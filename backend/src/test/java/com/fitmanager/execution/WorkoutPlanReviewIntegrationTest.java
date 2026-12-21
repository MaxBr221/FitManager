package com.fitmanager.execution;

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
import com.fitmanager.student.Student;
import com.fitmanager.student.StudentRepository;
import com.fitmanager.support.IntegrationTest;
import com.fitmanager.support.TestDatabaseCleaner;
import com.fitmanager.workout.WorkoutDay;
import com.fitmanager.workout.WorkoutDayRepository;
import com.fitmanager.workout.WorkoutPlan;
import com.fitmanager.workout.WorkoutPlanRepository;
import com.fitmanager.workout.WorkoutPlanStatus;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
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
class WorkoutPlanReviewIntegrationTest {

    private static final String PASSWORD = "Review!2026";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AcademyRepository academyRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserAcademyMembershipRepository membershipRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private WorkoutPlanRepository workoutPlanRepository;
    @Autowired private WorkoutDayRepository workoutDayRepository;
    @Autowired private WorkoutSessionRepository workoutSessionRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private Clock clock;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        TestDatabaseCleaner.cleanPreservingSeededStandardLibrary(jdbcTemplate);
    }

    @Test
    void signalsAllReviewReasonsWithoutMutatingPlansAndEnforcesIsolation() throws Exception {
        Instant now = Instant.now(clock);
        LocalDate today = now.atZone(ZoneOffset.UTC).toLocalDate();

        Academy alpha = academyRepository.saveAndFlush(Academy.create("Academia Review Alpha"));
        Academy beta = academyRepository.saveAndFlush(Academy.create("Academia Review Beta"));

        User profAlpha = createActiveUser("Prof Alpha", "prof@review.com", false);
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(profAlpha, alpha, MembershipRole.PROFESSIONAL));
        createActiveUser("Admin Plataforma", "admin@review.com", true);

        // 1) EXPIRED + NO_RECENT_ACTIVITY + STALE_AGE
        Student s1 = createActiveStudent(alpha, "Ana Expirada", "ana@review.com", now.minus(Duration.ofDays(60))).student();
        WorkoutPlan p1Expired =
                saveReleasedPlan(
                        alpha.getId(),
                        s1.getId(),
                        profAlpha.getId(),
                        "Ficha Expirada",
                        today.minusDays(50),
                        today.minusDays(2),
                        now.minus(Duration.ofDays(50)));

        // 2) EXPIRING_SOON (com treino recente)
        Student s2 = createActiveStudent(alpha, "Beto Vencendo", "beto@review.com", now.minus(Duration.ofDays(30))).student();
        WorkoutPlan p2Expiring =
                saveReleasedPlan(
                        alpha.getId(),
                        s2.getId(),
                        profAlpha.getId(),
                        "Ficha Vencendo",
                        today.minusDays(10),
                        today.plusDays(5),
                        now.minus(Duration.ofDays(10)));
        saveCompletedSession(alpha.getId(), s2.getId(), p2Expiring.getId(), now.minus(Duration.ofDays(2)));

        // 3) NO_RECENT_ACTIVITY (apenas sessões CANCELLED e IN_PROGRESS vinculadas!)
        Student s3 = createActiveStudent(alpha, "Carla Parada", "carla@review.com", now.minus(Duration.ofDays(30))).student();
        WorkoutPlan p3NoRecent =
                saveReleasedPlan(
                        alpha.getId(),
                        s3.getId(),
                        profAlpha.getId(),
                        "Ficha Sem Treino",
                        today.minusDays(20),
                        null,
                        now.minus(Duration.ofDays(20)));
        UUID p3DayId = ensureDayForPlan(alpha.getId(), p3NoRecent.getId(), now.minus(Duration.ofDays(20)));
        WorkoutSession cancelled =
                WorkoutSession.start(
                        alpha.getId(), s3.getId(), p3NoRecent.getId(), p3DayId, null, now.minus(Duration.ofDays(2)));
        cancelled.cancel(now.minus(Duration.ofDays(2)).plusSeconds(300));
        workoutSessionRepository.saveAndFlush(cancelled);
        workoutSessionRepository.saveAndFlush(
                WorkoutSession.start(
                        alpha.getId(), s3.getId(), p3NoRecent.getId(), p3DayId, null, now.minus(Duration.ofDays(1))));

        // 4) STALE_AGE (com treino recente)
        Student s4 = createActiveStudent(alpha, "Diego Antigo", "diego@review.com", now.minus(Duration.ofDays(60))).student();
        WorkoutPlan p4Stale =
                saveReleasedPlan(
                        alpha.getId(),
                        s4.getId(),
                        profAlpha.getId(),
                        "Ficha Antiga",
                        today.minusDays(45),
                        null,
                        now.minus(Duration.ofDays(45)));
        saveCompletedSession(alpha.getId(), s4.getId(), p4Stale.getId(), now.minus(Duration.ofDays(1)));

        // 5) HIGH_USAGE (testado com completedSessionsThreshold=2)
        Student s5 = createActiveStudent(alpha, "Elena Alta Carga", "elena@review.com", now.minus(Duration.ofDays(30))).student();
        WorkoutPlan p5HighUsage =
                saveReleasedPlan(
                        alpha.getId(),
                        s5.getId(),
                        profAlpha.getId(),
                        "Ficha Muito Usada",
                        today.minusDays(25),
                        null,
                        now.minus(Duration.ofDays(25)));
        saveCompletedSession(alpha.getId(), s5.getId(), p5HighUsage.getId(), now.minus(Duration.ofDays(3)));
        saveCompletedSession(alpha.getId(), s5.getId(), p5HighUsage.getId(), now.minus(Duration.ofDays(1)));

        // 6) Saudável -> EXCLUÍDA
        Student s6 = createActiveStudent(alpha, "Fabio Saudavel", "fabio@review.com", now.minus(Duration.ofDays(20))).student();
        WorkoutPlan p6Healthy =
                saveReleasedPlan(
                        alpha.getId(),
                        s6.getId(),
                        profAlpha.getId(),
                        "Ficha Saudavel",
                        today.minusDays(5),
                        today.plusDays(30),
                        now.minus(Duration.ofDays(5)));
        saveCompletedSession(alpha.getId(), s6.getId(), p6Healthy.getId(), now.minus(Duration.ofDays(1)));

        // 7) DRAFT expirada -> EXCLUÍDA
        WorkoutPlan draftExpired =
                workoutPlanRepository.saveAndFlush(
                        WorkoutPlan.createDraft(
                                alpha.getId(),
                                s6.getId(),
                                profAlpha.getId(),
                                null,
                                "Rascunho Expirado",
                                null,
                                null,
                                today.minusDays(20),
                                today.minusDays(1),
                                now.minus(Duration.ofDays(20))));

        // 8) ARCHIVED expirada -> EXCLUÍDA
        WorkoutPlan archivedExpired =
                WorkoutPlan.createDraft(
                        alpha.getId(),
                        s6.getId(),
                        profAlpha.getId(),
                        null,
                        "Arquivada Expirada",
                        null,
                        null,
                        today.minusDays(40),
                        today.minusDays(10),
                        now.minus(Duration.ofDays(40)));
        archivedExpired.release(now.minus(Duration.ofDays(40)));
        archivedExpired.archive(now.minus(Duration.ofDays(5)));
        workoutPlanRepository.saveAndFlush(archivedExpired);

        // 9) Aluno desativado com ficha expirada -> EXCLUÍDA
        StudentFixture deactivated =
                createActiveStudent(alpha, "Gabi Inativa", "gabi@review.com", now.minus(Duration.ofDays(60)));
        saveReleasedPlan(
                alpha.getId(),
                deactivated.student().getId(),
                profAlpha.getId(),
                "Ficha Inativa",
                today.minusDays(50),
                today.minusDays(2),
                now.minus(Duration.ofDays(50)));
        deactivated.membership().deactivate(now.minus(Duration.ofDays(1)));
        membershipRepository.saveAndFlush(deactivated.membership());

        // 10) Aluno PENDING_ACTIVATION com ficha expirada -> EXCLUÍDA
        User pendingUser =
                userRepository.saveAndFlush(
                        User.createPendingActivation("Hugo Pendente", "hugo@review.com", false, now.minus(Duration.ofDays(60))));
        UserAcademyMembership pendingMembership =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(pendingUser, alpha, MembershipRole.STUDENT));
        Student pendingStudent =
                studentRepository.saveAndFlush(
                        Student.register(
                                alpha.getId(),
                                pendingMembership.getId(),
                                pendingUser.getId(),
                                "Hugo Pendente",
                                "hugo@review.com",
                                null,
                                now.minus(Duration.ofDays(60))));
        saveReleasedPlan(
                alpha.getId(),
                pendingStudent.getId(),
                profAlpha.getId(),
                "Ficha Pendente",
                today.minusDays(50),
                today.minusDays(2),
                now.minus(Duration.ofDays(50)));

        // 11) Outra academia (Beta) com ficha expirada -> EXCLUÍDA
        Student betaStudent =
                createActiveStudent(beta, "Iara Beta", "iara@review.com", now.minus(Duration.ofDays(60))).student();
        User profBeta = createActiveUser("Prof Beta", "prof-beta@review.com", false);
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(profBeta, beta, MembershipRole.PROFESSIONAL));
        saveReleasedPlan(
                beta.getId(),
                betaStudent.getId(),
                profBeta.getId(),
                "Ficha Beta",
                today.minusDays(50),
                today.minusDays(2),
                now.minus(Duration.ofDays(50)));

        // Snapshot de estado e updatedAt de todas as fichas antes do GET
        List<String> snapshotBefore = snapshotPlansState();

        String profAuth = "Bearer " + loginAndExtractToken("prof@review.com");
        String studentAuth = "Bearer " + loginAndExtractToken("fabio@review.com");
        String adminAuth = "Bearer " + loginAndExtractToken("admin@review.com");

        // 1) Defaults (threshold=20): p1, p2, p3, p4 (p5 excluída por ter só 2 sessões)
        MvcResult defaultResult =
                mockMvc.perform(
                                get("/api/v1/workout-plans/review-alerts")
                                        .header("Authorization", profAuth))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.totalElements").value(4))
                        .andExpect(jsonPath("$.items[0].workoutPlanId").value(p1Expired.getId().toString()))
                        .andExpect(jsonPath("$.items[0].primaryReason").value("EXPIRED"))
                        .andExpect(jsonPath("$.items[1].workoutPlanId").value(p2Expiring.getId().toString()))
                        .andExpect(jsonPath("$.items[1].primaryReason").value("EXPIRING_SOON"))
                        .andExpect(jsonPath("$.items[2].workoutPlanId").value(p3NoRecent.getId().toString()))
                        .andExpect(jsonPath("$.items[2].primaryReason").value("NO_RECENT_ACTIVITY"))
                        .andExpect(jsonPath("$.items[3].workoutPlanId").value(p4Stale.getId().toString()))
                        .andExpect(jsonPath("$.items[3].primaryReason").value("STALE_AGE"))
                        .andReturn();
        assertThat(defaultResult.getResponse().getContentAsString()).doesNotContain("academyId");

        // 2) threshold=2 inclui p5 como HIGH_USAGE em 5º lugar
        mockMvc.perform(
                        get("/api/v1/workout-plans/review-alerts")
                                .header("Authorization", profAuth)
                                .param("completedSessionsThreshold", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(5))
                .andExpect(jsonPath("$.items[4].workoutPlanId").value(p5HighUsage.getId().toString()))
                .andExpect(jsonPath("$.items[4].primaryReason").value("HIGH_USAGE"))
                .andExpect(jsonPath("$.items[4].completedSessionsCount").value(2));

        // 3) Filtro por reason=STALE_AGE (retorna p1Expired e p4Stale)
        mockMvc.perform(
                        get("/api/v1/workout-plans/review-alerts")
                                .header("Authorization", profAuth)
                                .param("reason", "STALE_AGE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.items[0].workoutPlanId").value(p1Expired.getId().toString()))
                .andExpect(jsonPath("$.items[1].workoutPlanId").value(p4Stale.getId().toString()));

        // 4) Garantia explícita: nenhuma ficha foi alterada automaticamente e rota /{workoutPlanId} segue íntegra
        assertThat(snapshotPlansState()).isEqualTo(snapshotBefore);
        assertThat(workoutPlanRepository.findById(p1Expired.getId()).orElseThrow().getStatus())
                .isEqualTo(WorkoutPlanStatus.RELEASED);
        assertThat(workoutPlanRepository.findById(draftExpired.getId()).orElseThrow().getStatus())
                .isEqualTo(WorkoutPlanStatus.DRAFT);
        mockMvc.perform(
                        get("/api/v1/workout-plans/{workoutPlanId}", p1Expired.getId())
                                .header("Authorization", profAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(p1Expired.getId().toString()))
                .andExpect(jsonPath("$.status").value("RELEASED"));

        // 5) Autorização (401/403)
        mockMvc.perform(get("/api/v1/workout-plans/review-alerts"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        get("/api/v1/workout-plans/review-alerts")
                                .header("Authorization", studentAuth))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/workout-plans/review-alerts")
                                .header("Authorization", adminAuth))
                .andExpect(status().isForbidden());
    }

    private List<String> snapshotPlansState() {
        return jdbcTemplate.query(
                "SELECT id, status, updated_at, archived_at FROM workout_plans ORDER BY id",
                (rs, rowNum) ->
                        rs.getString("id")
                                + "|"
                                + rs.getString("status")
                                + "|"
                                + rs.getTimestamp("updated_at")
                                + "|"
                                + rs.getTimestamp("archived_at"));
    }

    private record StudentFixture(Student student, UserAcademyMembership membership) {}

    private User createActiveUser(String name, String email, boolean platformAdmin) {
        return userRepository.saveAndFlush(
                User.createActive(name, email, passwordEncoder.encode(PASSWORD), platformAdmin));
    }

    private StudentFixture createActiveStudent(
            Academy academy, String name, String email, Instant registeredAt) {
        User user = createActiveUser(name, email, false);
        UserAcademyMembership membership =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(user, academy, MembershipRole.STUDENT));
        Student student =
                studentRepository.saveAndFlush(
                        Student.register(
                                academy.getId(),
                                membership.getId(),
                                user.getId(),
                                name,
                                email,
                                null,
                                registeredAt));
        return new StudentFixture(student, membership);
    }

    private WorkoutPlan saveReleasedPlan(
            UUID academyId,
            UUID studentId,
            UUID profId,
            String title,
            LocalDate startsOn,
            LocalDate endsOn,
            Instant releasedAt) {
        WorkoutPlan plan =
                WorkoutPlan.createDraft(
                        academyId, studentId, profId, null, title, null, null, startsOn, endsOn, releasedAt);
        plan.release(releasedAt);
        return workoutPlanRepository.saveAndFlush(plan);
    }

    private void saveCompletedSession(
            UUID academyId, UUID studentId, UUID planId, Instant startedAt) {
        // Cria um WorkoutDay mínimo para satisfazer a FK composta (workout_day_id, workout_plan_id, academy_id)
        UUID dayId = ensureDayForPlan(academyId, planId, startedAt);
        WorkoutSession session =
                WorkoutSession.start(academyId, studentId, planId, dayId, null, startedAt);
        session.complete(startedAt.plusSeconds(1800));
        workoutSessionRepository.saveAndFlush(session);
    }

    private UUID ensureDayForPlan(UUID academyId, UUID planId, Instant now) {
        List<WorkoutDay> existing =
                workoutDayRepository.findAllByWorkoutPlanIdAndAcademyId(planId, academyId);
        if (!existing.isEmpty()) {
            return existing.getFirst().getId();
        }
        return workoutDayRepository
                .saveAndFlush(
                        WorkoutDay.create(academyId, planId, "A", "Treino A", 1, null, now))
                .getId();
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
