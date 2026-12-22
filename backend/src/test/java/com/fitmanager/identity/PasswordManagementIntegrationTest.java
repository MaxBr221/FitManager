package com.fitmanager.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitmanager.support.IntegrationTest;
import com.fitmanager.support.TestDatabaseCleaner;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@IntegrationTest
class PasswordManagementIntegrationTest {

    @TestConfiguration
    static class DeliverySpyConfig {
        @Bean
        @Primary
        CapturingDelivery capturingDelivery() {
            return new CapturingDelivery();
        }
    }

    static class CapturingDelivery implements PasswordResetTokenDelivery {
        final AtomicReference<String> lastEmail = new AtomicReference<>();
        final AtomicReference<String> lastToken = new AtomicReference<>();
        int count = 0;

        void reset() {
            lastEmail.set(null);
            lastToken.set(null);
            count = 0;
        }

        @Override
        public void deliver(String email, String rawToken, Instant expiresAt) {
            lastEmail.set(email);
            lastToken.set(rawToken);
            count++;
        }
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordResetTokenRepository tokenRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private CapturingDelivery capturingDelivery;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        capturingDelivery.reset();
        TestDatabaseCleaner.cleanPreservingSeededStandardLibrary(jdbcTemplate);
    }

    @Test
    void supportsFullResetAndChangePasswordFlowsWithAntiEnumerationAndSingleUse() throws Exception {
        User user =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Ana Senha",
                                "ana.pwd@fit.com",
                                passwordEncoder.encode("Initial!123"),
                                false));

        // 1) Anti-enumeração: inexistente, pendente e inativo retornam 202 neutro sem emitir token
        userRepository.saveAndFlush(
                User.createPendingActivation("Pend", "pend.pwd@fit.com", false));
        User inactive =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Inat",
                                "inat.pwd@fit.com",
                                passwordEncoder.encode("Initial!123"),
                                false));
        inactive.deactivate();
        userRepository.saveAndFlush(inactive);

        for (String silentEmail :
                new String[] {"naoexiste@fit.com", "pend.pwd@fit.com", "inat.pwd@fit.com"}) {
            mockMvc.perform(
                            post("/api/v1/auth/password-reset/request")
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"email\":\"" + silentEmail + "\"}"))
                    .andExpect(status().isAccepted())
                    .andExpect(
                            jsonPath("$.message")
                                    .value(PasswordResetRequestedResponse.NEUTRAL_MESSAGE));
        }
        assertThat(capturingDelivery.count).isZero();

        // change-password sem token -> 401
        mockMvc.perform(
                        post("/api/v1/auth/change-password")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"currentPassword\":\"Initial!123\",\"newPassword\":\"Other!1234\"}"))
                .andExpect(status().isUnauthorized());

        // Token expirado -> 422 uniforme
        String expiredRaw = "expired-token-integration";
        Instant past = Instant.now().minusSeconds(3600);
        tokenRepository.saveAndFlush(
                PasswordResetToken.issue(
                        user,
                        ActivationTokenCrypto.sha256Hex(expiredRaw),
                        past.plusSeconds(60),
                        past));
        mockMvc.perform(
                        post("/api/v1/auth/password-reset/confirm")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"token\":\""
                                                + expiredRaw
                                                + "\",\"newPassword\":\"ResetPass!1\"}"))
                .andExpect(status().isUnprocessableEntity());

        // 2) Primeiro pedido emite token; segundo pedido revoga o primeiro
        mockMvc.perform(
                        post("/api/v1/auth/password-reset/request")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"email\":\"ana.pwd@fit.com\"}"))
                .andExpect(status().isAccepted());
        String firstToken = capturingDelivery.lastToken.get();
        assertThat(firstToken).isNotBlank();

        // Apenas hash SHA-256 armazenado no PostgreSQL (junto ao token expirado semeado acima)
        assertThat(tokenRepository.findAll())
                .hasSize(2)
                .anySatisfy(
                        t ->
                                assertThat(t.getTokenHash())
                                        .isEqualTo(ActivationTokenCrypto.sha256Hex(firstToken)))
                .noneSatisfy(t -> assertThat(t.getTokenHash()).isEqualTo(firstToken));

        mockMvc.perform(
                        post("/api/v1/auth/password-reset/request")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"email\":\"ana.pwd@fit.com\"}"))
                .andExpect(status().isAccepted());
        String secondToken = capturingDelivery.lastToken.get();
        assertThat(secondToken).isNotBlank().isNotEqualTo(firstToken);

        // Token revogado é rejeitado com 422
        mockMvc.perform(
                        post("/api/v1/auth/password-reset/confirm")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"token\":\""
                                                + firstToken
                                                + "\",\"newPassword\":\"ResetPass!1\"}"))
                .andExpect(status().isUnprocessableEntity());

        // Token antigo emitido antes do reset deve ser imediatamente invalidado (AUT-11)
        String preResetJwt = loginAndExtractToken("ana.pwd@fit.com", "Initial!123");

        // 3) Confirmação com segundo token altera senha e impede reuso
        mockMvc.perform(
                        post("/api/v1/auth/password-reset/confirm")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"token\":\""
                                                + secondToken
                                                + "\",\"newPassword\":\"ResetPass!1\"}"))
                .andExpect(status().isNoContent());

        mockMvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                                        "/api/v1/auth/me")
                                .header("Authorization", "Bearer " + preResetJwt))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(
                        post("/api/v1/auth/password-reset/confirm")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"token\":\""
                                                + secondToken
                                                + "\",\"newPassword\":\"Another!2\"}"))
                .andExpect(status().isUnprocessableEntity());

        // Senha antiga falha (401), nova funciona (200)
        login("ana.pwd@fit.com", "Initial!123", 401);
        String jwt = loginAndExtractToken("ana.pwd@fit.com", "ResetPass!1");

        // 4) Troca autenticada: senha atual errada (422), igual à atual (422), válida (204)
        mockMvc.perform(
                        post("/api/v1/auth/change-password")
                                .header("Authorization", "Bearer " + jwt)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"currentPassword\":\"Wrong!999\",\"newPassword\":\"FinalPass!9\"}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        post("/api/v1/auth/change-password")
                                .header("Authorization", "Bearer " + jwt)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"currentPassword\":\"ResetPass!1\",\"newPassword\":\"ResetPass!1\"}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        post("/api/v1/auth/change-password")
                                .header("Authorization", "Bearer " + jwt)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"currentPassword\":\"ResetPass!1\",\"newPassword\":\"FinalPass!9\"}"))
                .andExpect(status().isNoContent());

        login("ana.pwd@fit.com", "ResetPass!1", 401);
        login("ana.pwd@fit.com", "FinalPass!9", 200);
        assertThat(userRepository.findById(user.getId())).isPresent();
    }

    private void login(String email, String password, int expectedStatus) throws Exception {
        mockMvc.perform(
                        post("/api/v1/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"email\":\""
                                                + email
                                                + "\",\"password\":\""
                                                + password
                                                + "\"}"))
                .andExpect(status().is(expectedStatus));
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
                .get("accessToken")
                .asText();
    }
}
