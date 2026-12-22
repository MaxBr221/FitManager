package com.fitmanager.workout;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitmanager.academy.Academy;
import com.fitmanager.academy.AcademyRepository;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.exercise.Exercise;
import com.fitmanager.exercise.ExerciseRepository;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserRepository;
import com.fitmanager.student.Student;
import com.fitmanager.student.StudentRepository;
import com.fitmanager.support.IntegrationTest;
import com.fitmanager.support.TestDatabaseCleaner;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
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
class StudentWorkoutPlanDaysIntegrationTest {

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
    void returnsOnlyOwnEffectivePlanDaysWithExactCountsAndNoContentOtherwise() throws Exception {
        Instant now = Instant.now(clock);
        LocalDate today = LocalDate.ofInstant(now, ZoneOffset.UTC);
        Academy academy = academyRepository.saveAndFlush(Academy.create("Academia Alpha"));
        String encoded = passwordEncoder.encode("Secret!123");

        User prof = userRepository.saveAndFlush(User.createActive("Prof", "prof@alp2.com", encoded, false));
        membershipRepository.saveAndFlush(UserAcademyMembership.grant(prof, academy, MembershipRole.PROFESSIONAL));

        User userA = userRepository.saveAndFlush(User.createActive("Ana", "ana@alp2.com", encoded, false));
        UserAcademyMembership memA =
                membershipRepository.saveAndFlush(UserAcademyMembership.grant(userA, academy, MembershipRole.STUDENT));
        Student studentA =
                studentRepository.saveAndFlush(
                        Student.register(academy.getId(), memA.getId(), userA.getId(), "Ana", "ana@alp2.com", null, now));

        User userB = userRepository.saveAndFlush(User.createActive("Beto", "beto@alp2.com", encoded, false));
        UserAcademyMembership memB =
                membershipRepository.saveAndFlush(UserAcademyMembership.grant(userB, academy, MembershipRole.STUDENT));
        Student studentB =
                studentRepository.saveAndFlush(
                        Student.register(academy.getId(), memB.getId(), userB.getId(), "Beto", "beto@alp2.com", null, now));

        List<Exercise> exercises = exerciseRepository.findAllGlobal();
        Exercise ex1 = exercises.get(0);
        Exercise ex2 = exercises.get(1);

        // Aluno A: ficha RELEASED vigente com divisões A (2 exercícios) e B (1 exercício)
        WorkoutPlan planA =
                WorkoutPlan.createDraft(
                        academy.getId(),
                        studentA.getId(),
                        prof.getId(),
                        null,
                        "Hipertrofia Ana",
                        "Ganho muscular",
                        null,
                        today.minusDays(1),
                        today.plusDays(30),
                        now);
        planA.release(now);
        workoutPlanRepository.saveAndFlush(planA);

        WorkoutDay dayA1 =
                workoutDayRepository.saveAndFlush(
                        WorkoutDay.create(academy.getId(), planA.getId(), "A", "Superiores", 1, "Foco peito", now));
        WorkoutDay dayA2 =
                workoutDayRepository.saveAndFlush(
                        WorkoutDay.create(academy.getId(), planA.getId(), "B", "Inferiores", 2, null, now));

        prescribedExerciseRepository.saveAndFlush(
                PrescribedExercise.create(academy.getId(), dayA1.getId(), ex1.getId(), 1, 4, "10", new java.math.BigDecimal("40.00"), 60, "Controlar descida", now));
        prescribedExerciseRepository.saveAndFlush(
                PrescribedExercise.create(academy.getId(), dayA1.getId(), ex2.getId(), 2, 3, "12", null, 45, null, now));
        prescribedExerciseRepository.saveAndFlush(
                PrescribedExercise.create(academy.getId(), dayA2.getId(), ex1.getId(), 1, 4, "8-10", null, 90, null, now));

        // Aluno B: ficha RELEASED vigente própria (prova isolamento real A × B)
        WorkoutPlan activePlanB =
                WorkoutPlan.createDraft(
                        academy.getId(),
                        studentB.getId(),
                        prof.getId(),
                        null,
                        "Ficha Ativa Beto",
                        null,
                        null,
                        today.minusDays(1),
                        today.plusDays(30),
                        now);
        activePlanB.release(now);
        workoutPlanRepository.saveAndFlush(activePlanB);
        WorkoutDay dayB =
                workoutDayRepository.saveAndFlush(
                        WorkoutDay.create(
                                academy.getId(), activePlanB.getId(), "Z", "Treino Beto", 1, null, now));

        // Aluno C: ficha expirada (RELEASED mas endsOn no passado) -> 204
        User userC = userRepository.saveAndFlush(User.createActive("Caio", "caio@alp2.com", encoded, false));
        UserAcademyMembership memC =
                membershipRepository.saveAndFlush(UserAcademyMembership.grant(userC, academy, MembershipRole.STUDENT));
        Student studentC =
                studentRepository.saveAndFlush(
                        Student.register(academy.getId(), memC.getId(), userC.getId(), "Caio", "caio@alp2.com", null, now));
        WorkoutPlan expiredPlanC =
                WorkoutPlan.createDraft(
                        academy.getId(),
                        studentC.getId(),
                        prof.getId(),
                        null,
                        "Ficha Expirada Caio",
                        null,
                        null,
                        today.minusDays(40),
                        today.minusDays(2),
                        now);
        expiredPlanC.release(now.minusSeconds(3600));
        workoutPlanRepository.saveAndFlush(expiredPlanC);
        WorkoutDay expiredDayC =
                workoutDayRepository.saveAndFlush(
                        WorkoutDay.create(academy.getId(), expiredPlanC.getId(), "X", "Não visível", 1, null, now));

        // Aluno D: apenas rascunho DRAFT -> 204
        User userD = userRepository.saveAndFlush(User.createActive("Dani", "dani@alp2.com", encoded, false));
        UserAcademyMembership memD =
                membershipRepository.saveAndFlush(UserAcademyMembership.grant(userD, academy, MembershipRole.STUDENT));
        Student studentD =
                studentRepository.saveAndFlush(
                        Student.register(academy.getId(), memD.getId(), userD.getId(), "Dani", "dani@alp2.com", null, now));
        WorkoutPlan draftPlanD =
                workoutPlanRepository.saveAndFlush(
                        WorkoutPlan.createDraft(
                                academy.getId(),
                                studentD.getId(),
                                prof.getId(),
                                null,
                                "Rascunho Dani",
                                null,
                                null,
                                today,
                                today.plusDays(30),
                                now));
        WorkoutDay draftDayD =
                workoutDayRepository.saveAndFlush(
                        WorkoutDay.create(academy.getId(), draftPlanD.getId(), "D", "Rascunho", 1, null, now));

        String tokenA = loginAndExtractToken("ana@alp2.com", "Secret!123");
        String tokenB = loginAndExtractToken("beto@alp2.com", "Secret!123");
        String tokenC = loginAndExtractToken("caio@alp2.com", "Secret!123");
        String tokenD = loginAndExtractToken("dani@alp2.com", "Secret!123");
        String tokenProf = loginAndExtractToken("prof@alp2.com", "Secret!123");

        // Mesmo enviando ?studentId=<B>, aluno A vê apenas suas próprias divisões
        mockMvc.perform(
                        get("/api/v1/students/me/workout-plan/days")
                                .param("studentId", studentB.getId().toString())
                                .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", Matchers.hasSize(2)))
                .andExpect(jsonPath("$[0].id").value(dayA1.getId().toString()))
                .andExpect(jsonPath("$[0].divisionCode").value("A"))
                .andExpect(jsonPath("$[0].title").value("Superiores"))
                .andExpect(jsonPath("$[0].notes").value("Foco peito"))
                .andExpect(jsonPath("$[0].exercisesCount").value(2))
                .andExpect(jsonPath("$[0].academyId").doesNotExist())
                .andExpect(jsonPath("$[1].id").value(dayA2.getId().toString()))
                .andExpect(jsonPath("$[1].divisionCode").value("B"))
                .andExpect(jsonPath("$[1].exercisesCount").value(1));

        // Aluno B vê apenas sua própria divisão Z (com 0 exercícios)
        mockMvc.perform(get("/api/v1/students/me/workout-plan/days").header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", Matchers.hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(dayB.getId().toString()))
                .andExpect(jsonPath("$[0].divisionCode").value("Z"))
                .andExpect(jsonPath("$[0].exercisesCount").value(0));

        // Ficha expirada e ficha DRAFT retornam 204
        mockMvc.perform(get("/api/v1/students/me/workout-plan/days").header("Authorization", "Bearer " + tokenC))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/students/me/workout-plan/days").header("Authorization", "Bearer " + tokenD))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/students/me/workout-plan/days").header("Authorization", "Bearer " + tokenProf))
                .andExpect(status().isForbidden());

        // ALP-03: aluno A consulta exercícios ordenados da própria divisão A1
        mockMvc.perform(
                        get("/api/v1/students/me/workout-plan/days/{dayId}/exercises", dayA1.getId())
                                .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", Matchers.hasSize(2)))
                .andExpect(jsonPath("$[0].position").value(1))
                .andExpect(jsonPath("$[0].exercise.name").value(ex1.getName()))
                .andExpect(jsonPath("$[0].sets").value(4))
                .andExpect(jsonPath("$[0].reps").value("10"))
                .andExpect(jsonPath("$[0].suggestedLoadKg").value(40.00))
                .andExpect(jsonPath("$[0].restSeconds").value(60))
                .andExpect(jsonPath("$[0].notes").value("Controlar descida"))
                .andExpect(jsonPath("$[0].academyId").doesNotExist())
                .andExpect(jsonPath("$[1].position").value(2))
                .andExpect(jsonPath("$[1].exercise.name").value(ex2.getName()))
                .andExpect(jsonPath("$[1].restSeconds").value(45));

        // Isolamento: aluno A recebe 404 para divisão de B, expirada C e rascunho D; prof recebe 403
        mockMvc.perform(
                        get("/api/v1/students/me/workout-plan/days/{dayId}/exercises", dayB.getId())
                                .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        get("/api/v1/students/me/workout-plan/days/{dayId}/exercises", expiredDayC.getId())
                                .header("Authorization", "Bearer " + tokenC))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        get("/api/v1/students/me/workout-plan/days/{dayId}/exercises", draftDayD.getId())
                                .header("Authorization", "Bearer " + tokenD))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        get("/api/v1/students/me/workout-plan/days/{dayId}/exercises", dayA1.getId())
                                .header("Authorization", "Bearer " + tokenProf))
                .andExpect(status().isForbidden());
    }

    private String loginAndExtractToken(String email, String password) throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"email\":\""
                                                        + email
                                                        + "\",\"password\":\""
                                                        + password
                                                        + "\"}"))
                        .andExpect(status().isOk())
                        .andReturn();
        return objectMapper
                .readTree(result.getResponse().getContentAsString())
                .get("accessToken")
                .asText();
    }
}
