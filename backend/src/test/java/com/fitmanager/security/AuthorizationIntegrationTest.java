package com.fitmanager.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitmanager.academy.Academy;
import com.fitmanager.academy.AcademyRepository;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.identity.ActivationTokenRepository;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserRepository;
import com.fitmanager.support.IntegrationTest;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@IntegrationTest
@Import(AuthorizationIntegrationTest.AuthorizationProbeController.class)
class AuthorizationIntegrationTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AcademyRepository academyRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserAcademyMembershipRepository membershipRepository;

    @Autowired
    private ActivationTokenRepository activationTokenRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @RestController
    static class AuthorizationProbeController {

        @RequirePlatformAdmin
        @GetMapping("/api/v1/admin/probe")
        String adminEndpoint() {
            return "admin-route-ok";
        }

        @RequirePlatformAdmin
        @GetMapping("/api/v1/method-admin-probe")
        String methodAdminEndpoint() {
            return "method-admin-ok";
        }

        @RequireAcademyProfessional
        @GetMapping("/api/v1/academy/professional-probe")
        String academyProfessionalEndpoint(AcademyScope scope) {
            return scope.academyId().toString();
        }

        @RequireAcademyMember
        @GetMapping("/api/v1/academy/member-probe")
        String academyMemberEndpoint(AcademyScope scope) {
            return scope.academyId() + ":" + scope.roles();
        }

        @GetMapping("/outside-api-probe")
        String outsideAllowlistEndpoint() {
            return "outside-ok";
        }
    }

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        activationTokenRepository.deleteAllInBatch();
        membershipRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
        academyRepository.deleteAllInBatch();
    }

    @Test
    void enforcesRoleAndAcademyScopedAuthorizationAcrossFilterChainAndMethodSecurity()
            throws Exception {
        Academy academyA = academyRepository.saveAndFlush(Academy.create("Academia Alpha"));
        Academy academyB = academyRepository.saveAndFlush(Academy.create("Academia Beta"));
        Academy foreignAcademy = academyRepository.saveAndFlush(Academy.create("Academia Estrangeira"));

        String rawPassword = "SenhaAutorizacao!2026";
        String encodedHash = passwordEncoder.encode(rawPassword);

        userRepository.saveAndFlush(
                User.createActive("Admin Plataforma", "admin@fit.com", encodedHash, true));
        User multiRoleUser =
                userRepository.saveAndFlush(
                        User.createActive("Lucas Multi", "lucas@fit.com", encodedHash, false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(multiRoleUser, academyA, MembershipRole.STUDENT));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(multiRoleUser, academyB, MembershipRole.PROFESSIONAL));

        // 1. Anônimos recebem 401 com WWW-Authenticate em /api/v1/**, /api/v1/admin/**, /actuator/beans e rotas fora da allowlist
        for (String protectedPath :
                new String[] {
                    "/api/v1/admin/probe",
                    "/api/v1/method-admin-probe",
                    "/api/v1/academy/professional-probe",
                    "/actuator/beans",
                    "/outside-api-probe"
                }) {
            mockMvc.perform(get(protectedPath))
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().string("WWW-Authenticate", Matchers.startsWith("Bearer")))
                    .andExpect(
                            content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        }

        String adminToken = loginAndExtractToken("admin@fit.com", rawPassword);
        String multiRoleToken = loginAndExtractToken("lucas@fit.com", rawPassword);

        // 2. Administrador da plataforma sem vínculo acessa rotas admin e actuator restrito, mas é bloqueado em rotas operacionais de academia (ADR-0001 §4)
        mockMvc.perform(get("/api/v1/admin/probe").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(content().string("admin-route-ok"));

        mockMvc.perform(
                        get("/api/v1/method-admin-probe")
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(content().string("method-admin-ok"));

        mockMvc.perform(get("/actuator/beans").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(
                        get("/api/v1/academy/professional-probe")
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403));

        // 3. Usuário comum é bloqueado em /api/v1/admin/**, /actuator/beans e @RequirePlatformAdmin
        mockMvc.perform(
                        get("/api/v1/admin/probe")
                                .header("Authorization", "Bearer " + multiRoleToken))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.title").value("Acesso negado"));

        mockMvc.perform(
                        get("/actuator/beans")
                                .header("Authorization", "Bearer " + multiRoleToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(
                        get("/api/v1/method-admin-probe")
                                .header("Authorization", "Bearer " + multiRoleToken))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.title").value("Acesso negado"));

        // 4. Multi-academia: sem X-Academy-Id -> 422; UUID malformado -> 400; academia sem vínculo -> 403
        mockMvc.perform(
                        get("/api/v1/academy/professional-probe")
                                .header("Authorization", "Bearer " + multiRoleToken))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(422));

        mockMvc.perform(
                        get("/api/v1/academy/professional-probe")
                                .header("Authorization", "Bearer " + multiRoleToken)
                                .header(SecurityAuthorizationService.ACADEMY_ID_HEADER, "uuid-invalido"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400));

        UUID foreignId = foreignAcademy.getId();
        mockMvc.perform(
                        get("/api/v1/academy/member-probe")
                                .header("Authorization", "Bearer " + multiRoleToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        foreignId.toString()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        // 5. Papel validado no escopo da academia selecionada: STUDENT na Alpha (403 em PROFESSIONAL, 200 em member) vs PROFESSIONAL na Beta (200)
        mockMvc.perform(
                        get("/api/v1/academy/professional-probe")
                                .header("Authorization", "Bearer " + multiRoleToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyA.getId().toString()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(
                        get("/api/v1/academy/member-probe")
                                .header("Authorization", "Bearer " + multiRoleToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyA.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString(academyA.getId().toString())));

        mockMvc.perform(
                        get("/api/v1/academy/professional-probe")
                                .header("Authorization", "Bearer " + multiRoleToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyB.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(content().string(academyB.getId().toString()));

        // 6. Rota autenticada fora de /api/v1/** libera com JWT válido
        mockMvc.perform(
                        get("/outside-api-probe")
                                .header("Authorization", "Bearer " + multiRoleToken))
                .andExpect(status().isOk())
                .andExpect(content().string("outside-ok"));
    }

    private String loginAndExtractToken(String email, String password) throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"email\":\""
                                                        + email
                                                        + "\",\"password\":\""
                                                        + password
                                                        + "\"}"))
                        .andExpect(status().isOk())
                        .andReturn();
        return objectMapper
                .readTree(result.getResponse().getContentAsString())
                .path("accessToken")
                .asText();
    }
}
