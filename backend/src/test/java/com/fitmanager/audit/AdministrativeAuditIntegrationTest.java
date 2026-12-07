package com.fitmanager.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitmanager.academy.Academy;
import com.fitmanager.academy.AcademyRepository;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.identity.AccessProvisioningService;
import com.fitmanager.identity.ActivationTokenRepository;
import com.fitmanager.identity.ProvisionAcademyAccessCommand;
import com.fitmanager.identity.ProvisionAccessResult;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserRepository;
import com.fitmanager.support.IntegrationTest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@IntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class AdministrativeAuditIntegrationTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired private Flyway flyway;
    @Autowired private MockMvc mockMvc;
    @Autowired private AcademyRepository academyRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserAcademyMembershipRepository membershipRepository;
    @Autowired private ActivationTokenRepository activationTokenRepository;
    @Autowired private AccessProvisioningService provisioningService;
    @Autowired private PasswordEncoder passwordEncoder;

    @MockitoSpyBean private AdministrativeAuditEventRepository auditEventRepository;

    private record ExpectedAuditEntry(
            UUID actorUserId,
            AuditOrigin origin,
            UUID academyId,
            AdministrativeAction action,
            AuditTargetType targetType,
            UUID targetId) {}

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        auditEventRepository.deleteAllInBatch();
        activationTokenRepository.deleteAllInBatch();
        membershipRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
        academyRepository.deleteAllInBatch();
    }

    @Test
    void recordsAndQueriesAdministrativeActionsEndToEndInReverseOrderWithoutPii(
            CapturedOutput output) throws Exception {
        int logBaseline = output.getOut().length();
        assertThat(flyway.info().applied())
                .extracting(m -> m.getVersion().getVersion())
                .contains("1", "2", "3", "4", "5");

        String adminPassword = "AdminPassword!2026";
        String anaPassword = "AnaPassword!2026";
        String studentPassword = "StudentPassword!2026";

        User admin =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Admin SaaS",
                                "admin@fitmanager.com",
                                passwordEncoder.encode(adminPassword),
                                true));
        String adminToken = loginAndExtractToken("admin@fitmanager.com", adminPassword);

        // 1. Fluxo na Academia A (admin e escopo profissional)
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

        mockMvc.perform(
                        put("/api/v1/admin/academies/{id}", academyAId)
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"FitManager Matriz Editada\"}"))
                .andExpect(status().isOk());

        JsonNode anaLink =
                linkByAdmin(adminToken, academyAId, "Ana Souza", "ana@fit.com");
        UUID anaMembershipId = UUID.fromString(anaLink.path("membershipId").asText());
        UUID anaUserId = UUID.fromString(anaLink.path("userId").asText());
        String anaInvite = anaLink.path("activationToken").asText();
        String anaToken = activateAndLogin("ana@fit.com", anaInvite, anaPassword);

        JsonNode brunoLink =
                linkInAcademy(anaToken, "Bruno Costa", "bruno@fit.com");
        UUID brunoMembershipId = UUID.fromString(brunoLink.path("membershipId").asText());
        String brunoInvite1 = brunoLink.path("activationToken").asText();

        // Falhas de regra (422 autodesativação e 409 duplicado) não podem gerar eventos
        mockMvc.perform(
                        patch("/api/v1/professionals/{id}/deactivate", anaMembershipId)
                                .header("Authorization", "Bearer " + anaToken))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        post("/api/v1/professionals")
                                .header("Authorization", "Bearer " + anaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Bruno\",\"email\":\"bruno@fit.com\"}"))
                .andExpect(status().isConflict());

        mockMvc.perform(
                        put("/api/v1/professionals/{id}", brunoMembershipId)
                                .header("Authorization", "Bearer " + anaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Bruno Atualizado\"}"))
                .andExpect(status().isOk());

        MvcResult reissueResult =
                mockMvc.perform(
                                post("/api/v1/professionals/{id}/reissue-invite", brunoMembershipId)
                                        .header("Authorization", "Bearer " + anaToken))
                        .andExpect(status().isOk())
                        .andReturn();
        String brunoInvite2 =
                objectMapper
                        .readTree(reissueResult.getResponse().getContentAsString())
                        .path("activationToken")
                        .asText();

        mockMvc.perform(
                        patch("/api/v1/professionals/{id}/deactivate", brunoMembershipId)
                                .header("Authorization", "Bearer " + anaToken))
                .andExpect(status().isOk());

        // Operação idempotente via Admin também gera evento
        mockMvc.perform(
                        patch(
                                        "/api/v1/admin/academies/{academyId}/professionals/{id}/deactivate",
                                        academyAId,
                                        brunoMembershipId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(
                        patch(
                                        "/api/v1/admin/academies/{academyId}/professionals/{id}/reactivate",
                                        academyAId,
                                        brunoMembershipId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        ProvisionAccessResult studentProvision =
                provisioningService.provisionInAcademy(
                        new AcademyScope(academyAId, Set.of(MembershipRole.PROFESSIONAL)),
                        anaUserId,
                        new ProvisionAcademyAccessCommand(
                                "Clara Aluna", "clara@fit.com", MembershipRole.STUDENT));
        String studentInvite = studentProvision.activationToken();
        String studentToken = activateAndLogin("clara@fit.com", studentInvite, studentPassword);

        // 2. Fluxo isolado na Academia B (inclui desativação e reativação da academia)
        UUID academyBId = createAcademy(adminToken, "{\"name\":\"FitManager Filial\"}");
        mockMvc.perform(
                        patch("/api/v1/admin/academies/{id}/deactivate", academyBId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(
                        patch("/api/v1/admin/academies/{id}/reactivate", academyBId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(
                        patch("/api/v1/admin/academies/{id}/deactivate", academyBId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        // 3. Consulta paginada da Academia A (10 eventos, mais recentes primeiro, zero PII)
        List<ExpectedAuditEntry> expectedAcademyA =
                List.of(
                        new ExpectedAuditEntry(
                                anaUserId,
                                AuditOrigin.ACADEMY_SCOPE,
                                academyAId,
                                AdministrativeAction.STUDENT_LINKED,
                                AuditTargetType.MEMBERSHIP,
                                studentProvision.membershipId()),
                        new ExpectedAuditEntry(
                                admin.getId(),
                                AuditOrigin.PLATFORM_ADMIN,
                                academyAId,
                                AdministrativeAction.PROFESSIONAL_REACTIVATED,
                                AuditTargetType.MEMBERSHIP,
                                brunoMembershipId),
                        new ExpectedAuditEntry(
                                admin.getId(),
                                AuditOrigin.PLATFORM_ADMIN,
                                academyAId,
                                AdministrativeAction.PROFESSIONAL_DEACTIVATED,
                                AuditTargetType.MEMBERSHIP,
                                brunoMembershipId),
                        new ExpectedAuditEntry(
                                anaUserId,
                                AuditOrigin.ACADEMY_SCOPE,
                                academyAId,
                                AdministrativeAction.PROFESSIONAL_DEACTIVATED,
                                AuditTargetType.MEMBERSHIP,
                                brunoMembershipId),
                        new ExpectedAuditEntry(
                                anaUserId,
                                AuditOrigin.ACADEMY_SCOPE,
                                academyAId,
                                AdministrativeAction.PROFESSIONAL_INVITE_REISSUED,
                                AuditTargetType.MEMBERSHIP,
                                brunoMembershipId),
                        new ExpectedAuditEntry(
                                anaUserId,
                                AuditOrigin.ACADEMY_SCOPE,
                                academyAId,
                                AdministrativeAction.PROFESSIONAL_UPDATED,
                                AuditTargetType.MEMBERSHIP,
                                brunoMembershipId),
                        new ExpectedAuditEntry(
                                anaUserId,
                                AuditOrigin.ACADEMY_SCOPE,
                                academyAId,
                                AdministrativeAction.PROFESSIONAL_LINKED,
                                AuditTargetType.MEMBERSHIP,
                                brunoMembershipId),
                        new ExpectedAuditEntry(
                                admin.getId(),
                                AuditOrigin.PLATFORM_ADMIN,
                                academyAId,
                                AdministrativeAction.PROFESSIONAL_LINKED,
                                AuditTargetType.MEMBERSHIP,
                                anaMembershipId),
                        new ExpectedAuditEntry(
                                admin.getId(),
                                AuditOrigin.PLATFORM_ADMIN,
                                academyAId,
                                AdministrativeAction.ACADEMY_UPDATED,
                                AuditTargetType.ACADEMY,
                                academyAId),
                        new ExpectedAuditEntry(
                                admin.getId(),
                                AuditOrigin.PLATFORM_ADMIN,
                                academyAId,
                                AdministrativeAction.ACADEMY_CREATED,
                                AuditTargetType.ACADEMY,
                                academyAId));

        List<ExpectedAuditEntry> actualAcademyA = new ArrayList<>();
        List<Instant> timestampsA = new ArrayList<>();
        StringBuilder rawResponsesA = new StringBuilder();
        for (int page = 0; page < 3; page++) {
            MvcResult res =
                    mockMvc.perform(
                                    get("/api/v1/admin/academies/{id}/audit-events", academyAId)
                                            .param("page", String.valueOf(page))
                                            .param("size", "4")
                                            .header("Authorization", "Bearer " + adminToken))
                            .andExpect(status().isOk())
                            .andExpect(jsonPath("$.page").value(page))
                            .andExpect(jsonPath("$.size").value(4))
                            .andExpect(jsonPath("$.totalElements").value(10))
                            .andExpect(jsonPath("$.totalPages").value(3))
                            .andReturn();
            String body = res.getResponse().getContentAsString();
            rawResponsesA.append(body);
            for (JsonNode item : objectMapper.readTree(body).path("items")) {
                timestampsA.add(Instant.parse(item.path("occurredAt").asText()));
                actualAcademyA.add(
                        new ExpectedAuditEntry(
                                UUID.fromString(item.path("actorUserId").asText()),
                                AuditOrigin.valueOf(item.path("origin").asText()),
                                UUID.fromString(item.path("academyId").asText()),
                                AdministrativeAction.valueOf(item.path("action").asText()),
                                AuditTargetType.valueOf(item.path("targetType").asText()),
                                UUID.fromString(item.path("targetId").asText())));
            }
        }

        assertThat(actualAcademyA).containsExactlyElementsOf(expectedAcademyA);
        for (int i = 1; i < timestampsA.size(); i++) {
            assertThat(timestampsA.get(i - 1)).isAfterOrEqualTo(timestampsA.get(i));
        }
        assertThat(rawResponsesA.toString())
                .doesNotContain(academyBId.toString())
                .doesNotContain("Ana Souza")
                .doesNotContain("ana@fit.com")
                .doesNotContain("Bruno")
                .doesNotContain("bruno@fit.com")
                .doesNotContain("Clara")
                .doesNotContain("clara@fit.com")
                .doesNotContain("FitManager Matriz")
                .doesNotContain(anaInvite)
                .doesNotContain(brunoInvite1)
                .doesNotContain(brunoInvite2)
                .doesNotContain(studentInvite);

        // 4. Academia B desativada preserva consulta histórica isolada
        mockMvc.perform(
                        get("/api/v1/admin/academies/{id}/audit-events", academyBId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.items[0].action").value("ACADEMY_DEACTIVATED"))
                .andExpect(jsonPath("$.items[1].action").value("ACADEMY_REACTIVATED"))
                .andExpect(jsonPath("$.items[2].action").value("ACADEMY_DEACTIVATED"))
                .andExpect(jsonPath("$.items[3].action").value("ACADEMY_CREATED"));

        // 5. Autorização e validação da rota de auditoria
        mockMvc.perform(get("/api/v1/admin/academies/{id}/audit-events", academyAId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        get("/api/v1/admin/academies/{id}/audit-events", academyAId)
                                .header("Authorization", "Bearer " + anaToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/admin/academies/{id}/audit-events", academyAId)
                                .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/admin/academies/{id}/audit-events", UUID.randomUUID())
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        get("/api/v1/admin/academies/{id}/audit-events", academyAId)
                                .param("page", "-1")
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        String logs = output.getOut().substring(logBaseline);
        assertThat(logs)
                .doesNotContain(adminPassword)
                .doesNotContain(anaPassword)
                .doesNotContain(studentPassword)
                .doesNotContain(adminToken)
                .doesNotContain(anaToken)
                .doesNotContain(studentToken)
                .doesNotContain(anaInvite)
                .doesNotContain(brunoInvite1)
                .doesNotContain(brunoInvite2)
                .doesNotContain(studentInvite);
    }

    @Test
    void rollsBackBusinessMutationWhenAuditPersistenceFails() throws Exception {
        String adminPassword = "AdminPassword!2026";
        String anaPassword = "AnaPassword!2026";

        userRepository.saveAndFlush(
                User.createActive(
                        "Admin SaaS",
                        "admin@fitmanager.com",
                        passwordEncoder.encode(adminPassword),
                        true));
        String adminToken = loginAndExtractToken("admin@fitmanager.com", adminPassword);
        Academy academy = academyRepository.saveAndFlush(Academy.create("Academia Rollback"));

        User ana =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Ana",
                                "ana@fit.com",
                                passwordEncoder.encode(anaPassword),
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(ana, academy, MembershipRole.PROFESSIONAL));
        String anaToken = loginAndExtractToken("ana@fit.com", anaPassword);

        User target =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Target",
                                "target@fit.com",
                                passwordEncoder.encode(anaPassword),
                                false));
        UserAcademyMembership targetMembership =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(target, academy, MembershipRole.PROFESSIONAL));

        long auditCountBefore = auditEventRepository.count();
        long academyCountBefore = academyRepository.count();

        doThrow(new DataAccessResourceFailureException("Falha simulada de auditoria"))
                .when(auditEventRepository)
                .saveAndFlush(any(AdministrativeAuditEvent.class));

        mockMvc.perform(
                        post("/api/v1/admin/academies")
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Academia Que Deve Reverter\"}"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        assertThat(academyRepository.count()).isEqualTo(academyCountBefore);
        assertThat(auditEventRepository.count()).isEqualTo(auditCountBefore);

        mockMvc.perform(
                        patch("/api/v1/professionals/{id}/deactivate", targetMembership.getId())
                                .header("Authorization", "Bearer " + anaToken))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        UserAcademyMembership persistedTarget =
                membershipRepository.findById(targetMembership.getId()).orElseThrow();
        assertThat(persistedTarget.isActive()).isTrue();
        assertThat(persistedTarget.getDeactivatedAt()).isNull();
        assertThat(auditEventRepository.count()).isEqualTo(auditCountBefore);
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

    private JsonNode linkByAdmin(
            String adminToken, UUID academyId, String name, String email) throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/admin/academies/{id}/professionals", academyId)
                                        .header("Authorization", "Bearer " + adminToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"" + name + "\",\"email\":\"" + email + "\"}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private JsonNode linkInAcademy(String token, String name, String email) throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/professionals")
                                        .header("Authorization", "Bearer " + token)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"" + name + "\",\"email\":\"" + email + "\"}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private String activateAndLogin(String email, String token, String password) throws Exception {
        mockMvc.perform(
                        post("/api/v1/auth/activate")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"token\":\"" + token + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk());
        return loginAndExtractToken(email, password);
    }

    private String loginAndExtractToken(String email, String password) throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                        .andExpect(status().isOk())
                        .andReturn();
        return objectMapper
                .readTree(result.getResponse().getContentAsString())
                .path("accessToken")
                .asText();
    }
}
