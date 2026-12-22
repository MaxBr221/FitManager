package com.fitmanager.identity;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitmanager.support.IntegrationTest;
import com.fitmanager.support.TestDatabaseCleaner;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@IntegrationTest
class TokenRevocationIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbcTemplate;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        TestDatabaseCleaner.cleanPreservingSeededStandardLibrary(jdbcTemplate);
    }

    @Test
    void enforcesIndividualLogoutLogoutAllAndRevocationOnPasswordChange() throws Exception {
        userRepository.saveAndFlush(
                User.createActive(
                        "Ana Revoke",
                        "ana.rev@fit.com",
                        passwordEncoder.encode("Initial!123"),
                        false));

        String token1 = loginAndExtractToken("ana.rev@fit.com", "Initial!123");
        String token2 = loginAndExtractToken("ana.rev@fit.com", "Initial!123");

        // 1) Logout individual revoga apenas token1; token2 continua válido
        mockMvc.perform(post("/api/v1/auth/logout").header("Authorization", "Bearer " + token1))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token1))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token2))
                .andExpect(status().isOk());

        // 2) Logout-all incrementa token_version e derruba token2 imediatamente
        mockMvc.perform(post("/api/v1/auth/logout-all").header("Authorization", "Bearer " + token2))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token2))
                .andExpect(status().isUnauthorized());

        // 3) Novo login imediato recebe novo tv e funciona mesmo no mesmo segundo
        String token3 = loginAndExtractToken("ana.rev@fit.com", "Initial!123");
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token3))
                .andExpect(status().isOk());

        // 4) Troca de senha invalida token3 imediatamente e novo login com senha nova funciona
        mockMvc.perform(
                        post("/api/v1/auth/change-password")
                                .header("Authorization", "Bearer " + token3)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"currentPassword\":\"Initial!123\",\"newPassword\":\"Changed!456\"}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token3))
                .andExpect(status().isUnauthorized());

        String token4 = loginAndExtractToken("ana.rev@fit.com", "Changed!456");
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token4))
                .andExpect(status().isOk());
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
