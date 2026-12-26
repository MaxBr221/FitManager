package com.fitmanager.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitmanager.academy.Academy;
import com.fitmanager.academy.AcademyRepository;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserRepository;
import com.fitmanager.security.JwtTokenService;
import com.fitmanager.support.IntegrationTest;
import com.fitmanager.support.TestDatabaseCleaner;
import com.fitmanager.support.TestPasswordHashes;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
@TestPropertySource(
        properties = {
            "fitmanager.billing.enabled=true",
            "fitmanager.billing.provider=NOOP_SANDBOX",
            "fitmanager.billing.webhook-secret=fitmanager-test-webhook-secret-32-bytes-minimum!!"
        })
class SubscriptionDelinquencyAndReportsIntegrationTest {

    private static final UUID STARTER_PLAN_ID =
            UUID.fromString("20000000-0000-4000-8000-000000000002");
    private static final UUID PRO_PLAN_ID =
            UUID.fromString("20000000-0000-4000-8000-000000000003");

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private AcademyRepository academyRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserAcademyMembershipRepository membershipRepository;
    @Autowired private JwtTokenService jwtTokenService;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        TestDatabaseCleaner.cleanPreservingSeededStandardLibrary(jdbcTemplate);
    }

    @Test
    void handlesDelinquencyExpirationCancellationReasonAndCommercialReport() throws Exception {
        User admin =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Admin Reports",
                                "admin.saas07@fitmanager.local",
                                TestPasswordHashes.VALID_BCRYPT_HASH,
                                true));
        String adminToken =
                jwtTokenService
                        .issueAccessToken(admin.getId(), admin.getEmail(), admin.getTokenVersion())
                        .token();

        Academy a1 = academyRepository.saveAndFlush(Academy.create("Academia Um"));
        Academy a2 = academyRepository.saveAndFlush(Academy.create("Academia Dois"));
        Academy a3 = academyRepository.saveAndFlush(Academy.create("Academia Tres"));

        User pro =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Pro Reports",
                                "pro.saas07@fitmanager.local",
                                TestPasswordHashes.VALID_BCRYPT_HASH,
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(pro, a1, MembershipRole.PROFESSIONAL));
        String proToken =
                jwtTokenService
                        .issueAccessToken(pro.getId(), pro.getEmail(), pro.getTokenVersion())
                        .token();

        // Profissional recebe 403 no relatório comercial
        mockMvc.perform(
                        get("/api/v1/admin/billing/reports/summary")
                                .header("Authorization", "Bearer " + proToken))
                .andExpect(status().isForbidden());

        UUID sub1 = createSub(adminToken, a1.getId(), PRO_PLAN_ID);
        UUID sub2 = createSub(adminToken, a2.getId(), STARTER_PLAN_ID);
        UUID sub3 = createSub(adminToken, a3.getId(), STARTER_PLAN_ID);

        // Confirmar pagamento sub1 e sub2 -> ACTIVE (sincroniza plan_id na academia)
        mockMvc.perform(
                        patch("/api/v1/admin/subscriptions/{id}/confirm-payment", sub1)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        assertThat(academyRepository.findById(a1.getId()).orElseThrow().getPlanId())
                .isEqualTo(PRO_PLAN_ID);

        mockMvc.perform(
                        patch("/api/v1/admin/subscriptions/{id}/confirm-payment", sub2)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        // Marcar sub2 como inadimplente -> PAST_DUE com pastDueSince preenchido
        mockMvc.perform(
                        patch("/api/v1/admin/subscriptions/{id}/mark-past-due", sub2)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAST_DUE"))
                .andExpect(jsonPath("$.pastDueSince").isNotEmpty());

        // Cancelar sub3 com motivo
        mockMvc.perform(
                        patch("/api/v1/admin/subscriptions/{id}/cancel", sub3)
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"reason\":\"Fechamento da unidade\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancellationReason").value("Fechamento da unidade"));

        // Relatório comercial antes da expiração: MRR=249.90, PastDue=99.90, Delinquency=50.00%
        mockMvc.perform(
                        get("/api/v1/admin/billing/reports/summary")
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mrrBrl").value(249.90))
                .andExpect(jsonPath("$.pastDueAmountBrl").value(99.90))
                .andExpect(jsonPath("$.activeSubscriptions").value(1))
                .andExpect(jsonPath("$.pastDueSubscriptions").value(1))
                .andExpect(jsonPath("$.cancelledSubscriptions").value(1))
                .andExpect(jsonPath("$.delinquencyRatePercent").value(50.00));

        // Retroagir past_due_since para 20 dias atrás e rodar expire-overdue?graceDays=15
        jdbcTemplate.update(
                "UPDATE subscriptions SET past_due_since = ? WHERE id = ?",
                Timestamp.from(Instant.now().minus(20, ChronoUnit.DAYS)),
                sub2);

        mockMvc.perform(
                        post("/api/v1/admin/subscriptions/expire-overdue?graceDays=15")
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.expiredCount").value(1))
                .andExpect(jsonPath("$.graceDays").value(15));

        mockMvc.perform(
                        get("/api/v1/admin/subscriptions/{id}", sub2)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EXPIRED"));

        // Dados da academia permanecem preservados
        assertThat(academyRepository.findById(a2.getId())).isPresent();
    }

    private UUID createSub(String token, UUID academyId, UUID planId) throws Exception {
        String body =
                mockMvc.perform(
                                post("/api/v1/admin/subscriptions")
                                        .header("Authorization", "Bearer " + token)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "academyId", academyId,
                                                                "planId", planId))))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        return UUID.fromString(objectMapper.readTree(body).get("id").asText());
    }
}
