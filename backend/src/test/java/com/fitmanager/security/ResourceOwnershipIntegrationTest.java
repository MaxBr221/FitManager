package com.fitmanager.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitmanager.academy.Academy;
import com.fitmanager.academy.AcademyRepository;
import com.fitmanager.assessment.Assessment;
import com.fitmanager.assessment.AssessmentRepository;
import com.fitmanager.assessment.BodyMeasurements;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.execution.ExecutedExercise;
import com.fitmanager.execution.ExecutedExerciseRepository;
import com.fitmanager.execution.ExecutedExerciseStatus;
import com.fitmanager.execution.ExecutedSet;
import com.fitmanager.execution.ExecutedSetRepository;
import com.fitmanager.execution.WorkoutSession;
import com.fitmanager.execution.WorkoutSessionRepository;
import com.fitmanager.execution.WorkoutSessionStatus;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserRepository;
import com.fitmanager.notification.Notification;
import com.fitmanager.notification.NotificationRepository;
import com.fitmanager.notification.NotificationService;
import com.fitmanager.notification.Reminder;
import com.fitmanager.notification.ReminderRepository;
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
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Set;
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
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Matriz de propriedade horizontal (BOLA/IDOR intra-academia) e integridade de cadeia pai-filho
 * entre recursos pertencentes à mesma academia (SEG-02).
 */
@IntegrationTest
class ResourceOwnershipIntegrationTest {

    private static final String PASSWORD = "Seg02!Password";
    private static final UUID SUPINO_ID = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final ZoneId SAO_PAULO = ZoneId.of("America/Sao_Paulo");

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
    @Autowired private AssessmentRepository assessmentRepository;
    @Autowired private NotificationService notificationService;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private ReminderRepository reminderRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private Clock clock;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        TestDatabaseCleaner.cleanPreservingSeededStandardLibrary(jdbcTemplate);
    }

    @Test
    void enforcesHorizontalOwnershipAndParentChildHierarchyWithinSameAcademy() throws Exception {
        Instant now = Instant.now(clock).truncatedTo(ChronoUnit.SECONDS).minusSeconds(60);
        LocalDate todayUtc = LocalDate.now(clock.withZone(ZoneOffset.UTC));

        Academy academy = academyRepository.saveAndFlush(Academy.create("Academia SEG02"));
        User prof = createUser("prof.seg02@fitmanager.local");
        User userA = createUser("aluno.a.seg02@fitmanager.local");
        User userB = createUser("aluno.b.seg02@fitmanager.local");

        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(prof, academy, MembershipRole.PROFESSIONAL));
        UserAcademyMembership memA =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(userA, academy, MembershipRole.STUDENT));
        UserAcademyMembership memB =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(userB, academy, MembershipRole.STUDENT));

        Student studentA =
                studentRepository.saveAndFlush(
                        Student.register(
                                academy.getId(),
                                memA.getId(),
                                userA.getId(),
                                "Aluno A",
                                userA.getEmail(),
                                null,
                                now));
        Student studentB =
                studentRepository.saveAndFlush(
                        Student.register(
                                academy.getId(),
                                memB.getId(),
                                userB.getId(),
                                "Aluno B",
                                userB.getEmail(),
                                null,
                                now));

        WorkoutPlan planA = createReleasedPlan(academy.getId(), studentA.getId(), prof.getId(), "A", todayUtc, now);
        WorkoutDay dayA =
                workoutDayRepository.saveAndFlush(
                        WorkoutDay.create(academy.getId(), planA.getId(), "A", "Peito", 1, null, now));
        prescribedExerciseRepository.saveAndFlush(
                PrescribedExercise.create(
                        academy.getId(), dayA.getId(), SUPINO_ID, 1, 3, "10", null, 60, null, now));

        WorkoutPlan planB = createReleasedPlan(academy.getId(), studentB.getId(), prof.getId(), "B", todayUtc, now);
        WorkoutDay dayB =
                workoutDayRepository.saveAndFlush(
                        WorkoutDay.create(academy.getId(), planB.getId(), "B", "Costas", 1, null, now));
        PrescribedExercise prescExB =
                prescribedExerciseRepository.saveAndFlush(
                        PrescribedExercise.create(
                                academy.getId(), dayB.getId(), SUPINO_ID, 1, 4, "8", null, 90, null, now));

        WorkoutSession sessionA =
                workoutSessionRepository.saveAndFlush(
                        WorkoutSession.start(
                                academy.getId(), studentA.getId(), planA.getId(), dayA.getId(), null, now));
        ExecutedExercise exA =
                executedExerciseRepository.saveAndFlush(
                        ExecutedExercise.createUnprescribed(
                                academy.getId(), sessionA.getId(), SUPINO_ID, 1, null, now));
        executedSetRepository.saveAndFlush(
                ExecutedSet.create(academy.getId(), exA.getId(), 1, 10, new BigDecimal("50.00"), true, null, now));

        WorkoutSession sessionB =
                workoutSessionRepository.saveAndFlush(
                        WorkoutSession.start(
                                academy.getId(), studentB.getId(), planB.getId(), dayB.getId(), null, now));
        ExecutedExercise exB =
                executedExerciseRepository.saveAndFlush(
                        ExecutedExercise.createUnprescribed(
                                academy.getId(), sessionB.getId(), SUPINO_ID, 1, null, now));
        ExecutedSet setB =
                executedSetRepository.saveAndFlush(
                        ExecutedSet.create(academy.getId(), exB.getId(), 1, 8, new BigDecimal("80.00"), true, null, now));

        Assessment assessmentA =
                assessmentRepository.saveAndFlush(
                        Assessment.create(
                                academy.getId(),
                                studentA.getId(),
                                prof.getId(),
                                todayUtc,
                                new BigDecimal("70.00"),
                                new BigDecimal("175.00"),
                                null,
                                BodyMeasurements.empty(),
                                null,
                                now));
        Assessment assessmentB =
                assessmentRepository.saveAndFlush(
                        Assessment.create(
                                academy.getId(),
                                studentB.getId(),
                                prof.getId(),
                                todayUtc,
                                new BigDecimal("85.00"),
                                new BigDecimal("182.00"),
                                null,
                                BodyMeasurements.empty(),
                                null,
                                now));

        Notification notifB =
                transactionTemplate.execute(
                        status ->
                                notificationService.notifyWorkoutPlanReleased(
                                        academy.getId(),
                                        userB.getId(),
                                        planB.getId(),
                                        "Plano B",
                                        now));
        assertThat(notifB).isNotNull();
        Reminder reminderB =
                reminderRepository.saveAndFlush(
                        Reminder.create(
                                academy.getId(),
                                userB.getId(),
                                "Lembrete B",
                                "Msg B",
                                Set.of(DayOfWeek.MONDAY),
                                LocalTime.of(8, 0),
                                SAO_PAULO,
                                false,
                                now));

        String tokenA = login(userA.getEmail());
        String profToken = login(prof.getEmail());

        // 1. Aluno A tentando acessar/mutar recursos de Aluno B na MESMA academia -> 404
        mockMvc.perform(
                        get("/api/v1/students/me/workout-plan/days/{dayId}/exercises", dayB.getId())
                                .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        post("/api/v1/workout-sessions")
                                .header("Authorization", "Bearer " + tokenA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"workoutDayId\":\"" + dayB.getId() + "\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        get("/api/v1/workout-sessions/{sessionId}", sessionB.getId())
                                .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        patch("/api/v1/workout-sessions/{sessionId}/complete", sessionB.getId())
                                .header("Authorization", "Bearer " + tokenA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        patch("/api/v1/workout-sessions/{sessionId}/cancel", sessionB.getId())
                                .header("Authorization", "Bearer " + tokenA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isNotFound());

        // IDOR de cadeia pai-filho: sessionB/exB/setB -> 404
        mockMvc.perform(
                        post("/api/v1/workout-sessions/{sessionId}/exercises", sessionB.getId())
                                .header("Authorization", "Bearer " + tokenA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"exerciseId\":\"" + SUPINO_ID + "\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        patch(
                                        "/api/v1/workout-sessions/{sessionId}/exercises/{exId}",
                                        sessionA.getId(),
                                        exB.getId())
                                .header("Authorization", "Bearer " + tokenA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        delete(
                                        "/api/v1/workout-sessions/{sessionId}/exercises/{exId}",
                                        sessionA.getId(),
                                        exB.getId())
                                .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        post(
                                        "/api/v1/workout-sessions/{sessionId}/exercises/{exId}/sets",
                                        sessionA.getId(),
                                        exB.getId())
                                .header("Authorization", "Bearer " + tokenA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"performedReps\":10,\"performedLoadKg\":10,\"completed\":true}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        put(
                                        "/api/v1/workout-sessions/{sessionId}/exercises/{exId}/sets/{setId}",
                                        sessionA.getId(),
                                        exA.getId(),
                                        setB.getId())
                                .header("Authorization", "Bearer " + tokenA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"performedReps\":1,\"performedLoadKg\":1,\"completed\":false}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        delete(
                                        "/api/v1/workout-sessions/{sessionId}/exercises/{exId}/sets/{setId}",
                                        sessionA.getId(),
                                        exA.getId(),
                                        setB.getId())
                                .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isNotFound());

        // Avaliação comparativa própria do aluno não aceita assessmentId de Aluno B -> 404
        mockMvc.perform(
                        get("/api/v1/students/me/assessments/comparison")
                                .param("baseId", assessmentB.getId().toString())
                                .param("targetId", assessmentA.getId().toString())
                                .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isNotFound());

        // Notificação e lembrete de Aluno B -> isolados nas listagens e 404 nas mutações
        mockMvc.perform(get("/api/v1/notifications").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.totalElements").value(0));
        mockMvc.perform(
                        get("/api/v1/notifications/unread-count")
                                .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.unreadCount").value(0));
        mockMvc.perform(
                        patch("/api/v1/notifications/read-all")
                                .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isNoContent());
        mockMvc.perform(
                        patch("/api/v1/notifications/{id}/read", notifB.getId())
                                .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/reminders").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.length()").value(0));
        mockMvc.perform(
                        put("/api/v1/reminders/{id}", reminderB.getId())
                                .header("Authorization", "Bearer " + tokenA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "title": "Hack",
                                          "message": "Hack",
                                          "daysOfWeek": ["FRIDAY"],
                                          "timeOfDay": "12:00",
                                          "timezone": "UTC",
                                          "sendEmail": true
                                        }
                                        """))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        patch("/api/v1/reminders/{id}/toggle", reminderB.getId())
                                .header("Authorization", "Bearer " + tokenA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"enabled\":false}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        delete("/api/v1/reminders/{id}", reminderB.getId())
                                .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isNotFound());

        // 2. Tampering pai-filho pelo profissional dentro da mesma academia -> 404
        mockMvc.perform(
                        get(
                                        "/api/v1/workout-plans/{planId}/days/{dayId}/exercises",
                                        planA.getId(),
                                        dayB.getId())
                                .header("Authorization", "Bearer " + profToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        get(
                                        "/api/v1/workout-plans/{planId}/days/{dayId}/exercises/{rxId}",
                                        planA.getId(),
                                        dayA.getId(),
                                        prescExB.getId())
                                .header("Authorization", "Bearer " + profToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        put(
                                        "/api/v1/workout-plans/{planId}/days/{dayId}",
                                        planA.getId(),
                                        dayB.getId())
                                .header("Authorization", "Bearer " + profToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"code\":\"X\",\"title\":\"Hack\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        delete(
                                        "/api/v1/workout-plans/{planId}/days/{dayId}",
                                        planA.getId(),
                                        dayB.getId())
                                .header("Authorization", "Bearer " + profToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        get(
                                        "/api/v1/students/{studentId}/workout-sessions/{sessionId}",
                                        studentA.getId(),
                                        sessionB.getId())
                                .header("Authorization", "Bearer " + profToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        get(
                                        "/api/v1/students/{studentId}/assessments/comparison",
                                        studentA.getId())
                                .param("baseId", assessmentB.getId().toString())
                                .param("targetId", assessmentA.getId().toString())
                                .header("Authorization", "Bearer " + profToken))
                .andExpect(status().isNotFound());

        // Controles: estado de Aluno B completamente intacto e Aluno A acessa o próprio dia
        mockMvc.perform(
                        get("/api/v1/students/me/workout-plan/days/{dayId}/exercises", dayA.getId())
                                .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk());

        WorkoutSession reloadedSessionB =
                workoutSessionRepository.findById(sessionB.getId()).orElseThrow();
        assertThat(reloadedSessionB.getStatus()).isEqualTo(WorkoutSessionStatus.IN_PROGRESS);
        assertThat(reloadedSessionB.getCompletedAt()).isNull();
        assertThat(reloadedSessionB.getCancelledAt()).isNull();

        ExecutedExercise reloadedExB =
                executedExerciseRepository.findById(exB.getId()).orElseThrow();
        assertThat(reloadedExB.getStatus()).isEqualTo(ExecutedExerciseStatus.PENDING);

        ExecutedSet reloadedSetB = executedSetRepository.findById(setB.getId()).orElseThrow();
        assertThat(reloadedSetB.getPerformedLoadKg()).isEqualByComparingTo("80.00");
        assertThat(reloadedSetB.getPerformedReps()).isEqualTo(8);
        assertThat(reloadedSetB.isCompleted()).isTrue();

        assertThat(notificationRepository.findById(notifB.getId()).orElseThrow().isRead())
                .isFalse();

        Reminder reloadedReminderB = reminderRepository.findById(reminderB.getId()).orElseThrow();
        assertThat(reloadedReminderB.isEnabled()).isTrue();
        assertThat(reloadedReminderB.getTitle()).isEqualTo("Lembrete B");
        assertThat(reloadedReminderB.getMessage()).isEqualTo("Msg B");
        assertThat(reloadedReminderB.getDaysOfWeek()).containsExactly(DayOfWeek.MONDAY);
        assertThat(reloadedReminderB.getTimeOfDay()).isEqualTo(LocalTime.of(8, 0));
        assertThat(reloadedReminderB.getTimezone()).isEqualTo("America/Sao_Paulo");
        assertThat(reloadedReminderB.isSendEmail()).isFalse();
    }

    private WorkoutPlan createReleasedPlan(
            UUID academyId,
            UUID studentId,
            UUID authorUserId,
            String label,
            LocalDate todayUtc,
            Instant now) {
        WorkoutPlan plan =
                WorkoutPlan.createDraft(
                        academyId,
                        studentId,
                        authorUserId,
                        null,
                        "Ficha " + label,
                        "Hipertrofia",
                        null,
                        todayUtc.minusDays(1),
                        todayUtc.plusDays(30),
                        now);
        plan.release(now);
        return workoutPlanRepository.saveAndFlush(plan);
    }

    private User createUser(String email) {
        return userRepository.saveAndFlush(
                User.createActive(
                        "Usuário SEG02", email, passwordEncoder.encode(PASSWORD), false));
    }

    private String login(String email) throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                { "email": "%s", "password": "%s" }
                                                """
                                                        .formatted(email, PASSWORD)))
                        .andExpect(status().isOk())
                        .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("accessToken")
                .asText();
    }
}
