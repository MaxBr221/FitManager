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
import com.fitmanager.execution.WorkoutSession;
import com.fitmanager.execution.WorkoutSessionRepository;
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
import com.fitmanager.workout.WorkoutPlanStatus;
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
 * Matriz transversal ponta a ponta garantindo que profissionais acessem e alterem exclusivamente
 * dados das academias às quais possuem vínculo ativo (AUT-08, ADR-0001, ADR-0002).
 */
@IntegrationTest
class ProfessionalAcademyIsolationIntegrationTest {

    private static final String PASSWORD = "ProfIso!2026";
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
    @Autowired private PrescribedExerciseRepository prescribedExerciseRepository;
    @Autowired private WorkoutSessionRepository workoutSessionRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private Clock clock;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        TestDatabaseCleaner.cleanPreservingSeededStandardLibrary(jdbcTemplate);
    }

    @Test
    void enforcesAcademyBoundaryForSingleAndMultiAcademyProfessionals() throws Exception {
        Instant now = Instant.now(clock);
        LocalDate todayUtc = LocalDate.now(clock.withZone(ZoneOffset.UTC));

        Academy alpha = academyRepository.saveAndFlush(Academy.create("Academia Prof Alpha"));
        Academy beta = academyRepository.saveAndFlush(Academy.create("Academia Prof Beta"));
        Academy gamma = academyRepository.saveAndFlush(Academy.create("Academia Prof Gamma"));

        User profAlpha = createActiveUser("Prof Alpha", "prof.alpha@iso.com");
        UserAcademyMembership profAlphaMembership =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(profAlpha, alpha, MembershipRole.PROFESSIONAL));

        User profBeta = createActiveUser("Prof Beta", "prof.beta@iso.com");
        UserAcademyMembership profBetaMembership =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(profBeta, beta, MembershipRole.PROFESSIONAL));

        User profMulti = createActiveUser("Prof Multi", "prof.multi@iso.com");
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(profMulti, alpha, MembershipRole.PROFESSIONAL));
        UserAcademyMembership profMultiBetaMembership =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(profMulti, beta, MembershipRole.PROFESSIONAL));

        Student studentAlpha =
                createStudent(alpha, "Alice Alpha", "alice.a@iso.com", now.minus(Duration.ofDays(30)));
        // Contagens assimétricas: Alpha tem 3 alunos (2 inativos sem treino); Beta tem 2 (1 inativo)
        createStudent(alpha, "Inativa Alpha", "inativa.a@iso.com", now.minus(Duration.ofDays(30)));
        createStudent(alpha, "Clara Alpha", "clara.a@iso.com", now.minus(Duration.ofDays(30)));
        Student studentBeta =
                createStudent(beta, "Bruno Beta", "bruno.b@iso.com", now.minus(Duration.ofDays(30)));
        createStudent(beta, "Inativa Beta", "inativa.b@iso.com", now.minus(Duration.ofDays(30)));

        Exercise customAlpha =
                exerciseRepository.saveAndFlush(
                        Exercise.createCustom(
                                alpha.getId(),
                                "Remada Exclusiva Alpha",
                                MuscleGroup.BACK,
                                Equipment.CABLE,
                                null,
                                null,
                                now));
        Exercise customBeta =
                exerciseRepository.saveAndFlush(
                        Exercise.createCustom(
                                beta.getId(),
                                "Remada Exclusiva Beta",
                                MuscleGroup.BACK,
                                Equipment.CABLE,
                                null,
                                null,
                                now));

        WorkoutPlan planAlpha =
                createReleasedPlan(
                        alpha,
                        studentAlpha,
                        profAlpha,
                        "Ficha Alpha Expirada",
                        todayUtc.minusDays(40),
                        todayUtc.minusDays(1),
                        now.minus(Duration.ofDays(40)));
        WorkoutDay dayAlpha =
                workoutDayRepository.saveAndFlush(
                        WorkoutDay.create(
                                alpha.getId(), planAlpha.getId(), "A", "Peito", 1, null, now));
        PrescribedExercise rxAlpha =
                prescribedExerciseRepository.saveAndFlush(
                        PrescribedExercise.create(
                                alpha.getId(),
                                dayAlpha.getId(),
                                SUPINO_ID,
                                1,
                                3,
                                "10",
                                new BigDecimal("40.00"),
                                60,
                                null,
                                now));

        WorkoutPlan planBeta =
                createReleasedPlan(
                        beta,
                        studentBeta,
                        profBeta,
                        "Ficha Beta Expirada",
                        todayUtc.minusDays(40),
                        todayUtc.minusDays(1),
                        now.minus(Duration.ofDays(40)));
        WorkoutDay dayBeta =
                workoutDayRepository.saveAndFlush(
                        WorkoutDay.create(
                                beta.getId(), planBeta.getId(), "A", "Costas", 1, null, now));
        PrescribedExercise rxBeta =
                prescribedExerciseRepository.saveAndFlush(
                        PrescribedExercise.create(
                                beta.getId(),
                                dayBeta.getId(),
                                SUPINO_ID,
                                1,
                                4,
                                "12",
                                new BigDecimal("50.00"),
                                60,
                                null,
                                now));

        WorkoutSession sessionAlpha =
                WorkoutSession.start(
                        alpha.getId(),
                        studentAlpha.getId(),
                        planAlpha.getId(),
                        dayAlpha.getId(),
                        "Sessão Alpha",
                        now.minus(Duration.ofDays(1)));
        sessionAlpha.complete(now.minus(Duration.ofDays(1)).plusSeconds(1800));
        workoutSessionRepository.saveAndFlush(sessionAlpha);

        WorkoutSession sessionBeta =
                WorkoutSession.start(
                        beta.getId(),
                        studentBeta.getId(),
                        planBeta.getId(),
                        dayBeta.getId(),
                        "Sessão Beta",
                        now.minus(Duration.ofDays(1)));
        sessionBeta.complete(now.minus(Duration.ofDays(1)).plusSeconds(1800));
        workoutSessionRepository.saveAndFlush(sessionBeta);

        String profAlphaAuth = "Bearer " + loginAndExtractToken("prof.alpha@iso.com");
        String profMultiAuth = "Bearer " + loginAndExtractToken("prof.multi@iso.com");

        // 1) Profissional único (Alpha): spoofing de X-Academy-Id para Beta/Gamma -> 403
        for (Academy forbiddenAcademy : new Academy[] {beta, gamma}) {
            mockMvc.perform(
                            get("/api/v1/dashboard/summary")
                                    .header("Authorization", profAlphaAuth)
                                    .header(
                                            SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                            forbiddenAcademy.getId().toString()))
                    .andExpect(status().isForbidden());
        }

        // 2) Profissional único (Alpha): leitura, mutação e IDs mistos em Beta -> 404 anti-enumeração
        assertCrossAcademyResourcesReturnNotFound(
                profAlphaAuth,
                null,
                studentBeta.getId(),
                planAlpha.getId(),
                dayAlpha.getId(),
                planBeta.getId(),
                dayBeta.getId(),
                rxBeta.getId(),
                customBeta.getId(),
                sessionBeta.getId(),
                profBetaMembership.getId());

        // 3) Profissional único (Alpha): listagens/painéis trazem apenas Alpha (inclusão + exclusão)
        assertAcademyListingsIsolated(
                profAlphaAuth,
                null,
                "Academia Prof Alpha",
                3,
                2,
                1,
                "Alice Alpha",
                "Bruno Beta",
                "Inativa Alpha",
                "Inativa Beta",
                "Remada Exclusiva Alpha",
                "Remada Exclusiva Beta",
                "Ficha Alpha Expirada",
                "Ficha Beta Expirada",
                "Prof Alpha",
                "Prof Beta");

        // Leituras positivas de detalhe próprio em Alpha (200 OK)
        mockMvc.perform(
                        get("/api/v1/workout-plans/{planId}", planAlpha.getId())
                                .header("Authorization", profAlphaAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Ficha Alpha Expirada"));
        mockMvc.perform(
                        get(
                                        "/api/v1/students/{studentId}/workout-sessions/{sessionId}",
                                        studentAlpha.getId(),
                                        sessionAlpha.getId())
                                .header("Authorization", profAlphaAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(sessionAlpha.getId().toString()));

        // 4) Profissional único (Alpha): rotas administrativas globais -> 403
        for (String adminUrl :
                new String[] {
                    "/api/v1/admin/academies",
                    "/api/v1/admin/academies/" + beta.getId() + "/overview",
                    "/api/v1/admin/academies/" + beta.getId() + "/professionals",
                    "/api/v1/admin/academies/" + beta.getId() + "/audit-events",
                    "/api/v1/admin/exercises"
                }) {
            mockMvc.perform(get(adminUrl).header("Authorization", profAlphaAuth))
                    .andExpect(status().isForbidden());
        }

        // 5) Profissional multi-academia sem X-Academy-Id -> 422 ambíguo
        mockMvc.perform(get("/api/v1/students").header("Authorization", profMultiAuth))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(get("/api/v1/dashboard/summary").header("Authorization", profMultiAuth))
                .andExpect(status().isUnprocessableEntity());

        // 6) Profissional multi-academia com X-Academy-Id=Alpha -> vê apenas Alpha, 404 em IDs de Beta
        assertAcademyListingsIsolated(
                profMultiAuth,
                alpha.getId(),
                "Academia Prof Alpha",
                3,
                2,
                1,
                "Alice Alpha",
                "Bruno Beta",
                "Inativa Alpha",
                "Inativa Beta",
                "Remada Exclusiva Alpha",
                "Remada Exclusiva Beta",
                "Ficha Alpha Expirada",
                "Ficha Beta Expirada",
                "Prof Alpha",
                "Prof Beta");
        assertCrossAcademyResourcesReturnNotFound(
                profMultiAuth,
                alpha.getId(),
                studentBeta.getId(),
                planAlpha.getId(),
                dayAlpha.getId(),
                planBeta.getId(),
                dayBeta.getId(),
                rxBeta.getId(),
                customBeta.getId(),
                sessionBeta.getId(),
                profBetaMembership.getId());

        // 7) Profissional multi-academia com X-Academy-Id=Beta -> vê apenas Beta, 404 em IDs de Alpha
        assertAcademyListingsIsolated(
                profMultiAuth,
                beta.getId(),
                "Academia Prof Beta",
                2,
                1,
                1,
                "Bruno Beta",
                "Alice Alpha",
                "Inativa Beta",
                "Inativa Alpha",
                "Remada Exclusiva Beta",
                "Remada Exclusiva Alpha",
                "Ficha Beta Expirada",
                "Ficha Alpha Expirada",
                "Prof Beta",
                "Prof Alpha");
        assertCrossAcademyResourcesReturnNotFound(
                profMultiAuth,
                beta.getId(),
                studentAlpha.getId(),
                planBeta.getId(),
                dayBeta.getId(),
                planAlpha.getId(),
                dayAlpha.getId(),
                rxAlpha.getId(),
                customAlpha.getId(),
                sessionAlpha.getId(),
                profAlphaMembership.getId());

        // 8) Profissional multi-academia tentando Gamma (não vinculado) -> 403
        mockMvc.perform(
                        get("/api/v1/students")
                                .header("Authorization", profMultiAuth)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        gamma.getId().toString()))
                .andExpect(status().isForbidden());

        // 9) Integridade de Beta preservada no PostgreSQL após tentativas bloqueadas
        assertThat(studentRepository.findById(studentBeta.getId()))
                .isPresent()
                .get()
                .satisfies(s -> assertThat(s.getName()).isEqualTo("Bruno Beta"));
        assertThat(exerciseRepository.findById(customBeta.getId()))
                .isPresent()
                .get()
                .satisfies(e -> assertThat(e.isActive()).isTrue());
        assertThat(workoutPlanRepository.findById(planBeta.getId()))
                .isPresent()
                .get()
                .satisfies(
                        p -> {
                            assertThat(p.getTitle()).isEqualTo("Ficha Beta Expirada");
                            assertThat(p.getStatus()).isEqualTo(WorkoutPlanStatus.RELEASED);
                            assertThat(p.getArchivedAt()).isNull();
                        });
        assertThat(prescribedExerciseRepository.findById(rxBeta.getId())).isPresent();
        assertThat(membershipRepository.findById(profBetaMembership.getId()))
                .isPresent()
                .get()
                .satisfies(m -> assertThat(m.isActive()).isTrue());

        // 10) Desativação do vínculo em Beta revoga acesso imediatamente (mesmo JWT), Alpha segue 200
        profMultiBetaMembership.deactivate(now);
        membershipRepository.saveAndFlush(profMultiBetaMembership);

        mockMvc.perform(
                        get("/api/v1/students")
                                .header("Authorization", profMultiAuth)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        beta.getId().toString()))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/dashboard/summary")
                                .header("Authorization", profMultiAuth)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        beta.getId().toString()))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/dashboard/summary")
                                .header("Authorization", profMultiAuth)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        alpha.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeStudentsCount").value(3));
    }

    private void assertCrossAcademyResourcesReturnNotFound(
            String auth,
            UUID academyHeader,
            UUID foreignStudentId,
            UUID ownPlanId,
            UUID ownDayId,
            UUID foreignPlanId,
            UUID foreignDayId,
            UUID foreignPrescribedId,
            UUID foreignExerciseId,
            UUID foreignSessionId,
            UUID foreignProfMembershipId)
            throws Exception {
        for (String url :
                new String[] {
                    "/api/v1/students/" + foreignStudentId,
                    "/api/v1/students/" + foreignStudentId + "/profile",
                    "/api/v1/students/" + foreignStudentId + "/workout-plans",
                    "/api/v1/students/" + foreignStudentId + "/workout-plans/current",
                    "/api/v1/students/" + foreignStudentId + "/workout-sessions",
                    "/api/v1/students/"
                            + foreignStudentId
                            + "/workout-sessions/"
                            + foreignSessionId,
                    "/api/v1/students/" + foreignStudentId + "/workout-sessions/frequency",
                    "/api/v1/students/"
                            + foreignStudentId
                            + "/workout-sessions/exercises/"
                            + SUPINO_ID
                            + "/progression",
                    "/api/v1/workout-plans/" + foreignPlanId,
                    "/api/v1/workout-plans/" + foreignPlanId + "/days",
                    "/api/v1/workout-plans/"
                            + foreignPlanId
                            + "/days/"
                            + foreignDayId
                            + "/exercises",
                    "/api/v1/workout-plans/"
                            + foreignPlanId
                            + "/days/"
                            + foreignDayId
                            + "/exercises/"
                            + foreignPrescribedId,
                    "/api/v1/exercises/" + foreignExerciseId,
                    "/api/v1/professionals/" + foreignProfMembershipId
                }) {
            var req = get(url).header("Authorization", auth);
            if (academyHeader != null) {
                req.header(
                        SecurityAuthorizationService.ACADEMY_ID_HEADER, academyHeader.toString());
            }
            mockMvc.perform(req).andExpect(status().isNotFound());
        }

        // Mutações cross-academy também retornam 404
        var putStudent =
                put("/api/v1/students/" + foreignStudentId)
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Invadido\"}");
        var deactivateExercise =
                patch("/api/v1/exercises/" + foreignExerciseId + "/deactivate")
                        .header("Authorization", auth);
        var deleteRx =
                delete(
                                "/api/v1/workout-plans/{planId}/days/{dayId}/exercises/{rxId}",
                                foreignPlanId,
                                foreignDayId,
                                foreignPrescribedId)
                        .header("Authorization", auth);
        var archivePlan =
                patch("/api/v1/workout-plans/" + foreignPlanId + "/archive")
                        .header("Authorization", auth);
        var putProf =
                put("/api/v1/professionals/" + foreignProfMembershipId)
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Prof Invadido\"}");
        var deactivateProf =
                patch("/api/v1/professionals/" + foreignProfMembershipId + "/deactivate")
                        .header("Authorization", auth);
        var addForeignExerciseToOwnDay =
                post("/api/v1/workout-plans/{planId}/days/{dayId}/exercises", ownPlanId, ownDayId)
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                "{\"exerciseId\":\""
                                        + foreignExerciseId
                                        + "\",\"sets\":3,\"reps\":\"10\"}");
        var duplicateToForeignStudent =
                post("/api/v1/workout-plans/{planId}/duplicate", ownPlanId)
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetStudentId\":\"" + foreignStudentId + "\"}");
        if (academyHeader != null) {
            for (var req :
                    new org.springframework.test.web.servlet.request
                                    .MockHttpServletRequestBuilder[] {
                        putStudent,
                        deactivateExercise,
                        deleteRx,
                        archivePlan,
                        putProf,
                        deactivateProf,
                        addForeignExerciseToOwnDay,
                        duplicateToForeignStudent
                    }) {
                req.header(
                        SecurityAuthorizationService.ACADEMY_ID_HEADER, academyHeader.toString());
            }
        }
        mockMvc.perform(putStudent).andExpect(status().isNotFound());
        mockMvc.perform(deactivateExercise).andExpect(status().isNotFound());
        mockMvc.perform(deleteRx).andExpect(status().isNotFound());
        mockMvc.perform(archivePlan).andExpect(status().isNotFound());
        mockMvc.perform(putProf).andExpect(status().isNotFound());
        mockMvc.perform(deactivateProf).andExpect(status().isNotFound());
        mockMvc.perform(addForeignExerciseToOwnDay).andExpect(status().isNotFound());
        mockMvc.perform(duplicateToForeignStudent).andExpect(status().isNotFound());
    }

    private void assertAcademyListingsIsolated(
            String auth,
            UUID academyHeader,
            String ownAcademyName,
            int expectedStudentsTotal,
            int expectedWithoutPlanCount,
            int expectedReviewCount,
            String ownStudentName,
            String foreignStudentName,
            String ownInactiveStudentName,
            String foreignInactiveStudentName,
            String ownExerciseName,
            String foreignExerciseName,
            String ownPlanTitle,
            String foreignPlanTitle,
            String ownProfName,
            String foreignProfName)
            throws Exception {
        for (String[] check :
                new String[][] {
                    {"/api/v1/students", ownStudentName, foreignStudentName},
                    {"/api/v1/dashboard/students-overview", ownStudentName, foreignStudentName},
                    {"/api/v1/dashboard/recent-activity", ownStudentName, foreignStudentName},
                    {"/api/v1/dashboard/pending-reviews", ownPlanTitle, foreignPlanTitle},
                    {"/api/v1/workout-plans/review-alerts", ownPlanTitle, foreignPlanTitle},
                    {
                        "/api/v1/workout-sessions/inactive-students",
                        ownInactiveStudentName,
                        foreignInactiveStudentName
                    },
                    {"/api/v1/exercises?origin=CUSTOM", ownExerciseName, foreignExerciseName},
                    {"/api/v1/professionals", ownProfName, foreignProfName}
                }) {
            var req = get(check[0]).header("Authorization", auth);
            if (academyHeader != null) {
                req.header(
                        SecurityAuthorizationService.ACADEMY_ID_HEADER, academyHeader.toString());
            }
            String body =
                    mockMvc.perform(req)
                            .andExpect(status().isOk())
                            .andReturn()
                            .getResponse()
                            .getContentAsString();
            assertThat(body).as("Endpoint %s should include %s", check[0], check[1]).contains(check[1]);
            assertThat(body)
                    .as("Endpoint %s must exclude %s", check[0], check[2])
                    .doesNotContain(check[2]);
        }

        var overviewReq = get("/api/v1/academy/overview").header("Authorization", auth);
        var summaryReq = get("/api/v1/dashboard/summary").header("Authorization", auth);
        var quickActionsReq = get("/api/v1/dashboard/quick-actions").header("Authorization", auth);
        if (academyHeader != null) {
            overviewReq.header(
                    SecurityAuthorizationService.ACADEMY_ID_HEADER, academyHeader.toString());
            summaryReq.header(
                    SecurityAuthorizationService.ACADEMY_ID_HEADER, academyHeader.toString());
            quickActionsReq.header(
                    SecurityAuthorizationService.ACADEMY_ID_HEADER, academyHeader.toString());
        }
        mockMvc.perform(overviewReq)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.academy.name").value(ownAcademyName))
                .andExpect(jsonPath("$.students.total").value(expectedStudentsTotal));
        mockMvc.perform(summaryReq)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeStudentsCount").value(expectedStudentsTotal))
                .andExpect(jsonPath("$.plansNeedingReviewCount").value(expectedReviewCount));
        mockMvc.perform(quickActionsReq)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[3].id").value("VIEW_STUDENTS_WITHOUT_PLAN"))
                .andExpect(jsonPath("$.items[3].badgeCount").value(expectedWithoutPlanCount))
                .andExpect(jsonPath("$.items[4].id").value("REVIEW_PENDING_PLANS"))
                .andExpect(jsonPath("$.items[4].badgeCount").value(expectedReviewCount))
                .andExpect(jsonPath("$.items[5].id").value("VIEW_RECENT_ACTIVITY"))
                .andExpect(jsonPath("$.items[5].badgeCount").value(1));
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
            LocalDate startsOn,
            LocalDate endsOn,
            Instant createdAt) {
        WorkoutPlan plan =
                WorkoutPlan.createDraft(
                        academy.getId(),
                        student.getId(),
                        creator.getId(),
                        null,
                        title,
                        null,
                        null,
                        startsOn,
                        endsOn,
                        createdAt);
        plan.release(createdAt);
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
