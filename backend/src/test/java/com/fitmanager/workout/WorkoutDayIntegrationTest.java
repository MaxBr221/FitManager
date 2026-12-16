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
class WorkoutDayIntegrationTest {

    private static final UUID SEEDED_SUPINO_RETO_ID =
            UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final Instant FIXED_NOW = Instant.parse("2026-12-14T10:30:00Z");

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired private Flyway flyway;
    @Autowired private MockMvc mockMvc;
    @Autowired private AcademyRepository academyRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserAcademyMembershipRepository membershipRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private WorkoutPlanRepository workoutPlanRepository;
    @Autowired private PrescribedExerciseRepository prescribedExerciseRepository;
    @Autowired private WorkoutDayService workoutDayService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbcTemplate;

    @BeforeEach
    @AfterEach
    void cleanDatabasePreservingSeededStandardLibrary() {
        TestDatabaseCleaner.cleanPreservingSeededStandardLibrary(jdbcTemplate);
    }

    @Test
    void createsListsUpdatesReordersDeletesAndEnforcesLifecycleConcurrencyAndEligibility()
            throws Exception {
        assertThat(flyway.info().applied())
                .extracting(m -> m.getVersion().getVersion())
                .contains("12");

        String password = "WorkoutDay!2026";
        Academy academyAlpha = academyRepository.saveAndFlush(Academy.create("Academia Alpha"));
        Academy academyBeta = academyRepository.saveAndFlush(Academy.create("Academia Beta"));

        User profAlpha =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Prof Alpha",
                                "prof.day.alpha@fitmanager.com",
                                passwordEncoder.encode(password),
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(profAlpha, academyAlpha, MembershipRole.PROFESSIONAL));
        String profAlphaToken = loginAndExtractToken(profAlpha.getEmail(), password);

        User multiUser =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Prof Multi",
                                "multi.day@fitmanager.com",
                                passwordEncoder.encode(password),
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(multiUser, academyAlpha, MembershipRole.PROFESSIONAL));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(multiUser, academyBeta, MembershipRole.STUDENT));
        String multiToken = loginAndExtractToken(multiUser.getEmail(), password);

        StudentFixture activeStudent =
                createActiveStudent(
                        academyAlpha, "Aluno Ativo", "ativo.day.it@fitmanager.com", password);
        StudentFixture pendingStudent =
                createPendingStudent(
                        academyAlpha, "Aluno Pendente", "pendente.day.it@fitmanager.com");

        UUID planId = createPlan(profAlphaToken, activeStudent.student().getId(), "Ficha ABC");

        // Listagem inicial vazia -> 200 []
        mockMvc.perform(
                        get("/api/v1/workout-plans/{workoutPlanId}/days", planId)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", Matchers.hasSize(0)));

        // Criar 3 divisões sequenciais (A, B e C sem código inicial)
        MvcResult createAResult =
                mockMvc.perform(
                                post("/api/v1/workout-plans/{workoutPlanId}/days", planId)
                                        .header("Authorization", "Bearer " + profAlphaToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"divisionCode\":\"  A  \",\"title\":\"  Peito e Tríceps  \",\"notes\":\"  Aquecer 2 séries\\nCarga firme  \"}"))
                        .andExpect(status().isCreated())
                        .andExpect(
                                header().string(
                                                "Location",
                                                Matchers.containsString(
                                                        "/api/v1/workout-plans/"
                                                                + planId
                                                                + "/days/")))
                        .andExpect(jsonPath("$.divisionCode").value("A"))
                        .andExpect(jsonPath("$.title").value("Peito e Tríceps"))
                        .andExpect(jsonPath("$.position").value(1))
                        .andExpect(jsonPath("$.notes").value("Aquecer 2 séries\nCarga firme"))
                        .andReturn();
        assertThat(createAResult.getResponse().getContentAsString()).doesNotContain("academyId");
        UUID dayAId = readId(createAResult);

        UUID dayBId =
                readId(
                        mockMvc.perform(
                                        post("/api/v1/workout-plans/{workoutPlanId}/days", planId)
                                                .header("Authorization", "Bearer " + multiToken)
                                                .header(
                                                        SecurityAuthorizationService
                                                                .ACADEMY_ID_HEADER,
                                                        academyAlpha.getId().toString())
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content(
                                                        "{\"divisionCode\":\"B\",\"title\":\"Costas e Bíceps\"}"))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.position").value(2))
                                .andReturn());

        UUID dayCId =
                readId(
                        mockMvc.perform(
                                        post("/api/v1/workout-plans/{workoutPlanId}/days", planId)
                                                .header("Authorization", "Bearer " + profAlphaToken)
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content("{\"title\":\"Inferiores Completo\"}"))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.divisionCode").value(Matchers.nullValue()))
                                .andExpect(jsonPath("$.position").value(3))
                                .andReturn());

        // Editar divisão A mantendo position e limpando campos opcionais; código pode repetir sem 409
        MvcResult updateAResult =
                mockMvc.perform(
                                put(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                                planId,
                                                dayAId)
                                        .header("Authorization", "Bearer " + multiToken)
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                academyAlpha.getId().toString())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"divisionCode\":\"   \",\"title\":\"  Superiores Revisado  \",\"notes\":\"   \"}"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.divisionCode").value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.title").value("Superiores Revisado"))
                        .andExpect(jsonPath("$.position").value(1))
                        .andExpect(jsonPath("$.notes").value(Matchers.nullValue()))
                        .andReturn();
        assertThat(updateAResult.getResponse().getContentAsString()).doesNotContain("academyId");

        // Liberar ficha (RELEASED) -> divisões continuam editáveis e reordenáveis (DEFERRABLE no PostgreSQL)
        WorkoutPlan releasedPlan = workoutPlanRepository.findById(planId).orElseThrow();
        releasedPlan.release(FIXED_NOW.plusSeconds(30));
        workoutPlanRepository.saveAndFlush(releasedPlan);

        mockMvc.perform(
                        put(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                        planId,
                                        dayCId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"divisionCode\":\"B\",\"title\":\"Pernas e Core\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.divisionCode").value("B"))
                .andExpect(jsonPath("$.position").value(3));

        mockMvc.perform(
                        patch("/api/v1/workout-plans/{workoutPlanId}/days/reorder", planId)
                                .header("Authorization", "Bearer " + multiToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyAlpha.getId().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"dayIds\":[\""
                                                + dayCId
                                                + "\",\""
                                                + dayAId
                                                + "\",\""
                                                + dayBId
                                                + "\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", Matchers.hasSize(3)))
                .andExpect(jsonPath("$[0].id").value(dayCId.toString()))
                .andExpect(jsonPath("$[0].position").value(1))
                .andExpect(jsonPath("$[1].id").value(dayAId.toString()))
                .andExpect(jsonPath("$[1].position").value(2))
                .andExpect(jsonPath("$[2].id").value(dayBId.toString()))
                .andExpect(jsonPath("$[2].position").value(3));

        // Remover divisão intermediária (dayA na posição 2) -> 204 e recompacta dayC=1, dayB=2
        mockMvc.perform(
                        delete(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                        planId,
                                        dayAId)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(
                        get("/api/v1/workout-plans/{workoutPlanId}/days", planId)
                                .header("Authorization", "Bearer " + multiToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyAlpha.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", Matchers.hasSize(2)))
                .andExpect(jsonPath("$[0].id").value(dayCId.toString()))
                .andExpect(jsonPath("$[0].position").value(1))
                .andExpect(jsonPath("$[1].id").value(dayBId.toString()))
                .andExpect(jsonPath("$[1].position").value(2));

        // Bloqueia DELETE com 422 quando houver exercício prescrito vinculado à divisão
        prescribedExerciseRepository.saveAndFlush(
                PrescribedExercise.create(
                        academyAlpha.getId(),
                        dayCId,
                        SEEDED_SUPINO_RETO_ID,
                        1,
                        4,
                        "8-12",
                        new BigDecimal("40.00"),
                        90,
                        null,
                        FIXED_NOW.plusSeconds(40)));
        mockMvc.perform(
                        delete(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                        planId,
                                        dayCId)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(
                        jsonPath("$.detail")
                                .value(
                                        "Divisão de treino possui exercícios prescritos vinculados"
                                                + " e não pode ser removida."));

        // Concorrência: dois POSTs simultâneos na mesma ficha serializam pelo lock da ficha sem colidir
        AcademyScope alphaScope =
                new AcademyScope(academyAlpha.getId(), Set.of(MembershipRole.PROFESSIONAL));
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CyclicBarrier barrier = new CyclicBarrier(2);
        try {
            Callable<WorkoutDayResponse> task1 =
                    () -> {
                        barrier.await(5, TimeUnit.SECONDS);
                        return workoutDayService.create(
                                alphaScope,
                                planId,
                                new SaveWorkoutDayCommand("D", "Concorrente 1", null));
                    };
            Callable<WorkoutDayResponse> task2 =
                    () -> {
                        barrier.await(5, TimeUnit.SECONDS);
                        return workoutDayService.create(
                                alphaScope,
                                planId,
                                new SaveWorkoutDayCommand("E", "Concorrente 2", null));
                    };
            Future<WorkoutDayResponse> f1 = executor.submit(task1);
            Future<WorkoutDayResponse> f2 = executor.submit(task2);
            WorkoutDayResponse r1 = f1.get(15, TimeUnit.SECONDS);
            WorkoutDayResponse r2 = f2.get(15, TimeUnit.SECONDS);
            assertThat(List.of(r1.position(), r2.position())).containsExactlyInAnyOrder(3, 4);
        } finally {
            executor.shutdownNow();
        }

        // Arquivar ficha bloqueia todas as mutações (422) preservando GET 200
        WorkoutPlan archivedPlan = workoutPlanRepository.findById(planId).orElseThrow();
        archivedPlan.archive(FIXED_NOW.plusSeconds(50));
        workoutPlanRepository.saveAndFlush(archivedPlan);

        mockMvc.perform(
                        post("/api/v1/workout-plans/{workoutPlanId}/days", planId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Arquivada Post\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(
                        jsonPath("$.detail")
                                .value("Ficha de treino arquivada não pode ser alterada."));
        mockMvc.perform(
                        put(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                        planId,
                                        dayBId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Arquivada Put\"}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        patch("/api/v1/workout-plans/{workoutPlanId}/days/reorder", planId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"dayIds\":[\"" + dayBId + "\"]}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        delete(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                        planId,
                                        dayBId)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        get("/api/v1/workout-plans/{workoutPlanId}/days", planId)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", Matchers.hasSize(4)));

        // Aluno PENDING_ACTIVATION permite organizar divisões; após desativar vínculo ou conta -> 422 preservando GET
        UUID pendingPlanId =
                createPlan(profAlphaToken, pendingStudent.student().getId(), "Ficha Pendente");
        UUID pendingDayId =
                readId(
                        mockMvc.perform(
                                        post(
                                                        "/api/v1/workout-plans/{workoutPlanId}/days",
                                                        pendingPlanId)
                                                .header(
                                                        "Authorization",
                                                        "Bearer " + profAlphaToken)
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content("{\"divisionCode\":\"A\",\"title\":\"Full Body\"}"))
                                .andExpect(status().isCreated())
                                .andReturn());

        UserAcademyMembership pendingMembership = pendingStudent.membership();
        pendingMembership.deactivate(FIXED_NOW.plusSeconds(60));
        membershipRepository.saveAndFlush(pendingMembership);

        mockMvc.perform(
                        post("/api/v1/workout-plans/{workoutPlanId}/days", pendingPlanId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Vínculo Inativo\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(
                        jsonPath("$.detail")
                                .value("Vínculo de aluno inativo não permite alterar ficha de treino."));
        mockMvc.perform(
                        put(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                        pendingPlanId,
                                        pendingDayId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Vínculo Inativo\"}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        patch("/api/v1/workout-plans/{workoutPlanId}/days/reorder", pendingPlanId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"dayIds\":[\"" + pendingDayId + "\"]}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        delete(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                        pendingPlanId,
                                        pendingDayId)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isUnprocessableEntity());

        pendingMembership.reactivate(FIXED_NOW.plusSeconds(70));
        membershipRepository.saveAndFlush(pendingMembership);
        User pendingUser = pendingStudent.user();
        pendingUser.deactivate();
        userRepository.saveAndFlush(pendingUser);

        mockMvc.perform(
                        put(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                        pendingPlanId,
                                        pendingDayId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Usuário Inativo\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(
                        jsonPath("$.detail")
                                .value(
                                        "Conta de usuário desativada não permite alterar ficha de"
                                                + " treino."));
        mockMvc.perform(
                        get("/api/v1/workout-plans/{workoutPlanId}/days", pendingPlanId)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", Matchers.hasSize(1)));
    }

    @Test
    void enforcesSecurityAntiEnumerationValidationReorderRulesAndDeactivatedAcademy()
            throws Exception {
        String password = "SecurityDay!2026";
        Academy academyAlpha = academyRepository.saveAndFlush(Academy.create("Academia Alpha"));
        Academy academyBeta = academyRepository.saveAndFlush(Academy.create("Academia Beta"));
        Academy academyGamma = academyRepository.saveAndFlush(Academy.create("Academia Gamma"));

        User platformAdmin =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Admin SaaS",
                                "admin.day.sec@fitmanager.com",
                                passwordEncoder.encode(password),
                                true));
        String platformAdminToken = loginAndExtractToken(platformAdmin.getEmail(), password);

        User noMembershipUser =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Sem Vinculo",
                                "semvinculo.day.sec@fitmanager.com",
                                passwordEncoder.encode(password),
                                false));
        String noMembershipToken = loginAndExtractToken(noMembershipUser.getEmail(), password);

        String profAlphaToken =
                createProfessionalAndLogin(academyAlpha, "prof.day.sec.alpha@fitmanager.com", password);
        String profBetaToken =
                createProfessionalAndLogin(academyBeta, "prof.day.sec.beta@fitmanager.com", password);
        String profGammaToken =
                createProfessionalAndLogin(academyGamma, "prof.day.sec.gamma@fitmanager.com", password);

        User multiUser =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Multi Sec",
                                "multi.day.sec@fitmanager.com",
                                passwordEncoder.encode(password),
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(multiUser, academyAlpha, MembershipRole.PROFESSIONAL));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(multiUser, academyBeta, MembershipRole.STUDENT));
        String multiToken = loginAndExtractToken(multiUser.getEmail(), password);

        StudentFixture studentAlpha =
                createActiveStudent(
                        academyAlpha, "Aluno Alpha", "aluno.day.sec.alpha@fitmanager.com", password);
        String studentAlphaToken = loginAndExtractToken(studentAlpha.user().getEmail(), password);
        StudentFixture studentBeta =
                createActiveStudent(
                        academyBeta, "Aluno Beta", "aluno.day.sec.beta@fitmanager.com", password);
        StudentFixture studentGamma =
                createActiveStudent(
                        academyGamma, "Aluno Gamma", "aluno.day.sec.gamma@fitmanager.com", password);

        UUID alphaPlanId = createPlan(profAlphaToken, studentAlpha.student().getId(), "Ficha Alpha");
        UUID alphaOtherPlanId =
                createPlan(profAlphaToken, studentAlpha.student().getId(), "Ficha Alpha 2");
        UUID betaPlanId = createPlan(profBetaToken, studentBeta.student().getId(), "Ficha Beta");
        UUID gammaPlanId = createPlan(profGammaToken, studentGamma.student().getId(), "Ficha Gamma");

        UUID alphaDay1Id = createDay(profAlphaToken, alphaPlanId, "A", "Peito");
        UUID alphaDay2Id = createDay(profAlphaToken, alphaPlanId, "B", "Costas");
        UUID alphaOtherDayId = createDay(profAlphaToken, alphaOtherPlanId, "A", "Full Body");
        UUID betaDay1Id = createDay(profBetaToken, betaPlanId, "A", "Treino Beta");
        UUID gammaDay1Id = createDay(profGammaToken, gammaPlanId, "A", "Treino Gamma");

        // 401 sem token
        mockMvc.perform(get("/api/v1/workout-plans/{workoutPlanId}/days", alphaPlanId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        post("/api/v1/workout-plans/{workoutPlanId}/days", alphaPlanId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Sem Auth\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        put(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                        alphaPlanId,
                                        alphaDay1Id)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Sem Auth\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        patch("/api/v1/workout-plans/{workoutPlanId}/days/reorder", alphaPlanId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"dayIds\":[\"" + alphaDay1Id + "\"]}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        delete(
                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                alphaPlanId,
                                alphaDay1Id))
                .andExpect(status().isUnauthorized());

        // 403 para STUDENT, PLATFORM_ADMIN e usuário sem vínculo
        for (String forbiddenToken :
                List.of(studentAlphaToken, platformAdminToken, noMembershipToken)) {
            mockMvc.perform(
                            get("/api/v1/workout-plans/{workoutPlanId}/days", alphaPlanId)
                                    .header("Authorization", "Bearer " + forbiddenToken))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            post("/api/v1/workout-plans/{workoutPlanId}/days", alphaPlanId)
                                    .header("Authorization", "Bearer " + forbiddenToken)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"title\":\"Proibido\"}"))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            put(
                                            "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                            alphaPlanId,
                                            alphaDay1Id)
                                    .header("Authorization", "Bearer " + forbiddenToken)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"title\":\"Proibido\"}"))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            patch("/api/v1/workout-plans/{workoutPlanId}/days/reorder", alphaPlanId)
                                    .header("Authorization", "Bearer " + forbiddenToken)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(
                                            "{\"dayIds\":[\""
                                                    + alphaDay1Id
                                                    + "\",\""
                                                    + alphaDay2Id
                                                    + "\"]}"))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            delete(
                                            "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                            alphaPlanId,
                                            alphaDay1Id)
                                    .header("Authorization", "Bearer " + forbiddenToken))
                    .andExpect(status().isForbidden());
        }

        // 422 para multi-academia sem header e 403 com header de academia onde é STUDENT ou estrangeiro
        mockMvc.perform(
                        get("/api/v1/workout-plans/{workoutPlanId}/days", alphaPlanId)
                                .header("Authorization", "Bearer " + multiToken))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        post("/api/v1/workout-plans/{workoutPlanId}/days", betaPlanId)
                                .header("Authorization", "Bearer " + multiToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Role Errada\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        delete(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                        betaPlanId,
                                        betaDay1Id)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString()))
                .andExpect(status().isForbidden());

        // Anti-enumeração 404 uniforme: ficha estrangeira vs UUID inexistente e divisão estrangeira/outra ficha vs inexistente
        UUID randomId = UUID.randomUUID();
        MvcResult crossPlanGet =
                mockMvc.perform(
                                get("/api/v1/workout-plans/{workoutPlanId}/days", betaPlanId)
                                        .header("Authorization", "Bearer " + profAlphaToken))
                        .andExpect(status().isNotFound())
                        .andReturn();
        MvcResult missingPlanGet =
                mockMvc.perform(
                                get("/api/v1/workout-plans/{workoutPlanId}/days", randomId)
                                        .header("Authorization", "Bearer " + profAlphaToken))
                        .andExpect(status().isNotFound())
                        .andReturn();
        assertThat(readDetail(crossPlanGet)).isEqualTo(readDetail(missingPlanGet));

        MvcResult crossDayPut =
                mockMvc.perform(
                                put(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                                alphaPlanId,
                                                betaDay1Id)
                                        .header("Authorization", "Bearer " + profAlphaToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"title\":\"Cross Day\"}"))
                        .andExpect(status().isNotFound())
                        .andReturn();
        MvcResult otherPlanDayPut =
                mockMvc.perform(
                                put(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                                alphaPlanId,
                                                alphaOtherDayId)
                                        .header("Authorization", "Bearer " + profAlphaToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"title\":\"Other Plan Day\"}"))
                        .andExpect(status().isNotFound())
                        .andReturn();
        MvcResult missingDayPut =
                mockMvc.perform(
                                put(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                                alphaPlanId,
                                                randomId)
                                        .header("Authorization", "Bearer " + profAlphaToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"title\":\"Missing Day\"}"))
                        .andExpect(status().isNotFound())
                        .andReturn();
        assertThat(readDetail(crossDayPut))
                .isEqualTo(readDetail(otherPlanDayPut))
                .isEqualTo(readDetail(missingDayPut));

        MvcResult crossDayDelete =
                mockMvc.perform(
                                delete(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                                alphaPlanId,
                                                betaDay1Id)
                                        .header("Authorization", "Bearer " + profAlphaToken))
                        .andExpect(status().isNotFound())
                        .andReturn();
        MvcResult missingDayDelete =
                mockMvc.perform(
                                delete(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                                alphaPlanId,
                                                randomId)
                                        .header("Authorization", "Bearer " + profAlphaToken))
                        .andExpect(status().isNotFound())
                        .andReturn();
        assertThat(readDetail(crossDayDelete)).isEqualTo(readDetail(missingDayDelete));

        // Reordenação inválida -> 422 (duplicados, incompleto, outra ficha ou outra academia)
        for (String badOrder :
                List.of(
                        "{\"dayIds\":[\"" + alphaDay1Id + "\",\"" + alphaDay1Id + "\"]}",
                        "{\"dayIds\":[\"" + alphaDay1Id + "\"]}",
                        "{\"dayIds\":[\"" + alphaDay1Id + "\",\"" + alphaOtherDayId + "\"]}",
                        "{\"dayIds\":[\"" + alphaDay1Id + "\",\"" + betaDay1Id + "\"]}")) {
            mockMvc.perform(
                            patch("/api/v1/workout-plans/{workoutPlanId}/days/reorder", alphaPlanId)
                                    .header("Authorization", "Bearer " + profAlphaToken)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(badOrder))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(
                            content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        }

        // Validações 400 (sem vazar rejectedValue) e regras de domínio 422
        String tooLongTitle = "t".repeat(WorkoutDay.MAX_TITLE_LENGTH + 1);
        MvcResult beanValidationResult =
                mockMvc.perform(
                                post("/api/v1/workout-plans/{workoutPlanId}/days", alphaPlanId)
                                        .header("Authorization", "Bearer " + profAlphaToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"title\":\"" + tooLongTitle + "\"}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(
                                content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                        .andReturn();
        assertThat(beanValidationResult.getResponse().getContentAsString())
                .doesNotContain("rejectedValue")
                .doesNotContain(tooLongTitle);

        mockMvc.perform(
                        patch("/api/v1/workout-plans/{workoutPlanId}/days/reorder", alphaPlanId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"dayIds\":[]}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(
                        get("/api/v1/workout-plans/{workoutPlanId}/days", "invalid-uuid")
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isBadRequest());
        mockMvc.perform(
                        post("/api/v1/workout-plans/{workoutPlanId}/days", alphaPlanId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        "not-a-uuid")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Teste\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(
                        post("/api/v1/workout-plans/{workoutPlanId}/days", alphaPlanId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"divisionCode\":\"A\\nB\",\"title\":\"Peito\"}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        put(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                        alphaPlanId,
                                        alphaDay1Id)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Peito\\tProibido\"}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        put(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                        alphaPlanId,
                                        alphaDay1Id)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Peito\",\"notes\":\"Obs\\u0000Proibida\"}"))
                .andExpect(status().isUnprocessableEntity());

        // Academia desativada após login bloqueia todos os 5 endpoints com 403
        academyGamma.deactivate(FIXED_NOW.plusSeconds(120));
        academyRepository.saveAndFlush(academyGamma);

        mockMvc.perform(
                        get("/api/v1/workout-plans/{workoutPlanId}/days", gammaPlanId)
                                .header("Authorization", "Bearer " + profGammaToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        post("/api/v1/workout-plans/{workoutPlanId}/days", gammaPlanId)
                                .header("Authorization", "Bearer " + profGammaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Academia Inativa\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        put(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                        gammaPlanId,
                                        gammaDay1Id)
                                .header("Authorization", "Bearer " + profGammaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Academia Inativa\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        patch("/api/v1/workout-plans/{workoutPlanId}/days/reorder", gammaPlanId)
                                .header("Authorization", "Bearer " + profGammaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"dayIds\":[\"" + gammaDay1Id + "\"]}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        delete(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                        gammaPlanId,
                                        gammaDay1Id)
                                .header("Authorization", "Bearer " + profGammaToken))
                .andExpect(status().isForbidden());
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
