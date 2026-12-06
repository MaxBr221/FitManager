package com.fitmanager.academy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.identity.ActivationTokenRepository;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserRepository;
import com.fitmanager.security.RequireAcademyMember;
import com.fitmanager.support.IntegrationTest;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@IntegrationTest
@Import(AcademyIntegrationTest.AcademyScopeProbeController.class)
@ExtendWith(OutputCaptureExtension.class)
class AcademyIntegrationTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    private Flyway flyway;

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
    static class AcademyScopeProbeController {

        @RequireAcademyMember
        @GetMapping("/api/v1/academy-status-probe")
        String activeScope(AcademyScope scope) {
            return scope.academyId().toString();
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
    void managesAcademiesEndToEndWithFlywayV4AndImmediateDeactivationCascade(
            CapturedOutput output) throws Exception {
        int logBaseline = output.getOut().length();

        assertThat(flyway.info().applied())
                .extracting(m -> m.getVersion().getVersion())
                .contains("1", "2", "3", "4");

        String adminPassword = "AdminPassword!2026";
        String memberPassword = "MemberPassword!2026";
        userRepository.saveAndFlush(
                User.createActive(
                        "Admin SaaS",
                        "admin@fitmanager.com",
                        passwordEncoder.encode(adminPassword),
                        true));
        User professionalUser =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Carla Profissional",
                                "carla@fitmanager.com",
                                passwordEncoder.encode(memberPassword),
                                false));

        String adminToken = loginAndExtractToken("admin@fitmanager.com", adminPassword);

        // 1. Criação com campos completos + permissão para homônimos sem conflito global
        MvcResult firstCreate =
                mockMvc.perform(
                                post("/api/v1/admin/academies")
                                        .header("Authorization", "Bearer " + adminToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {
                                                  "name": "  FitManager Centro  ",
                                                  "email": "  CENTRO@FitManager.COM  ",
                                                  "phone": "  +55 11 98888-7777  ",
                                                  "address": "  Av. Brasil, 100  "
                                                }
                                                """))
                        .andExpect(status().isCreated())
                        .andExpect(header().string("Location", Matchers.containsString("/api/v1/admin/academies/")))
                        .andExpect(jsonPath("$.name").value("FitManager Centro"))
                        .andExpect(jsonPath("$.email").value("centro@fitmanager.com"))
                        .andExpect(jsonPath("$.phone").value("+55 11 98888-7777"))
                        .andExpect(jsonPath("$.address").value("Av. Brasil, 100"))
                        .andExpect(jsonPath("$.active").value(true))
                        .andReturn();

        JsonNode createdJson = objectMapper.readTree(firstCreate.getResponse().getContentAsString());
        UUID academyOneId = UUID.fromString(createdJson.path("id").asText());

        mockMvc.perform(
                        post("/api/v1/admin/academies")
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"FitManager Centro\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(Matchers.not(academyOneId.toString())))
                .andExpect(jsonPath("$.email").value(Matchers.nullValue()));

        // 2. Consulta por ID, 404 para UUID inexistente, listagem e filtro active
        mockMvc.perform(
                        get("/api/v1/admin/academies/{id}", academyOneId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(academyOneId.toString()));

        mockMvc.perform(
                        get("/api/v1/admin/academies/{id}", UUID.randomUUID())
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));

        mockMvc.perform(
                        get("/api/v1/admin/academies")
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // 3. Atualização cadastral limpa campos enviados em branco para null no PostgreSQL
        mockMvc.perform(
                        put("/api/v1/admin/academies/{id}", academyOneId)
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "name": "FitManager Unidade 1",
                                          "email": "",
                                          "phone": "   ",
                                          "address": "Rua das Flores, 50"
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("FitManager Unidade 1"))
                .andExpect(jsonPath("$.email").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.phone").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.address").value("Rua das Flores, 50"));

        // 4. Usuário vinculado opera normalmente enquanto academia está ativa e recebe 403 nos endpoints admin
        Academy persistedAcademyOne = academyRepository.findById(academyOneId).orElseThrow();
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(
                        professionalUser, persistedAcademyOne, MembershipRole.PROFESSIONAL));

        String memberToken = loginAndExtractToken("carla@fitmanager.com", memberPassword);

        mockMvc.perform(
                        post("/api/v1/admin/academies")
                                .header("Authorization", "Bearer " + memberToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Nao Permitido\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberships.length()").value(1))
                .andExpect(jsonPath("$.memberships[0].academyId").value(academyOneId.toString()));

        mockMvc.perform(
                        get("/api/v1/academy-status-probe")
                                .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isOk())
                .andExpect(content().string(academyOneId.toString()));

        // 5. Desativação pelo Admin exclui imediatamente o escopo em /me e na rota da academia + reflete no filtro ?active=false
        mockMvc.perform(
                        patch("/api/v1/admin/academies/{id}/deactivate", academyOneId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(
                        get("/api/v1/admin/academies")
                                .param("active", "false")
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(academyOneId.toString()));

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberships.length()").value(0));

        mockMvc.perform(
                        get("/api/v1/academy-status-probe")
                                .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        // 6. Reativação restaura acesso imediatamente sem reemitir JWT
        mockMvc.perform(
                        patch("/api/v1/admin/academies/{id}/reactivate", academyOneId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberships.length()").value(1));

        mockMvc.perform(
                        get("/api/v1/academy-status-probe")
                                .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isOk())
                .andExpect(content().string(academyOneId.toString()));

        String logs = output.getOut().substring(logBaseline);
        assertThat(logs)
                .doesNotContain(adminPassword)
                .doesNotContain(memberPassword)
                .doesNotContain(adminToken)
                .doesNotContain(memberToken);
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
