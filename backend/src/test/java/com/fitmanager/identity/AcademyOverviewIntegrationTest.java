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
class AcademyOverviewIntegrationTest {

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
    void returnsConsolidatedOverviewIsolatedPerAcademyAndReflectsMembershipLifecycle(
            CapturedOutput output) throws Exception {
        int logBaseline = output.getOut().length();
        String adminPassword = "AdminPassword!2026";
        String anaPassword = "AnaPassword!2026";
        String studentPassword = "StudentPassword!2026";

        userRepository.saveAndFlush(
                User.createActive(
                        "Admin SaaS",
                        "admin@fitmanager.com",
                        passwordEncoder.encode(adminPassword),
                        true));
        String adminToken = loginAndExtractToken("admin@fitmanager.com", adminPassword);

        UUID academyAId =
                createAcademy(
                        adminToken,
                        """
                        {
                          "name": "FitManager Matriz",
                          "email": "matriz@fitmanager.com",
                          "phone": "+55 11 99999-1111",
                          "address": "Av. Paulista, 1000"
                        }
                        """);
        UUID academyBId = createAcademy(adminToken, "{\"name\":\"FitManager Filial\"}");

        Academy academyA = academyRepository.findById(academyAId).orElseThrow();
        Academy academyB = academyRepository.findById(academyBId).orElseThrow();

        JsonNode anaLinkA = linkProfessional(adminToken, academyAId, "Ana Souza", "ana@fit.com");
        String anaInvite = anaLinkA.path("activationToken").asText();
        String anaToken = activateAndLogin("ana@fit.com", anaInvite, anaPassword);
        linkProfessional(adminToken, academyBId, "Ana Souza", "ana@fit.com");

        JsonNode brunoLink = linkProfessional(adminToken, academyAId, "Bruno Pendente", "bruno@fit.com");
        UUID brunoMembershipId = UUID.fromString(brunoLink.path("membershipId").asText());

        JsonNode cesarLink = linkProfessional(adminToken, academyAId, "Cesar Inativo", "cesar@fit.com");
        UUID cesarMembershipId = UUID.fromString(cesarLink.path("membershipId").asText());
        mockMvc.perform(
                        patch("/api/v1/admin/academies/{academyId}/professionals/{id}/deactivate", academyAId, cesarMembershipId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        JsonNode daviLink = linkProfessional(adminToken, academyAId, "Davi Pendente Desativado", "davi@fit.com");
        UUID daviMembershipId = UUID.fromString(daviLink.path("membershipId").asText());
        mockMvc.perform(
                        patch("/api/v1/admin/academies/{academyId}/professionals/{id}/deactivate", academyAId, daviMembershipId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        User student1 =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Aluno Ativo",
                                "aluno1@fit.com",
                                passwordEncoder.encode(studentPassword),
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(student1, academyA, MembershipRole.STUDENT));
        String studentToken = loginAndExtractToken("aluno1@fit.com", studentPassword);

        User student2Pending =
                userRepository.saveAndFlush(
                        User.createPendingActivation("Aluno Pendente", "aluno2@fit.com", false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(student2Pending, academyA, MembershipRole.STUDENT));

        User student3Inactive =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Aluno Desativado",
                                "aluno3@fit.com",
                                passwordEncoder.encode(studentPassword),
                                false));
        UserAcademyMembership student3Membership =
                UserAcademyMembership.grant(student3Inactive, academyA, MembershipRole.STUDENT);
        student3Membership.deactivate();
        membershipRepository.saveAndFlush(student3Membership);

        User studentB =
                userRepository.saveAndFlush(
                        User.createPendingActivation("Aluno Filial", "alunob@fit.com", false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(studentB, academyB, MembershipRole.STUDENT));

        // 1. Escopo multi-academia sem X-Academy-Id exige seleção explícita (422)
        mockMvc.perform(get("/api/v1/academy/overview").header("Authorization", "Bearer " + anaToken))
                .andExpect(status().isUnprocessableEntity());

        // 2. Visão consolidada da Academia A sem vazar PII de alunos/profissionais
        MvcResult overviewAResult =
                mockMvc.perform(
                                get("/api/v1/academy/overview")
                                        .header("Authorization", "Bearer " + anaToken)
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                academyAId.toString()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.academy.id").value(academyAId.toString()))
                        .andExpect(jsonPath("$.academy.name").value("FitManager Matriz"))
                        .andExpect(jsonPath("$.academy.email").value("matriz@fitmanager.com"))
                        .andExpect(jsonPath("$.academy.phone").value("+55 11 99999-1111"))
                        .andExpect(jsonPath("$.academy.address").value("Av. Paulista, 1000"))
                        .andExpect(jsonPath("$.academy.active").value(true))
                        .andExpect(jsonPath("$.professionals.total").value(4))
                        .andExpect(jsonPath("$.professionals.active").value(2))
                        .andExpect(jsonPath("$.professionals.inactive").value(2))
                        .andExpect(jsonPath("$.professionals.pendingActivation").value(1))
                        .andExpect(jsonPath("$.students.total").value(3))
                        .andExpect(jsonPath("$.students.active").value(2))
                        .andExpect(jsonPath("$.students.inactive").value(1))
                        .andExpect(jsonPath("$.students.pendingActivation").value(1))
                        .andExpect(jsonPath("$.generatedAt").isNotEmpty())
                        .andReturn();
        assertThat(overviewAResult.getResponse().getContentAsString())
                .doesNotContain("aluno1@fit.com")
                .doesNotContain("Aluno Ativo")
                .doesNotContain("ana@fit.com")
                .doesNotContain("Ana Souza");

        // 3. Visão consolidada isolada para Academia B
        mockMvc.perform(
                        get("/api/v1/academy/overview")
                                .header("Authorization", "Bearer " + anaToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.academy.id").value(academyBId.toString()))
                .andExpect(jsonPath("$.academy.name").value("FitManager Filial"))
                .andExpect(jsonPath("$.professionals.total").value(1))
                .andExpect(jsonPath("$.professionals.active").value(1))
                .andExpect(jsonPath("$.professionals.inactive").value(0))
                .andExpect(jsonPath("$.professionals.pendingActivation").value(0))
                .andExpect(jsonPath("$.students.total").value(1))
                .andExpect(jsonPath("$.students.active").value(1))
                .andExpect(jsonPath("$.students.inactive").value(0))
                .andExpect(jsonPath("$.students.pendingActivation").value(1));

        // 4. Desativar profissional pendente atualiza os contadores imediatamente no SQL e no eixo Admin
        mockMvc.perform(
                        patch("/api/v1/professionals/{id}/deactivate", brunoMembershipId)
                                .header("Authorization", "Bearer " + anaToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyAId.toString()))
                .andExpect(status().isOk());

        mockMvc.perform(
                        get("/api/v1/admin/academies/{id}/overview", academyAId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.professionals.total").value(4))
                .andExpect(jsonPath("$.professionals.active").value(1))
                .andExpect(jsonPath("$.professionals.inactive").value(3))
                .andExpect(jsonPath("$.professionals.pendingActivation").value(0))
                .andExpect(jsonPath("$.students.total").value(3));

        // 4b. Reativar o profissional pendente restaura os contadores imediatamente
        mockMvc.perform(
                        patch(
                                        "/api/v1/admin/academies/{academyId}/professionals/{id}/reactivate",
                                        academyAId,
                                        brunoMembershipId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(
                        get("/api/v1/admin/academies/{id}/overview", academyAId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.professionals.total").value(4))
                .andExpect(jsonPath("$.professionals.active").value(2))
                .andExpect(jsonPath("$.professionals.inactive").value(2))
                .andExpect(jsonPath("$.professionals.pendingActivation").value(1));

        // 5. Segurança: 401 anônimo, 403 aluno e admin sem vínculo em /academy/overview, 404 admin inexistente
        mockMvc.perform(get("/api/v1/academy/overview")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/academy/overview").header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/academy/overview").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/admin/academies/{id}/overview", UUID.randomUUID())
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        // 6. Academia desativada permanece legível ao Administrador da Plataforma e bloqueada via AcademyScope
        mockMvc.perform(
                        patch("/api/v1/admin/academies/{id}/deactivate", academyBId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(
                        get("/api/v1/academy/overview")
                                .header("Authorization", "Bearer " + anaToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBId.toString()))
                .andExpect(status().isForbidden());

        mockMvc.perform(
                        get("/api/v1/admin/academies/{id}/overview", academyBId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.academy.active").value(false))
                .andExpect(jsonPath("$.professionals.total").value(1))
                .andExpect(jsonPath("$.students.total").value(1));

        String logs = output.getOut().substring(logBaseline);
        assertThat(logs)
                .doesNotContain(adminPassword)
                .doesNotContain(anaPassword)
                .doesNotContain(studentPassword)
                .doesNotContain(adminToken)
                .doesNotContain(anaToken)
                .doesNotContain(studentToken)
                .doesNotContain(anaInvite);
    }

    private UUID createAcademy(String adminToken, String payload) throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/admin/academies")
                                        .header("Authorization", "Bearer " + adminToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(payload))
                        .andExpect(status().isCreated())
                        .andReturn();
        return UUID.fromString(
                objectMapper
                        .readTree(result.getResponse().getContentAsString())
                        .path("id")
                        .asText());
    }

    private JsonNode linkProfessional(
            String adminToken, UUID academyId, String name, String email) throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/admin/academies/{id}/professionals", academyId)
                                        .header("Authorization", "Bearer " + adminToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"name\":\""
                                                        + name
                                                        + "\",\"email\":\""
                                                        + email
                                                        + "\"}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private String activateAndLogin(String email, String token, String password) throws Exception {
        mockMvc.perform(
                        post("/api/v1/auth/activate")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"token\":\""
                                                + token
                                                + "\",\"password\":\""
                                                + password
                                                + "\"}"))
                .andExpect(status().isOk());
        return loginAndExtractToken(email, password);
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
