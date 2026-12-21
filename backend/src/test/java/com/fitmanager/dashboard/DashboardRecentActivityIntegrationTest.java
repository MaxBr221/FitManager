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
import com.fitmanager.execution.ExecutedExercise;
import com.fitmanager.execution.ExecutedExerciseRepository;
import com.fitmanager.execution.ExecutedSet;
import com.fitmanager.execution.ExecutedSetRepository;
import com.fitmanager.execution.WorkoutSession;
import com.fitmanager.execution.WorkoutSessionRepository;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserRepository;
import com.fitmanager.security.SecurityAuthorizationService;
import com.fitmanager.student.Student;
import com.fitmanager.student.StudentRepository;
import com.fitmanager.support.IntegrationTest;
import com.fitmanager.support.TestDatabaseCleaner;
import com.fitmanager.workout.WorkoutDay;
import com.fitmanager.workout.WorkoutDayRepository;
import com.fitmanager.workout.WorkoutPlan;
import com.fitmanager.workout.WorkoutPlanRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.hamcrest.Matchers;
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
class DashboardRecentActivityIntegrationTest {

    private static final String PASSWORD = "Activity!2026";
    private static final UUID SUPINO_ID = UUID.fromString("10000000-0000-4000-8000-000000000001");

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AcademyRepository academyRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserAcademyMembershipRepository membershipRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private WorkoutPlanRepository workoutPlanRepository;
    @Autowired private WorkoutDayRepository workoutDayRepository;
    @Autowired private WorkoutSessionRepository workoutSessionRepository;
    @Autowired private ExecutedExerciseRepository executedExerciseRepository;
    @Autowired private ExecutedSetRepository executedSetRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private Clock clock;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        TestDatabaseCleaner.cleanPreservingSeededStandardLibrary(jdbcTemplate);
    }

    @Test
    void returnsRecentActivityOrderedWithSummariesFiltersAndTenantIsolation() throws Exception {
        Instant now = Instant.now(clock);
        Academy alpha = academyRepository.saveAndFlush(Academy.create("Academia Activity Alpha"));
        Academy beta = academyRepository.saveAndFlush(Academy.create("Academia Activity Beta"));

        User profAlpha = createActiveUser("Prof Alpha", "prof@act.com", false);
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(profAlpha, alpha, MembershipRole.PROFESSIONAL));
        createActiveUser("Admin Plataforma", "admin@act.com", true);

        StudentFixture ana = createStudent(alpha, "Ana Ativa", "ana@act.com", now.minus(Duration.ofDays(30)));
        StudentFixture bruno = createStudent(alpha, "Bruno Desativado", "bruno@act.com", now.minus(Duration.ofDays(30)));
        StudentFixture betaStudent = createStudent(beta, "Clara Beta", "clara@act.com", now.minus(Duration.ofDays(30)));

        WorkoutPlan plan =
                WorkoutPlan.createDraft(
                        alpha.getId(), ana.student().getId(), profAlpha.getId(), null, "Hipertrofia A", null, null, null, null, now);
        plan.release(now);
        workoutPlanRepository.saveAndFlush(plan);
        WorkoutDay day =
                workoutDayRepository.saveAndFlush(
                        WorkoutDay.create(alpha.getId(), plan.getId(), "A", "Peito", 1, null, now));

        // 1) Sessão COMPLETED vinculada à ficha (2 dias atrás) com 1 exercício extra e 1 série concluída
        Instant tCompleted = now.minus(Duration.ofDays(2));
        WorkoutSession sCompleted =
                WorkoutSession.start(alpha.getId(), ana.student().getId(), plan.getId(), day.getId(), null, tCompleted);
        sCompleted.complete(tCompleted.plusSeconds(3600));
        workoutSessionRepository.saveAndFlush(sCompleted);
        ExecutedExercise ex =
                executedExerciseRepository.saveAndFlush(
                        ExecutedExercise.createUnprescribed(
                                alpha.getId(), sCompleted.getId(), SUPINO_ID, 1, null, tCompleted));
        executedSetRepository.saveAndFlush(
                ExecutedSet.create(
                        alpha.getId(), ex.getId(), 1, 10, new BigDecimal("60.00"), true, null, tCompleted));

        // 2) Sessão CANCELLED avulsa de aluno depois desativado (1 dia atrás) -> preservada no feed!
        Instant tCancelled = now.minus(Duration.ofDays(1));
        WorkoutSession sCancelled =
                WorkoutSession.start(alpha.getId(), bruno.student().getId(), null, null, null, tCancelled);
        sCancelled.cancel(tCancelled.plusSeconds(300));
        workoutSessionRepository.saveAndFlush(sCancelled);
        bruno.membership().deactivate(now.minusSeconds(600));
        membershipRepository.saveAndFlush(bruno.membership());

        // 3) Duas sessões CANCELLED com o mesmo startedAt (3h atrás) -> desempate determinístico por id DESC
        Instant tTie = now.minus(Duration.ofHours(3));
        WorkoutSession sTieA =
                WorkoutSession.start(alpha.getId(), ana.student().getId(), null, null, null, tTie);
        sTieA.cancel(tTie.plusSeconds(300));
        workoutSessionRepository.saveAndFlush(sTieA);
        WorkoutSession sTieB =
                WorkoutSession.start(alpha.getId(), bruno.student().getId(), null, null, null, tTie);
        sTieB.cancel(tTie.plusSeconds(300));
        workoutSessionRepository.saveAndFlush(sTieB);
        List<UUID> expectedTieOrder =
                List.of(sTieA.getId(), sTieB.getId()).stream()
                        .sorted(Comparator.comparing(UUID::toString).reversed())
                        .toList();

        // 4) Sessão IN_PROGRESS avulsa mais recente (2 horas atrás)
        Instant tActive = now.minus(Duration.ofHours(2));
        WorkoutSession sActive =
                workoutSessionRepository.saveAndFlush(
                        WorkoutSession.start(alpha.getId(), ana.student().getId(), null, null, null, tActive));

        // 5) Sessão antiga (15 dias atrás) -> excluída da janela padrão de 7 dias
        Instant tOld = now.minus(Duration.ofDays(15));
        WorkoutSession sOld =
                WorkoutSession.start(alpha.getId(), ana.student().getId(), null, null, null, tOld);
        sOld.complete(tOld.plusSeconds(1800));
        workoutSessionRepository.saveAndFlush(sOld);

        // 6) Sessão de outra academia (Beta) -> excluída do feed de Alpha
        Instant tBeta = now.minus(Duration.ofHours(1));
        WorkoutSession sBeta =
                WorkoutSession.start(beta.getId(), betaStudent.student().getId(), null, null, null, tBeta);
        sBeta.complete(tBeta.plusSeconds(1800));
        workoutSessionRepository.saveAndFlush(sBeta);

        String profAuth = "Bearer " + loginAndExtractToken("prof@act.com");
        String studentAuth = "Bearer " + loginAndExtractToken("ana@act.com");
        String adminAuth = "Bearer " + loginAndExtractToken("admin@act.com");

        // 1) Defaults (days=7, limit=10): sActive -> tie(id DESC) -> sCancelled -> sCompleted (sem sOld nem sBeta)
        MvcResult result =
                mockMvc.perform(
                                get("/api/v1/dashboard/recent-activity")
                                        .header("Authorization", profAuth))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.daysWindow").value(7))
                        .andExpect(jsonPath("$.limit").value(10))
                        .andExpect(jsonPath("$.items.length()").value(5))
                        .andExpect(jsonPath("$.items[0].sessionId").value(sActive.getId().toString()))
                        .andExpect(jsonPath("$.items[0].status").value("IN_PROGRESS"))
                        .andExpect(jsonPath("$.items[0].workoutPlanId").value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.items[0].workoutPlanTitle").value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.items[0].completedAt").value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.items[0].cancelledAt").value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.items[0].summary.totalVolumeKg").value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.items[1].sessionId").value(expectedTieOrder.get(0).toString()))
                        .andExpect(jsonPath("$.items[2].sessionId").value(expectedTieOrder.get(1).toString()))
                        .andExpect(jsonPath("$.items[3].sessionId").value(sCancelled.getId().toString()))
                        .andExpect(jsonPath("$.items[3].studentName").value("Bruno Desativado"))
                        .andExpect(jsonPath("$.items[3].workoutPlanTitle").value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.items[3].status").value("CANCELLED"))
                        .andExpect(jsonPath("$.items[3].completedAt").value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.items[3].cancelledAt").value(Matchers.notNullValue()))
                        .andExpect(jsonPath("$.items[4].sessionId").value(sCompleted.getId().toString()))
                        .andExpect(jsonPath("$.items[4].workoutPlanTitle").value("Hipertrofia A"))
                        .andExpect(jsonPath("$.items[4].completedAt").value(Matchers.notNullValue()))
                        .andExpect(jsonPath("$.items[4].cancelledAt").value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.items[4].summary.extraExercisesCount").value(1))
                        .andExpect(jsonPath("$.items[4].summary.totalVolumeKg").value(600.0))
                        .andReturn();
        assertThat(result.getResponse().getContentAsString()).doesNotContain("academyId");

        // 2) Filtro status=COMPLETED com janela days=30 -> sCompleted e sOld
        mockMvc.perform(
                        get("/api/v1/dashboard/recent-activity")
                                .header("Authorization", profAuth)
                                .param("status", "COMPLETED")
                                .param("days", "30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].sessionId").value(sCompleted.getId().toString()))
                .andExpect(jsonPath("$.items[1].sessionId").value(sOld.getId().toString()));

        // 3) Filtro sem correspondência na janela (days=1, status=COMPLETED) -> lista vazia
        mockMvc.perform(
                        get("/api/v1/dashboard/recent-activity")
                                .header("Authorization", profAuth)
                                .param("status", "COMPLETED")
                                .param("days", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray())
                .andExpect(jsonPath("$.items.length()").value(0));

        // 4) Limit=1 -> apenas a mais recente
        mockMvc.perform(
                        get("/api/v1/dashboard/recent-activity")
                                .header("Authorization", profAuth)
                                .param("limit", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].sessionId").value(sActive.getId().toString()));

        // 4) Isolamento cross-academy e papéis (401/403)
        mockMvc.perform(
                        get("/api/v1/dashboard/recent-activity")
                                .header("Authorization", profAuth)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        beta.getId().toString()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/dashboard/recent-activity"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        get("/api/v1/dashboard/recent-activity")
                                .header("Authorization", studentAuth))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/dashboard/recent-activity")
                                .header("Authorization", adminAuth))
                .andExpect(status().isForbidden());
    }

    private record StudentFixture(Student student, UserAcademyMembership membership) {}

    private User createActiveUser(String name, String email, boolean platformAdmin) {
        return userRepository.saveAndFlush(
                User.createActive(name, email, passwordEncoder.encode(PASSWORD), platformAdmin));
    }

    private StudentFixture createStudent(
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
