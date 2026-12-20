package com.fitmanager.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitmanager.academy.Academy;
import com.fitmanager.academy.AcademyRepository;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.exercise.Equipment;
import com.fitmanager.exercise.Exercise;
import com.fitmanager.exercise.ExerciseRepository;
import com.fitmanager.exercise.MuscleGroup;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserRepository;
import com.fitmanager.student.Student;
import com.fitmanager.student.StudentRepository;
import com.fitmanager.support.IntegrationTest;
import com.fitmanager.support.TestDatabaseCleaner;
import java.math.BigDecimal;
import java.time.Instant;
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
class WorkoutProgressIntegrationTest {

    private static final String PASSWORD = "Progress!2026";
    private static final UUID SUPINO_ID = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID UNUSED_EXERCISE_ID =
            UUID.fromString("10000000-0000-4000-8000-000000000003");

    private static final Instant FROM = Instant.parse("2026-12-01T00:00:00Z");
    private static final Instant TO = Instant.parse("2026-12-20T23:59:59Z");

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AcademyRepository academyRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserAcademyMembershipRepository membershipRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private WorkoutSessionRepository workoutSessionRepository;
    @Autowired private ExecutedExerciseRepository executedExerciseRepository;
    @Autowired private ExecutedSetRepository executedSetRepository;
    @Autowired private ExerciseRepository exerciseRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbcTemplate;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        TestDatabaseCleaner.cleanPreservingSeededStandardLibrary(jdbcTemplate);
    }

    @Test
    void computesFrequencyAndProgressionFromRealCompletedRecordsAcrossRolesAndTenants()
            throws Exception {
        Academy alpha = academyRepository.saveAndFlush(Academy.create("Academia Progress Alpha"));
        Academy beta = academyRepository.saveAndFlush(Academy.create("Academia Progress Beta"));

        User profAlpha = createUser("prof@progress.com");
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(profAlpha, alpha, MembershipRole.PROFESSIONAL));

        StudentFixture active = createStudent(alpha, "ativo@progress.com", "Aluno Ativo", FROM);
        StudentFixture inactive =
                createStudent(alpha, "inativo@progress.com", "Aluno Inativo", FROM);
        StudentFixture betaStudent = createStudent(beta, "beta@progress.com", "Aluno Beta", FROM);

        // Sessão 1 (W49: 2026-12-02): COMPLETED com supino (2 concluídas: 60x10 e 65x8; 1 pendente: 99x10)
        Instant t1 = Instant.parse("2026-12-02T10:00:00Z");
        WorkoutSession s1 = saveCompletedSession(alpha.getId(), active.student().getId(), t1);
        ExecutedExercise s1Ex1 =
                executedExerciseRepository.saveAndFlush(
                        ExecutedExercise.createUnprescribed(
                                alpha.getId(), s1.getId(), SUPINO_ID, 1, null, t1));
        executedSetRepository.saveAndFlush(
                ExecutedSet.create(alpha.getId(), s1Ex1.getId(), 1, 10, new BigDecimal("60.00"), true, null, t1));
        executedSetRepository.saveAndFlush(
                ExecutedSet.create(alpha.getId(), s1Ex1.getId(), 2, 8, new BigDecimal("65.00"), true, null, t1));
        executedSetRepository.saveAndFlush(
                ExecutedSet.create(alpha.getId(), s1Ex1.getId(), 3, 10, new BigDecimal("99.00"), false, null, t1));

        // Sessão 2 (W51: 2026-12-18): COMPLETED com 2 ocorrências do supino (devem agregar em um único ponto)
        Instant t2 = Instant.parse("2026-12-18T10:00:00Z");
        WorkoutSession s2 = saveCompletedSession(alpha.getId(), active.student().getId(), t2);
        ExecutedExercise s2Ex1 =
                executedExerciseRepository.saveAndFlush(
                        ExecutedExercise.createUnprescribed(
                                alpha.getId(), s2.getId(), SUPINO_ID, 1, null, t2));
        ExecutedExercise s2Ex2 =
                executedExerciseRepository.saveAndFlush(
                        ExecutedExercise.createUnprescribed(
                                alpha.getId(), s2.getId(), SUPINO_ID, 2, null, t2));
        executedSetRepository.saveAndFlush(
                ExecutedSet.create(alpha.getId(), s2Ex1.getId(), 1, 8, new BigDecimal("70.00"), true, null, t2));
        executedSetRepository.saveAndFlush(
                ExecutedSet.create(alpha.getId(), s2Ex2.getId(), 1, 6, new BigDecimal("75.00"), true, null, t2));

        // Sessão 3 (W51: 2026-12-19 = TO - 1): COMPLETED sem supino (conta na frequência e streak=2!)
        Instant t3 = Instant.parse("2026-12-19T09:00:00Z");
        saveCompletedSession(alpha.getId(), active.student().getId(), t3);

        // Sessão CANCELLED (2026-12-20) com supino concluído -> ignorada em frequência e evolução!
        Instant tCancelled = Instant.parse("2026-12-20T09:00:00Z");
        WorkoutSession cancelled =
                WorkoutSession.start(alpha.getId(), active.student().getId(), null, null, null, tCancelled);
        cancelled.cancel(tCancelled.plusSeconds(300));
        workoutSessionRepository.saveAndFlush(cancelled);
        ExecutedExercise cancelledEx =
                executedExerciseRepository.saveAndFlush(
                        ExecutedExercise.createUnprescribed(
                                alpha.getId(), cancelled.getId(), SUPINO_ID, 1, null, tCancelled));
        executedSetRepository.saveAndFlush(
                ExecutedSet.create(
                        alpha.getId(), cancelledEx.getId(), 1, 10, new BigDecimal("150.00"), true, null, tCancelled));

        // Sessão IN_PROGRESS (2026-12-20) com supino concluído -> ignorada em frequência e evolução!
        Instant tActive = Instant.parse("2026-12-20T14:00:00Z");
        WorkoutSession inProgress =
                workoutSessionRepository.saveAndFlush(
                        WorkoutSession.start(
                                alpha.getId(), active.student().getId(), null, null, null, tActive));
        ExecutedExercise activeEx =
                executedExerciseRepository.saveAndFlush(
                        ExecutedExercise.createUnprescribed(
                                alpha.getId(), inProgress.getId(), SUPINO_ID, 1, null, tActive));
        executedSetRepository.saveAndFlush(
                ExecutedSet.create(
                        alpha.getId(), activeEx.getId(), 1, 10, new BigDecimal("200.00"), true, null, tActive));

        // Sessão histórica de aluno que será desativado (emite token antes de desativar para testar 403 pós-desativação)
        String inactiveStudentAuth = "Bearer " + loginAndExtractToken("inativo@progress.com");
        WorkoutSession inactiveSession =
                saveCompletedSession(alpha.getId(), inactive.student().getId(), t1);
        ExecutedExercise inactiveEx =
                executedExerciseRepository.saveAndFlush(
                        ExecutedExercise.createUnprescribed(
                                alpha.getId(), inactiveSession.getId(), SUPINO_ID, 1, null, t1));
        executedSetRepository.saveAndFlush(
                ExecutedSet.create(
                        alpha.getId(), inactiveEx.getId(), 1, 10, new BigDecimal("50.00"), true, null, t1));
        inactive.membership().deactivate(t2);
        membershipRepository.saveAndFlush(inactive.membership());

        // Exercício personalizado exclusivo da academia Beta (não deve vazar existência para Alpha)
        Exercise betaCustomExercise =
                exerciseRepository.saveAndFlush(
                        Exercise.createCustom(
                                beta.getId(),
                                "Remada Exclusiva Beta",
                                MuscleGroup.BACK,
                                Equipment.CABLE,
                                null,
                                null,
                                t1));

        // Sessão de aluno de outra academia
        saveCompletedSession(beta.getId(), betaStudent.student().getId(), t1);

        String studentAuth = "Bearer " + loginAndExtractToken("ativo@progress.com");
        String profAuth = "Bearer " + loginAndExtractToken("prof@progress.com");

        // 1) Frequência do aluno (valida roteamento sem conflito com /{sessionId} e exclusão de CANCELLED/IN_PROGRESS)
        MvcResult freqResult =
                mockMvc.perform(
                                get("/api/v1/workout-sessions/frequency")
                                        .header("Authorization", studentAuth)
                                        .param("from", FROM.toString())
                                        .param("to", TO.toString()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.inclusiveDays").value(20))
                        .andExpect(jsonPath("$.totalCompletedSessions").value(3))
                        .andExpect(jsonPath("$.distinctTrainingDays").value(3))
                        .andExpect(jsonPath("$.averageSessionsPerWeek").value(1.05))
                        .andExpect(jsonPath("$.currentStreakDays").value(2))
                        .andExpect(jsonPath("$.weeklyBreakdown.length()").value(3))
                        .andExpect(jsonPath("$.weeklyBreakdown[0].week").value("2026-W49"))
                        .andExpect(jsonPath("$.weeklyBreakdown[0].completedSessions").value(1))
                        .andExpect(jsonPath("$.weeklyBreakdown[1].week").value("2026-W50"))
                        .andExpect(jsonPath("$.weeklyBreakdown[1].completedSessions").value(0))
                        .andExpect(jsonPath("$.weeklyBreakdown[2].week").value("2026-W51"))
                        .andExpect(jsonPath("$.weeklyBreakdown[2].completedSessions").value(2))
                        .andReturn();
        assertThat(freqResult.getResponse().getContentAsString()).doesNotContain("academyId");

        // 2) Evolução de cargas do aluno (s1 e s2 agregados em ordem cronológica; s3/CANCELLED/IN_PROGRESS/pendente ignorados)
        MvcResult progResult =
                mockMvc.perform(
                                get(
                                                "/api/v1/workout-sessions/exercises/{exerciseId}/progression",
                                                SUPINO_ID)
                                        .header("Authorization", studentAuth)
                                        .param("from", FROM.toString())
                                        .param("to", TO.toString()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.exerciseId").value(SUPINO_ID.toString()))
                        .andExpect(jsonPath("$.totalSessions").value(2))
                        .andExpect(jsonPath("$.overallMaxLoadKg").value(75.0))
                        .andExpect(jsonPath("$.firstMaxLoadKg").value(65.0))
                        .andExpect(jsonPath("$.latestMaxLoadKg").value(75.0))
                        .andExpect(jsonPath("$.loadDeltaKg").value(10.0))
                        .andExpect(jsonPath("$.points.length()").value(2))
                        .andExpect(jsonPath("$.points[0].sessionId").value(s1.getId().toString()))
                        .andExpect(jsonPath("$.points[0].completedSets").value(2))
                        .andExpect(jsonPath("$.points[0].totalCompletedReps").value(18))
                        .andExpect(jsonPath("$.points[0].maxLoadKg").value(65.0))
                        // 10*60 + 8*65 = 600 + 520 = 1120.0
                        .andExpect(jsonPath("$.points[0].totalVolumeKg").value(1120.0))
                        .andExpect(jsonPath("$.points[0].bestSetLoadKg").value(65.0))
                        .andExpect(jsonPath("$.points[0].bestSetReps").value(8))
                        .andExpect(jsonPath("$.points[1].sessionId").value(s2.getId().toString()))
                        .andExpect(jsonPath("$.points[1].completedSets").value(2))
                        .andExpect(jsonPath("$.points[1].maxLoadKg").value(75.0))
                        // 8*70 + 6*75 = 560 + 450 = 1010.0
                        .andExpect(jsonPath("$.points[1].totalVolumeKg").value(1010.0))
                        .andReturn();
        assertThat(progResult.getResponse().getContentAsString()).doesNotContain("academyId");

        // 3) Exercício sem histórico e exercício personalizado de outra academia retornam 200 vazio (anti-enumeração)
        mockMvc.perform(
                        get(
                                        "/api/v1/workout-sessions/exercises/{exerciseId}/progression",
                                        UNUSED_EXERCISE_ID)
                                .header("Authorization", studentAuth)
                                .param("from", FROM.toString())
                                .param("to", TO.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSessions").value(0))
                .andExpect(jsonPath("$.overallMaxLoadKg").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.loadDeltaKg").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.points").isEmpty());
        mockMvc.perform(
                        get(
                                        "/api/v1/workout-sessions/exercises/{exerciseId}/progression",
                                        betaCustomExercise.getId())
                                .header("Authorization", studentAuth)
                                .param("from", FROM.toString())
                                .param("to", TO.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSessions").value(0))
                .andExpect(jsonPath("$.overallMaxLoadKg").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.points").isEmpty());

        // 4) Profissional consulta aluno DESATIVADO (200 OK)
        mockMvc.perform(
                        get(
                                        "/api/v1/students/{studentId}/workout-sessions/frequency",
                                        inactive.student().getId())
                                .header("Authorization", profAuth)
                                .param("from", FROM.toString())
                                .param("to", TO.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCompletedSessions").value(1));

        mockMvc.perform(
                        get(
                                        "/api/v1/students/{studentId}/workout-sessions/exercises/{exerciseId}/progression",
                                        inactive.student().getId(),
                                        SUPINO_ID)
                                .header("Authorization", profAuth)
                                .param("from", FROM.toString())
                                .param("to", TO.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSessions").value(1))
                .andExpect(jsonPath("$.overallMaxLoadKg").value(50.0));

        // 5) Intervalos inválidos (from > to e > 366 dias) -> 422 ProblemDetail
        mockMvc.perform(
                        get("/api/v1/workout-sessions/frequency")
                                .header("Authorization", studentAuth)
                                .param("from", TO.toString())
                                .param("to", FROM.toString()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        get("/api/v1/workout-sessions/frequency")
                                .header("Authorization", studentAuth)
                                .param("from", "2025-01-01T00:00:00Z")
                                .param("to", "2026-12-20T00:00:00Z"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        // 6) Isolamento entre academias (404) e papéis (401/403)
        mockMvc.perform(
                        get(
                                        "/api/v1/students/{studentId}/workout-sessions/frequency",
                                        betaStudent.student().getId())
                                .header("Authorization", profAuth))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        get(
                                        "/api/v1/students/{studentId}/workout-sessions/exercises/{exerciseId}/progression",
                                        betaStudent.student().getId(),
                                        SUPINO_ID)
                                .header("Authorization", profAuth))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/workout-sessions/frequency"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        get("/api/v1/workout-sessions/frequency")
                                .header("Authorization", profAuth))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get(
                                        "/api/v1/students/{studentId}/workout-sessions/frequency",
                                        active.student().getId())
                                .header("Authorization", studentAuth))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get(
                                        "/api/v1/students/{studentId}/workout-sessions/exercises/{exerciseId}/progression",
                                        inactive.student().getId(),
                                        SUPINO_ID)
                                .header("Authorization", studentAuth))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/workout-sessions/frequency")
                                .header("Authorization", inactiveStudentAuth))
                .andExpect(status().isForbidden());
    }

    private record StudentFixture(Student student, UserAcademyMembership membership) {}

    private WorkoutSession saveCompletedSession(UUID academyId, UUID studentId, Instant startedAt) {
        WorkoutSession session =
                WorkoutSession.start(academyId, studentId, null, null, null, startedAt);
        session.complete(startedAt.plusSeconds(3600));
        return workoutSessionRepository.saveAndFlush(session);
    }

    private User createUser(String email) {
        return userRepository.saveAndFlush(
                User.createActive("Usuário", email, passwordEncoder.encode(PASSWORD), false));
    }

    private StudentFixture createStudent(Academy academy, String email, String name, Instant now) {
        User user = createUser(email);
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
                                now));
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
