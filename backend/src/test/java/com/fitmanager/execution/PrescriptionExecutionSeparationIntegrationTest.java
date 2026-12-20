package com.fitmanager.execution;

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
class PrescriptionExecutionSeparationIntegrationTest {

    private static final String PASSWORD = "Separation!2026";
    private static final UUID SUPINO_ID = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID SECOND_EX_ID =
            UUID.fromString("10000000-0000-4000-8000-000000000002");

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AcademyRepository academyRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserAcademyMembershipRepository membershipRepository;
    @Autowired private StudentRepository studentRepository;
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
    void enforcesStudentCannotMutatePrescriptionAndComputesPlannedVsPerformedSeparately()
            throws Exception {
        Instant now = Instant.now(clock);
        Academy academy = academyRepository.saveAndFlush(Academy.create("Academia Separação"));
        User prof =
                userRepository.saveAndFlush(
                        User.createActive("Prof", "prof@sep.com", passwordEncoder.encode(PASSWORD), false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(prof, academy, MembershipRole.PROFESSIONAL));

        User studentUser =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Aluno", "aluno@sep.com", passwordEncoder.encode(PASSWORD), false));
        UserAcademyMembership studentMembership =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(studentUser, academy, MembershipRole.STUDENT));
        Student student =
                studentRepository.saveAndFlush(
                        Student.register(
                                academy.getId(),
                                studentMembership.getId(),
                                studentUser.getId(),
                                "Aluno",
                                "aluno@sep.com",
                                null,
                                now));
        String studentToken = loginAndExtractToken("aluno@sep.com");

        WorkoutPlan plan =
                WorkoutPlan.createDraft(
                        academy.getId(),
                        student.getId(),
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
                        WorkoutDay.create(
                                academy.getId(), plan.getId(), "A", "Peito", 1, null, now));
        PrescribedExercise p1 =
                prescribedExerciseRepository.saveAndFlush(
                        PrescribedExercise.create(
                                academy.getId(),
                                day.getId(),
                                SUPINO_ID,
                                1,
                                4,
                                "8-12",
                                new BigDecimal("60.00"),
                                90,
                                null,
                                now));
        prescribedExerciseRepository.saveAndFlush(
                PrescribedExercise.create(
                        academy.getId(),
                        day.getId(),
                        SECOND_EX_ID,
                        2,
                        3,
                        "12",
                        new BigDecimal("20.00"),
                        60,
                        null,
                        now));

        // §§5.9 e 6.2: Aluno recebe 403 em mutações de ficha, divisões e exercícios prescritos
        String auth = "Bearer " + studentToken;
        mockMvc.perform(
                        post("/api/v1/students/{id}/workout-plans", student.getId())
                                .header("Authorization", auth)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Hack\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        put("/api/v1/workout-plans/{id}", plan.getId())
                                .header("Authorization", auth)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Hack\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        patch("/api/v1/workout-plans/{id}/release", plan.getId())
                                .header("Authorization", auth))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        patch("/api/v1/workout-plans/{id}/archive", plan.getId())
                                .header("Authorization", auth))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        post("/api/v1/workout-plans/{id}/duplicate", plan.getId())
                                .header("Authorization", auth)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Hack\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        post("/api/v1/workout-plans/{id}/days", plan.getId())
                                .header("Authorization", auth)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Hack\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        put("/api/v1/workout-plans/{p}/days/{d}", plan.getId(), day.getId())
                                .header("Authorization", auth)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Hack\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        delete("/api/v1/workout-plans/{p}/days/{d}", plan.getId(), day.getId())
                                .header("Authorization", auth))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        post(
                                        "/api/v1/workout-plans/{p}/days/{d}/exercises",
                                        plan.getId(),
                                        day.getId())
                                .header("Authorization", auth)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"exerciseId\":\"" + SUPINO_ID + "\",\"sets\":3,\"reps\":\"10\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        put(
                                        "/api/v1/workout-plans/{p}/days/{d}/exercises/{e}",
                                        plan.getId(),
                                        day.getId(),
                                        p1.getId())
                                .header("Authorization", auth)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"exerciseId\":\"" + SUPINO_ID + "\",\"sets\":3,\"reps\":\"10\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        delete(
                                        "/api/v1/workout-plans/{p}/days/{d}/exercises/{e}",
                                        plan.getId(),
                                        day.getId(),
                                        p1.getId())
                                .header("Authorization", auth))
                .andExpect(status().isForbidden());

        // Inicia sessão, conclui 1 prescrito (com 1 série feita e 1 pendente), pula 1 prescrito e faz 1 extra
        MvcResult started =
                mockMvc.perform(
                                post("/api/v1/workout-sessions")
                                        .header("Authorization", auth)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"workoutDayId\":\"" + day.getId() + "\"}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        JsonNode startJson = objectMapper.readTree(started.getResponse().getContentAsString());
        UUID sessionId = UUID.fromString(startJson.get("id").asText());
        UUID exec1Id = UUID.fromString(startJson.get("exercises").get(0).get("id").asText());
        UUID exec2Id = UUID.fromString(startJson.get("exercises").get(1).get("id").asText());

        mockMvc.perform(
                        post(
                                        "/api/v1/workout-sessions/{s}/exercises/{e}/sets",
                                        sessionId,
                                        exec1Id)
                                .header("Authorization", auth)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"performedReps\":10,\"performedLoadKg\":65.50,\"completed\":true}"))
                .andExpect(status().isCreated());
        mockMvc.perform(
                        post(
                                        "/api/v1/workout-sessions/{s}/exercises/{e}/sets",
                                        sessionId,
                                        exec1Id)
                                .header("Authorization", auth)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"performedReps\":12,\"performedLoadKg\":200.00,\"completed\":false}"))
                .andExpect(status().isCreated());
        mockMvc.perform(
                        patch("/api/v1/workout-sessions/{s}/exercises/{e}", sessionId, exec1Id)
                                .header("Authorization", auth)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(
                        patch("/api/v1/workout-sessions/{s}/exercises/{e}", sessionId, exec2Id)
                                .header("Authorization", auth)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"SKIPPED\"}"))
                .andExpect(status().isOk());

        MvcResult addedExtra =
                mockMvc.perform(
                                post("/api/v1/workout-sessions/{s}/exercises", sessionId)
                                        .header("Authorization", auth)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"exerciseId\":\"" + SUPINO_ID + "\"}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        UUID extraId =
                UUID.fromString(
                        objectMapper
                                .readTree(addedExtra.getResponse().getContentAsString())
                                .get("id")
                                .asText());
        mockMvc.perform(
                        post(
                                        "/api/v1/workout-sessions/{s}/exercises/{e}/sets",
                                        sessionId,
                                        extraId)
                                .header("Authorization", auth)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"performedReps\":8,\"performedLoadKg\":50.00,\"completed\":true}"))
                .andExpect(status().isCreated());
        mockMvc.perform(
                        patch("/api/v1/workout-sessions/{s}/exercises/{e}", sessionId, extraId)
                                .header("Authorization", auth)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isOk());

        // Editar p1 na ficha liberada não altera origin, prescribed nem summary
        p1.updatePrescription(
                SECOND_EX_ID, 5, "5", new BigDecimal("100.00"), 120, "Nova", now.plusSeconds(10));
        prescribedExerciseRepository.saveAndFlush(p1);
        mockMvc.perform(get("/api/v1/workout-sessions/active").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exercises[0].exerciseId").value(SUPINO_ID.toString()))
                .andExpect(
                        jsonPath("$.exercises[0].prescribed.prescribedExerciseId")
                                .value(p1.getId().toString()))
                .andExpect(jsonPath("$.exercises[0].prescribed.sets").value(4))
                .andExpect(jsonPath("$.exercises[0].prescribed.reps").value("8-12"))
                .andExpect(jsonPath("$.exercises[0].prescribed.loadKg").value(60.0))
                .andExpect(jsonPath("$.exercises[0].prescribed.restSeconds").value(90));

        // Excluir p1 limpa apenas prescribedExerciseId mantendo snapshot e resumo intactos
        jdbcTemplate.update("DELETE FROM prescribed_exercises WHERE id = ?", p1.getId());

        MvcResult activeAfterDelete =
                mockMvc.perform(
                                get("/api/v1/workout-sessions/active").header("Authorization", auth))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.summary.prescribedExercisesCount").value(2))
                        .andExpect(jsonPath("$.summary.completedPrescribedExercisesCount").value(1))
                        .andExpect(jsonPath("$.summary.skippedPrescribedExercisesCount").value(1))
                        .andExpect(jsonPath("$.summary.extraExercisesCount").value(1))
                        .andExpect(jsonPath("$.summary.completedSetsCount").value(2))
                        .andExpect(jsonPath("$.summary.totalVolumeKg").value(1055.0))
                        .andExpect(jsonPath("$.exercises[0].origin").value("PRESCRIBED"))
                        .andExpect(jsonPath("$.exercises[0].exerciseId").value(SUPINO_ID.toString()))
                        .andExpect(
                                jsonPath("$.exercises[0].prescribed.prescribedExerciseId")
                                        .value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.exercises[0].prescribed.sets").value(4))
                        .andExpect(jsonPath("$.exercises[0].prescribed.reps").value("8-12"))
                        .andExpect(jsonPath("$.exercises[0].prescribed.loadKg").value(60.0))
                        .andExpect(jsonPath("$.exercises[0].prescribed.restSeconds").value(90))
                        .andExpect(jsonPath("$.exercises[0].performed.status").value("COMPLETED"))
                        .andExpect(jsonPath("$.exercises[0].performed.totalSets").value(2))
                        .andExpect(jsonPath("$.exercises[0].performed.completedSets").value(1))
                        .andExpect(jsonPath("$.exercises[0].performed.totalCompletedReps").value(10))
                        .andExpect(jsonPath("$.exercises[0].performed.maxCompletedLoadKg").value(65.5))
                        .andExpect(jsonPath("$.exercises[0].performed.totalVolumeKg").value(655.0))
                        .andExpect(jsonPath("$.exercises[0].prescribedSets").doesNotExist())
                        .andExpect(jsonPath("$.exercises[0].prescribedReps").doesNotExist())
                        .andExpect(jsonPath("$.exercises[0].status").doesNotExist())
                        .andExpect(jsonPath("$.exercises[1].origin").value("PRESCRIBED"))
                        .andExpect(jsonPath("$.exercises[1].performed.status").value("SKIPPED"))
                        .andExpect(jsonPath("$.exercises[2].origin").value("EXTRA"))
                        .andExpect(jsonPath("$.exercises[2].prescribed").value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.exercises[2].performed.status").value("COMPLETED"))
                        .andExpect(jsonPath("$.exercises[2].performed.totalVolumeKg").value(400.0))
                        .andReturn();
        org.assertj.core.api.Assertions.assertThat(
                        activeAfterDelete.getResponse().getContentAsString())
                .doesNotContain("academyId");

        // Após encerrar, GET /{sessionId} preserva exatamente a separação e o resumo
        mockMvc.perform(
                        patch("/api/v1/workout-sessions/{s}/complete", sessionId)
                                .header("Authorization", auth))
                .andExpect(status().isOk());
        mockMvc.perform(
                        get("/api/v1/workout-sessions/{s}", sessionId)
                                .header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.summary.prescribedExercisesCount").value(2))
                .andExpect(jsonPath("$.summary.completedPrescribedExercisesCount").value(1))
                .andExpect(jsonPath("$.summary.extraExercisesCount").value(1))
                .andExpect(jsonPath("$.summary.totalVolumeKg").value(1055.0))
                .andExpect(jsonPath("$.exercises[0].origin").value("PRESCRIBED"))
                .andExpect(
                        jsonPath("$.exercises[0].prescribed.prescribedExerciseId")
                                .value(Matchers.nullValue()));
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
