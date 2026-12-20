package com.fitmanager.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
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
import com.fitmanager.workout.PrescribedExercise;
import com.fitmanager.workout.PrescribedExerciseRepository;
import com.fitmanager.workout.WorkoutDay;
import com.fitmanager.workout.WorkoutDayRepository;
import com.fitmanager.workout.WorkoutPlan;
import com.fitmanager.workout.WorkoutPlanRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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
class WorkoutSessionIntegrationTest {

    private static final UUID SEEDED_SUPINO_RETO_ID =
            UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID SEEDED_SECOND_EXERCISE_ID =
            UUID.fromString("10000000-0000-4000-8000-000000000002");
    private static final String PASSWORD = "SessionFlow!2026";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AcademyRepository academyRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserAcademyMembershipRepository membershipRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private WorkoutPlanRepository workoutPlanRepository;
    @Autowired private WorkoutDayRepository workoutDayRepository;
    @Autowired private PrescribedExerciseRepository prescribedExerciseRepository;
    @Autowired private ExecutedExerciseRepository executedExerciseRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private Clock clock;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        TestDatabaseCleaner.cleanPreservingSeededStandardLibrary(jdbcTemplate);
    }

    @Test
    void runsFullLifecycleWithSnapshotPreservationIsolationAndImmutability() throws Exception {
        Instant now = Instant.now(clock);
        LocalDate todayUtc = LocalDate.ofInstant(now, ZoneOffset.UTC);

        Academy alpha = academyRepository.saveAndFlush(Academy.create("Academia Alpha"));
        Academy beta = academyRepository.saveAndFlush(Academy.create("Academia Beta"));

        User profAlpha = createActiveUser("prof.alpha@fitmanager.com", alpha, MembershipRole.PROFESSIONAL);
        String profAlphaToken = loginAndExtractToken("prof.alpha@fitmanager.com");

        StudentFixture studentA = createActiveStudent(alpha, "aluno.a@fitmanager.com", "Aluno A", now);
        StudentFixture studentA2 = createActiveStudent(alpha, "aluno.a2@fitmanager.com", "Aluno A2", now);
        StudentFixture studentB = createActiveStudent(beta, "aluno.b@fitmanager.com", "Aluno B", now);

        WorkoutPlan releasedPlan =
                WorkoutPlan.createDraft(
                        alpha.getId(),
                        studentA.student().getId(),
                        profAlpha.getId(),
                        null,
                        "Hipertrofia A",
                        null,
                        null,
                        todayUtc.minusDays(5),
                        todayUtc.plusDays(15),
                        now);
        releasedPlan.release(now);
        workoutPlanRepository.saveAndFlush(releasedPlan);

        WorkoutDay dayA =
                workoutDayRepository.saveAndFlush(
                        WorkoutDay.create(
                                alpha.getId(), releasedPlan.getId(), "A", "Peito", 1, null, now));
        PrescribedExercise prescribed =
                prescribedExerciseRepository.saveAndFlush(
                        PrescribedExercise.create(
                                alpha.getId(),
                                dayA.getId(),
                                SEEDED_SUPINO_RETO_ID,
                                1,
                                4,
                                "8-12",
                                new BigDecimal("60.00"),
                                90,
                                "Controle excêntrico",
                                now));
        prescribedExerciseRepository.saveAndFlush(
                PrescribedExercise.create(
                        alpha.getId(),
                        dayA.getId(),
                        SEEDED_SECOND_EXERCISE_ID,
                        2,
                        3,
                        "10-12",
                        null,
                        60,
                        null,
                        now));

        WorkoutPlan draftPlan =
                workoutPlanRepository.saveAndFlush(
                        WorkoutPlan.createDraft(
                                alpha.getId(),
                                studentA.student().getId(),
                                profAlpha.getId(),
                                null,
                                "Rascunho",
                                null,
                                null,
                                null,
                                null,
                                now));
        WorkoutDay draftDay =
                workoutDayRepository.saveAndFlush(
                        WorkoutDay.create(
                                alpha.getId(), draftPlan.getId(), "B", "Costas", 1, null, now));

        // Profissional é bloqueado (403) e anônimo (401)
        mockMvc.perform(get("/api/v1/workout-sessions/active"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        post("/api/v1/workout-sessions")
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isForbidden());

        // Inicialmente sem sessão ativa -> 204
        mockMvc.perform(
                        get("/api/v1/workout-sessions/active")
                                .header("Authorization", "Bearer " + studentA.token()))
                .andExpect(status().isNoContent());

        // Dia de ficha em rascunho -> 422
        mockMvc.perform(
                        post("/api/v1/workout-sessions")
                                .header("Authorization", "Bearer " + studentA.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"workoutDayId\":\"" + draftDay.getId() + "\"}"))
                .andExpect(status().isUnprocessableEntity());

        // Outro aluno da mesma academia ou de outra academia -> 404 anti-enumeração
        mockMvc.perform(
                        post("/api/v1/workout-sessions")
                                .header("Authorization", "Bearer " + studentA2.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"workoutDayId\":\"" + dayA.getId() + "\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        post("/api/v1/workout-sessions")
                                .header("Authorization", "Bearer " + studentB.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"workoutDayId\":\"" + dayA.getId() + "\"}"))
                .andExpect(status().isNotFound());

        // Início vinculado ao dia da ficha liberada vigente -> 201 + snapshot imutável
        MvcResult started =
                mockMvc.perform(
                                post("/api/v1/workout-sessions")
                                        .header("Authorization", "Bearer " + studentA.token())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {"workoutDayId":"%s","notes":"  Treino forte  "}
                                                """
                                                        .formatted(dayA.getId())))
                        .andExpect(status().isCreated())
                        .andExpect(
                                header().string(
                                                "Location",
                                                Matchers.containsString("/api/v1/workout-sessions/")))
                        .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                        .andExpect(jsonPath("$.workoutPlanId").value(releasedPlan.getId().toString()))
                        .andExpect(jsonPath("$.workoutDayId").value(dayA.getId().toString()))
                        .andExpect(jsonPath("$.notes").value("Treino forte"))
                        .andExpect(jsonPath("$.exercises", Matchers.hasSize(2)))
                        .andExpect(jsonPath("$.summary.prescribedExercisesCount").value(2))
                        .andExpect(jsonPath("$.summary.extraExercisesCount").value(0))
                        .andExpect(jsonPath("$.exercises[0].position").value(1))
                        .andExpect(jsonPath("$.exercises[0].origin").value("PRESCRIBED"))
                        .andExpect(jsonPath("$.exercises[0].prescribed.sets").value(4))
                        .andExpect(jsonPath("$.exercises[0].prescribed.reps").value("8-12"))
                        .andExpect(jsonPath("$.exercises[0].performed.status").value("PENDING"))
                        .andExpect(jsonPath("$.exercises[1].position").value(2))
                        .andExpect(jsonPath("$.exercises[1].exerciseId").value(SEEDED_SECOND_EXERCISE_ID.toString()))
                        .andReturn();
        assertThat(started.getResponse().getContentAsString()).doesNotContain("academyId");
        UUID sessionId = UUID.fromString(
                objectMapper.readTree(started.getResponse().getContentAsString()).get("id").asText());
        assertThat(started.getResponse().getHeader("Location"))
                .endsWith("/api/v1/workout-sessions/" + sessionId);

        // Segunda sessão simultânea -> 409
        mockMvc.perform(
                        post("/api/v1/workout-sessions")
                                .header("Authorization", "Bearer " + studentA.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isConflict());

        // Editar a ficha liberada não reescreve o snapshot já criado na sessão
        prescribed.updatePrescription(
                SEEDED_SUPINO_RETO_ID, 5, "6", new BigDecimal("90.00"), 120, "Alterado", now.plusSeconds(30));
        prescribedExerciseRepository.saveAndFlush(prescribed);

        mockMvc.perform(
                        get("/api/v1/workout-sessions/active")
                                .header("Authorization", "Bearer " + studentA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(sessionId.toString()))
                .andExpect(jsonPath("$.exercises[0].origin").value("PRESCRIBED"))
                .andExpect(jsonPath("$.exercises[0].prescribed.sets").value(4))
                .andExpect(jsonPath("$.exercises[0].prescribed.reps").value("8-12"))
                .andExpect(jsonPath("$.exercises[0].prescribed.loadKg").value(60.0));

        // Outro aluno/academia não enxerga a sessão -> 404
        mockMvc.perform(
                        get("/api/v1/workout-sessions/{id}", sessionId)
                                .header("Authorization", "Bearer " + studentA2.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        get("/api/v1/workout-sessions/{id}", sessionId)
                                .header("Authorization", "Bearer " + studentB.token()))
                .andExpect(status().isNotFound());

        // Caractere de controle ISO (\u000B) não limpa notas e mantém sessão IN_PROGRESS (422)
        mockMvc.perform(
                        patch("/api/v1/workout-sessions/{id}/complete", sessionId)
                                .header("Authorization", "Bearer " + studentA.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"notes\":\"\\u000B\"}"))
                .andExpect(status().isUnprocessableEntity());

        // Conclusão sem body preserva notas; GET /active volta a 204; GET /{id} retorna 200
        mockMvc.perform(
                        patch("/api/v1/workout-sessions/{id}/complete", sessionId)
                                .header("Authorization", "Bearer " + studentA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.notes").value("Treino forte"))
                .andExpect(jsonPath("$.completedAt").isNotEmpty());

        mockMvc.perform(
                        get("/api/v1/workout-sessions/active")
                                .header("Authorization", "Bearer " + studentA.token()))
                .andExpect(status().isNoContent());

        mockMvc.perform(
                        get("/api/v1/workout-sessions/{id}", sessionId)
                                .header("Authorization", "Bearer " + studentA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        mockMvc.perform(
                        patch("/api/v1/workout-sessions/{id}/cancel", sessionId)
                                .header("Authorization", "Bearer " + studentA.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"notes\":\"Retroativo\"}"))
                .andExpect(status().isUnprocessableEntity());

        // Sessão avulsa seguida de cancelamento com limpeza explícita de notas
        MvcResult freeStarted =
                mockMvc.perform(
                                post("/api/v1/workout-sessions")
                                        .header("Authorization", "Bearer " + studentA.token())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"notes\":\"Livre\"}"))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.workoutPlanId").value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.workoutDayId").value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.exercises", Matchers.hasSize(0)))
                        .andReturn();
        UUID freeSessionId = UUID.fromString(
                objectMapper.readTree(freeStarted.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(
                        patch("/api/v1/workout-sessions/{id}/cancel", freeSessionId)
                                .header("Authorization", "Bearer " + studentA.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"notes\":\"   \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.notes").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.cancelledAt").isNotEmpty());

        assertThat(executedExerciseRepository.findAllByWorkoutSessionIdAndAcademyId(
                        sessionId, alpha.getId()))
                .hasSize(2);
    }

    @Test
    void concurrentCompleteAndCancelAllowExactlyOne200AndOne422() throws Exception {
        Instant now = Instant.now(clock);
        Academy academy = academyRepository.saveAndFlush(Academy.create("Academia Close Race"));
        StudentFixture student =
                createActiveStudent(academy, "close.race@fitmanager.com", "Aluno Close", now);
        MvcResult started =
                mockMvc.perform(
                                post("/api/v1/workout-sessions")
                                        .header("Authorization", "Bearer " + student.token())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        UUID sessionId =
                UUID.fromString(
                        objectMapper
                                .readTree(started.getResponse().getContentAsString())
                                .get("id")
                                .asText());

        CyclicBarrier barrier = new CyclicBarrier(2);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> completeTask =
                    () -> {
                        barrier.await(5, TimeUnit.SECONDS);
                        return mockMvc.perform(
                                        patch("/api/v1/workout-sessions/{id}/complete", sessionId)
                                                .header(
                                                        "Authorization",
                                                        "Bearer " + student.token()))
                                .andReturn()
                                .getResponse()
                                .getStatus();
                    };
            Callable<Integer> cancelTask =
                    () -> {
                        barrier.await(5, TimeUnit.SECONDS);
                        return mockMvc.perform(
                                        patch("/api/v1/workout-sessions/{id}/cancel", sessionId)
                                                .header(
                                                        "Authorization",
                                                        "Bearer " + student.token()))
                                .andReturn()
                                .getResponse()
                                .getStatus();
                    };
            Future<Integer> first = executor.submit(completeTask);
            Future<Integer> second = executor.submit(cancelTask);
            List<Integer> statuses =
                    List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS));
            assertThat(statuses).containsExactlyInAnyOrder(200, 422);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void concurrentStartRequestsAllowExactlyOne201AndOne409() throws Exception {
        Instant now = Instant.now(clock);
        Academy academy = academyRepository.saveAndFlush(Academy.create("Academia Concorrência"));
        StudentFixture student =
                createActiveStudent(academy, "concorrente@fitmanager.com", "Aluno Race", now);

        CyclicBarrier barrier = new CyclicBarrier(2);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> task =
                    () -> {
                        barrier.await(5, TimeUnit.SECONDS);
                        return mockMvc.perform(
                                        post("/api/v1/workout-sessions")
                                                .header("Authorization", "Bearer " + student.token())
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content("{\"notes\":\"Corrida\"}"))
                                .andReturn()
                                .getResponse()
                                .getStatus();
                    };
            Future<Integer> first = executor.submit(task);
            Future<Integer> second = executor.submit(task);
            List<Integer> statuses =
                    List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS));
            assertThat(statuses).containsExactlyInAnyOrder(201, 409);
        } finally {
            executor.shutdownNow();
        }
    }

    private record StudentFixture(Student student, String token) {}

    private User createActiveUser(String email, Academy academy, MembershipRole role) {
        User user =
                userRepository.saveAndFlush(
                        User.createActive("Usuário", email, passwordEncoder.encode(PASSWORD), false));
        membershipRepository.saveAndFlush(UserAcademyMembership.grant(user, academy, role));
        return user;
    }

    private StudentFixture createActiveStudent(
            Academy academy, String email, String name, Instant now) throws Exception {
        User user =
                userRepository.saveAndFlush(
                        User.createActive(name, email, passwordEncoder.encode(PASSWORD), false));
        UserAcademyMembership membership =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(user, academy, MembershipRole.STUDENT));
        Student student =
                studentRepository.saveAndFlush(
                        Student.register(
                                academy.getId(), membership.getId(), user.getId(), name, email, null, now));
        return new StudentFixture(student, loginAndExtractToken(email));
    }

    private String loginAndExtractToken(String email) throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {"email":"%s","password":"%s"}
                                                """
                                                        .formatted(email, PASSWORD)))
                        .andExpect(status().isOk())
                        .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("accessToken").asText();
    }
}
