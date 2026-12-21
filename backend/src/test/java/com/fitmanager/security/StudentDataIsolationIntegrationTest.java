package com.fitmanager.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitmanager.academy.Academy;
import com.fitmanager.academy.AcademyRepository;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.execution.ExecutedExercise;
import com.fitmanager.execution.ExecutedExerciseRepository;
import com.fitmanager.execution.ExecutedExerciseStatus;
import com.fitmanager.execution.ExecutedSet;
import com.fitmanager.execution.ExecutedSetRepository;
import com.fitmanager.execution.WorkoutSession;
import com.fitmanager.execution.WorkoutSessionRepository;
import com.fitmanager.execution.WorkoutSessionStatus;
import com.fitmanager.exercise.Equipment;
import com.fitmanager.exercise.Exercise;
import com.fitmanager.exercise.ExerciseRepository;
import com.fitmanager.exercise.MuscleGroup;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserRepository;
import com.fitmanager.student.ExperienceLevel;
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
import java.time.LocalDate;
import java.time.ZoneOffset;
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
 * Matriz transversal ponta a ponta garantindo que um aluno acesse e altere exclusivamente seus
 * próprios dados na academia autenticada (AUT-07, ADR-0001).
 */
@IntegrationTest
class StudentDataIsolationIntegrationTest {

    private static final String PASSWORD = "StudentIso!2026";
    private static final UUID SUPINO_ID = UUID.fromString("10000000-0000-4000-8000-000000000001");

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AcademyRepository academyRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserAcademyMembershipRepository membershipRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private ExerciseRepository exerciseRepository;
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
    void enforcesStudentOwnDataOnlyAcrossStudentProfessionalAndAdminEndpoints() throws Exception {
        Instant now = Instant.now(clock);
        LocalDate todayUtc = LocalDate.now(clock.withZone(ZoneOffset.UTC));

        Academy alpha = academyRepository.saveAndFlush(Academy.create("Academia Isolamento Alpha"));
        Academy beta = academyRepository.saveAndFlush(Academy.create("Academia Isolamento Beta"));

        User profAlpha = createActiveUser("Prof Alpha", "prof@iso.com");
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(profAlpha, alpha, MembershipRole.PROFESSIONAL));

        Student studentA =
                createStudent(alpha, "Alice Aluna", "alice@iso.com", now.minus(Duration.ofDays(20)));
        studentA.updateTrainingContext(
                ExperienceLevel.BEGINNER,
                "Seg/Qua/Sex",
                "OBSERVACAO_PRIVADA_DO_PROFISSIONAL",
                now.minus(Duration.ofDays(10)));
        studentRepository.saveAndFlush(studentA);

        Student studentB =
                createStudent(alpha, "Bruno Aluno", "bruno@iso.com", now.minus(Duration.ofDays(20)));

        Exercise betaCustom =
                exerciseRepository.saveAndFlush(
                        Exercise.createCustom(
                                beta.getId(),
                                "Exercicio Exclusivo Beta",
                                MuscleGroup.BACK,
                                Equipment.CABLE,
                                null,
                                null,
                                now));

        WorkoutPlan planA = createReleasedPlan(alpha, studentA, profAlpha, "Ficha Alice", todayUtc, now);
        WorkoutDay dayA =
                workoutDayRepository.saveAndFlush(
                        WorkoutDay.create(alpha.getId(), planA.getId(), "A", "Peito", 1, null, now));
        WorkoutPlan planB = createReleasedPlan(alpha, studentB, profAlpha, "Ficha Bruno", todayUtc, now);
        WorkoutDay dayB =
                workoutDayRepository.saveAndFlush(
                        WorkoutDay.create(alpha.getId(), planB.getId(), "A", "Peito", 1, null, now));

        // Dados reais de Alice (para provar inclusão positiva de A + exclusão de B)
        WorkoutSession completedA =
                WorkoutSession.start(
                        alpha.getId(),
                        studentA.getId(),
                        planA.getId(),
                        dayA.getId(),
                        null,
                        now.minus(Duration.ofDays(3)));
        completedA.complete(now.minus(Duration.ofDays(3)).plusSeconds(2400));
        workoutSessionRepository.saveAndFlush(completedA);
        ExecutedExercise exCompletedA =
                executedExerciseRepository.saveAndFlush(
                        ExecutedExercise.createUnprescribed(
                                alpha.getId(),
                                completedA.getId(),
                                SUPINO_ID,
                                1,
                                null,
                                now.minus(Duration.ofDays(3))));
        executedSetRepository.saveAndFlush(
                ExecutedSet.create(
                        alpha.getId(),
                        exCompletedA.getId(),
                        1,
                        10,
                        new BigDecimal("50.00"),
                        true,
                        null,
                        now.minus(Duration.ofDays(3))));

        WorkoutSession activeA =
                workoutSessionRepository.saveAndFlush(
                        WorkoutSession.start(
                                alpha.getId(),
                                studentA.getId(),
                                null,
                                null,
                                "Sessão Ativa Alice",
                                now.minus(Duration.ofMinutes(30))));

        // Sessão concluída de Bruno com carga 100.00 kg (não pode vazar em Alice)
        WorkoutSession completedB =
                WorkoutSession.start(
                        alpha.getId(),
                        studentB.getId(),
                        planB.getId(),
                        dayB.getId(),
                        "Nota Bruno",
                        now.minus(Duration.ofDays(2)));
        completedB.complete(now.minus(Duration.ofDays(2)).plusSeconds(3600));
        workoutSessionRepository.saveAndFlush(completedB);
        ExecutedExercise exCompletedB =
                executedExerciseRepository.saveAndFlush(
                        ExecutedExercise.createUnprescribed(
                                alpha.getId(),
                                completedB.getId(),
                                SUPINO_ID,
                                1,
                                null,
                                now.minus(Duration.ofDays(2))));
        executedSetRepository.saveAndFlush(
                ExecutedSet.create(
                        alpha.getId(),
                        exCompletedB.getId(),
                        1,
                        10,
                        new BigDecimal("100.00"),
                        true,
                        null,
                        now.minus(Duration.ofDays(2))));

        // Sessão ativa de Bruno com exercício avulso e série (não pode ser lida nem mutada por Alice)
        WorkoutSession activeB =
                workoutSessionRepository.saveAndFlush(
                        WorkoutSession.start(
                                alpha.getId(),
                                studentB.getId(),
                                null,
                                null,
                                "Sessão Ativa Bruno",
                                now.minus(Duration.ofHours(1))));
        ExecutedExercise exActiveB =
                executedExerciseRepository.saveAndFlush(
                        ExecutedExercise.createUnprescribed(
                                alpha.getId(),
                                activeB.getId(),
                                SUPINO_ID,
                                1,
                                "Nota Ex Bruno",
                                now.minus(Duration.ofMinutes(50))));
        ExecutedSet setActiveB =
                executedSetRepository.saveAndFlush(
                        ExecutedSet.create(
                                alpha.getId(),
                                exActiveB.getId(),
                                1,
                                8,
                                new BigDecimal("80.00"),
                                false,
                                "Nota Set Bruno",
                                now.minus(Duration.ofMinutes(45))));

        String aliceAuth = "Bearer " + loginAndExtractToken("alice@iso.com");

        // 1) /auth/me e /students/me: apenas Alice, ignora ?studentId=Bruno, sem observations
        mockMvc.perform(
                        get("/api/v1/auth/me")
                                .header("Authorization", aliceAuth)
                                .param("studentId", studentB.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(studentA.getUserId().toString()))
                .andExpect(jsonPath("$.email").value("alice@iso.com"))
                .andExpect(jsonPath("$.memberships.length()").value(1))
                .andExpect(jsonPath("$.memberships[0].academyId").value(alpha.getId().toString()))
                .andExpect(jsonPath("$.memberships[0].role").value("STUDENT"));

        MvcResult selfResult =
                mockMvc.perform(
                                get("/api/v1/students/me")
                                        .header("Authorization", aliceAuth)
                                        .param("studentId", studentB.getId().toString()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.studentId").value(studentA.getId().toString()))
                        .andExpect(jsonPath("$.registration.email").value("alice@iso.com"))
                        .andExpect(jsonPath("$.academy.academyId").value(alpha.getId().toString()))
                        .andReturn();
        String selfJson = selfResult.getResponse().getContentAsString();
        assertThat(selfJson).doesNotContain("observations");
        assertThat(selfJson).doesNotContain("OBSERVACAO_PRIVADA_DO_PROFISSIONAL");

        // 2) Spoofing de X-Academy-Id para academia Beta -> 403
        mockMvc.perform(
                        get("/api/v1/students/me")
                                .header("Authorization", aliceAuth)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        beta.getId().toString()))
                .andExpect(status().isForbidden());

        // 3) /students/me/workout-plan: apenas ficha de Alice, sem academyId
        MvcResult planResult =
                mockMvc.perform(
                                get("/api/v1/students/me/workout-plan")
                                        .header("Authorization", aliceAuth)
                                        .param("studentId", studentB.getId().toString()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.id").value(planA.getId().toString()))
                        .andExpect(jsonPath("$.title").value("Ficha Alice"))
                        .andReturn();
        assertThat(planResult.getResponse().getContentAsString()).doesNotContain("academyId");

        // 4) Catálogo de exercícios: global aparece, personalizado de Beta retorna 404 e não aparece
        mockMvc.perform(
                        get("/api/v1/exercises")
                                .header("Authorization", aliceAuth)
                                .param("q", "Supino"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(org.hamcrest.Matchers.greaterThan(0)));
        mockMvc.perform(
                        get("/api/v1/exercises/{exerciseId}", betaCustom.getId())
                                .header("Authorization", aliceAuth))
                .andExpect(status().isNotFound());
        MvcResult catalogResult =
                mockMvc.perform(
                                get("/api/v1/exercises")
                                        .header("Authorization", aliceAuth)
                                        .param("q", "Exclusivo Beta"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.totalElements").value(0))
                        .andReturn();
        assertThat(catalogResult.getResponse().getContentAsString())
                .doesNotContain("Exercicio Exclusivo Beta");

        // 5) Sessões de treino: Alice vê apenas sua ativa, não inicia de dayB, não lê/muta sessões de B nem mistura IDs
        mockMvc.perform(
                        post("/api/v1/workout-sessions")
                                .header("Authorization", aliceAuth)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"workoutDayId\":\"" + dayB.getId() + "\"}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/workout-sessions/active").header("Authorization", aliceAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(activeA.getId().toString()));

        mockMvc.perform(
                        post("/api/v1/workout-sessions/{sessionId}/exercises", activeA.getId())
                                .header("Authorization", aliceAuth)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"exerciseId\":\"" + betaCustom.getId() + "\"}"))
                .andExpect(status().isNotFound());

        // Mistura de sessionId de Alice com executedExerciseId / setId de Bruno -> 404
        mockMvc.perform(
                        patch(
                                        "/api/v1/workout-sessions/{sessionId}/exercises/{exId}",
                                        activeA.getId(),
                                        exActiveB.getId())
                                .header("Authorization", aliceAuth)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        put(
                                        "/api/v1/workout-sessions/{sessionId}/exercises/{exId}/sets/{setId}",
                                        activeA.getId(),
                                        exActiveB.getId(),
                                        setActiveB.getId())
                                .header("Authorization", aliceAuth)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"performedReps\":1,\"performedLoadKg\":1.00,\"completed\":true}"))
                .andExpect(status().isNotFound());

        // Sessões de Bruno (ativa e concluída) retornam 404
        mockMvc.perform(
                        get("/api/v1/workout-sessions/{sessionId}", completedB.getId())
                                .header("Authorization", aliceAuth))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        get("/api/v1/workout-sessions/{sessionId}", activeB.getId())
                                .header("Authorization", aliceAuth))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        patch("/api/v1/workout-sessions/{sessionId}/complete", activeB.getId())
                                .header("Authorization", aliceAuth)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        patch("/api/v1/workout-sessions/{sessionId}/cancel", activeB.getId())
                                .header("Authorization", aliceAuth)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(
                        post("/api/v1/workout-sessions/{sessionId}/exercises", activeB.getId())
                                .header("Authorization", aliceAuth)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"exerciseId\":\"" + SUPINO_ID + "\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        patch(
                                        "/api/v1/workout-sessions/{sessionId}/exercises/{exId}",
                                        activeB.getId(),
                                        exActiveB.getId())
                                .header("Authorization", aliceAuth)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"COMPLETED\",\"notes\":\"Invadido\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        delete(
                                        "/api/v1/workout-sessions/{sessionId}/exercises/{exId}",
                                        activeB.getId(),
                                        exActiveB.getId())
                                .header("Authorization", aliceAuth))
                .andExpect(status().isNotFound());

        mockMvc.perform(
                        post(
                                        "/api/v1/workout-sessions/{sessionId}/exercises/{exId}/sets",
                                        activeB.getId(),
                                        exActiveB.getId())
                                .header("Authorization", aliceAuth)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"performedReps\":12,\"performedLoadKg\":90.00,\"completed\":true}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        put(
                                        "/api/v1/workout-sessions/{sessionId}/exercises/{exId}/sets/{setId}",
                                        activeB.getId(),
                                        exActiveB.getId(),
                                        setActiveB.getId())
                                .header("Authorization", aliceAuth)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"performedReps\":1,\"performedLoadKg\":1.00,\"completed\":true}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        delete(
                                        "/api/v1/workout-sessions/{sessionId}/exercises/{exId}/sets/{setId}",
                                        activeB.getId(),
                                        exActiveB.getId(),
                                        setActiveB.getId())
                                .header("Authorization", aliceAuth))
                .andExpect(status().isNotFound());

        // 6) Histórico, frequência e evolução: inclusão positiva de Alice + exclusão de Bruno
        MvcResult historyResult =
                mockMvc.perform(
                                get("/api/v1/workout-sessions")
                                        .header("Authorization", aliceAuth)
                                        .param("studentId", studentB.getId().toString()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.totalElements").value(2))
                        .andExpect(jsonPath("$.items[0].id").value(activeA.getId().toString()))
                        .andExpect(jsonPath("$.items[1].id").value(completedA.getId().toString()))
                        .andReturn();
        assertThat(historyResult.getResponse().getContentAsString()).doesNotContain("academyId");

        mockMvc.perform(
                        get("/api/v1/workout-sessions")
                                .header("Authorization", aliceAuth)
                                .param("workoutPlanId", planB.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(
                        get("/api/v1/workout-sessions/frequency")
                                .header("Authorization", aliceAuth)
                                .param("studentId", studentB.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCompletedSessions").value(1));

        mockMvc.perform(
                        get("/api/v1/workout-sessions/exercises/{exerciseId}/progression", SUPINO_ID)
                                .header("Authorization", aliceAuth)
                                .param("studentId", studentB.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSessions").value(1))
                .andExpect(jsonPath("$.overallMaxLoadKg").value(50.0));

        // 7) Estado e contagem de registros de Bruno permanecem intactos no PostgreSQL
        assertThat(workoutSessionRepository.findById(activeB.getId()))
                .isPresent()
                .get()
                .satisfies(
                        session -> {
                            assertThat(session.getStatus())
                                    .isEqualTo(WorkoutSessionStatus.IN_PROGRESS);
                            assertThat(session.getNotes()).isEqualTo("Sessão Ativa Bruno");
                            assertThat(session.getCompletedAt()).isNull();
                            assertThat(session.getCancelledAt()).isNull();
                        });
        assertThat(
                        executedExerciseRepository.findAllByWorkoutSessionIdAndAcademyId(
                                activeB.getId(), alpha.getId()))
                .hasSize(1);
        assertThat(executedExerciseRepository.findById(exActiveB.getId()))
                .isPresent()
                .get()
                .satisfies(
                        ex -> {
                            assertThat(ex.getStatus()).isEqualTo(ExecutedExerciseStatus.PENDING);
                            assertThat(ex.getNotes()).isEqualTo("Nota Ex Bruno");
                        });
        assertThat(
                        executedSetRepository.findAllByExecutedExerciseIdAndAcademyId(
                                exActiveB.getId(), alpha.getId()))
                .hasSize(1);
        assertThat(executedSetRepository.findById(setActiveB.getId()))
                .isPresent()
                .get()
                .satisfies(
                        set -> {
                            assertThat(set.getPerformedReps()).isEqualTo(8);
                            assertThat(set.getPerformedLoadKg())
                                    .isEqualByComparingTo("80.00");
                            assertThat(set.getNotes()).isEqualTo("Nota Set Bruno");
                            assertThat(set.isCompleted()).isFalse();
                        });

        // 8) Bloqueio 403 em rotas profissionais e administrativas
        for (String forbiddenGet :
                new String[] {
                    "/api/v1/students",
                    "/api/v1/students/" + studentB.getId(),
                    "/api/v1/students/" + studentB.getId() + "/profile",
                    "/api/v1/students/" + studentB.getId() + "/workout-plans",
                    "/api/v1/students/" + studentB.getId() + "/workout-plans/current",
                    "/api/v1/students/" + studentB.getId() + "/workout-sessions",
                    "/api/v1/students/" + studentB.getId() + "/workout-sessions/" + activeB.getId(),
                    "/api/v1/students/" + studentB.getId() + "/workout-sessions/frequency",
                    "/api/v1/students/"
                            + studentB.getId()
                            + "/workout-sessions/exercises/"
                            + SUPINO_ID
                            + "/progression",
                    "/api/v1/workout-plans/" + planB.getId(),
                    "/api/v1/workout-plans/" + planB.getId() + "/days",
                    "/api/v1/workout-plans/" + planB.getId() + "/days/" + dayB.getId() + "/exercises",
                    "/api/v1/workout-plans/review-alerts",
                    "/api/v1/workout-sessions/inactive-students",
                    "/api/v1/dashboard/summary",
                    "/api/v1/dashboard/students-overview",
                    "/api/v1/dashboard/pending-reviews",
                    "/api/v1/dashboard/recent-activity",
                    "/api/v1/dashboard/quick-actions",
                    "/api/v1/professionals",
                    "/api/v1/academy/overview",
                    "/api/v1/admin/academies"
                }) {
            mockMvc.perform(get(forbiddenGet).header("Authorization", aliceAuth))
                    .andExpect(status().isForbidden());
        }
        mockMvc.perform(
                        post("/api/v1/exercises")
                                .header("Authorization", aliceAuth)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Tentativa Aluno\"}"))
                .andExpect(status().isForbidden());
    }

    private User createActiveUser(String name, String email) {
        return userRepository.saveAndFlush(
                User.createActive(name, email, passwordEncoder.encode(PASSWORD), false));
    }

    private Student createStudent(Academy academy, String name, String email, Instant registeredAt) {
        User user = createActiveUser(name, email);
        UserAcademyMembership membership =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(user, academy, MembershipRole.STUDENT));
        return studentRepository.saveAndFlush(
                Student.register(
                        academy.getId(),
                        membership.getId(),
                        user.getId(),
                        name,
                        email,
                        null,
                        registeredAt));
    }

    private WorkoutPlan createReleasedPlan(
            Academy academy,
            Student student,
            User creator,
            String title,
            LocalDate todayUtc,
            Instant now) {
        WorkoutPlan plan =
                WorkoutPlan.createDraft(
                        academy.getId(),
                        student.getId(),
                        creator.getId(),
                        null,
                        title,
                        null,
                        null,
                        todayUtc.minusDays(5),
                        todayUtc.plusDays(30),
                        now.minus(Duration.ofDays(5)));
        plan.release(now.minus(Duration.ofDays(5)));
        return workoutPlanRepository.saveAndFlush(plan);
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
