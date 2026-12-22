package com.fitmanager.identity;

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
import com.fitmanager.support.IntegrationTest;
import com.fitmanager.support.TestDatabaseCleaner;
import java.time.Instant;
import java.util.UUID;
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
class AdminUserIntegrationTest {

    private static final String PASSWORD = "AccountLifecycle!2026";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AcademyRepository academyRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserAcademyMembershipRepository membershipRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbcTemplate;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        TestDatabaseCleaner.cleanPreservingSeededStandardLibrary(jdbcTemplate);
    }

    @Test
    void deactivatesAndReactivatesUserWithImmediateAuthEffectAndPreservedMemberships()
            throws Exception {
        Academy alpha = academyRepository.saveAndFlush(Academy.create("Academia Conta Alpha"));
        Academy beta = academyRepository.saveAndFlush(Academy.create("Academia Conta Beta"));

        User admin = createActiveUser("Admin Global", "admin@acct.com", true);
        User multiUser = createActiveUser("Carlos Multi", "carlos@acct.com", false);
        UserAcademyMembership alphaMembership =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(multiUser, alpha, MembershipRole.PROFESSIONAL));
        UserAcademyMembership betaMembership =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(multiUser, beta, MembershipRole.STUDENT));
        User pendingUser =
                userRepository.saveAndFlush(
                        User.createPendingActivation("Zara Pendente", "zara@acct.com", false));

        String adminAuth = "Bearer " + loginAndExtractToken("admin@acct.com");
        String userJwt = loginAndExtractToken("carlos@acct.com");
        String userAuth = "Bearer " + userJwt;

        // 1) Não autenticado -> 401; não-admin -> 403
        mockMvc.perform(get("/api/v1/admin/users")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/users").header("Authorization", userAuth))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        patch("/api/v1/admin/users/{id}/deactivate", multiUser.getId())
                                .header("Authorization", userAuth))
                .andExpect(status().isForbidden());

        // 2) Admin lista ordenado (LOWER(name) ASC), filtra por status e consulta por ID
        mockMvc.perform(get("/api/v1/admin/users").header("Authorization", adminAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].name").value("Admin Global"))
                .andExpect(jsonPath("$.items[1].name").value("Carlos Multi"))
                .andExpect(jsonPath("$.items[2].name").value("Zara Pendente"));
        mockMvc.perform(
                        get("/api/v1/admin/users")
                                .header("Authorization", adminAuth)
                                .param("status", "PENDING_ACTIVATION"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].email").value("zara@acct.com"));
        MvcResult detailResult =
                mockMvc.perform(
                                get("/api/v1/admin/users/{id}", multiUser.getId())
                                        .header("Authorization", adminAuth))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.email").value("carlos@acct.com"))
                        .andReturn();
        assertThat(detailResult.getResponse().getContentAsString()).doesNotContain("passwordHash");

        // 3) Regras de bloqueio: autodesativação (422), PENDING_ACTIVATION deactivate/reactivate (422) e 404
        mockMvc.perform(
                        patch("/api/v1/admin/users/{id}/deactivate", admin.getId())
                                .header("Authorization", adminAuth))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        patch("/api/v1/admin/users/{id}/deactivate", pendingUser.getId())
                                .header("Authorization", adminAuth))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        patch("/api/v1/admin/users/{id}/reactivate", pendingUser.getId())
                                .header("Authorization", adminAuth))
                .andExpect(status().isUnprocessableEntity());
        UUID missingId = UUID.randomUUID();
        mockMvc.perform(
                        get("/api/v1/admin/users/{id}", missingId)
                                .header("Authorization", adminAuth))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        patch("/api/v1/admin/users/{id}/deactivate", missingId)
                                .header("Authorization", adminAuth))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        patch("/api/v1/admin/users/{id}/reactivate", missingId)
                                .header("Authorization", adminAuth))
                .andExpect(status().isNotFound());

        // 4) Desativação global (idempotente) bloqueia imediatamente JWT e login (401)
        MvcResult deactResult =
                mockMvc.perform(
                                patch("/api/v1/admin/users/{id}/deactivate", multiUser.getId())
                                        .header("Authorization", adminAuth))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.status").value("INACTIVE"))
                        .andReturn();
        assertThat(deactResult.getResponse().getContentAsString()).doesNotContain("passwordHash");
        Instant firstDeactUpdatedAt =
                userRepository.findById(multiUser.getId()).orElseThrow().getUpdatedAt();
        mockMvc.perform(
                        patch("/api/v1/admin/users/{id}/deactivate", multiUser.getId())
                                .header("Authorization", adminAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.updatedAt").value(firstDeactUpdatedAt.toString()));

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", userAuth))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        post("/api/v1/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"email\":\"carlos@acct.com\",\"password\":\""
                                                + PASSWORD
                                                + "\"}"))
                .andExpect(status().isUnauthorized());

        // Vínculos históricos permanecem intactos no banco
        assertThat(membershipRepository.findById(alphaMembership.getId()))
                .isPresent()
                .get()
                .satisfies(m -> assertThat(m.isActive()).isTrue());
        assertThat(membershipRepository.findById(betaMembership.getId()))
                .isPresent()
                .get()
                .satisfies(m -> assertThat(m.isActive()).isTrue());

        // 5) Reativação (idempotente) restaura imediatamente JWT e novos logins
        MvcResult reactResult =
                mockMvc.perform(
                                patch("/api/v1/admin/users/{id}/reactivate", multiUser.getId())
                                        .header("Authorization", adminAuth))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.status").value("ACTIVE"))
                        .andReturn();
        assertThat(reactResult.getResponse().getContentAsString()).doesNotContain("passwordHash");
        Instant firstReactUpdatedAt =
                userRepository.findById(multiUser.getId()).orElseThrow().getUpdatedAt();
        mockMvc.perform(
                        patch("/api/v1/admin/users/{id}/reactivate", multiUser.getId())
                                .header("Authorization", adminAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.updatedAt").value(firstReactUpdatedAt.toString()));

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", userAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberships.length()").value(2));
        loginAndExtractToken("carlos@acct.com");
    }

    private User createActiveUser(String name, String email, boolean platformAdmin) {
        return userRepository.saveAndFlush(
                User.createActive(name, email, passwordEncoder.encode(PASSWORD), platformAdmin));
    }

    private String loginAndExtractToken(String email) throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"email\":\""
                                                        + email
                                                        + "\",\"password\":\""
                                                        + PASSWORD
                                                        + "\"}"))
                        .andExpect(status().isOk())
                        .andReturn();
        return objectMapper
                .readTree(result.getResponse().getContentAsString())
                .get("accessToken")
                .asText();
    }
}
