package com.fitmanager.dashboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitmanager.academy.Academy;
import com.fitmanager.academy.AcademyRepository;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.execution.WorkoutSession;
import com.fitmanager.execution.WorkoutSessionRepository;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserRepository;
import com.fitmanager.security.SecurityAuthorizationService;
import com.fitmanager.student.Student;
import com.fitmanager.student.StudentRepository;
import com.fitmanager.support.IntegrationTest;
import com.fitmanager.support.TestDatabaseCleaner;
import com.fitmanager.workout.WorkoutPlan;
import com.fitmanager.workout.WorkoutPlanRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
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
class DashboardQuickActionsIntegrationTest {

    private static final String PASSWORD = "QuickActions!2026";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AcademyRepository academyRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserAcademyMembershipRepository membershipRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private WorkoutPlanRepository workoutPlanRepository;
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
    void returnsQuickActionsWithLiveAcademyCountsAndTenantIsolation() throws Exception {
        Instant now = Instant.now(clock);
        LocalDate todayUtc = LocalDate.now(clock.withZone(ZoneOffset.UTC));

        Academy alpha = academyRepository.saveAndFlush(Academy.create("Academia Quick Alpha"));
        Academy beta = academyRepository.saveAndFlush(Academy.create("Academia Quick Beta"));

        User profAlpha = createActiveUser("Prof Alpha", "prof@quick.com", false);
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(profAlpha, alpha, MembershipRole.PROFESSIONAL));
        createActiveUser("Admin Plataforma", "admin@quick.com", true);

        // 1) Aluna ativa com ficha RELEASED expirada (conta como plansNeedingReviewCount = 1, não sem ficha)
        StudentFixture ana =
                createActiveStudent(alpha, "Ana Com Ficha", "ana@quick.com", now.minus(Duration.ofDays(30)));
        WorkoutPlan expiredPlan =
                WorkoutPlan.createDraft(
                        alpha.getId(),
                        ana.student().getId(),
                        profAlpha.getId(),
                        null,
                        "Ficha Expirada",
                        null,
                        null,
                        todayUtc.minusDays(40),
                        todayUtc.minusDays(1),
                        now.minus(Duration.ofDays(40)));
        expiredPlan.release(now.minus(Duration.ofDays(40)));
        workoutPlanRepository.saveAndFlush(expiredPlan);

        // 2) Aluno ativo sem ficha (sem plano)
        createActiveStudent(alpha, "Carlos Sem Ficha", "carlos@quick.com", now.minus(Duration.ofDays(10)));

        // 3) Aluno pendente de ativação (vínculo ativo, sem ficha) -> pendingActivationCount = 1, sem ficha = 2
        createPendingStudent(alpha, "Diana Pendente", "diana@quick.com", now.minus(Duration.ofDays(2)));

        // 4) Aluno desativado com sessão recente (1 dia atrás) -> não entra em sem ficha, mas sessão conta em recentActivity
        StudentFixture bruno =
                createActiveStudent(alpha, "Bruno Desativado", "bruno@quick.com", now.minus(Duration.ofDays(30)));
        Instant tRecent1 = now.minus(Duration.ofDays(1));
        WorkoutSession sBruno =
                WorkoutSession.start(alpha.getId(), bruno.student().getId(), null, null, null, tRecent1);
        sBruno.cancel(tRecent1.plusSeconds(120));
        workoutSessionRepository.saveAndFlush(sBruno);
        bruno.membership().deactivate(now.minusSeconds(300));
        membershipRepository.saveAndFlush(bruno.membership());

        // 5) Sessão recente de Ana (2 horas atrás) + sessão antiga de Ana (15 dias atrás, excluída da janela 7d)
        WorkoutSession sAnaRecent =
                WorkoutSession.start(
                        alpha.getId(),
                        ana.student().getId(),
                        null,
                        null,
                        null,
                        now.minus(Duration.ofHours(2)));
        sAnaRecent.complete(now.minus(Duration.ofHours(1)));
        workoutSessionRepository.saveAndFlush(sAnaRecent);
        WorkoutSession sAnaOld =
                WorkoutSession.start(
                        alpha.getId(),
                        ana.student().getId(),
                        null,
                        null,
                        null,
                        now.minus(Duration.ofDays(15)));
        sAnaOld.complete(now.minus(Duration.ofDays(15)).plusSeconds(1800));
        workoutSessionRepository.saveAndFlush(sAnaOld);

        // 6) Dados em Beta (devem ser ignorados)
        StudentFixture betaStudent =
                createActiveStudent(beta, "Eva Beta", "eva@quick.com", now.minus(Duration.ofDays(10)));
        createPendingStudent(beta, "Fábio Beta", "fabio@quick.com", now.minus(Duration.ofDays(1)));
        WorkoutSession sBeta =
                WorkoutSession.start(
                        beta.getId(),
                        betaStudent.student().getId(),
                        null,
                        null,
                        null,
                        now.minus(Duration.ofHours(1)));
        sBeta.complete(now.minusSeconds(1800));
        workoutSessionRepository.saveAndFlush(sBeta);

        String profAuth = "Bearer " + loginAndExtractToken("prof@quick.com");
        String studentAuth = "Bearer " + loginAndExtractToken("ana@quick.com");
        String adminAuth = "Bearer " + loginAndExtractToken("admin@quick.com");

        MvcResult result =
                mockMvc.perform(
                                get("/api/v1/dashboard/quick-actions")
                                        .header("Authorization", profAuth))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.generatedAt").value(Matchers.notNullValue()))
                        .andExpect(jsonPath("$.items.length()").value(6))
                        .andExpect(jsonPath("$.items[0].id").value("CREATE_STUDENT"))
                        .andExpect(jsonPath("$.items[0].apiMethod").value("POST"))
                        .andExpect(jsonPath("$.items[0].apiPath").value("/api/v1/students"))
                        .andExpect(jsonPath("$.items[0].enabled").value(true))
                        .andExpect(jsonPath("$.items[0].badgeCount").value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.items[1].id").value("CREATE_CUSTOM_EXERCISE"))
                        .andExpect(jsonPath("$.items[1].apiMethod").value("POST"))
                        .andExpect(jsonPath("$.items[1].apiPath").value("/api/v1/exercises"))
                        .andExpect(jsonPath("$.items[1].badgeCount").value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.items[2].id").value("VIEW_PENDING_ACTIVATIONS"))
                        .andExpect(jsonPath("$.items[2].apiMethod").value("GET"))
                        .andExpect(
                                jsonPath("$.items[2].apiPath")
                                        .value(
                                                "/api/v1/students?active=true"
                                                        + "&userStatus=PENDING_ACTIVATION"))
                        .andExpect(jsonPath("$.items[2].enabled").value(true))
                        .andExpect(jsonPath("$.items[2].badgeCount").value(1))
                        .andExpect(jsonPath("$.items[3].id").value("VIEW_STUDENTS_WITHOUT_PLAN"))
                        .andExpect(jsonPath("$.items[3].apiMethod").value("GET"))
                        .andExpect(
                                jsonPath("$.items[3].apiPath")
                                        .value(
                                                "/api/v1/dashboard/students-overview?active=true"
                                                        + "&planState=WITHOUT_RELEASED"))
                        .andExpect(jsonPath("$.items[3].enabled").value(true))
                        .andExpect(jsonPath("$.items[3].badgeCount").value(2))
                        .andExpect(jsonPath("$.items[4].id").value("REVIEW_PENDING_PLANS"))
                        .andExpect(jsonPath("$.items[4].apiMethod").value("GET"))
                        .andExpect(
                                jsonPath("$.items[4].apiPath")
                                        .value("/api/v1/dashboard/pending-reviews"))
                        .andExpect(jsonPath("$.items[4].enabled").value(true))
                        .andExpect(jsonPath("$.items[4].badgeCount").value(1))
                        .andExpect(jsonPath("$.items[5].id").value("VIEW_RECENT_ACTIVITY"))
                        .andExpect(jsonPath("$.items[5].apiMethod").value("GET"))
                        .andExpect(
                                jsonPath("$.items[5].apiPath")
                                        .value("/api/v1/dashboard/recent-activity?days=7"))
                        .andExpect(jsonPath("$.items[5].enabled").value(true))
                        .andExpect(jsonPath("$.items[5].badgeCount").value(2))
                        .andReturn();
        assertThat(result.getResponse().getContentAsString()).doesNotContain("academyId");

        // Isolamento cross-academy e controle de papéis (401/403)
        mockMvc.perform(
                        get("/api/v1/dashboard/quick-actions")
                                .header("Authorization", profAuth)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        beta.getId().toString()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/dashboard/quick-actions"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        get("/api/v1/dashboard/quick-actions")
                                .header("Authorization", studentAuth))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/dashboard/quick-actions")
                                .header("Authorization", adminAuth))
                .andExpect(status().isForbidden());
    }

    private record StudentFixture(Student student, UserAcademyMembership membership) {}

    private User createActiveUser(String name, String email, boolean platformAdmin) {
        return userRepository.saveAndFlush(
                User.createActive(name, email, passwordEncoder.encode(PASSWORD), platformAdmin));
    }

    private StudentFixture createActiveStudent(
            Academy academy, String name, String email, Instant registeredAt) {
        User user = createActiveUser(name, email, false);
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
                                registeredAt));
        return new StudentFixture(student, membership);
    }

    private void createPendingStudent(
            Academy academy, String name, String email, Instant registeredAt) {
        User user = userRepository.saveAndFlush(User.createPendingActivation(name, email, false));
        UserAcademyMembership membership =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(user, academy, MembershipRole.STUDENT));
        studentRepository.saveAndFlush(
                Student.register(
                        academy.getId(),
                        membership.getId(),
                        user.getId(),
                        name,
                        email,
                        null,
                        registeredAt));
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
