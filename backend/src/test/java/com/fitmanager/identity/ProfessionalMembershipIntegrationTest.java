package com.fitmanager.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitmanager.academy.Academy;
import com.fitmanager.academy.AcademyRepository;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.security.SecurityAuthorizationService;
import com.fitmanager.support.IntegrationTest;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@IntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class ProfessionalMembershipIntegrationTest {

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

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        activationTokenRepository.deleteAllInBatch();
        membershipRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
        academyRepository.deleteAllInBatch();
    }

    @Test
    void linksProfessionalsByAdminAndAcademyScopeSupportsMultiAcademyAndEnforcesIsolation(
            CapturedOutput output) throws Exception {
        int logBaseline = output.getOut().length();
        String adminPassword = "AdminPassword!2026";
        String anaPassword = "AnaPassword!2026";
        String brunoPassword = "BrunoPassword!2026";
        String carlaPassword = "CarlaPassword!2026";
        String studentPassword = "StudentPassword!2026";
        String inactiveUserPassword = "InactivePassword!2026";

        userRepository.saveAndFlush(
                User.createActive(
                        "Admin SaaS",
                        "admin@fitmanager.com",
                        passwordEncoder.encode(adminPassword),
                        true));

        String adminToken = loginAndExtractToken("admin@fitmanager.com", adminPassword);

        UUID academyAId = createAcademy(adminToken, "FitManager A");
        UUID academyBId = createAcademy(adminToken, "FitManager B");
        UUID inactiveAcademyId = createAcademy(adminToken, "FitManager Encerrada");
        mockMvc.perform(
                        patch("/api/v1/admin/academies/{id}/deactivate", inactiveAcademyId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        // 1. Admin vincula primeiro profissional em Academy A (novo usuário + token de ativação)
        MvcResult firstLinkResult =
                mockMvc.perform(
                                post("/api/v1/admin/academies/{id}/professionals", academyAId)
                                        .header("Authorization", "Bearer " + adminToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"name\":\"  Ana Souza  \",\"email\":\"  ANA.SOUZA@FitManager.COM  \"}"))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.membershipId").isNotEmpty())
                        .andExpect(jsonPath("$.academyId").value(academyAId.toString()))
                        .andExpect(jsonPath("$.role").value("PROFESSIONAL"))
                        .andExpect(jsonPath("$.userStatus").value("PENDING_ACTIVATION"))
                        .andExpect(jsonPath("$.activationRequired").value(true))
                        .andExpect(jsonPath("$.activationToken").isNotEmpty())
                        .andExpect(jsonPath("$.expiresAt").isNotEmpty())
                        .andReturn();

        JsonNode firstLinkJson =
                objectMapper.readTree(firstLinkResult.getResponse().getContentAsString());
        UUID anaFirstMembershipId = UUID.fromString(firstLinkJson.path("membershipId").asText());
        UUID anaUserId = UUID.fromString(firstLinkJson.path("userId").asText());
        String anaInviteToken = firstLinkJson.path("activationToken").asText();

        UserAcademyMembership persistedAnaMembership =
                membershipRepository.findById(anaFirstMembershipId).orElseThrow();
        assertThat(persistedAnaMembership.isActive()).isTrue();
        assertThat(persistedAnaMembership.getRole()).isEqualTo(MembershipRole.PROFESSIONAL);

        // 2. Profissional ativada e autenticada opera normalmente e conflita em vínculo duplicado
        mockMvc.perform(
                        post("/api/v1/auth/activate")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"token\":\""
                                                + anaInviteToken
                                                + "\",\"password\":\""
                                                + anaPassword
                                                + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        String anaToken = loginAndExtractToken("ana.souza@fitmanager.com", anaPassword);

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + anaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberships.length()").value(1))
                .andExpect(jsonPath("$.memberships[0].academyId").value(academyAId.toString()))
                .andExpect(jsonPath("$.memberships[0].role").value("PROFESSIONAL"));

        mockMvc.perform(
                        post("/api/v1/admin/academies/{id}/professionals", academyAId)
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Ana Souza\",\"email\":\"ana.souza@fitmanager.com\"}"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        // 3. Profissional ativa reativa vínculo inativo existente dentro da própria academia
        Academy academyA = academyRepository.findById(academyAId).orElseThrow();
        User bruno =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Bruno Lima",
                                "bruno@fitmanager.com",
                                passwordEncoder.encode(brunoPassword),
                                false));
        UserAcademyMembership brunoInactiveMembership =
                UserAcademyMembership.grant(bruno, academyA, MembershipRole.PROFESSIONAL);
        brunoInactiveMembership.deactivate();
        brunoInactiveMembership = membershipRepository.saveAndFlush(brunoInactiveMembership);

        mockMvc.perform(
                        post("/api/v1/professionals")
                                .header("Authorization", "Bearer " + anaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Bruno Alterado\",\"email\":\"bruno@fitmanager.com\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.membershipId").value(brunoInactiveMembership.getId().toString()))
                .andExpect(jsonPath("$.userId").value(bruno.getId().toString()))
                .andExpect(jsonPath("$.userStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.activationRequired").value(false))
                .andExpect(jsonPath("$.activationToken").value(Matchers.nullValue()));
        assertThat(userRepository.findById(bruno.getId()).orElseThrow().getName())
                .isEqualTo("Bruno Lima");

        // 4. Multi-academia: Admin vincula Ana (já ACTIVE) em Academy B sem redefinir senha ou nome
        mockMvc.perform(
                        post("/api/v1/admin/academies/{id}/professionals", academyBId)
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Nome Ignorado\",\"email\":\"ana.souza@fitmanager.com\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").value(anaUserId.toString()))
                .andExpect(jsonPath("$.academyId").value(academyBId.toString()))
                .andExpect(jsonPath("$.userStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.activationRequired").value(false))
                .andExpect(jsonPath("$.activationToken").value(Matchers.nullValue()));
        assertThat(userRepository.findById(anaUserId).orElseThrow().getName())
                .isEqualTo("Ana Souza");

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + anaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberships.length()").value(2));

        // 5. Ana com 2 vínculos precisa informar X-Academy-Id em POST /api/v1/professionals
        mockMvc.perform(
                        post("/api/v1/professionals")
                                .header("Authorization", "Bearer " + anaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Carla Dias\",\"email\":\"carla@fitmanager.com\"}"))
                .andExpect(status().isUnprocessableEntity());

        MvcResult carlaLinkResult =
                mockMvc.perform(
                                post("/api/v1/professionals")
                                        .header("Authorization", "Bearer " + anaToken)
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                academyBId.toString())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"name\":\"Carla Dias\",\"email\":\"carla@fitmanager.com\"}"))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.academyId").value(academyBId.toString()))
                        .andExpect(jsonPath("$.userStatus").value("PENDING_ACTIVATION"))
                        .andExpect(jsonPath("$.activationRequired").value(true))
                        .andExpect(jsonPath("$.activationToken").isNotEmpty())
                        .andReturn();

        String carlaInviteToken =
                objectMapper
                        .readTree(carlaLinkResult.getResponse().getContentAsString())
                        .path("activationToken")
                        .asText();
        mockMvc.perform(
                        post("/api/v1/auth/activate")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"token\":\""
                                                + carlaInviteToken
                                                + "\",\"password\":\""
                                                + carlaPassword
                                                + "\"}"))
                .andExpect(status().isOk());
        String carlaToken = loginAndExtractToken("carla@fitmanager.com", carlaPassword);
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + carlaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberships.length()").value(1))
                .andExpect(jsonPath("$.memberships[0].academyId").value(academyBId.toString()));

        MvcResult diegoLinkResult =
                mockMvc.perform(
                                post("/api/v1/professionals")
                                        .header("Authorization", "Bearer " + anaToken)
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                academyAId.toString())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"name\":\"Diego Martins\",\"email\":\"diego@fitmanager.com\"}"))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.academyId").value(academyAId.toString()))
                        .andExpect(jsonPath("$.userStatus").value("PENDING_ACTIVATION"))
                        .andReturn();
        String diegoInviteToken =
                objectMapper
                        .readTree(diegoLinkResult.getResponse().getContentAsString())
                        .path("activationToken")
                        .asText();

        // 6. Bloqueios de segurança, usuário/academia inativos e 404
        mockMvc.perform(
                        post("/api/v1/professionals")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"X\",\"email\":\"x@fitmanager.com\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(
                        post("/api/v1/professionals")
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"X\",\"email\":\"x@fitmanager.com\"}"))
                .andExpect(status().isForbidden());

        User student =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Lucas Aluno",
                                "lucas@fitmanager.com",
                                passwordEncoder.encode(studentPassword),
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(student, academyA, MembershipRole.STUDENT));
        String studentToken = loginAndExtractToken("lucas@fitmanager.com", studentPassword);

        mockMvc.perform(
                        post("/api/v1/professionals")
                                .header("Authorization", "Bearer " + studentToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"X\",\"email\":\"x@fitmanager.com\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(
                        post("/api/v1/admin/academies/{id}/professionals", inactiveAcademyId)
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"X\",\"email\":\"x@fitmanager.com\"}"))
                .andExpect(status().isUnprocessableEntity());

        User inactiveUser =
                User.createActive(
                        "Usuario Desativado",
                        "desativado@fitmanager.com",
                        passwordEncoder.encode(inactiveUserPassword),
                        false);
        inactiveUser.deactivate();
        userRepository.saveAndFlush(inactiveUser);

        mockMvc.perform(
                        post("/api/v1/admin/academies/{id}/professionals", academyAId)
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Usuario Desativado\",\"email\":\"desativado@fitmanager.com\"}"))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(
                        post("/api/v1/admin/academies/{id}/professionals", UUID.randomUUID())
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"X\",\"email\":\"x@fitmanager.com\"}"))
                .andExpect(status().isNotFound());

        String logs = output.getOut().substring(logBaseline);
        assertThat(logs)
                .doesNotContain(adminPassword)
                .doesNotContain(anaPassword)
                .doesNotContain(brunoPassword)
                .doesNotContain(carlaPassword)
                .doesNotContain(studentPassword)
                .doesNotContain(inactiveUserPassword)
                .doesNotContain(adminToken)
                .doesNotContain(anaToken)
                .doesNotContain(carlaToken)
                .doesNotContain(studentToken)
                .doesNotContain(anaInviteToken)
                .doesNotContain(carlaInviteToken)
                .doesNotContain(diegoInviteToken);
    }

    private UUID createAcademy(String adminToken, String name) throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/admin/academies")
                                        .header("Authorization", "Bearer " + adminToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"" + name + "\"}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        return UUID.fromString(
                objectMapper
                        .readTree(result.getResponse().getContentAsString())
                        .path("id")
                        .asText());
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
