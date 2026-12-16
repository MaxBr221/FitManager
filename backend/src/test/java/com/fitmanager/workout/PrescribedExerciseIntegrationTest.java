package com.fitmanager.workout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitmanager.academy.Academy;
import com.fitmanager.academy.AcademyRepository;
import com.fitmanager.common.tenancy.AcademyScope;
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
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.flywaydb.core.Flyway;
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
class PrescribedExerciseIntegrationTest {

    private static final UUID SEEDED_SUPINO_RETO_ID =
            UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final Instant FIXED_NOW = Instant.parse("2026-12-14T11:35:00Z");

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired private Flyway flyway;
    @Autowired private MockMvc mockMvc;
    @Autowired private AcademyRepository academyRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserAcademyMembershipRepository membershipRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private WorkoutPlanRepository workoutPlanRepository;
    @Autowired private PrescribedExerciseService prescribedExerciseService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbcTemplate;

    @BeforeEach
    @AfterEach
    void cleanDatabasePreservingSeededStandardLibrary() {
        TestDatabaseCleaner.cleanPreservingSeededStandardLibrary(jdbcTemplate);
    }

    @Test
    void addsListsRepeatedCustomAndGlobalExercisesPreservingInactiveHistoryAndConcurrency()
            throws Exception {
        assertThat(flyway.info().applied())
                .extracting(m -> m.getVersion().getVersion())
                .contains("12");

        String password = "Prescribed!2026";
        Academy academyAlpha = academyRepository.saveAndFlush(Academy.create("Academia Alpha"));
        Academy academyBeta = academyRepository.saveAndFlush(Academy.create("Academia Beta"));

        User platformAdmin =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Admin Global",
                                "admin.pe.it@fitmanager.com",
                                passwordEncoder.encode(password),
                                true));
        String adminToken = loginAndExtractToken(platformAdmin.getEmail(), password);

        String profAlphaToken =
                createProfessionalAndLogin(academyAlpha, "prof.pe.alpha@fitmanager.com", password);

        User multiUser =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Multi PE",
                                "multi.pe@fitmanager.com",
                                passwordEncoder.encode(password),
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(multiUser, academyAlpha, MembershipRole.PROFESSIONAL));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(multiUser, academyBeta, MembershipRole.STUDENT));
        String multiToken = loginAndExtractToken(multiUser.getEmail(), password);

        StudentFixture activeStudent =
                createActiveStudent(
                        academyAlpha, "Aluno Ativo PE", "ativo.pe.it@fitmanager.com", password);
        StudentFixture pendingStudent =
                createPendingStudent(
                        academyAlpha, "Aluno Pendente PE", "pendente.pe.it@fitmanager.com");

        UUID planId = createPlan(profAlphaToken, activeStudent.student().getId(), "Hipertrofia AB");
        UUID dayAId = createDay(profAlphaToken, planId, "A", "Peito e Tríceps");

        // Listagem inicial vazia -> 200 []
        mockMvc.perform(
                        get(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                        planId,
                                        dayAId)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", Matchers.hasSize(0)));

        // Criar exercício personalizado na Alpha e global desativado via admin
        UUID customAlphaExerciseId =
                readId(
                        mockMvc.perform(
                                        post("/api/v1/exercises")
                                                .header(
                                                        "Authorization",
                                                        "Bearer " + profAlphaToken)
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content(
                                                        "{\"name\":\"Crucifixo Articulado"
                                                                + " Alpha\",\"muscleGroup\":\"CHEST\",\"equipment\":\"MACHINE\"}"))
                                .andExpect(status().isCreated())
                                .andReturn());

        UUID inactiveGlobalExerciseId =
                readId(
                        mockMvc.perform(
                                        post("/api/v1/admin/exercises")
                                                .header("Authorization", "Bearer " + adminToken)
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content(
                                                        "{\"name\":\"Supino Global Arquivado\",\"muscleGroup\":\"CHEST\"}"))
                                .andExpect(status().isCreated())
                                .andReturn());
        mockMvc.perform(
                        patch(
                                        "/api/v1/admin/exercises/{exerciseId}/deactivate",
                                        inactiveGlobalExerciseId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        // 1) Adicionar Exercício Padrão global em ficha DRAFT (position = 1)
        MvcResult firstResult =
                mockMvc.perform(
                                post(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                                planId,
                                                dayAId)
                                        .header("Authorization", "Bearer " + profAlphaToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {
                                                  "exerciseId": "10000000-0000-4000-8000-000000000001",
                                                  "sets": 4,
                                                  "reps": "  8-12  ",
                                                  "suggestedLoadKg": 60.5,
                                                  "restSeconds": 90,
                                                  "notes": "  Aquecer 2 séries\\nCadência 3-1-1  "
                                                }
                                                """))
                        .andExpect(status().isCreated())
                        .andExpect(
                                header().string(
                                                "Location",
                                                Matchers.containsString(
                                                        "/api/v1/workout-plans/"
                                                                + planId
                                                                + "/days/"
                                                                + dayAId
                                                                + "/exercises/")))
                        .andExpect(jsonPath("$.position").value(1))
                        .andExpect(jsonPath("$.sets").value(4))
                        .andExpect(jsonPath("$.reps").value("8-12"))
                        .andExpect(jsonPath("$.suggestedLoadKg").value(60.5))
                        .andExpect(jsonPath("$.restSeconds").value(90))
                        .andExpect(jsonPath("$.notes").value("Aquecer 2 séries\nCadência 3-1-1"))
                        .andExpect(jsonPath("$.exercise.id").value(SEEDED_SUPINO_RETO_ID.toString()))
                        .andExpect(jsonPath("$.exercise.origin").value("GLOBAL"))
                        .andExpect(jsonPath("$.exercise.active").value(true))
                        .andReturn();
        assertThat(firstResult.getResponse().getContentAsString()).doesNotContain("academyId");

        // 2) Repetir mesmo exerciseId via multiToken + X-Academy-Id (position = 2)
        mockMvc.perform(
                        post(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                        planId,
                                        dayAId)
                                .header("Authorization", "Bearer " + multiToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyAlpha.getId().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"exerciseId\":\""
                                                + SEEDED_SUPINO_RETO_ID
                                                + "\",\"sets\":2,\"reps\":\"15-20\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.position").value(2))
                .andExpect(jsonPath("$.exerciseId").value(SEEDED_SUPINO_RETO_ID.toString()))
                .andExpect(jsonPath("$.suggestedLoadKg").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.restSeconds").value(Matchers.nullValue()));

        // 3) Adicionar exercício personalizado (position = 3)
        mockMvc.perform(
                        post(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                        planId,
                                        dayAId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"exerciseId\":\""
                                                + customAlphaExerciseId
                                                + "\",\"sets\":3,\"reps\":\"10-12\",\"suggestedLoadKg\":25}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.position").value(3))
                .andExpect(jsonPath("$.exercise.origin").value("CUSTOM"))
                .andExpect(jsonPath("$.exercise.name").value("Crucifixo Articulado Alpha"));

        // 4) Desativar customAlphaExerciseId: bloqueia novo POST (422), mas preserva GET histórico (active = false)
        mockMvc.perform(
                        patch("/api/v1/exercises/{exerciseId}/deactivate", customAlphaExerciseId)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isOk());

        for (UUID inactiveExId : List.of(customAlphaExerciseId, inactiveGlobalExerciseId)) {
            mockMvc.perform(
                            post(
                                            "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                            planId,
                                            dayAId)
                                    .header("Authorization", "Bearer " + profAlphaToken)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(
                                            "{\"exerciseId\":\""
                                                    + inactiveExId
                                                    + "\",\"sets\":3,\"reps\":\"10\"}"))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(
                            content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(
                            jsonPath("$.detail")
                                    .value(
                                            "Exercício desativado não pode ser adicionado à divisão"
                                                    + " de treino."));
        }

        MvcResult listResult =
                mockMvc.perform(
                                get(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                                planId,
                                                dayAId)
                                        .header("Authorization", "Bearer " + multiToken)
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                academyAlpha.getId().toString()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$", Matchers.hasSize(3)))
                        .andExpect(jsonPath("$[0].position").value(1))
                        .andExpect(jsonPath("$[1].position").value(2))
                        .andExpect(jsonPath("$[2].position").value(3))
                        .andExpect(jsonPath("$[2].exercise.active").value(false))
                        .andExpect(jsonPath("$[2].exercise.origin").value("CUSTOM"))
                        .andReturn();
        assertThat(listResult.getResponse().getContentAsString()).doesNotContain("academyId");

        // 5) Liberar ficha (RELEASED) mantém adição permitida (position = 4) e concorrência (5 e 6)
        WorkoutPlan releasedPlan = workoutPlanRepository.findById(planId).orElseThrow();
        releasedPlan.release(FIXED_NOW.plusSeconds(30));
        workoutPlanRepository.saveAndFlush(releasedPlan);

        mockMvc.perform(
                        post(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                        planId,
                                        dayAId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"exerciseId\":\""
                                                + SEEDED_SUPINO_RETO_ID
                                                + "\",\"sets\":5,\"reps\":\"5\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.position").value(4));

        AcademyScope alphaScope =
                new AcademyScope(academyAlpha.getId(), Set.of(MembershipRole.PROFESSIONAL));
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CyclicBarrier barrier = new CyclicBarrier(2);
        try {
            Callable<PrescribedExerciseResponse> task1 =
                    () -> {
                        barrier.await(5, TimeUnit.SECONDS);
                        return prescribedExerciseService.add(
                                alphaScope,
                                planId,
                                dayAId,
                                new SavePrescribedExerciseCommand(
                                        SEEDED_SUPINO_RETO_ID, 3, "10", null, null, null));
                    };
            Callable<PrescribedExerciseResponse> task2 =
                    () -> {
                        barrier.await(5, TimeUnit.SECONDS);
                        return prescribedExerciseService.add(
                                alphaScope,
                                planId,
                                dayAId,
                                new SavePrescribedExerciseCommand(
                                        SEEDED_SUPINO_RETO_ID, 3, "12", null, null, null));
                    };
            Future<PrescribedExerciseResponse> f1 = executor.submit(task1);
            Future<PrescribedExerciseResponse> f2 = executor.submit(task2);
            PrescribedExerciseResponse r1 = f1.get(15, TimeUnit.SECONDS);
            PrescribedExerciseResponse r2 = f2.get(15, TimeUnit.SECONDS);
            assertThat(List.of(r1.position(), r2.position())).containsExactlyInAnyOrder(5, 6);
        } finally {
            executor.shutdownNow();
        }

        // 6) Arquivar ficha bloqueia POST (422) preservando GET 200
        WorkoutPlan archivedPlan = workoutPlanRepository.findById(planId).orElseThrow();
        archivedPlan.archive(FIXED_NOW.plusSeconds(50));
        workoutPlanRepository.saveAndFlush(archivedPlan);

        mockMvc.perform(
                        post(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                        planId,
                                        dayAId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"exerciseId\":\""
                                                + SEEDED_SUPINO_RETO_ID
                                                + "\",\"sets\":3,\"reps\":\"10\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(
                        jsonPath("$.detail")
                                .value("Ficha de treino arquivada não pode ser alterada."));

        mockMvc.perform(
                        get(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                        planId,
                                        dayAId)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", Matchers.hasSize(6)));

        // 7) Aluno PENDING_ACTIVATION permite adicionar; após desativar vínculo ou usuário -> 422 preservando GET
        UUID pendingPlanId =
                createPlan(profAlphaToken, pendingStudent.student().getId(), "Ficha Pendente");
        UUID pendingDayId = createDay(profAlphaToken, pendingPlanId, "A", "Adaptação");

        mockMvc.perform(
                        post(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                        pendingPlanId,
                                        pendingDayId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"exerciseId\":\""
                                                + SEEDED_SUPINO_RETO_ID
                                                + "\",\"sets\":3,\"reps\":\"12\"}"))
                .andExpect(status().isCreated());

        UserAcademyMembership pendingMembership = pendingStudent.membership();
        pendingMembership.deactivate(FIXED_NOW.plusSeconds(60));
        membershipRepository.saveAndFlush(pendingMembership);

        mockMvc.perform(
                        post(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                        pendingPlanId,
                                        pendingDayId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"exerciseId\":\""
                                                + SEEDED_SUPINO_RETO_ID
                                                + "\",\"sets\":3,\"reps\":\"12\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(
                        jsonPath("$.detail")
                                .value("Vínculo de aluno inativo não permite alterar ficha de treino."));

        pendingMembership.reactivate(FIXED_NOW.plusSeconds(70));
        membershipRepository.saveAndFlush(pendingMembership);
        User pendingUser = pendingStudent.user();
        pendingUser.deactivate();
        userRepository.saveAndFlush(pendingUser);

        mockMvc.perform(
                        post(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                        pendingPlanId,
                                        pendingDayId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"exerciseId\":\""
                                                + SEEDED_SUPINO_RETO_ID
                                                + "\",\"sets\":3,\"reps\":\"12\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(
                        jsonPath("$.detail")
                                .value(
                                        "Conta de usuário desativada não permite alterar ficha de"
                                                + " treino."));

        mockMvc.perform(
                        get(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                        pendingPlanId,
                                        pendingDayId)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", Matchers.hasSize(1)));
    }

    @Test
    void enforcesSecurityAntiEnumerationValidationAndDeactivatedAcademy() throws Exception {
        String password = "SecurityPE!2026";
        Academy academyAlpha = academyRepository.saveAndFlush(Academy.create("Academia Alpha"));
        Academy academyBeta = academyRepository.saveAndFlush(Academy.create("Academia Beta"));
        Academy academyGamma = academyRepository.saveAndFlush(Academy.create("Academia Gamma"));

        User platformAdmin =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Admin SaaS",
                                "admin.pe.sec@fitmanager.com",
                                passwordEncoder.encode(password),
                                true));
        String platformAdminToken = loginAndExtractToken(platformAdmin.getEmail(), password);

        User noMembershipUser =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Sem Vinculo",
                                "semvinculo.pe.sec@fitmanager.com",
                                passwordEncoder.encode(password),
                                false));
        String noMembershipToken = loginAndExtractToken(noMembershipUser.getEmail(), password);

        String profAlphaToken =
                createProfessionalAndLogin(academyAlpha, "prof.pe.sec.alpha@fitmanager.com", password);
        String profBetaToken =
                createProfessionalAndLogin(academyBeta, "prof.pe.sec.beta@fitmanager.com", password);
        String profGammaToken =
                createProfessionalAndLogin(academyGamma, "prof.pe.sec.gamma@fitmanager.com", password);

        User multiUser =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Multi Sec",
                                "multi.pe.sec@fitmanager.com",
                                passwordEncoder.encode(password),
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(multiUser, academyAlpha, MembershipRole.PROFESSIONAL));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(multiUser, academyBeta, MembershipRole.STUDENT));
        String multiToken = loginAndExtractToken(multiUser.getEmail(), password);

        StudentFixture studentAlpha =
                createActiveStudent(
                        academyAlpha, "Aluno Alpha", "aluno.pe.sec.alpha@fitmanager.com", password);
        String studentAlphaToken = loginAndExtractToken(studentAlpha.user().getEmail(), password);
        StudentFixture studentBeta =
                createActiveStudent(
                        academyBeta, "Aluno Beta", "aluno.pe.sec.beta@fitmanager.com", password);
        StudentFixture studentGamma =
                createActiveStudent(
                        academyGamma, "Aluno Gamma", "aluno.pe.sec.gamma@fitmanager.com", password);

        UUID alphaPlanId = createPlan(profAlphaToken, studentAlpha.student().getId(), "Ficha Alpha");
        UUID alphaOtherPlanId =
                createPlan(profAlphaToken, studentAlpha.student().getId(), "Ficha Alpha 2");
        UUID betaPlanId = createPlan(profBetaToken, studentBeta.student().getId(), "Ficha Beta");
        UUID gammaPlanId = createPlan(profGammaToken, studentGamma.student().getId(), "Ficha Gamma");

        UUID alphaDayId = createDay(profAlphaToken, alphaPlanId, "A", "Peito");
        UUID alphaOtherDayId = createDay(profAlphaToken, alphaOtherPlanId, "A", "Costas");
        UUID betaDayId = createDay(profBetaToken, betaPlanId, "A", "Beta Day");
        UUID gammaDayId = createDay(profGammaToken, gammaPlanId, "A", "Gamma Day");

        UUID betaCustomExerciseId =
                readId(
                        mockMvc.perform(
                                        post("/api/v1/exercises")
                                                .header("Authorization", "Bearer " + profBetaToken)
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content("{\"name\":\"Personalizado Beta PE\"}"))
                                .andExpect(status().isCreated())
                                .andReturn());

        String validBody =
                "{\"exerciseId\":\""
                        + SEEDED_SUPINO_RETO_ID
                        + "\",\"sets\":3,\"reps\":\"10\"}";

        // 401 sem token
        mockMvc.perform(
                        get(
                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                alphaPlanId,
                                alphaDayId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        post(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                        alphaPlanId,
                                        alphaDayId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validBody))
                .andExpect(status().isUnauthorized());

        // 403 STUDENT, PLATFORM_ADMIN e sem vínculo
        for (String forbiddenToken :
                List.of(studentAlphaToken, platformAdminToken, noMembershipToken)) {
            mockMvc.perform(
                            get(
                                            "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                            alphaPlanId,
                                            alphaDayId)
                                    .header("Authorization", "Bearer " + forbiddenToken))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            post(
                                            "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                            alphaPlanId,
                                            alphaDayId)
                                    .header("Authorization", "Bearer " + forbiddenToken)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(validBody))
                    .andExpect(status().isForbidden());
        }

        // 422 multi sem header e 403 header onde só é STUDENT / estrangeiro
        mockMvc.perform(
                        get(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                        alphaPlanId,
                                        alphaDayId)
                                .header("Authorization", "Bearer " + multiToken))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        post(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                        betaPlanId,
                                        betaDayId)
                                .header("Authorization", "Bearer " + multiToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validBody))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        post(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                        betaPlanId,
                                        betaDayId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validBody))
                .andExpect(status().isForbidden());

        // Anti-enumeração 404 uniforme: ficha estrangeira, divisão estrangeira/outra ficha e exercício estrangeiro
        UUID randomId = UUID.randomUUID();
        MvcResult crossPlanGet =
                mockMvc.perform(
                                get(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                                betaPlanId,
                                                betaDayId)
                                        .header("Authorization", "Bearer " + profAlphaToken))
                        .andExpect(status().isNotFound())
                        .andReturn();
        MvcResult missingPlanGet =
                mockMvc.perform(
                                get(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                                randomId,
                                                betaDayId)
                                        .header("Authorization", "Bearer " + profAlphaToken))
                        .andExpect(status().isNotFound())
                        .andReturn();
        assertThat(readDetail(crossPlanGet)).isEqualTo(readDetail(missingPlanGet));

        MvcResult crossDayPost =
                mockMvc.perform(
                                post(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                                alphaPlanId,
                                                betaDayId)
                                        .header("Authorization", "Bearer " + profAlphaToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(validBody))
                        .andExpect(status().isNotFound())
                        .andReturn();
        MvcResult otherPlanDayPost =
                mockMvc.perform(
                                post(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                                alphaPlanId,
                                                alphaOtherDayId)
                                        .header("Authorization", "Bearer " + profAlphaToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(validBody))
                        .andExpect(status().isNotFound())
                        .andReturn();
        MvcResult missingDayPost =
                mockMvc.perform(
                                post(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                                alphaPlanId,
                                                randomId)
                                        .header("Authorization", "Bearer " + profAlphaToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(validBody))
                        .andExpect(status().isNotFound())
                        .andReturn();
        assertThat(readDetail(crossDayPost))
                .isEqualTo(readDetail(otherPlanDayPost))
                .isEqualTo(readDetail(missingDayPost));

        MvcResult crossExercisePost =
                mockMvc.perform(
                                post(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                                alphaPlanId,
                                                alphaDayId)
                                        .header("Authorization", "Bearer " + profAlphaToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"exerciseId\":\""
                                                        + betaCustomExerciseId
                                                        + "\",\"sets\":3,\"reps\":\"10\"}"))
                        .andExpect(status().isNotFound())
                        .andReturn();
        MvcResult missingExercisePost =
                mockMvc.perform(
                                post(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                                alphaPlanId,
                                                alphaDayId)
                                        .header("Authorization", "Bearer " + profAlphaToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"exerciseId\":\""
                                                        + randomId
                                                        + "\",\"sets\":3,\"reps\":\"10\"}"))
                        .andExpect(status().isNotFound())
                        .andReturn();
        assertThat(readDetail(crossExercisePost)).isEqualTo(readDetail(missingExercisePost));

        // Validações 400 (sem rejectedValue) e regras de domínio 422
        String tooLongNotes = "n".repeat(PrescribedExercise.MAX_NOTES_LENGTH + 1);
        MvcResult beanValidationResult =
                mockMvc.perform(
                                post(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                                alphaPlanId,
                                                alphaDayId)
                                        .header("Authorization", "Bearer " + profAlphaToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"exerciseId\":\""
                                                        + SEEDED_SUPINO_RETO_ID
                                                        + "\",\"sets\":0,\"reps\":\"   \",\"suggestedLoadKg\":10000.00,\"restSeconds\":601,\"notes\":\""
                                                        + tooLongNotes
                                                        + "\"}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(
                                content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                        .andReturn();
        assertThat(beanValidationResult.getResponse().getContentAsString())
                .doesNotContain("rejectedValue")
                .doesNotContain(tooLongNotes);

        mockMvc.perform(
                        post(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                        alphaPlanId,
                                        alphaDayId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"exerciseId\":\""
                                                + SEEDED_SUPINO_RETO_ID
                                                + "\",\"sets\":3,\"reps\":\"10\\n12\"}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        post(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                        alphaPlanId,
                                        alphaDayId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"exerciseId\":\""
                                                + SEEDED_SUPINO_RETO_ID
                                                + "\",\"sets\":3,\"reps\":\"10\",\"notes\":\"Obs\\u0000\"}"))
                .andExpect(status().isUnprocessableEntity());

        // Academia desativada após login -> 403 em GET e POST
        academyGamma.deactivate(FIXED_NOW.plusSeconds(120));
        academyRepository.saveAndFlush(academyGamma);

        mockMvc.perform(
                        get(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                        gammaPlanId,
                                        gammaDayId)
                                .header("Authorization", "Bearer " + profGammaToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        post(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                        gammaPlanId,
                                        gammaDayId)
                                .header("Authorization", "Bearer " + profGammaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validBody))
                .andExpect(status().isForbidden());
    }

    @Test
    void definesPositionParametersUpdatesPreservesSameInactiveExerciseAndEnforcesIsolationInPostgres()
            throws Exception {
        String password = "Prescribed!2026";
        Academy academyAlpha = academyRepository.saveAndFlush(Academy.create("Academia Alpha T6"));
        Academy academyBeta = academyRepository.saveAndFlush(Academy.create("Academia Beta T6"));

        User platformAdmin =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Admin Global T6",
                                "admin.t6.it@fitmanager.com",
                                passwordEncoder.encode(password),
                                true));
        String adminToken = loginAndExtractToken(platformAdmin.getEmail(), password);

        String profAlphaToken =
                createProfessionalAndLogin(academyAlpha, "prof.t6.alpha@fitmanager.com", password);
        String profBetaToken =
                createProfessionalAndLogin(academyBeta, "prof.t6.beta@fitmanager.com", password);

        User multiUser =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Multi T6",
                                "multi.t6@fitmanager.com",
                                passwordEncoder.encode(password),
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(multiUser, academyAlpha, MembershipRole.PROFESSIONAL));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(multiUser, academyBeta, MembershipRole.STUDENT));
        String multiToken = loginAndExtractToken(multiUser.getEmail(), password);

        StudentFixture activeStudent =
                createActiveStudent(
                        academyAlpha, "Aluno T6", "aluno.t6.alpha@fitmanager.com", password);
        String studentAlphaToken =
                loginAndExtractToken(activeStudent.user().getEmail(), password);
        StudentFixture secondAlphaStudent =
                createActiveStudent(
                        academyAlpha, "Aluno 2 T6", "aluno2.t6.alpha@fitmanager.com", password);
        StudentFixture betaStudent =
                createActiveStudent(
                        academyBeta, "Aluno Beta T6", "aluno.t6.beta@fitmanager.com", password);

        UUID alphaPlanId =
                createPlan(profAlphaToken, activeStudent.student().getId(), "Ficha T6 Alpha");
        UUID alphaDayAId = createDay(profAlphaToken, alphaPlanId, "A", "Peito e Ombros");
        UUID alphaDayBId = createDay(profAlphaToken, alphaPlanId, "B", "Costas");

        UUID alphaSecondPlanId =
                createPlan(
                        profAlphaToken, secondAlphaStudent.student().getId(), "Ficha 2 T6 Alpha");
        UUID alphaSecondDayId = createDay(profAlphaToken, alphaSecondPlanId, "A", "Full Body");

        UUID betaPlanId = createPlan(profBetaToken, betaStudent.student().getId(), "Ficha T6 Beta");
        UUID betaDayId = createDay(profBetaToken, betaPlanId, "A", "Sessão Beta");

        UUID customAlphaExerciseId =
                readId(
                        mockMvc.perform(
                                        post("/api/v1/exercises")
                                                .header(
                                                        "Authorization",
                                                        "Bearer " + profAlphaToken)
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content(
                                                        "{\"name\":\"Supino Inclinado Alpha"
                                                                + " T6\",\"muscleGroup\":\"CHEST\",\"equipment\":\"MACHINE\"}"))
                                .andExpect(status().isCreated())
                                .andReturn());
        UUID customBetaExerciseId =
                readId(
                        mockMvc.perform(
                                        post("/api/v1/exercises")
                                                .header(
                                                        "Authorization",
                                                        "Bearer " + profBetaToken)
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content(
                                                        "{\"name\":\"Crucifixo Beta"
                                                                + " T6\",\"muscleGroup\":\"CHEST\"}"))
                                .andExpect(status().isCreated())
                                .andReturn());
        UUID inactiveOtherGlobalId =
                readId(
                        mockMvc.perform(
                                        post("/api/v1/admin/exercises")
                                                .header("Authorization", "Bearer " + adminToken)
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content(
                                                        "{\"name\":\"Global Inativo"
                                                                + " T6\",\"muscleGroup\":\"CHEST\"}"))
                                .andExpect(status().isCreated())
                                .andReturn());
        mockMvc.perform(
                        patch(
                                        "/api/v1/admin/exercises/{exerciseId}/deactivate",
                                        inactiveOtherGlobalId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        // Adiciona 2 exercícios no final e depois insere o 3º na position = 1 via POST
        UUID pe1Id =
                readId(
                        mockMvc.perform(
                                        post(
                                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                                        alphaPlanId,
                                                        alphaDayAId)
                                                .header(
                                                        "Authorization",
                                                        "Bearer " + profAlphaToken)
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content(
                                                        "{\"exerciseId\":\""
                                                                + SEEDED_SUPINO_RETO_ID
                                                                + "\",\"sets\":4,\"reps\":\"8-10\",\"suggestedLoadKg\":60.00,\"restSeconds\":90,\"notes\":\"Controle"
                                                                + " excêntrico\"}"))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.position").value(1))
                                .andReturn());
        UUID pe2Id =
                readId(
                        mockMvc.perform(
                                        post(
                                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                                        alphaPlanId,
                                                        alphaDayAId)
                                                .header(
                                                        "Authorization",
                                                        "Bearer " + profAlphaToken)
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content(
                                                        "{\"exerciseId\":\""
                                                                + SEEDED_SUPINO_RETO_ID
                                                                + "\",\"sets\":3,\"reps\":\"12\",\"suggestedLoadKg\":40.00,\"restSeconds\":60}"))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.position").value(2))
                                .andReturn());
        UUID pe3Id =
                readId(
                        mockMvc.perform(
                                        post(
                                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                                        alphaPlanId,
                                                        alphaDayAId)
                                                .header(
                                                        "Authorization",
                                                        "Bearer " + profAlphaToken)
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content(
                                                        "{\"exerciseId\":\""
                                                                + SEEDED_SUPINO_RETO_ID
                                                                + "\",\"position\":1,\"sets\":2,\"reps\":\"15\",\"restSeconds\":45,\"notes\":\"Aquecimento\"}"))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.position").value(1))
                                .andReturn());

        // Confirma ordem [pe3(1), pe1(2), pe2(3)] e GET unitário sem academyId
        mockMvc.perform(
                        get(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                        alphaPlanId,
                                        alphaDayAId)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(pe3Id.toString()))
                .andExpect(jsonPath("$[0].position").value(1))
                .andExpect(jsonPath("$[1].id").value(pe1Id.toString()))
                .andExpect(jsonPath("$[1].position").value(2))
                .andExpect(jsonPath("$[2].id").value(pe2Id.toString()))
                .andExpect(jsonPath("$[2].position").value(3));

        MvcResult getSingleRes =
                mockMvc.perform(
                                get(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}",
                                                alphaPlanId,
                                                alphaDayAId,
                                                pe3Id)
                                        .header("Authorization", "Bearer " + multiToken)
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                academyAlpha.getId().toString()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.id").value(pe3Id.toString()))
                        .andExpect(jsonPath("$.position").value(1))
                        .andExpect(jsonPath("$.notes").value("Aquecimento"))
                        .andReturn();
        assertThat(getSingleRes.getResponse().getContentAsString()).doesNotContain("academyId");

        // Move pe2 de 3 -> 1 trocando exercício para customAlpha e atualizando todos os parâmetros
        MvcResult moveUpRes =
                mockMvc.perform(
                                put(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}",
                                                alphaPlanId,
                                                alphaDayAId,
                                                pe2Id)
                                        .header("Authorization", "Bearer " + multiToken)
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                academyAlpha.getId().toString())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"exerciseId\":\""
                                                        + customAlphaExerciseId
                                                        + "\",\"position\":1,\"sets\":5,\"reps\":\"6-8\",\"suggestedLoadKg\":82.5,\"restSeconds\":120,\"notes\":\"  Carga"
                                                        + " principal  \"}"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.position").value(1))
                        .andExpect(jsonPath("$.exerciseId").value(customAlphaExerciseId.toString()))
                        .andExpect(jsonPath("$.exercise.origin").value("CUSTOM"))
                        .andExpect(jsonPath("$.sets").value(5))
                        .andExpect(jsonPath("$.reps").value("6-8"))
                        .andExpect(jsonPath("$.suggestedLoadKg").value(82.5))
                        .andExpect(jsonPath("$.restSeconds").value(120))
                        .andExpect(jsonPath("$.notes").value("Carga principal"))
                        .andReturn();
        assertThat(moveUpRes.getResponse().getContentAsString()).doesNotContain("academyId");

        // Ordem atual no banco: [pe2(1), pe3(2), pe1(3)]; agora move pe2 de 1 -> 3 limpando opcionais
        mockMvc.perform(
                        put(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}",
                                        alphaPlanId,
                                        alphaDayAId,
                                        pe2Id)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"exerciseId\":\""
                                                + customAlphaExerciseId
                                                + "\",\"position\":3,\"sets\":4,\"reps\":\"10-12\",\"suggestedLoadKg\":null,\"restSeconds\":null,\"notes\":\"   \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.position").value(3))
                .andExpect(jsonPath("$.suggestedLoadKg").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.restSeconds").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.notes").value(Matchers.nullValue()));

        // Atualiza pe3 omitindo position (preserva position = 1)
        mockMvc.perform(
                        put(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}",
                                        alphaPlanId,
                                        alphaDayAId,
                                        pe3Id)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"exerciseId\":\""
                                                + SEEDED_SUPINO_RETO_ID
                                                + "\",\"sets\":3,\"reps\":\"12-15\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.position").value(1))
                .andExpect(jsonPath("$.sets").value(3))
                .andExpect(jsonPath("$.reps").value("12-15"));

        // Ordem consolidada: [pe3(1), pe1(2), pe2(3)]
        mockMvc.perform(
                        get(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                        alphaPlanId,
                                        alphaDayAId)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(pe3Id.toString()))
                .andExpect(jsonPath("$[0].position").value(1))
                .andExpect(jsonPath("$[1].id").value(pe1Id.toString()))
                .andExpect(jsonPath("$[1].position").value(2))
                .andExpect(jsonPath("$[2].id").value(pe2Id.toString()))
                .andExpect(jsonPath("$[2].position").value(3));

        // Desativa customAlphaExerciseId: editar pe2 mantendo mesmo ID funciona; trocar pe3 para outro inativo falha (422)
        mockMvc.perform(
                        patch(
                                        "/api/v1/exercises/{exerciseId}/deactivate",
                                        customAlphaExerciseId)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isOk());

        mockMvc.perform(
                        put(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}",
                                        alphaPlanId,
                                        alphaDayAId,
                                        pe2Id)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"exerciseId\":\""
                                                + customAlphaExerciseId
                                                + "\",\"position\":1,\"sets\":6,\"reps\":\"8\",\"suggestedLoadKg\":55.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.position").value(1))
                .andExpect(jsonPath("$.sets").value(6))
                .andExpect(jsonPath("$.exercise.active").value(false));

        mockMvc.perform(
                        put(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}",
                                        alphaPlanId,
                                        alphaDayAId,
                                        pe3Id)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"exerciseId\":\""
                                                + inactiveOtherGlobalId
                                                + "\",\"sets\":3,\"reps\":\"10\"}"))
                .andExpect(status().isUnprocessableEntity());

        // Posição inválida (400 < 1 e 422 > faixa)
        MvcResult badPosValidation =
                mockMvc.perform(
                                put(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}",
                                                alphaPlanId,
                                                alphaDayAId,
                                                pe2Id)
                                        .header("Authorization", "Bearer " + profAlphaToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"exerciseId\":\""
                                                        + SEEDED_SUPINO_RETO_ID
                                                        + "\",\"position\":0,\"sets\":3,\"reps\":\"10\"}"))
                        .andExpect(status().isBadRequest())
                        .andReturn();
        assertThat(badPosValidation.getResponse().getContentAsString())
                .doesNotContain("rejectedValue");

        mockMvc.perform(
                        post(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                        alphaPlanId,
                                        alphaDayAId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"exerciseId\":\""
                                                + SEEDED_SUPINO_RETO_ID
                                                + "\",\"position\":5,\"sets\":3,\"reps\":\"10\"}"))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(
                        put(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}",
                                        alphaPlanId,
                                        alphaDayAId,
                                        pe2Id)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"exerciseId\":\""
                                                + SEEDED_SUPINO_RETO_ID
                                                + "\",\"position\":4,\"sets\":3,\"reps\":\"10\"}"))
                .andExpect(status().isUnprocessableEntity());

        // Ficha ARCHIVED bloqueia PUT (422) preservando GET /{id} (200)
        WorkoutPlan alphaPlan = workoutPlanRepository.findById(alphaPlanId).orElseThrow();
        alphaPlan.archive(FIXED_NOW.plusSeconds(60));
        workoutPlanRepository.saveAndFlush(alphaPlan);

        mockMvc.perform(
                        put(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}",
                                        alphaPlanId,
                                        alphaDayAId,
                                        pe2Id)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"exerciseId\":\""
                                                + SEEDED_SUPINO_RETO_ID
                                                + "\",\"sets\":3,\"reps\":\"10\"}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        get(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}",
                                        alphaPlanId,
                                        alphaDayAId,
                                        pe2Id)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isOk());

        // Aluno desativado bloqueia PUT (422) preservando GET /{id} (200)
        UUID alphaSecondPeId =
                readId(
                        mockMvc.perform(
                                        post(
                                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                                        alphaSecondPlanId,
                                                        alphaSecondDayId)
                                                .header(
                                                        "Authorization",
                                                        "Bearer " + profAlphaToken)
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content(
                                                        "{\"exerciseId\":\""
                                                                + SEEDED_SUPINO_RETO_ID
                                                                + "\",\"sets\":3,\"reps\":\"10\"}"))
                                .andExpect(status().isCreated())
                                .andReturn());
        mockMvc.perform(
                        patch("/api/v1/students/{studentId}/deactivate", secondAlphaStudent.student().getId())
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isOk());
        mockMvc.perform(
                        put(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}",
                                        alphaSecondPlanId,
                                        alphaSecondDayId,
                                        alphaSecondPeId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"exerciseId\":\""
                                                + SEEDED_SUPINO_RETO_ID
                                                + "\",\"sets\":4,\"reps\":\"12\"}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        get(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}",
                                        alphaSecondPlanId,
                                        alphaSecondDayId,
                                        alphaSecondPeId)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isOk());

        // Anti-enumeração 404 uniforme cross-academy / cross-day / cross-exercise e segurança
        UUID betaPeId =
                readId(
                        mockMvc.perform(
                                        post(
                                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                                        betaPlanId,
                                                        betaDayId)
                                                .header("Authorization", "Bearer " + profBetaToken)
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content(
                                                        "{\"exerciseId\":\""
                                                                + SEEDED_SUPINO_RETO_ID
                                                                + "\",\"sets\":3,\"reps\":\"10\"}"))
                                .andExpect(status().isCreated())
                                .andReturn());
        // Restaura alphaPlan para DRAFT para adicionar item em dayB e testar anti-enumeração no PUT
        jdbcTemplate.update(
                "UPDATE workout_plans SET status = 'DRAFT', archived_at = NULL WHERE id = ?",
                alphaPlanId);
        UUID alphaDayBPeId =
                readId(
                        mockMvc.perform(
                                        post(
                                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                                        alphaPlanId,
                                                        alphaDayBId)
                                                .header(
                                                        "Authorization",
                                                        "Bearer " + profAlphaToken)
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content(
                                                        "{\"exerciseId\":\""
                                                                + SEEDED_SUPINO_RETO_ID
                                                                + "\",\"sets\":3,\"reps\":\"10\"}"))
                                .andExpect(status().isCreated())
                                .andReturn());

        UUID randomId = UUID.randomUUID();
        MvcResult crossAcademyGet =
                mockMvc.perform(
                                get(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}",
                                                betaPlanId,
                                                betaDayId,
                                                betaPeId)
                                        .header("Authorization", "Bearer " + profAlphaToken))
                        .andExpect(status().isNotFound())
                        .andReturn();
        MvcResult crossDayGet =
                mockMvc.perform(
                                get(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}",
                                                alphaPlanId,
                                                alphaDayAId,
                                                alphaDayBPeId)
                                        .header("Authorization", "Bearer " + profAlphaToken))
                        .andExpect(status().isNotFound())
                        .andReturn();
        MvcResult missingItemGet =
                mockMvc.perform(
                                get(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}",
                                                alphaPlanId,
                                                alphaDayAId,
                                                randomId)
                                        .header("Authorization", "Bearer " + profAlphaToken))
                        .andExpect(status().isNotFound())
                        .andReturn();
        assertThat(readDetail(crossDayGet)).isEqualTo(readDetail(missingItemGet));
        assertThat(readDetail(crossAcademyGet)).isEqualTo("Ficha de treino não encontrada.");

        MvcResult crossDayPut =
                mockMvc.perform(
                                put(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}",
                                                alphaPlanId,
                                                alphaDayAId,
                                                alphaDayBPeId)
                                        .header("Authorization", "Bearer " + profAlphaToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"exerciseId\":\""
                                                        + SEEDED_SUPINO_RETO_ID
                                                        + "\",\"sets\":3,\"reps\":\"10\"}"))
                        .andExpect(status().isNotFound())
                        .andReturn();
        MvcResult missingItemPut =
                mockMvc.perform(
                                put(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}",
                                                alphaPlanId,
                                                alphaDayAId,
                                                randomId)
                                        .header("Authorization", "Bearer " + profAlphaToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"exerciseId\":\""
                                                        + SEEDED_SUPINO_RETO_ID
                                                        + "\",\"sets\":3,\"reps\":\"10\"}"))
                        .andExpect(status().isNotFound())
                        .andReturn();
        assertThat(readDetail(crossDayPut)).isEqualTo(readDetail(missingItemPut));

        MvcResult crossExercisePut =
                mockMvc.perform(
                                put(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}",
                                                alphaPlanId,
                                                alphaDayAId,
                                                pe1Id)
                                        .header("Authorization", "Bearer " + profAlphaToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"exerciseId\":\""
                                                        + customBetaExerciseId
                                                        + "\",\"sets\":3,\"reps\":\"10\"}"))
                        .andExpect(status().isNotFound())
                        .andReturn();
        MvcResult missingExercisePut =
                mockMvc.perform(
                                put(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}",
                                                alphaPlanId,
                                                alphaDayAId,
                                                pe1Id)
                                        .header("Authorization", "Bearer " + profAlphaToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"exerciseId\":\""
                                                        + randomId
                                                        + "\",\"sets\":3,\"reps\":\"10\"}"))
                        .andExpect(status().isNotFound())
                        .andReturn();
        assertThat(readDetail(crossExercisePut)).isEqualTo(readDetail(missingExercisePut));

        mockMvc.perform(
                        put(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}",
                                        alphaPlanId,
                                        alphaDayAId,
                                        pe1Id)
                                .header("Authorization", "Bearer " + studentAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"exerciseId\":\""
                                                + SEEDED_SUPINO_RETO_ID
                                                + "\",\"sets\":3,\"reps\":\"10\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get(
                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}",
                                alphaPlanId,
                                alphaDayAId,
                                pe1Id))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void reordersMovesBetweenDaysDeletesWithRecompactionAndEnforcesIsolationInPostgres()
            throws Exception {
        String password = "Prescribed!2026";
        Academy academyAlpha = academyRepository.saveAndFlush(Academy.create("Academia Alpha T7"));
        Academy academyBeta = academyRepository.saveAndFlush(Academy.create("Academia Beta T7"));

        String profAlphaToken =
                createProfessionalAndLogin(academyAlpha, "prof.t7.alpha@fitmanager.com", password);
        String profBetaToken =
                createProfessionalAndLogin(academyBeta, "prof.t7.beta@fitmanager.com", password);

        User multiUser =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Multi T7",
                                "multi.t7@fitmanager.com",
                                passwordEncoder.encode(password),
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(multiUser, academyAlpha, MembershipRole.PROFESSIONAL));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(multiUser, academyBeta, MembershipRole.STUDENT));
        String multiToken = loginAndExtractToken(multiUser.getEmail(), password);

        StudentFixture activeStudent =
                createActiveStudent(
                        academyAlpha, "Aluno T7", "aluno.t7.alpha@fitmanager.com", password);
        String studentAlphaToken =
                loginAndExtractToken(activeStudent.user().getEmail(), password);
        StudentFixture secondStudent =
                createActiveStudent(
                        academyAlpha, "Aluno 2 T7", "aluno2.t7.alpha@fitmanager.com", password);
        StudentFixture betaStudent =
                createActiveStudent(
                        academyBeta, "Aluno Beta T7", "aluno.t7.beta@fitmanager.com", password);

        UUID alphaPlanId =
                createPlan(profAlphaToken, activeStudent.student().getId(), "Ficha T7 Alpha");
        UUID dayAId = createDay(profAlphaToken, alphaPlanId, "A", "Peito e Tríceps");
        UUID dayBId = createDay(profAlphaToken, alphaPlanId, "B", "Costas e Bíceps");

        UUID secondAlphaPlanId =
                createPlan(profAlphaToken, secondStudent.student().getId(), "Ficha 2 T7 Alpha");
        UUID secondPlanDayId = createDay(profAlphaToken, secondAlphaPlanId, "A", "Full Body");

        UUID betaPlanId = createPlan(profBetaToken, betaStudent.student().getId(), "Ficha T7 Beta");
        UUID betaDayId = createDay(profBetaToken, betaPlanId, "A", "Sessão Beta");

        UUID customAlphaExerciseId =
                readId(
                        mockMvc.perform(
                                        post("/api/v1/exercises")
                                                .header(
                                                        "Authorization",
                                                        "Bearer " + profAlphaToken)
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content(
                                                        "{\"name\":\"Crucifixo Polia Alpha"
                                                                + " T7\",\"muscleGroup\":\"CHEST\",\"equipment\":\"CABLE\"}"))
                                .andExpect(status().isCreated())
                                .andReturn());

        // Adiciona 3 exercícios em Day A e 1 em Day B
        UUID e1Id =
                readId(
                        mockMvc.perform(
                                        post(
                                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                                        alphaPlanId,
                                                        dayAId)
                                                .header(
                                                        "Authorization",
                                                        "Bearer " + profAlphaToken)
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content(
                                                        "{\"exerciseId\":\""
                                                                + SEEDED_SUPINO_RETO_ID
                                                                + "\",\"sets\":4,\"reps\":\"8-10\",\"suggestedLoadKg\":60.00,\"restSeconds\":90}"))
                                .andExpect(status().isCreated())
                                .andReturn());
        UUID e2Id =
                readId(
                        mockMvc.perform(
                                        post(
                                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                                        alphaPlanId,
                                                        dayAId)
                                                .header(
                                                        "Authorization",
                                                        "Bearer " + profAlphaToken)
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content(
                                                        "{\"exerciseId\":\""
                                                                + customAlphaExerciseId
                                                                + "\",\"sets\":3,\"reps\":\"12\",\"restSeconds\":60,\"notes\":\"Bi-set\"}"))
                                .andExpect(status().isCreated())
                                .andReturn());
        UUID e3Id =
                readId(
                        mockMvc.perform(
                                        post(
                                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                                        alphaPlanId,
                                                        dayAId)
                                                .header(
                                                        "Authorization",
                                                        "Bearer " + profAlphaToken)
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content(
                                                        "{\"exerciseId\":\""
                                                                + SEEDED_SUPINO_RETO_ID
                                                                + "\",\"sets\":2,\"reps\":\"15\"}"))
                                .andExpect(status().isCreated())
                                .andReturn());
        UUID b1Id =
                readId(
                        mockMvc.perform(
                                        post(
                                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                                        alphaPlanId,
                                                        dayBId)
                                                .header(
                                                        "Authorization",
                                                        "Bearer " + profAlphaToken)
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content(
                                                        "{\"exerciseId\":\""
                                                                + SEEDED_SUPINO_RETO_ID
                                                                + "\",\"sets\":4,\"reps\":\"10\"}"))
                                .andExpect(status().isCreated())
                                .andReturn());

        // Desativa customAlphaExerciseId para validar preservação histórica em reorder, move e delete
        mockMvc.perform(
                        patch(
                                        "/api/v1/exercises/{exerciseId}/deactivate",
                                        customAlphaExerciseId)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isOk());

        // 1) PATCH /reorder com X-Academy-Id -> [e3(1), e1(2), e2(3)]
        MvcResult reorderResult =
                mockMvc.perform(
                                patch(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/reorder",
                                                alphaPlanId,
                                                dayAId)
                                        .header("Authorization", "Bearer " + multiToken)
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                academyAlpha.getId().toString())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"prescribedExerciseIds\":[\""
                                                        + e3Id
                                                        + "\",\""
                                                        + e1Id
                                                        + "\",\""
                                                        + e2Id
                                                        + "\"]}"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$[0].id").value(e3Id.toString()))
                        .andExpect(jsonPath("$[0].position").value(1))
                        .andExpect(jsonPath("$[1].id").value(e1Id.toString()))
                        .andExpect(jsonPath("$[1].position").value(2))
                        .andExpect(jsonPath("$[2].id").value(e2Id.toString()))
                        .andExpect(jsonPath("$[2].position").value(3))
                        .andExpect(jsonPath("$[2].exercise.active").value(false))
                        .andReturn();
        assertThat(reorderResult.getResponse().getContentAsString()).doesNotContain("academyId");

        // Rejeições de validação e regra no /reorder
        MvcResult invalidReorderValidation =
                mockMvc.perform(
                                patch(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/reorder",
                                                alphaPlanId,
                                                dayAId)
                                        .header("Authorization", "Bearer " + profAlphaToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"prescribedExerciseIds\":[]}"))
                        .andExpect(status().isBadRequest())
                        .andReturn();
        assertThat(invalidReorderValidation.getResponse().getContentAsString())
                .doesNotContain("rejectedValue");

        mockMvc.perform(
                        patch(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/reorder",
                                        alphaPlanId,
                                        dayAId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"prescribedExerciseIds\":[\""
                                                + e3Id
                                                + "\",\""
                                                + e3Id
                                                + "\",\""
                                                + e2Id
                                                + "\"]}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        patch(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/reorder",
                                        alphaPlanId,
                                        dayAId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"prescribedExerciseIds\":[\""
                                                + e3Id
                                                + "\",\""
                                                + e1Id
                                                + "\"]}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        patch(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/reorder",
                                        alphaPlanId,
                                        dayAId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"prescribedExerciseIds\":[\""
                                                + e3Id
                                                + "\",\""
                                                + e1Id
                                                + "\",\""
                                                + b1Id
                                                + "\"]}"))
                .andExpect(status().isUnprocessableEntity());

        // 2) Move na mesma divisão (idempotente com null e mesma posição explícita e reposicionamento para 1) -> [e2(1), e3(2), e1(3)]
        mockMvc.perform(
                        patch(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}/move",
                                        alphaPlanId,
                                        dayAId,
                                        e2Id)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"targetWorkoutDayId\":\"" + dayAId + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.position").value(3));
        mockMvc.perform(
                        patch(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}/move",
                                        alphaPlanId,
                                        dayAId,
                                        e2Id)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"targetWorkoutDayId\":\""
                                                + dayAId
                                                + "\",\"position\":3}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.position").value(3));

        mockMvc.perform(
                        patch(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}/move",
                                        alphaPlanId,
                                        dayAId,
                                        e2Id)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"targetWorkoutDayId\":\""
                                                + dayAId
                                                + "\",\"position\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.position").value(1));

        // 3) Move entre divisões: e2 (dayA -> dayB, position=1), depois e1 (dayA -> dayB, position=null)
        MvcResult crossDayMoveResult =
                mockMvc.perform(
                                patch(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}/move",
                                                alphaPlanId,
                                                dayAId,
                                                e2Id)
                                        .header("Authorization", "Bearer " + multiToken)
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                academyAlpha.getId().toString())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"targetWorkoutDayId\":\""
                                                        + dayBId
                                                        + "\",\"position\":1}"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.id").value(e2Id.toString()))
                        .andExpect(jsonPath("$.workoutDayId").value(dayBId.toString()))
                        .andExpect(jsonPath("$.position").value(1))
                        .andExpect(jsonPath("$.notes").value("Bi-set"))
                        .andExpect(jsonPath("$.exercise.active").value(false))
                        .andReturn();
        assertThat(crossDayMoveResult.getResponse().getContentAsString()).doesNotContain("academyId");

        // dayA agora tem [e3(1), e1(2)]; dayB tem [e2(1), b1(2)]
        mockMvc.perform(
                        get(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                        alphaPlanId,
                                        dayAId)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(e3Id.toString()))
                .andExpect(jsonPath("$[0].position").value(1))
                .andExpect(jsonPath("$[1].id").value(e1Id.toString()))
                .andExpect(jsonPath("$[1].position").value(2));

        mockMvc.perform(
                        patch(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}/move",
                                        alphaPlanId,
                                        dayAId,
                                        e1Id)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"targetWorkoutDayId\":\"" + dayBId + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workoutDayId").value(dayBId.toString()))
                .andExpect(jsonPath("$.position").value(3));

        // Day B agora tem [e2(1), b1(2), e1(3)]; Day A tem apenas [e3(1)]
        MvcResult badMovePos =
                mockMvc.perform(
                                patch(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}/move",
                                                alphaPlanId,
                                                dayAId,
                                                e3Id)
                                        .header("Authorization", "Bearer " + profAlphaToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"targetWorkoutDayId\":\""
                                                        + dayBId
                                                        + "\",\"position\":0}"))
                        .andExpect(status().isBadRequest())
                        .andReturn();
        assertThat(badMovePos.getResponse().getContentAsString()).doesNotContain("rejectedValue");

        mockMvc.perform(
                        patch(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}/move",
                                        alphaPlanId,
                                        dayAId,
                                        e3Id)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"targetWorkoutDayId\":\""
                                                + dayBId
                                                + "\",\"position\":5}"))
                .andExpect(status().isUnprocessableEntity());

        // 4) DELETE intermediário recompacta Day B ([e2(1), e1(2)]) e esvaziar Day A libera exclusão do WorkoutDay (TRE-04)
        mockMvc.perform(
                        delete(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}",
                                        alphaPlanId,
                                        dayBId,
                                        b1Id)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(
                        get(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}",
                                        alphaPlanId,
                                        dayBId,
                                        b1Id)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(
                        get(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                        alphaPlanId,
                                        dayBId)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", Matchers.hasSize(2)))
                .andExpect(jsonPath("$[0].id").value(e2Id.toString()))
                .andExpect(jsonPath("$[0].position").value(1))
                .andExpect(jsonPath("$[1].id").value(e1Id.toString()))
                .andExpect(jsonPath("$[1].position").value(2));

        mockMvc.perform(
                        delete(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}",
                                        alphaPlanId,
                                        dayAId,
                                        e3Id)
                                .header("Authorization", "Bearer " + multiToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyAlpha.getId().toString()))
                .andExpect(status().isNoContent());

        // Anti-enumeração 404 uniforme cross-day (item de dayB endereçado via dayA) antes de remover dayA
        UUID randomId = UUID.randomUUID();
        MvcResult crossDayMoveItem =
                mockMvc.perform(
                                patch(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}/move",
                                                alphaPlanId,
                                                dayAId,
                                                e2Id)
                                        .header("Authorization", "Bearer " + profAlphaToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"targetWorkoutDayId\":\"" + dayBId + "\"}"))
                        .andExpect(status().isNotFound())
                        .andReturn();
        MvcResult missingMoveItem =
                mockMvc.perform(
                                patch(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}/move",
                                                alphaPlanId,
                                                dayAId,
                                                randomId)
                                        .header("Authorization", "Bearer " + profAlphaToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"targetWorkoutDayId\":\"" + dayBId + "\"}"))
                        .andExpect(status().isNotFound())
                        .andReturn();
        assertThat(readDetail(crossDayMoveItem)).isEqualTo(readDetail(missingMoveItem));

        MvcResult crossDayDeleteItem =
                mockMvc.perform(
                                delete(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}",
                                                alphaPlanId,
                                                dayAId,
                                                e2Id)
                                        .header("Authorization", "Bearer " + profAlphaToken))
                        .andExpect(status().isNotFound())
                        .andReturn();
        MvcResult missingDeleteItem =
                mockMvc.perform(
                                delete(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}",
                                                alphaPlanId,
                                                dayAId,
                                                randomId)
                                        .header("Authorization", "Bearer " + profAlphaToken))
                        .andExpect(status().isNotFound())
                        .andReturn();
        assertThat(readDetail(crossDayDeleteItem)).isEqualTo(readDetail(missingDeleteItem));

        mockMvc.perform(
                        delete(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                        alphaPlanId,
                                        dayAId)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isNoContent());

        // 5) Anti-enumeração 404 uniforme cross-academy / cross-plan / cross-day
        UUID betaPeId =
                readId(
                        mockMvc.perform(
                                        post(
                                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                                        betaPlanId,
                                                        betaDayId)
                                                .header("Authorization", "Bearer " + profBetaToken)
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content(
                                                        "{\"exerciseId\":\""
                                                                + SEEDED_SUPINO_RETO_ID
                                                                + "\",\"sets\":3,\"reps\":\"10\"}"))
                                .andExpect(status().isCreated())
                                .andReturn());
        MvcResult crossPlanTargetMove =
                mockMvc.perform(
                                patch(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}/move",
                                                alphaPlanId,
                                                dayBId,
                                                e2Id)
                                        .header("Authorization", "Bearer " + profAlphaToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"targetWorkoutDayId\":\""
                                                        + secondPlanDayId
                                                        + "\"}"))
                        .andExpect(status().isNotFound())
                        .andReturn();
        MvcResult crossAcademyTargetMove =
                mockMvc.perform(
                                patch(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}/move",
                                                alphaPlanId,
                                                dayBId,
                                                e2Id)
                                        .header("Authorization", "Bearer " + profAlphaToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"targetWorkoutDayId\":\"" + betaDayId + "\"}"))
                        .andExpect(status().isNotFound())
                        .andReturn();
        MvcResult missingTargetMove =
                mockMvc.perform(
                                patch(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}/move",
                                                alphaPlanId,
                                                dayBId,
                                                e2Id)
                                        .header("Authorization", "Bearer " + profAlphaToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"targetWorkoutDayId\":\"" + randomId + "\"}"))
                        .andExpect(status().isNotFound())
                        .andReturn();
        assertThat(readDetail(crossPlanTargetMove))
                .isEqualTo(readDetail(crossAcademyTargetMove))
                .isEqualTo(readDetail(missingTargetMove));

        MvcResult crossAcademyDelete =
                mockMvc.perform(
                                delete(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}",
                                                betaPlanId,
                                                betaDayId,
                                                betaPeId)
                                        .header("Authorization", "Bearer " + profAlphaToken))
                        .andExpect(status().isNotFound())
                        .andReturn();
        MvcResult missingPlanDelete =
                mockMvc.perform(
                                delete(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}",
                                                randomId,
                                                betaDayId,
                                                betaPeId)
                                        .header("Authorization", "Bearer " + profAlphaToken))
                        .andExpect(status().isNotFound())
                        .andReturn();
        assertThat(readDetail(crossAcademyDelete)).isEqualTo(readDetail(missingPlanDelete));

        // 6) Aluno desativado e ficha ARCHIVED bloqueiam reorder, move e delete (422) + 401/403/422 multi
        UUID lockedPeId =
                readId(
                        mockMvc.perform(
                                        post(
                                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                                        secondAlphaPlanId,
                                                        secondPlanDayId)
                                                .header(
                                                        "Authorization",
                                                        "Bearer " + profAlphaToken)
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content(
                                                        "{\"exerciseId\":\""
                                                                + SEEDED_SUPINO_RETO_ID
                                                                + "\",\"sets\":3,\"reps\":\"10\"}"))
                                .andExpect(status().isCreated())
                                .andReturn());
        mockMvc.perform(
                        patch("/api/v1/students/{studentId}/deactivate", secondStudent.student().getId())
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isOk());

        mockMvc.perform(
                        patch(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/reorder",
                                        secondAlphaPlanId,
                                        secondPlanDayId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"prescribedExerciseIds\":[\"" + lockedPeId + "\"]}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        patch(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}/move",
                                        secondAlphaPlanId,
                                        secondPlanDayId,
                                        lockedPeId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"targetWorkoutDayId\":\"" + secondPlanDayId + "\"}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        delete(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}",
                                        secondAlphaPlanId,
                                        secondPlanDayId,
                                        lockedPeId)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isUnprocessableEntity());

        WorkoutPlan alphaPlan = workoutPlanRepository.findById(alphaPlanId).orElseThrow();
        alphaPlan.archive(FIXED_NOW.plusSeconds(120));
        workoutPlanRepository.saveAndFlush(alphaPlan);

        mockMvc.perform(
                        patch(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/reorder",
                                        alphaPlanId,
                                        dayBId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"prescribedExerciseIds\":[\""
                                                + e1Id
                                                + "\",\""
                                                + e2Id
                                                + "\"]}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        patch(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}/move",
                                        alphaPlanId,
                                        dayBId,
                                        e2Id)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"targetWorkoutDayId\":\"" + dayBId + "\"}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        delete(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}",
                                        alphaPlanId,
                                        dayBId,
                                        e2Id)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(
                        delete(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}",
                                        alphaPlanId,
                                        dayBId,
                                        e2Id)
                                .header("Authorization", "Bearer " + studentAlphaToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        patch(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}/move",
                                        alphaPlanId,
                                        dayBId,
                                        e2Id)
                                .header("Authorization", "Bearer " + multiToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"targetWorkoutDayId\":\"" + dayBId + "\"}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        delete(
                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}",
                                alphaPlanId,
                                dayBId,
                                e2Id))
                .andExpect(status().isUnauthorized());
    }

    private record StudentFixture(User user, UserAcademyMembership membership, Student student) {}

    private StudentFixture createActiveStudent(
            Academy academy, String name, String email, String rawPassword) {
        User user =
                userRepository.saveAndFlush(
                        User.createActive(name, email, passwordEncoder.encode(rawPassword), false));
        UserAcademyMembership membership =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(user, academy, MembershipRole.STUDENT, FIXED_NOW));
        Student student =
                studentRepository.saveAndFlush(
                        Student.register(
                                academy.getId(),
                                membership.getId(),
                                user.getId(),
                                user.getName(),
                                user.getEmail(),
                                null,
                                FIXED_NOW));
        return new StudentFixture(user, membership, student);
    }

    private StudentFixture createPendingStudent(Academy academy, String name, String email) {
        User user =
                userRepository.saveAndFlush(
                        User.createPendingActivation(name, email, false, FIXED_NOW));
        UserAcademyMembership membership =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(user, academy, MembershipRole.STUDENT, FIXED_NOW));
        Student student =
                studentRepository.saveAndFlush(
                        Student.register(
                                academy.getId(),
                                membership.getId(),
                                user.getId(),
                                user.getName(),
                                user.getEmail(),
                                null,
                                FIXED_NOW));
        return new StudentFixture(user, membership, student);
    }

    private String createProfessionalAndLogin(Academy academy, String email, String password)
            throws Exception {
        User prof =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Prof " + academy.getName(),
                                email,
                                passwordEncoder.encode(password),
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(prof, academy, MembershipRole.PROFESSIONAL));
        return loginAndExtractToken(email, password);
    }

    private UUID createPlan(String token, UUID studentId, String title) throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/students/{studentId}/workout-plans", studentId)
                                        .header("Authorization", "Bearer " + token)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"title\":\"" + title + "\"}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        return readId(result);
    }

    private UUID createDay(String token, UUID planId, String divisionCode, String title)
            throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/workout-plans/{workoutPlanId}/days", planId)
                                        .header("Authorization", "Bearer " + token)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"divisionCode\":\""
                                                        + divisionCode
                                                        + "\",\"title\":\""
                                                        + title
                                                        + "\"}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        return readId(result);
    }

    private String loginAndExtractToken(String email, String password) throws Exception {
        MvcResult loginResult =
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
        JsonNode json = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        return json.get("accessToken").asText();
    }

    private UUID readId(MvcResult result) throws Exception {
        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private String readDetail(MvcResult result) throws Exception {
        return objectMapper
                .readTree(result.getResponse().getContentAsString())
                .get("detail")
                .asText();
    }
}
