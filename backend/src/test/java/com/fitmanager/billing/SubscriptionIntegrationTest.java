package com.fitmanager.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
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
import java.nio.charset.StandardCharsets;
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
class SubscriptionIntegrationTest {

    private static final String WEBHOOK_SECRET =
            "fitmanager-test-webhook-secret-32-bytes-minimum!!";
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
    void handlesSubscriptionCreationWebhookActivationIdempotencyConflictAndCancel()
            throws Exception {
        User admin =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Admin Billing",
                                "admin.saas06@fitmanager.local",
                                TestPasswordHashes.VALID_BCRYPT_HASH,
                                true));
        String adminToken =
                jwtTokenService
                        .issueAccessToken(admin.getId(), admin.getEmail(), admin.getTokenVersion())
                        .token();

        Academy academy = academyRepository.saveAndFlush(Academy.create("Academy Billing"));
        User pro =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Pro Billing",
                                "pro.saas06@fitmanager.local",
                                TestPasswordHashes.VALID_BCRYPT_HASH,
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(pro, academy, MembershipRole.PROFESSIONAL));
        String proToken =
                jwtTokenService
                        .issueAccessToken(pro.getId(), pro.getEmail(), pro.getTokenVersion())
                        .token();

        // Profissional recebe 403 em /api/v1/admin/subscriptions
        mockMvc.perform(
                        get("/api/v1/admin/subscriptions")
                                .header("Authorization", "Bearer " + proToken))
                .andExpect(status().isForbidden());

        // Criar assinatura -> PENDING_PAYMENT
        String createdJson =
                mockMvc.perform(
                                post("/api/v1/admin/subscriptions")
                                        .header("Authorization", "Bearer " + adminToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "academyId", academy.getId(),
                                                                "planId", PRO_PLAN_ID))))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                        .andExpect(jsonPath("$.amountBrl").value(249.90))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        JsonNode created = objectMapper.readTree(createdJson);
        UUID subscriptionId = UUID.fromString(created.get("id").asText());
        String externalSubId = created.get("externalSubscriptionId").asText();

        // Segunda assinatura aberta para a mesma academia -> 409
        mockMvc.perform(
                        post("/api/v1/admin/subscriptions")
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "academyId", academy.getId(),
                                                        "planId", PRO_PLAN_ID))))
                .andExpect(status().isConflict());

        // Webhook sem assinatura ou com assinatura inválida -> 401
        byte[] webhookBody =
                objectMapper
                        .writeValueAsString(
                                Map.of(
                                        "eventId", "evt-pay-1",
                                        "eventType", "PAYMENT_CONFIRMED",
                                        "provider", "NOOP_SANDBOX",
                                        "externalSubscriptionId", externalSubId))
                        .getBytes(StandardCharsets.UTF_8);

        mockMvc.perform(
                        post("/api/v1/billing/webhooks")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(webhookBody))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(
                        post("/api/v1/billing/webhooks")
                                .header(WebhookSignatureVerifier.SIGNATURE_HEADER, "invalid-hex")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(webhookBody))
                .andExpect(status().isUnauthorized());

        // Webhook válido PAYMENT_CONFIRMED -> ativa assinatura e sincroniza academy.planId
        String signature = WebhookSignatureVerifier.computeHex(WEBHOOK_SECRET, webhookBody);
        mockMvc.perform(
                        post("/api/v1/billing/webhooks")
                                .header(WebhookSignatureVerifier.SIGNATURE_HEADER, "sha256=" + signature)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(webhookBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PROCESSED"))
                .andExpect(jsonPath("$.subscriptionStatus").value("ACTIVE"));

        Academy reloadedAcademy = academyRepository.findById(academy.getId()).orElseThrow();
        assertThat(reloadedAcademy.getPlanId()).isEqualTo(PRO_PLAN_ID);

        // Retry idempotente do mesmo eventId -> IGNORED_DUPLICATE
        mockMvc.perform(
                        post("/api/v1/billing/webhooks")
                                .header(WebhookSignatureVerifier.SIGNATURE_HEADER, signature)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(webhookBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IGNORED_DUPLICATE"));

        // Cancelar assinatura -> CANCELLED (dados da academia preservados)
        mockMvc.perform(
                        patch("/api/v1/admin/subscriptions/{id}/cancel", subscriptionId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        Long auditCount =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM administrative_audit_events"
                                + " WHERE target_type = 'SUBSCRIPTION' AND academy_id = ?",
                        Long.class,
                        academy.getId());
        assertThat(auditCount).isEqualTo(2L);
    }
}
