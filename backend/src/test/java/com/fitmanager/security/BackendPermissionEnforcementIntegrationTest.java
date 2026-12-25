package com.fitmanager.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitmanager.academy.Academy;
import com.fitmanager.academy.AcademyRepository;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserRepository;
import com.fitmanager.support.IntegrationTest;
import com.fitmanager.support.TestDatabaseCleaner;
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

/**
 * Matriz transversal de validação de permissões server-side com JWTs reais provando que o backend
 * nunca depende do frontend para bloquear acessos indevidos (SEG-01, ADR-0001).
 */
@IntegrationTest
class BackendPermissionEnforcementIntegrationTest {

    private static final String PASSWORD = "Seg01!Password";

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
    void enforcesAuthenticationAndRoleBoundariesServerSideAcrossAllDomains() throws Exception {
        Academy academy = academyRepository.saveAndFlush(Academy.create("Academia SEG01"));
        User student = createUser("aluno.seg01@fitmanager.local", false);
        User prof = createUser("prof.seg01@fitmanager.local", false);
        User admin = createUser("admin.seg01@fitmanager.local", true);

        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(student, academy, MembershipRole.STUDENT));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(prof, academy, MembershipRole.PROFESSIONAL));

        String studentToken = login(student.getEmail());
        String profToken = login(prof.getEmail());
        String adminToken = login(admin.getEmail());
        UUID randomId = UUID.randomUUID();

        // 0. Healthcheck público permanece acessível (200 UP mesmo com MAIL_ENABLED=false)
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());

        // Demais endpoints exigem autenticação (401)
        String[] protectedGets = {
            "/api/v1/auth/me",
            "/api/v1/admin/academies",
            "/api/v1/admin/academies/" + randomId + "/overview",
            "/api/v1/admin/academies/" + randomId + "/audit-events",
            "/api/v1/admin/academies/" + randomId + "/professionals",
            "/api/v1/admin/users",
            "/api/v1/admin/exercises",
            "/api/v1/academy/overview",
            "/api/v1/professionals",
            "/api/v1/students",
            "/api/v1/students/me",
            "/api/v1/students/me/assessments",
            "/api/v1/students/me/assessments/comparison",
            "/api/v1/students/me/workout-plan",
            "/api/v1/students/me/workout-plan/days",
            "/api/v1/students/me/workout-plan/days/" + randomId + "/exercises",
            "/api/v1/students/" + randomId + "/workout-plans",
            "/api/v1/workout-plans/" + randomId + "/days",
            "/api/v1/students/" + randomId + "/workout-sessions",
            "/api/v1/exercises",
            "/api/v1/workout-plans/review-alerts",
            "/api/v1/workout-sessions",
            "/api/v1/workout-sessions/active",
            "/api/v1/workout-sessions/inactive-students",
            "/api/v1/workout-sessions/exercises/" + randomId + "/progression",
            "/api/v1/dashboard/summary",
            "/api/v1/notifications",
            "/api/v1/notifications/unread-count",
            "/api/v1/reminders",
            "/actuator/env"
        };
        for (String path : protectedGets) {
            mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
        }
        mockMvc.perform(
                        post("/api/v1/auth/change-password")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/logout")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/logout-all")).andExpect(status().isUnauthorized());
        mockMvc.perform(
                        put("/api/v1/reminders/" + randomId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/v1/reminders/" + randomId))
                .andExpect(status().isUnauthorized());

        // 1. STUDENT bloqueado (403) em endpoints exclusivos de PLATFORM_ADMIN e PROFESSIONAL
        String[] studentForbiddenGets = {
            "/api/v1/admin/academies",
            "/api/v1/admin/academies/" + randomId + "/overview",
            "/api/v1/admin/academies/" + randomId + "/audit-events",
            "/api/v1/admin/academies/" + randomId + "/professionals",
            "/api/v1/admin/users",
            "/api/v1/admin/exercises",
            "/api/v1/academy/overview",
            "/api/v1/professionals",
            "/api/v1/students",
            "/api/v1/students/" + randomId + "/workout-plans",
            "/api/v1/students/" + randomId + "/workout-sessions",
            "/api/v1/students/" + randomId + "/assessments",
            "/api/v1/students/" + randomId + "/assessments/comparison",
            "/api/v1/assessments/" + randomId,
            "/api/v1/workout-plans/" + randomId + "/days",
            "/api/v1/workout-plans/review-alerts",
            "/api/v1/workout-sessions/inactive-students",
            "/api/v1/dashboard/summary",
            "/api/v1/dashboard/students-overview",
            "/api/v1/dashboard/pending-reviews",
            "/api/v1/dashboard/recent-activity",
            "/api/v1/dashboard/quick-actions",
            "/actuator/env"
        };
        for (String path : studentForbiddenGets) {
            mockMvc.perform(get(path).header("Authorization", "Bearer " + studentToken))
                    .andExpect(status().isForbidden());
        }
        mockMvc.perform(
                        post("/api/v1/students/" + randomId + "/assessments")
                                .header("Authorization", "Bearer " + studentToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"assessedOn\":\"2026-12-24\",\"weightKg\":70.0}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        patch("/api/v1/assessments/" + randomId + "/observations")
                                .header("Authorization", "Bearer " + studentToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"observations\":\"Tentativa aluno\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        post("/api/v1/exercises")
                                .header("Authorization", "Bearer " + studentToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"Hack\",\"muscleGroup\":\"CHEST\","
                                                + "\"equipment\":\"BARBELL\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        patch("/api/v1/workout-plans/" + randomId + "/release")
                                .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());

        // 2. PROFESSIONAL bloqueado (403) em endpoints exclusivos de PLATFORM_ADMIN e STUDENT
        String[] profForbiddenGets = {
            "/api/v1/admin/academies",
            "/api/v1/admin/users",
            "/api/v1/admin/exercises",
            "/api/v1/students/me",
            "/api/v1/students/me/assessments",
            "/api/v1/students/me/assessments/comparison",
            "/api/v1/students/me/workout-plan",
            "/api/v1/students/me/workout-plan/days",
            "/api/v1/students/me/workout-plan/days/" + randomId + "/exercises",
            "/api/v1/workout-sessions",
            "/api/v1/workout-sessions/active",
            "/api/v1/workout-sessions/frequency",
            "/api/v1/workout-sessions/exercises/" + randomId + "/progression",
            "/actuator/env"
        };
        for (String path : profForbiddenGets) {
            mockMvc.perform(get(path).header("Authorization", "Bearer " + profToken))
                    .andExpect(status().isForbidden());
        }
        mockMvc.perform(
                        post("/api/v1/admin/academies")
                                .header("Authorization", "Bearer " + profToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Invasão\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        post("/api/v1/workout-sessions")
                                .header("Authorization", "Bearer " + profToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isForbidden());

        // 3. PLATFORM_ADMIN separado dos dados privados de academia (403, ADR-0001)
        String[] adminForbiddenGets = {
            "/api/v1/academy/overview",
            "/api/v1/professionals",
            "/api/v1/students",
            "/api/v1/students/me",
            "/api/v1/students/me/assessments",
            "/api/v1/assessments/" + randomId,
            "/api/v1/dashboard/summary",
            "/api/v1/exercises",
            "/api/v1/workout-plans/review-alerts",
            "/api/v1/workout-sessions",
            "/api/v1/notifications",
            "/api/v1/notifications/unread-count",
            "/api/v1/reminders"
        };
        for (String path : adminForbiddenGets) {
            mockMvc.perform(get(path).header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isForbidden());
        }
        mockMvc.perform(
                        delete("/api/v1/reminders/" + randomId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
        // /actuator/env não está exposto nem para PLATFORM_ADMIN (404)
        mockMvc.perform(get("/actuator/env").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());

        // X-Academy-Id malformado -> 400
        mockMvc.perform(
                        get("/api/v1/notifications")
                                .header("Authorization", "Bearer " + studentToken)
                                .header("X-Academy-Id", "nao-e-uuid"))
                .andExpect(status().isBadRequest());

        // Controles positivos: papéis autorizados acessam seus próprios endpoints
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk());
        mockMvc.perform(
                        get("/api/v1/admin/academies")
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(
                        get("/api/v1/dashboard/summary")
                                .header("Authorization", "Bearer " + profToken))
                .andExpect(status().isOk());
        mockMvc.perform(
                        get("/api/v1/notifications")
                                .header("Authorization", "Bearer " + profToken))
                .andExpect(status().isOk());
        mockMvc.perform(
                        get("/api/v1/notifications")
                                .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk());
        mockMvc.perform(
                        get("/api/v1/reminders")
                                .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk());

        // Usuário desativado pós-login -> JWT deixa de funcionar imediatamente (401)
        student.deactivate();
        userRepository.saveAndFlush(student);
        mockMvc.perform(
                        get("/api/v1/notifications")
                                .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isUnauthorized());
    }

    private User createUser(String email, boolean platformAdmin) {
        return userRepository.saveAndFlush(
                User.createActive(
                        "Usuário SEG01",
                        email,
                        passwordEncoder.encode(PASSWORD),
                        platformAdmin));
    }

    private String login(String email) throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                { "email": "%s", "password": "%s" }
                                                """
                                                        .formatted(email, PASSWORD)))
                        .andExpect(status().isOk())
                        .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("accessToken")
                .asText();
    }
}
