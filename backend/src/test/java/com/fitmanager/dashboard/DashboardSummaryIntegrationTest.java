package com.fitmanager.dashboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import com.fitmanager.security.SecurityAuthorizationService;
import com.fitmanager.student.Student;
import com.fitmanager.student.StudentRepository;
import com.fitmanager.support.IntegrationTest;
import com.fitmanager.support.TestDatabaseCleaner;
import com.fitmanager.workout.WorkoutPlan;
import com.fitmanager.workout.WorkoutPlanRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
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
class DashboardSummaryIntegrationTest {

    private static final String PASSWORD = "Dashboard!2026";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AcademyRepository academyRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserAcademyMembershipRepository membershipRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private WorkoutPlanRepository workoutPlanRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private Clock clock;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        TestDatabaseCleaner.cleanPreservingSeededStandardLibrary(jdbcTemplate);
    }

    @Test
    void returnsExactStudentCountsIsolatedByAcademyAndEnforcesRoles() throws Exception {
        Academy alpha = academyRepository.saveAndFlush(Academy.create("Academia Dashboard Alpha"));
        Academy beta = academyRepository.saveAndFlush(Academy.create("Academia Dashboard Beta"));

        User profAlpha = createActiveUser("Prof Alpha", "prof@dash.com", false);
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(profAlpha, alpha, MembershipRole.PROFESSIONAL));
        createActiveUser("Admin Plataforma", "admin@dash.com", true);

        Instant now = Instant.now(clock);
        LocalDate today = now.atZone(ZoneOffset.UTC).toLocalDate();

        // Alpha: 2 alunos ativos ACTIVE, 1 ativo PENDING_ACTIVATION, 1 vínculo ativo com conta INACTIVE, 1 desativado, 1 profissional extra
        User s1 = createActiveUser("Aluno 1", "s1@dash.com", false);
        UserAcademyMembership m1 =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(s1, alpha, MembershipRole.STUDENT));
        Student st1 =
                studentRepository.saveAndFlush(
                        Student.register(
                                alpha.getId(), m1.getId(), s1.getId(), "Aluno 1", "s1@dash.com", null, now));
        WorkoutPlan expiredPlan =
                WorkoutPlan.createDraft(
                        alpha.getId(),
                        st1.getId(),
                        profAlpha.getId(),
                        null,
                        "Ficha Expirada",
                        null,
                        null,
                        today.minusDays(30),
                        today.minusDays(2),
                        now);
        expiredPlan.release(now);
        workoutPlanRepository.saveAndFlush(expiredPlan);

        User s2 = createActiveUser("Aluno 2", "s2@dash.com", false);
        UserAcademyMembership m2 =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(s2, alpha, MembershipRole.STUDENT));
        Student st2 =
                studentRepository.saveAndFlush(
                        Student.register(
                                alpha.getId(), m2.getId(), s2.getId(), "Aluno 2", "s2@dash.com", null, now));
        WorkoutPlan expiringPlan =
                WorkoutPlan.createDraft(
                        alpha.getId(),
                        st2.getId(),
                        profAlpha.getId(),
                        null,
                        "Ficha Vencendo",
                        null,
                        null,
                        today.minusDays(10),
                        today.plusDays(4),
                        now);
        expiringPlan.release(now);
        workoutPlanRepository.saveAndFlush(expiringPlan);

        // Aluno 3 com ficha saudável (RELEASED e vigente) -> não entra em plansNeedingReviewCount nem /pending-reviews
        User s3 = createActiveUser("Aluno 3", "s3@dash.com", false);
        UserAcademyMembership m3 =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(s3, alpha, MembershipRole.STUDENT));
        Student st3 =
                studentRepository.saveAndFlush(
                        Student.register(
                                alpha.getId(), m3.getId(), s3.getId(), "Aluno 3", "s3@dash.com", null, now));
        WorkoutPlan healthyPlan =
                WorkoutPlan.createDraft(
                        alpha.getId(),
                        st3.getId(),
                        profAlpha.getId(),
                        null,
                        "Ficha Saudavel",
                        null,
                        null,
                        today.minusDays(5),
                        today.plusDays(30),
                        now);
        healthyPlan.release(now);
        workoutPlanRepository.saveAndFlush(healthyPlan);
        User pending =
                userRepository.saveAndFlush(
                        User.createPendingActivation("Pendente", "pend@dash.com", false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(pending, alpha, MembershipRole.STUDENT));
        User inactiveAccount = createActiveUser("Conta Inativa", "acc-inact@dash.com", false);
        inactiveAccount.deactivate();
        userRepository.saveAndFlush(inactiveAccount);
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(inactiveAccount, alpha, MembershipRole.STUDENT));
        User inactive = createActiveUser("Desativado", "inact@dash.com", false);
        UserAcademyMembership inactiveMembership =
                UserAcademyMembership.grant(inactive, alpha, MembershipRole.STUDENT);
        inactiveMembership.deactivate(Instant.parse("2026-12-10T10:00:00Z"));
        membershipRepository.saveAndFlush(inactiveMembership);
        User extraProf = createActiveUser("Prof Extra", "prof2@dash.com", false);
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(extraProf, alpha, MembershipRole.PROFESSIONAL));

        // Beta: 1 aluno ativo ACTIVE com ficha expirada (não deve entrar na contagem nem alertas de Alpha)
        User profBeta = createActiveUser("Prof Beta", "prof-beta@dash.com", false);
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(profBeta, beta, MembershipRole.PROFESSIONAL));
        User betaStudent = createActiveUser("Beta Aluno", "beta@dash.com", false);
        UserAcademyMembership betaMembership =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(betaStudent, beta, MembershipRole.STUDENT));
        Student betaSt =
                studentRepository.saveAndFlush(
                        Student.register(
                                beta.getId(),
                                betaMembership.getId(),
                                betaStudent.getId(),
                                "Beta Aluno",
                                "beta@dash.com",
                                null,
                                now));
        WorkoutPlan betaExpired =
                WorkoutPlan.createDraft(
                        beta.getId(),
                        betaSt.getId(),
                        profBeta.getId(),
                        null,
                        "Ficha Beta Expirada",
                        null,
                        null,
                        today.minusDays(30),
                        today.minusDays(3),
                        now);
        betaExpired.release(now);
        workoutPlanRepository.saveAndFlush(betaExpired);

        String profAuth = "Bearer " + loginAndExtractToken("prof@dash.com");
        String studentAuth = "Bearer " + loginAndExtractToken("s1@dash.com");
        String adminAuth = "Bearer " + loginAndExtractToken("admin@dash.com");

        MvcResult result =
                mockMvc.perform(
                                get("/api/v1/dashboard/summary")
                                        .header("Authorization", profAuth))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.activeStudentsCount").value(3))
                        .andExpect(jsonPath("$.totalActiveMemberships").value(5))
                        .andExpect(jsonPath("$.pendingActivationCount").value(1))
                        .andExpect(jsonPath("$.inactiveStudentsCount").value(1))
                        .andExpect(jsonPath("$.plansNeedingReviewCount").value(2))
                        .andExpect(jsonPath("$.generatedAt").isNotEmpty())
                        .andReturn();
        assertThat(result.getResponse().getContentAsString()).doesNotContain("academyId");

        // Prévia de fichas pendentes de revisão (DSH-03) ordenada por urgência
        MvcResult pendingResult =
                mockMvc.perform(
                                get("/api/v1/dashboard/pending-reviews")
                                        .header("Authorization", profAuth))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.totalElements").value(2))
                        .andExpect(
                                jsonPath("$.items[0].workoutPlanId")
                                        .value(expiredPlan.getId().toString()))
                        .andExpect(jsonPath("$.items[0].primaryReason").value("EXPIRED"))
                        .andExpect(
                                jsonPath("$.items[1].workoutPlanId")
                                        .value(expiringPlan.getId().toString()))
                        .andExpect(jsonPath("$.items[1].primaryReason").value("EXPIRING_SOON"))
                        .andReturn();
        assertThat(pendingResult.getResponse().getContentAsString()).doesNotContain("academyId");

        mockMvc.perform(
                        get("/api/v1/dashboard/pending-reviews")
                                .header("Authorization", profAuth)
                                .param("limit", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(
                        jsonPath("$.items[0].workoutPlanId").value(expiredPlan.getId().toString()))
                .andExpect(jsonPath("$.totalElements").value(2));
        mockMvc.perform(
                        get("/api/v1/dashboard/pending-reviews")
                                .header("Authorization", profAuth)
                                .param("reason", "EXPIRING_SOON"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(
                        jsonPath("$.items[0].workoutPlanId")
                                .value(expiringPlan.getId().toString()));

        // Acesso cruzado: profissional de Alpha tentando selecionar academia Beta (sem vínculo) -> 403
        mockMvc.perform(
                        get("/api/v1/dashboard/summary")
                                .header("Authorization", profAuth)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        beta.getId().toString()))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/dashboard/pending-reviews")
                                .header("Authorization", profAuth)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        beta.getId().toString()))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/dashboard/summary")).andExpect(status().isUnauthorized());
        mockMvc.perform(
                        get("/api/v1/dashboard/summary").header("Authorization", studentAuth))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/dashboard/summary").header("Authorization", adminAuth))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/dashboard/pending-reviews"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        get("/api/v1/dashboard/pending-reviews")
                                .header("Authorization", studentAuth))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/dashboard/pending-reviews").header("Authorization", adminAuth))
                .andExpect(status().isForbidden());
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
