package com.fitmanager.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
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
import com.fitmanager.workout.PrescribedExercise;
import com.fitmanager.workout.PrescribedExerciseRepository;
import com.fitmanager.workout.WorkoutDay;
import com.fitmanager.workout.WorkoutDayRepository;
import com.fitmanager.workout.WorkoutPlan;
import com.fitmanager.workout.WorkoutPlanRepository;
import java.math.BigDecimal;
import java.time.Clock;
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
class ExecutionLoggingIntegrationTest {

    private static final String PASSWORD = "LoggingFlow!2026";
    private static final UUID SEEDED_SUPINO_ID =
            UUID.fromString("10000000-0000-4000-8000-000000000001");

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AcademyRepository academyRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserAcademyMembershipRepository membershipRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private ExerciseRepository exerciseRepository;
    @Autowired private WorkoutPlanRepository workoutPlanRepository;
    @Autowired private WorkoutDayRepository workoutDayRepository;
    @Autowired private PrescribedExerciseRepository prescribedExerciseRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private Clock clock;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        TestDatabaseCleaner.cleanPreservingSeededStandardLibrary(jdbcTemplate);
    }

    @Test
    void logsUnprescribedExercisesAndSetsWithRecompactionPrescriptionProtectionAndIsolation()
            throws Exception {
        Instant now = Instant.now(clock);
        Academy alpha = academyRepository.saveAndFlush(Academy.create("Academia Alpha"));
        Academy beta = academyRepository.saveAndFlush(Academy.create("Academia Beta"));

        User prof = createUser("prof@fitmanager.com", alpha, MembershipRole.PROFESSIONAL);
        StudentFixture studentA = createStudent(alpha, "a@fitmanager.com", "Aluno A", now);
        StudentFixture studentA2 = createStudent(alpha, "a2@fitmanager.com", "Aluno A2", now);
        StudentFixture studentB = createStudent(beta, "b@fitmanager.com", "Aluno B", now);
        Exercise customBeta =
                exerciseRepository.saveAndFlush(
                        Exercise.createCustom(
                                beta.getId(),
                                "Personalizado Beta",
                                MuscleGroup.BACK,
                                Equipment.MACHINE,
                                null,
                                null,
                                now));

        Exercise customActive =
                exerciseRepository.saveAndFlush(
                        Exercise.createCustom(
                                alpha.getId(),
                                "Crucifixo Cabo",
                                MuscleGroup.CHEST,
                                Equipment.CABLE,
                                null,
                                null,
                                now));
        Exercise customInactive =
                Exercise.createCustom(
                        alpha.getId(),
                        "Exercício Desativado",
                        MuscleGroup.CHEST,
                        Equipment.MACHINE,
                        null,
                        null,
                        now);
        customInactive.deactivate(now);
        exerciseRepository.saveAndFlush(customInactive);

        WorkoutPlan plan =
                WorkoutPlan.createDraft(
                        alpha.getId(),
                        studentA.student().getId(),
                        prof.getId(),
                        null,
                        "Ficha A",
                        null,
                        null,
                        null,
                        null,
                        now);
        plan.release(now);
        workoutPlanRepository.saveAndFlush(plan);
        WorkoutDay day =
                workoutDayRepository.saveAndFlush(
                        WorkoutDay.create(alpha.getId(), plan.getId(), "A", "Peito", 1, null, now));
        PrescribedExercise prescribed =
                prescribedExerciseRepository.saveAndFlush(
                        PrescribedExercise.create(
                                alpha.getId(),
                                day.getId(),
                                SEEDED_SUPINO_ID,
                                1,
                                4,
                                "8-12",
                                new BigDecimal("60.00"),
                                90,
                                null,
                                now));

        MvcResult started =
                mockMvc.perform(
                                post("/api/v1/workout-sessions")
                                        .header("Authorization", "Bearer " + studentA.token())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"workoutDayId\":\"" + day.getId() + "\"}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        JsonNode startJson = objectMapper.readTree(started.getResponse().getContentAsString());
        UUID sessionId = UUID.fromString(startJson.get("id").asText());
        UUID prescribedExecId = UUID.fromString(startJson.get("exercises").get(0).get("id").asText());

        // Exercício inativo ao adicionar avulso -> 422
        mockMvc.perform(
                        post("/api/v1/workout-sessions/{sessionId}/exercises", sessionId)
                                .header("Authorization", "Bearer " + studentA.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"exerciseId\":\"" + customInactive.getId() + "\"}"))
                .andExpect(status().isUnprocessableEntity());

        // Exercício personalizado de outra academia ao adicionar avulso -> 404
        mockMvc.perform(
                        post("/api/v1/workout-sessions/{sessionId}/exercises", sessionId)
                                .header("Authorization", "Bearer " + studentA.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"exerciseId\":\"" + customBeta.getId() + "\"}"))
                .andExpect(status().isNotFound());

        // Adiciona exercício avulso ativo -> posição 2
        MvcResult addedEx1 =
                mockMvc.perform(
                                post("/api/v1/workout-sessions/{sessionId}/exercises", sessionId)
                                        .header("Authorization", "Bearer " + studentA.token())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"exerciseId\":\""
                                                        + customActive.getId()
                                                        + "\",\"notes\":\"  Extra 1  \"}"))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.position").value(2))
                        .andExpect(jsonPath("$.origin").value("EXTRA"))
                        .andExpect(jsonPath("$.prescribed").value(Matchers.nullValue()))
                        .andReturn();
        UUID extra1Id =
                UUID.fromString(
                        objectMapper
                                .readTree(addedEx1.getResponse().getContentAsString())
                                .get("id")
                                .asText());

        // Adiciona segundo avulso -> posição 3
        MvcResult addedEx2 =
                mockMvc.perform(
                                post("/api/v1/workout-sessions/{sessionId}/exercises", sessionId)
                                        .header("Authorization", "Bearer " + studentA.token())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"exerciseId\":\"" + SEEDED_SUPINO_ID + "\"}"))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.position").value(3))
                        .andReturn();
        UUID extra2Id =
                UUID.fromString(
                        objectMapper
                                .readTree(addedEx2.getResponse().getContentAsString())
                                .get("id")
                                .asText());

        // Desativar o exercício personalizado depois não impede registrar séries nele
        customActive.deactivate(now.plusSeconds(10));
        exerciseRepository.saveAndFlush(customActive);

        String setsBase =
                "/api/v1/workout-sessions/" + sessionId + "/exercises/" + extra1Id + "/sets";
        MvcResult set1Result =
                mockMvc.perform(
                                post(setsBase)
                                        .header("Authorization", "Bearer " + studentA.token())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {"performedReps":12,"performedLoadKg":20.50,"completed":true,"notes":"Leve"}
                                                """))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.setNumber").value(1))
                        .andReturn();
        UUID set1Id =
                UUID.fromString(
                        objectMapper
                                .readTree(set1Result.getResponse().getContentAsString())
                                .get("id")
                                .asText());

        MvcResult set2Result =
                mockMvc.perform(
                                post(setsBase)
                                        .header("Authorization", "Bearer " + studentA.token())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {"performedReps":10,"performedLoadKg":25.00,"completed":true}
                                                """))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.setNumber").value(2))
                        .andReturn();
        UUID set2Id =
                UUID.fromString(
                        objectMapper
                                .readTree(set2Result.getResponse().getContentAsString())
                                .get("id")
                                .asText());

        // Edita série 2 e remove série 1 -> série 2 vira setNumber=1 (DEFERRABLE)
        mockMvc.perform(
                        put(setsBase + "/{setId}", set2Id)
                                .header("Authorization", "Bearer " + studentA.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {"performedReps":9,"performedLoadKg":27.50,"completed":true,"notes":"Top set"}
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.performedReps").value(9));

        mockMvc.perform(
                        delete(setsBase + "/{setId}", set1Id)
                                .header("Authorization", "Bearer " + studentA.token()))
                .andExpect(status().isNoContent());

        // GET /active retorna exercícios e séries em lote com setNumber recompactado
        mockMvc.perform(
                        get("/api/v1/workout-sessions/active")
                                .header("Authorization", "Bearer " + studentA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exercises", Matchers.hasSize(3)))
                .andExpect(jsonPath("$.exercises[1].sets", Matchers.hasSize(1)))
                .andExpect(jsonPath("$.exercises[1].sets[0].setNumber").value(1))
                .andExpect(jsonPath("$.exercises[1].sets[0].performedLoadKg").value(27.5));

        // Mesmo após excluir o PrescribedExercise da ficha (ON DELETE SET NULL),
        // o exercício prescrito mantém snapshot e NÃO pode ser removido da sessão (422)
        jdbcTemplate.update("DELETE FROM prescribed_exercises WHERE id = ?", prescribed.getId());
        assertThat(
                        jdbcTemplate.queryForObject(
                                "SELECT prescribed_exercise_id FROM executed_exercises WHERE id = ?",
                                UUID.class,
                                prescribedExecId))
                .isNull();
        assertThat(
                        jdbcTemplate.queryForObject(
                                "SELECT prescribed_sets FROM executed_exercises WHERE id = ?",
                                Integer.class,
                                prescribedExecId))
                .isEqualTo(4);
        mockMvc.perform(
                        delete(
                                        "/api/v1/workout-sessions/{sessionId}/exercises/{id}",
                                        sessionId,
                                        prescribedExecId)
                                .header("Authorization", "Bearer " + studentA.token()))
                .andExpect(status().isUnprocessableEntity());

        // Marcar exercício prescrito como SKIPPED e limpar notas com string em branco
        mockMvc.perform(
                        patch(
                                        "/api/v1/workout-sessions/{sessionId}/exercises/{id}",
                                        sessionId,
                                        prescribedExecId)
                                .header("Authorization", "Bearer " + studentA.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"SKIPPED\",\"notes\":\"Fila no aparelho\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.performed.status").value("SKIPPED"))
                .andExpect(jsonPath("$.performed.notes").value("Fila no aparelho"));
        mockMvc.perform(
                        patch(
                                        "/api/v1/workout-sessions/{sessionId}/exercises/{id}",
                                        sessionId,
                                        prescribedExecId)
                                .header("Authorization", "Bearer " + studentA.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"COMPLETED\",\"notes\":\"   \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.performed.status").value("COMPLETED"))
                .andExpect(jsonPath("$.performed.notes").value(Matchers.nullValue()));

        // Remoção de série intermediária (3 -> remove #2 -> #3 vira #2)
        String extra2SetsBase =
                "/api/v1/workout-sessions/" + sessionId + "/exercises/" + extra2Id + "/sets";
        mockMvc.perform(
                        post(extra2SetsBase)
                                .header("Authorization", "Bearer " + studentA.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"performedReps\":12,\"completed\":true}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.setNumber").value(1));
        MvcResult midSet =
                mockMvc.perform(
                                post(extra2SetsBase)
                                        .header("Authorization", "Bearer " + studentA.token())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"performedReps\":10,\"completed\":true}"))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.setNumber").value(2))
                        .andReturn();
        UUID midSetId =
                UUID.fromString(
                        objectMapper
                                .readTree(midSet.getResponse().getContentAsString())
                                .get("id")
                                .asText());
        MvcResult lastSet =
                mockMvc.perform(
                                post(extra2SetsBase)
                                        .header("Authorization", "Bearer " + studentA.token())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"performedReps\":8,\"completed\":true}"))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.setNumber").value(3))
                        .andReturn();
        UUID lastSetId =
                UUID.fromString(
                        objectMapper
                                .readTree(lastSet.getResponse().getContentAsString())
                                .get("id")
                                .asText());
        mockMvc.perform(
                        delete(extra2SetsBase + "/{setId}", midSetId)
                                .header("Authorization", "Bearer " + studentA.token()))
                .andExpect(status().isNoContent());

        // Remover exercício avulso extra1 cascateia sua série e recompõe extra2 para posição 2
        mockMvc.perform(
                        delete(
                                        "/api/v1/workout-sessions/{sessionId}/exercises/{id}",
                                        sessionId,
                                        extra1Id)
                                .header("Authorization", "Bearer " + studentA.token()))
                .andExpect(status().isNoContent());

        mockMvc.perform(
                        get("/api/v1/workout-sessions/{id}", sessionId)
                                .header("Authorization", "Bearer " + studentA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exercises", Matchers.hasSize(2)))
                .andExpect(jsonPath("$.exercises[1].id").value(extra2Id.toString()))
                .andExpect(jsonPath("$.exercises[1].position").value(2))
                .andExpect(jsonPath("$.exercises[1].sets", Matchers.hasSize(2)))
                .andExpect(jsonPath("$.exercises[1].sets[1].id").value(lastSetId.toString()))
                .andExpect(jsonPath("$.exercises[1].sets[1].setNumber").value(2));

        // Isolamento entre alunos da mesma academia e entre academias -> 404
        mockMvc.perform(
                        patch(
                                        "/api/v1/workout-sessions/{sessionId}/exercises/{id}",
                                        sessionId,
                                        extra2Id)
                                .header("Authorization", "Bearer " + studentA2.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"SKIPPED\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        delete(extra2SetsBase + "/{setId}", lastSetId)
                                .header("Authorization", "Bearer " + studentA2.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        post("/api/v1/workout-sessions/{sessionId}/exercises", sessionId)
                                .header("Authorization", "Bearer " + studentB.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"exerciseId\":\"" + SEEDED_SUPINO_ID + "\"}"))
                .andExpect(status().isNotFound());

        // Após concluir a sessão, sets vêm na resposta e novas mutações retornam 422
        mockMvc.perform(
                        patch("/api/v1/workout-sessions/{id}/complete", sessionId)
                                .header("Authorization", "Bearer " + studentA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exercises[1].sets", Matchers.hasSize(2)));

        mockMvc.perform(
                        post(
                                        "/api/v1/workout-sessions/{sessionId}/exercises/{id}/sets",
                                        sessionId,
                                        extra2Id)
                                .header("Authorization", "Bearer " + studentA.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"completed\":true}"))
                .andExpect(status().isUnprocessableEntity());

        // Sessão cancelada também bloqueia mutações (422)
        MvcResult freeResult =
                mockMvc.perform(
                                post("/api/v1/workout-sessions")
                                        .header("Authorization", "Bearer " + studentA.token())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        UUID freeSessionId =
                UUID.fromString(
                        objectMapper
                                .readTree(freeResult.getResponse().getContentAsString())
                                .get("id")
                                .asText());
        mockMvc.perform(
                        patch("/api/v1/workout-sessions/{id}/cancel", freeSessionId)
                                .header("Authorization", "Bearer " + studentA.token()))
                .andExpect(status().isOk());
        mockMvc.perform(
                        post("/api/v1/workout-sessions/{sessionId}/exercises", freeSessionId)
                                .header("Authorization", "Bearer " + studentA.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"exerciseId\":\"" + SEEDED_SUPINO_ID + "\"}"))
                .andExpect(status().isUnprocessableEntity());

        assertThat(
                        jdbcTemplate.queryForObject(
                                "SELECT COUNT(*) FROM executed_sets WHERE executed_exercise_id = ?",
                                Integer.class,
                                extra1Id))
                .isZero();
    }

    private record StudentFixture(Student student, String token) {}

    private User createUser(String email, Academy academy, MembershipRole role) {
        User user =
                userRepository.saveAndFlush(
                        User.createActive("Usuário", email, passwordEncoder.encode(PASSWORD), false));
        membershipRepository.saveAndFlush(UserAcademyMembership.grant(user, academy, role));
        return user;
    }

    private StudentFixture createStudent(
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
        String token =
                objectMapper
                        .readTree(result.getResponse().getContentAsString())
                        .get("accessToken")
                        .asText();
        return new StudentFixture(student, token);
    }
}
