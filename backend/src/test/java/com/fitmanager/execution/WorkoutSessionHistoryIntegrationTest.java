package com.fitmanager.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import com.fitmanager.workout.PrescribedExercise;
import com.fitmanager.workout.PrescribedExerciseRepository;
import com.fitmanager.workout.WorkoutDay;
import com.fitmanager.workout.WorkoutDayRepository;
import com.fitmanager.workout.WorkoutPlan;
import com.fitmanager.workout.WorkoutPlanRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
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
class WorkoutSessionHistoryIntegrationTest {

    private static final String PASSWORD = "History!2026";
    private static final UUID SUPINO_ID = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID SECOND_EX_ID =
            UUID.fromString("10000000-0000-4000-8000-000000000002");

    private static final Instant T1 = Instant.parse("2026-12-01T10:00:00Z");
    private static final Instant T2 = Instant.parse("2026-12-05T10:00:00Z");
    private static final Instant T3 = Instant.parse("2026-12-10T10:00:00Z");
    private static final Instant T4 = Instant.parse("2026-12-15T10:00:00Z");

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AcademyRepository academyRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserAcademyMembershipRepository membershipRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private WorkoutPlanRepository workoutPlanRepository;
    @Autowired private WorkoutDayRepository workoutDayRepository;
    @Autowired private PrescribedExerciseRepository prescribedExerciseRepository;
    @Autowired private WorkoutSessionRepository workoutSessionRepository;
    @Autowired private ExecutedExerciseRepository executedExerciseRepository;
    @Autowired private ExecutedSetRepository executedSetRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbcTemplate;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        TestDatabaseCleaner.cleanPreservingSeededStandardLibrary(jdbcTemplate);
    }

    @Test
    void filtersOrdersPaginatesEnforcesIsolationAndReadsDeactivatedStudents() throws Exception {
        Academy alpha = academyRepository.saveAndFlush(Academy.create("Academia History Alpha"));
        Academy beta = academyRepository.saveAndFlush(Academy.create("Academia History Beta"));

        User profAlpha = createUser("prof-alpha@history.com");
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(profAlpha, alpha, MembershipRole.PROFESSIONAL));

        StudentFixture activeStudent =
                createStudent(alpha, "aluno-ativo@history.com", "Aluno Ativo", T1);
        StudentFixture otherAlphaStudent =
                createStudent(alpha, "aluno-outro@history.com", "Outro Aluno", T1);
        StudentFixture inactiveStudent =
                createStudent(alpha, "aluno-inativo@history.com", "Aluno Inativo", T1);
        StudentFixture betaStudent =
                createStudent(beta, "aluno-beta@history.com", "Aluno Beta", T1);

        // Dois planos do aluno ativo na academia Alpha
        WorkoutPlan planA = createReleasedPlan(alpha.getId(), activeStudent.student().getId(), profAlpha.getId(), "Ficha A", T1);
        WorkoutDay dayA =
                workoutDayRepository.saveAndFlush(
                        WorkoutDay.create(alpha.getId(), planA.getId(), "A", "Peito", 1, null, T1));
        PrescribedExercise p1 =
                prescribedExerciseRepository.saveAndFlush(
                        PrescribedExercise.create(
                                alpha.getId(),
                                dayA.getId(),
                                SUPINO_ID,
                                1,
                                3,
                                "10",
                                new BigDecimal("60.00"),
                                90,
                                null,
                                T1));
        planA.archive(T2);
        workoutPlanRepository.saveAndFlush(planA);

        WorkoutPlan planB = createReleasedPlan(alpha.getId(), activeStudent.student().getId(), profAlpha.getId(), "Ficha B", T2);
        WorkoutDay dayB =
                workoutDayRepository.saveAndFlush(
                        WorkoutDay.create(alpha.getId(), planB.getId(), "B", "Costas", 1, null, T1));

        // Plano de outro aluno para testar filtro sem vazamento
        WorkoutPlan otherPlan =
                createReleasedPlan(
                        alpha.getId(),
                        otherAlphaStudent.student().getId(),
                        profAlpha.getId(),
                        "Ficha Outro",
                        T1);

        // Sessão 1 (T1): COMPLETED no plano A, com 1 exercício prescrito (2 séries concluídas + 1 pendente) e 1 extra (1 série concluída)
        WorkoutSession s1 =
                WorkoutSession.start(
                        alpha.getId(),
                        activeStudent.student().getId(),
                        planA.getId(),
                        dayA.getId(),
                        "Sessão 1",
                        T1);
        s1.complete(T1.plusSeconds(3600));
        workoutSessionRepository.saveAndFlush(s1);

        ExecutedExercise s1Ex1 =
                ExecutedExercise.createFromPrescription(
                        alpha.getId(),
                        s1.getId(),
                        SUPINO_ID,
                        p1.getId(),
                        1,
                        3,
                        "10",
                        new BigDecimal("60.00"),
                        90,
                        null,
                        T1);
        s1Ex1.markCompleted(T1.plusSeconds(1200));
        executedExerciseRepository.saveAndFlush(s1Ex1);
        executedSetRepository.saveAndFlush(
                ExecutedSet.create(
                        alpha.getId(), s1Ex1.getId(), 1, 10, new BigDecimal("60.00"), true, null, T1));
        executedSetRepository.saveAndFlush(
                ExecutedSet.create(
                        alpha.getId(), s1Ex1.getId(), 2, 8, new BigDecimal("65.00"), true, null, T1));
        executedSetRepository.saveAndFlush(
                ExecutedSet.create(
                        alpha.getId(), s1Ex1.getId(), 3, 10, new BigDecimal("70.00"), false, null, T1));

        ExecutedExercise s1Ex2 =
                ExecutedExercise.createUnprescribed(
                        alpha.getId(), s1.getId(), SECOND_EX_ID, 2, "Extra", T1);
        s1Ex2.markCompleted(T1.plusSeconds(2000));
        executedExerciseRepository.saveAndFlush(s1Ex2);
        executedSetRepository.saveAndFlush(
                ExecutedSet.create(
                        alpha.getId(), s1Ex2.getId(), 1, 12, new BigDecimal("20.00"), true, null, T1));

        // Sessões 2 e 3 com o MESMO startedAt (T2) para validar desempate determinístico por id DESC
        WorkoutSession s2TieA =
                WorkoutSession.start(
                        alpha.getId(),
                        activeStudent.student().getId(),
                        planA.getId(),
                        dayA.getId(),
                        "Empate A",
                        T2);
        s2TieA.complete(T2.plusSeconds(3600));
        workoutSessionRepository.saveAndFlush(s2TieA);

        WorkoutSession s3TieB =
                WorkoutSession.start(
                        alpha.getId(),
                        activeStudent.student().getId(),
                        planB.getId(),
                        dayB.getId(),
                        "Empate B",
                        T2);
        s3TieB.cancel(T2.plusSeconds(600));
        workoutSessionRepository.saveAndFlush(s3TieB);

        // Sessão 4 (T4): IN_PROGRESS avulsa sem exercícios
        WorkoutSession s4Active =
                workoutSessionRepository.saveAndFlush(
                        WorkoutSession.start(
                                alpha.getId(),
                                activeStudent.student().getId(),
                                null,
                                null,
                                "Em andamento",
                                T4));

        // Sessão de outro aluno da mesma academia
        WorkoutSession otherStudentSession =
                WorkoutSession.start(
                        alpha.getId(), otherAlphaStudent.student().getId(), null, null, "Outro", T3);
        otherStudentSession.complete(T3.plusSeconds(1800));
        workoutSessionRepository.saveAndFlush(otherStudentSession);

        // Sessão de aluno que será desativado
        WorkoutSession inactiveSession =
                WorkoutSession.start(
                        alpha.getId(), inactiveStudent.student().getId(), null, null, "Histórico antigo", T2);
        inactiveSession.complete(T2.plusSeconds(1800));
        workoutSessionRepository.saveAndFlush(inactiveSession);
        ExecutedExercise inactiveEx =
                ExecutedExercise.createUnprescribed(
                        alpha.getId(), inactiveSession.getId(), SUPINO_ID, 1, "Livre", T2);
        inactiveEx.markCompleted(T2.plusSeconds(900));
        executedExerciseRepository.saveAndFlush(inactiveEx);
        executedSetRepository.saveAndFlush(
                ExecutedSet.create(
                        alpha.getId(), inactiveEx.getId(), 1, 10, new BigDecimal("50.00"), true, null, T2));

        // Desativa vínculo do aluno (preservando leitura histórica pelo profissional)
        inactiveStudent.membership().deactivate(T3);
        membershipRepository.saveAndFlush(inactiveStudent.membership());

        // Sessão do aluno da academia Beta
        WorkoutSession betaSession =
                WorkoutSession.start(beta.getId(), betaStudent.student().getId(), null, null, "Beta", T3);
        betaSession.complete(T3.plusSeconds(1800));
        workoutSessionRepository.saveAndFlush(betaSession);

        String studentAuth = "Bearer " + loginAndExtractToken("aluno-ativo@history.com");
        String profAuth = "Bearer " + loginAndExtractToken("prof-alpha@history.com");

        // 1) Todos filtros nulos no PostgreSQL + ordenação determinística (startedAt DESC, id DESC)
        // Compara pela representação hex canônica (ordem unsigned do PostgreSQL, evitando signed UUID.compareTo)
        List<UUID> expectedTieOrder =
                List.of(s2TieA.getId(), s3TieB.getId()).stream()
                        .sorted(Comparator.comparing(UUID::toString).reversed())
                        .toList();
        MvcResult allResult =
                mockMvc.perform(
                                get("/api/v1/workout-sessions").header("Authorization", studentAuth))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.page").value(0))
                        .andExpect(jsonPath("$.size").value(20))
                        .andExpect(jsonPath("$.totalElements").value(4))
                        .andExpect(jsonPath("$.totalPages").value(1))
                        .andExpect(jsonPath("$.items[0].id").value(s4Active.getId().toString()))
                        .andExpect(jsonPath("$.items[0].summary.prescribedExercisesCount").value(0))
                        .andExpect(
                                jsonPath("$.items[0].summary.totalVolumeKg")
                                        .value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.items[1].id").value(expectedTieOrder.get(0).toString()))
                        .andExpect(jsonPath("$.items[2].id").value(expectedTieOrder.get(1).toString()))
                        .andExpect(jsonPath("$.items[3].id").value(s1.getId().toString()))
                        .andExpect(jsonPath("$.items[3].summary.prescribedExercisesCount").value(1))
                        .andExpect(
                                jsonPath("$.items[3].summary.completedPrescribedExercisesCount")
                                        .value(1))
                        .andExpect(jsonPath("$.items[3].summary.extraExercisesCount").value(1))
                        .andExpect(jsonPath("$.items[3].summary.completedSetsCount").value(3))
                        // 10*60 + 8*65 + 12*20 = 600 + 520 + 240 = 1360.00 (série pendente 10*70 ignorada)
                        .andExpect(jsonPath("$.items[3].summary.totalVolumeKg").value(1360.0))
                        .andExpect(jsonPath("$.items[3].exercises").doesNotExist())
                        .andReturn();
        assertThat(allResult.getResponse().getContentAsString()).doesNotContain("academyId");

        // 2) Paginação real (page=1, size=2)
        mockMvc.perform(
                        get("/api/v1/workout-sessions")
                                .header("Authorization", studentAuth)
                                .param("page", "1")
                                .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].id").value(expectedTieOrder.get(1).toString()))
                .andExpect(jsonPath("$.items[1].id").value(s1.getId().toString()));

        // 2b) Página muito alta com overflow de offset int retorna 200 vazio (sem 500)
        mockMvc.perform(
                        get("/api/v1/workout-sessions")
                                .header("Authorization", studentAuth)
                                .param("page", "107374183")
                                .param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(4));

        // 3) Filtros combinados (status + workoutPlanId + from/to inclusivo)
        mockMvc.perform(
                        get("/api/v1/workout-sessions")
                                .header("Authorization", studentAuth)
                                .param("status", "COMPLETED")
                                .param("workoutPlanId", planA.getId().toString())
                                .param("from", T1.toString())
                                .param("to", T2.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.items[0].id").value(s2TieA.getId().toString()))
                .andExpect(jsonPath("$.items[1].id").value(s1.getId().toString()));

        // 4) Filtro por ficha de outro aluno -> 200 vazio sem vazar existência
        mockMvc.perform(
                        get("/api/v1/workout-sessions")
                                .header("Authorization", studentAuth)
                                .param("workoutPlanId", otherPlan.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.items").isEmpty());

        // 5) Intervalo inválido (from > to) -> 422 ProblemDetail
        mockMvc.perform(
                        get("/api/v1/workout-sessions")
                                .header("Authorization", studentAuth)
                                .param("from", T3.toString())
                                .param("to", T1.toString()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        // 6) Profissional consulta histórico e detalhe de aluno ATIVO
        mockMvc.perform(
                        get(
                                        "/api/v1/students/{studentId}/workout-sessions",
                                        activeStudent.student().getId())
                                .header("Authorization", profAuth)
                                .param("status", "CANCELLED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(s3TieB.getId().toString()));

        MvcResult detailResult =
                mockMvc.perform(
                                get(
                                                "/api/v1/students/{studentId}/workout-sessions/{sessionId}",
                                                activeStudent.student().getId(),
                                                s1.getId())
                                        .header("Authorization", profAuth))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.id").value(s1.getId().toString()))
                        .andExpect(jsonPath("$.summary.totalVolumeKg").value(1360.0))
                        .andExpect(jsonPath("$.exercises.length()").value(2))
                        .andExpect(jsonPath("$.exercises[0].origin").value("PRESCRIBED"))
                        .andExpect(jsonPath("$.exercises[0].prescribed.sets").value(3))
                        .andExpect(jsonPath("$.exercises[0].performed.completedSets").value(2))
                        .andExpect(jsonPath("$.exercises[0].performed.totalVolumeKg").value(1120.0))
                        .andExpect(jsonPath("$.exercises[0].sets.length()").value(3))
                        .andExpect(jsonPath("$.exercises[1].origin").value("EXTRA"))
                        .andExpect(
                                jsonPath("$.exercises[1].prescribed")
                                        .value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.exercises[1].performed.totalVolumeKg").value(240.0))
                        .andReturn();
        assertThat(detailResult.getResponse().getContentAsString()).doesNotContain("academyId");

        // 7) Profissional consulta histórico e detalhe de aluno DESATIVADO (200 OK)
        mockMvc.perform(
                        get(
                                        "/api/v1/students/{studentId}/workout-sessions",
                                        inactiveStudent.student().getId())
                                .header("Authorization", profAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(inactiveSession.getId().toString()))
                .andExpect(jsonPath("$.items[0].summary.extraExercisesCount").value(1))
                .andExpect(jsonPath("$.items[0].summary.totalVolumeKg").value(500.0));

        mockMvc.perform(
                        get(
                                        "/api/v1/students/{studentId}/workout-sessions/{sessionId}",
                                        inactiveStudent.student().getId(),
                                        inactiveSession.getId())
                                .header("Authorization", profAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(inactiveSession.getId().toString()))
                .andExpect(jsonPath("$.exercises.length()").value(1))
                .andExpect(jsonPath("$.exercises[0].sets.length()").value(1));

        // 8) Anti-enumeração (404): sessão de outro aluno, aluno de outra academia, sessão de outra academia
        mockMvc.perform(
                        get(
                                        "/api/v1/students/{studentId}/workout-sessions/{sessionId}",
                                        activeStudent.student().getId(),
                                        otherStudentSession.getId())
                                .header("Authorization", profAuth))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        get(
                                        "/api/v1/students/{studentId}/workout-sessions",
                                        betaStudent.student().getId())
                                .header("Authorization", profAuth))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        get(
                                        "/api/v1/students/{studentId}/workout-sessions/{sessionId}",
                                        betaStudent.student().getId(),
                                        betaSession.getId())
                                .header("Authorization", profAuth))
                .andExpect(status().isNotFound());

        // 9) Autorização por papel (401/403)
        mockMvc.perform(get("/api/v1/workout-sessions")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/workout-sessions").header("Authorization", profAuth))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get(
                                        "/api/v1/students/{studentId}/workout-sessions",
                                        activeStudent.student().getId())
                                .header("Authorization", studentAuth))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get(
                                        "/api/v1/students/{studentId}/workout-sessions/{sessionId}",
                                        activeStudent.student().getId(),
                                        s1.getId())
                                .header("Authorization", studentAuth))
                .andExpect(status().isForbidden());
    }

    private record StudentFixture(Student student, UserAcademyMembership membership) {}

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

    private WorkoutPlan createReleasedPlan(
            UUID academyId, UUID studentId, UUID profId, String title, Instant now) {
        WorkoutPlan plan =
                WorkoutPlan.createDraft(
                        academyId, studentId, profId, null, title, null, null, null, null, now);
        plan.release(now);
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
