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
import com.fitmanager.assessment.Assessment;
import com.fitmanager.assessment.AssessmentRepository;
import com.fitmanager.assessment.BodyMeasurements;
import com.fitmanager.common.tenancy.MembershipRole;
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
 * Complementa {@code ProfessionalAcademyIsolationIntegrationTest} ({@code AUT-08}) e {@code
 * StudentDataIsolationIntegrationTest} ({@code AUT-07}) cobrindo isolamento cross-academy em
 * avaliações físicas ({@code AVA}), notificações internas ({@code NOT-02}) e lembretes
 * configuráveis ({@code NOT-04}), além de alternância multi-academia via {@code X-Academy-Id} e
 * separação de {@code PLATFORM_ADMIN} (SAAS-03, ADR-0001).
 */
@IntegrationTest
class CrossAcademyDataIsolationIntegrationTest {

    private static final String PASSWORD = "CrossIso!2026";
    private static final ZoneId SAO_PAULO = ZoneId.of("America/Sao_Paulo");

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AcademyRepository academyRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserAcademyMembershipRepository membershipRepository;
    @Autowired private StudentRepository studentRepository;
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
    void preventsCrossAcademyAccessAcrossAssessmentsNotificationsAndReminders() throws Exception {
        Instant now = Instant.now(clock).truncatedTo(ChronoUnit.SECONDS).minusSeconds(60);
        LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));

        Academy alpha = academyRepository.saveAndFlush(Academy.create("Academia Alpha SAAS03"));
        Academy beta = academyRepository.saveAndFlush(Academy.create("Academia Beta SAAS03"));

        User profAlpha = createUser("prof.alpha.saas03@fitmanager.local", false);
        User profBeta = createUser("prof.beta.saas03@fitmanager.local", false);
        User studentAlphaUser = createUser("aluno.alpha.saas03@fitmanager.local", false);
        User studentBetaUser = createUser("aluno.beta.saas03@fitmanager.local", false);
        User multiUser = createUser("multi.saas03@fitmanager.local", false);
        User adminUser = createUser("admin.saas03@fitmanager.local", true);

        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(profAlpha, alpha, MembershipRole.PROFESSIONAL));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(profBeta, beta, MembershipRole.PROFESSIONAL));
        UserAcademyMembership memAlpha =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(
                                studentAlphaUser, alpha, MembershipRole.STUDENT));
        UserAcademyMembership memBeta =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(studentBetaUser, beta, MembershipRole.STUDENT));
        UserAcademyMembership memMultiAlpha =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(multiUser, alpha, MembershipRole.STUDENT));
        UserAcademyMembership memMultiBeta =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(multiUser, beta, MembershipRole.STUDENT));

        Student studentAlpha =
                studentRepository.saveAndFlush(
                        Student.register(
                                alpha.getId(),
                                memAlpha.getId(),
                                studentAlphaUser.getId(),
                                "Aluno Alpha",
                                studentAlphaUser.getEmail(),
                                null,
                                now));
        Student studentBeta =
                studentRepository.saveAndFlush(
                        Student.register(
                                beta.getId(),
                                memBeta.getId(),
                                studentBetaUser.getId(),
                                "Aluno Beta",
                                studentBetaUser.getEmail(),
                                null,
                                now));
        Student multiAlphaStudent =
                studentRepository.saveAndFlush(
                        Student.register(
                                alpha.getId(),
                                memMultiAlpha.getId(),
                                multiUser.getId(),
                                "Multi Alpha",
                                multiUser.getEmail(),
                                null,
                                now));
        Student multiBetaStudent =
                studentRepository.saveAndFlush(
                        Student.register(
                                beta.getId(),
                                memMultiBeta.getId(),
                                multiUser.getId(),
                                "Multi Beta",
                                multiUser.getEmail(),
                                null,
                                now));

        Assessment assessmentAlpha =
                assessmentRepository.saveAndFlush(
                        Assessment.create(
                                alpha.getId(),
                                studentAlpha.getId(),
                                profAlpha.getId(),
                                today,
                                new BigDecimal("70.00"),
                                new BigDecimal("175.00"),
                                new BigDecimal("18.00"),
                                BodyMeasurements.empty(),
                                "Obs Alpha",
                                now));
        Assessment assessmentBeta =
                assessmentRepository.saveAndFlush(
                        Assessment.create(
                                beta.getId(),
                                studentBeta.getId(),
                                profBeta.getId(),
                                today,
                                new BigDecimal("82.00"),
                                new BigDecimal("180.00"),
                                new BigDecimal("15.00"),
                                BodyMeasurements.empty(),
                                "Obs Beta Confidencial",
                                now));
        assessmentRepository.saveAndFlush(
                Assessment.create(
                        alpha.getId(),
                        multiAlphaStudent.getId(),
                        profAlpha.getId(),
                        today,
                        new BigDecimal("65.00"),
                        new BigDecimal("170.00"),
                        null,
                        BodyMeasurements.empty(),
                        null,
                        now));
        assessmentRepository.saveAndFlush(
                Assessment.create(
                        beta.getId(),
                        multiBetaStudent.getId(),
                        profBeta.getId(),
                        today,
                        new BigDecimal("68.00"),
                        new BigDecimal("170.00"),
                        null,
                        BodyMeasurements.empty(),
                        null,
                        now));

        Notification[] notifs = new Notification[4];
        transactionTemplate.executeWithoutResult(
                status -> {
                    notifs[0] =
                            notificationService.notifyWorkoutPlanReleased(
                                    alpha.getId(),
                                    studentAlphaUser.getId(),
                                    UUID.randomUUID(),
                                    "Plano Alpha",
                                    now);
                    notifs[1] =
                            notificationService.notifyWorkoutPlanReleased(
                                    beta.getId(),
                                    studentBetaUser.getId(),
                                    UUID.randomUUID(),
                                    "Plano Beta",
                                    now);
                    notifs[2] =
                            notificationService.notifyWorkoutPlanReleased(
                                    alpha.getId(),
                                    multiUser.getId(),
                                    UUID.randomUUID(),
                                    "Multi Alpha",
                                    now);
                    notifs[3] =
                            notificationService.notifyWorkoutPlanReleased(
                                    beta.getId(),
                                    multiUser.getId(),
                                    UUID.randomUUID(),
                                    "Multi Beta",
                                    now);
                });

        Reminder reminderAlpha =
                reminderRepository.saveAndFlush(
                        Reminder.create(
                                alpha.getId(),
                                studentAlphaUser.getId(),
                                "Lembrete Alpha",
                                "Msg Alpha",
                                Set.of(DayOfWeek.MONDAY),
                                LocalTime.of(8, 0),
                                SAO_PAULO,
                                false,
                                now));
        Reminder reminderBeta =
                reminderRepository.saveAndFlush(
                        Reminder.create(
                                beta.getId(),
                                studentBetaUser.getId(),
                                "Lembrete Beta",
                                "Msg Beta",
                                Set.of(DayOfWeek.TUESDAY),
                                LocalTime.of(9, 0),
                                SAO_PAULO,
                                false,
                                now));
        Reminder reminderMultiAlpha =
                reminderRepository.saveAndFlush(
                        Reminder.create(
                                alpha.getId(),
                                multiUser.getId(),
                                "Lembrete Multi Alpha",
                                "Msg MA",
                                Set.of(DayOfWeek.WEDNESDAY),
                                LocalTime.of(10, 0),
                                SAO_PAULO,
                                false,
                                now));
        Reminder reminderMultiBeta =
                reminderRepository.saveAndFlush(
                        Reminder.create(
                                beta.getId(),
                                multiUser.getId(),
                                "Lembrete Multi Beta",
                                "Msg MB",
                                Set.of(DayOfWeek.THURSDAY),
                                LocalTime.of(11, 0),
                                SAO_PAULO,
                                false,
                                now));

        String profAlphaToken = login(profAlpha.getEmail());
        String studentAlphaToken = login(studentAlphaUser.getEmail());
        String studentBetaToken = login(studentBetaUser.getEmail());
        String multiToken = login(multiUser.getEmail());
        String adminToken = login(adminUser.getEmail());

        // 1. Profissional Alpha tentando acessar/mutar avaliações de Beta -> 404 anti-enumeração
        mockMvc.perform(
                        get("/api/v1/students/{studentId}/assessments", studentBeta.getId())
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        get(
                                        "/api/v1/students/{studentId}/assessments/comparison",
                                        studentBeta.getId())
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        post("/api/v1/students/{studentId}/assessments", studentBeta.getId())
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "assessedOn": "%s",
                                          "weightKg": 80.0
                                        }
                                        """
                                                .formatted(today)))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        get("/api/v1/assessments/{id}", assessmentBeta.getId())
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        patch("/api/v1/assessments/{id}/biometrics", assessmentBeta.getId())
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"weightKg\": 90.0}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        patch("/api/v1/assessments/{id}/measurements", assessmentBeta.getId())
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"waistCm\": 85.0}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        patch("/api/v1/assessments/{id}/observations", assessmentBeta.getId())
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"observations\": \"Invasão\"}"))
                .andExpect(status().isNotFound());
        // Ataque de IDs mistos: profissional Alpha consulta próprio aluno com assessmentId de Beta
        mockMvc.perform(
                        get(
                                        "/api/v1/students/{studentId}/assessments/comparison",
                                        studentAlpha.getId())
                                .param("baseId", assessmentBeta.getId().toString())
                                .param("targetId", assessmentAlpha.getId().toString())
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isNotFound());
        // Controle: Alpha continua vendo sua própria avaliação
        mockMvc.perform(
                        get("/api/v1/assessments/{id}", assessmentAlpha.getId())
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(assessmentAlpha.getId().toString()));
        // Spoof de X-Academy-Id -> 403
        mockMvc.perform(
                        get("/api/v1/assessments/{id}", assessmentBeta.getId())
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .header("X-Academy-Id", beta.getId().toString()))
                .andExpect(status().isForbidden());

        // 2. Aluno Alpha tentando acessar/mutar notificações de Beta -> isolado e 404
        mockMvc.perform(
                        get("/api/v1/notifications/unread-count")
                                .header("Authorization", "Bearer " + studentAlphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(1));
        mockMvc.perform(
                        get("/api/v1/notifications")
                                .param("unreadOnly", "true")
                                .header("Authorization", "Bearer " + studentAlphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(notifs[0].getId().toString()));
        mockMvc.perform(
                        patch("/api/v1/notifications/{id}/read", notifs[1].getId())
                                .header("Authorization", "Bearer " + studentAlphaToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        patch("/api/v1/notifications/{id}/read", notifs[1].getId())
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        patch("/api/v1/notifications/read-all")
                                .header("Authorization", "Bearer " + studentAlphaToken))
                .andExpect(status().isNoContent());
        assertThat(notificationRepository.findById(notifs[0].getId()).orElseThrow().isRead())
                .isTrue();
        assertThat(notificationRepository.findById(notifs[1].getId()).orElseThrow().isRead())
                .isFalse();
        mockMvc.perform(
                        get("/api/v1/notifications")
                                .header("Authorization", "Bearer " + studentAlphaToken)
                                .header("X-Academy-Id", beta.getId().toString()))
                .andExpect(status().isForbidden());

        // 3. Aluno Alpha tentando acessar/mutar lembretes de Beta -> isolado e 404
        mockMvc.perform(
                        get("/api/v1/reminders")
                                .header("Authorization", "Bearer " + studentAlphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(reminderAlpha.getId().toString()));
        mockMvc.perform(
                        post("/api/v1/reminders")
                                .header("Authorization", "Bearer " + studentAlphaToken)
                                .header("X-Academy-Id", beta.getId().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "title": "Spoof",
                                          "message": "Invasão",
                                          "daysOfWeek": ["MONDAY"],
                                          "timeOfDay": "07:00",
                                          "timezone": "America/Sao_Paulo",
                                          "sendEmail": false
                                        }
                                        """))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        put("/api/v1/reminders/{id}", reminderBeta.getId())
                                .header("Authorization", "Bearer " + studentAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "title": "Alterado",
                                          "message": "Invasão",
                                          "daysOfWeek": ["FRIDAY"],
                                          "timeOfDay": "12:00",
                                          "timezone": "America/Sao_Paulo",
                                          "sendEmail": false
                                        }
                                        """))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        patch("/api/v1/reminders/{id}/toggle", reminderBeta.getId())
                                .header("Authorization", "Bearer " + studentAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"enabled\": false}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        delete("/api/v1/reminders/{id}", reminderBeta.getId())
                                .header("Authorization", "Bearer " + studentAlphaToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        get("/api/v1/reminders")
                                .header("Authorization", "Bearer " + studentBetaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(reminderBeta.getId().toString()))
                .andExpect(jsonPath("$[0].title").value("Lembrete Beta"))
                .andExpect(jsonPath("$[0].message").value("Msg Beta"))
                .andExpect(jsonPath("$[0].daysOfWeek[0]").value("TUESDAY"))
                .andExpect(jsonPath("$[0].timeOfDay").value("09:00"))
                .andExpect(jsonPath("$[0].enabled").value(true));

        // 4. Usuário multi-academia: sem X-Academy-Id -> 422; com header vê apenas a academia
        // selecionada e não consegue acessar/mutar IDs da outra
        mockMvc.perform(
                        get("/api/v1/students/me/assessments")
                                .header("Authorization", "Bearer " + multiToken))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        get("/api/v1/students/me/assessments/comparison")
                                .header("Authorization", "Bearer " + multiToken))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        get("/api/v1/notifications")
                                .header("Authorization", "Bearer " + multiToken))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        get("/api/v1/notifications/unread-count")
                                .header("Authorization", "Bearer " + multiToken))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        get("/api/v1/reminders")
                                .header("Authorization", "Bearer " + multiToken))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(
                        get("/api/v1/students/me/assessments")
                                .header("Authorization", "Bearer " + multiToken)
                                .header("X-Academy-Id", alpha.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].weightKg").value(65.0));
        mockMvc.perform(
                        get("/api/v1/students/me/assessments")
                                .header("Authorization", "Bearer " + multiToken)
                                .header("X-Academy-Id", beta.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].weightKg").value(68.0));
        mockMvc.perform(
                        get("/api/v1/students/me/assessments/comparison")
                                .header("Authorization", "Bearer " + multiToken)
                                .header("X-Academy-Id", alpha.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAssessments").value(1))
                .andExpect(jsonPath("$.series[0].weightKg").value(65.0));
        mockMvc.perform(
                        get("/api/v1/students/me/assessments/comparison")
                                .header("Authorization", "Bearer " + multiToken)
                                .header("X-Academy-Id", beta.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAssessments").value(1))
                .andExpect(jsonPath("$.series[0].weightKg").value(68.0));

        mockMvc.perform(
                        get("/api/v1/notifications")
                                .param("unreadOnly", "true")
                                .header("Authorization", "Bearer " + multiToken)
                                .header("X-Academy-Id", alpha.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(notifs[2].getId().toString()));
        mockMvc.perform(
                        get("/api/v1/notifications")
                                .param("unreadOnly", "true")
                                .header("Authorization", "Bearer " + multiToken)
                                .header("X-Academy-Id", beta.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(notifs[3].getId().toString()));
        mockMvc.perform(
                        patch("/api/v1/notifications/{id}/read", notifs[3].getId())
                                .header("Authorization", "Bearer " + multiToken)
                                .header("X-Academy-Id", alpha.getId().toString()))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        patch("/api/v1/notifications/read-all")
                                .header("Authorization", "Bearer " + multiToken)
                                .header("X-Academy-Id", alpha.getId().toString()))
                .andExpect(status().isNoContent());
        assertThat(notificationRepository.findById(notifs[2].getId()).orElseThrow().isRead())
                .isTrue();
        assertThat(notificationRepository.findById(notifs[3].getId()).orElseThrow().isRead())
                .isFalse();
        mockMvc.perform(
                        get("/api/v1/notifications/unread-count")
                                .header("Authorization", "Bearer " + multiToken)
                                .header("X-Academy-Id", beta.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(1));

        mockMvc.perform(
                        put("/api/v1/reminders/{id}", reminderMultiBeta.getId())
                                .header("Authorization", "Bearer " + multiToken)
                                .header("X-Academy-Id", alpha.getId().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "title": "Invadido",
                                          "message": "Invasão",
                                          "daysOfWeek": ["FRIDAY"],
                                          "timeOfDay": "12:00",
                                          "timezone": "America/Sao_Paulo",
                                          "sendEmail": false
                                        }
                                        """))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        patch("/api/v1/reminders/{id}/toggle", reminderMultiBeta.getId())
                                .header("Authorization", "Bearer " + multiToken)
                                .header("X-Academy-Id", alpha.getId().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"enabled\": false}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        delete("/api/v1/reminders/{id}", reminderMultiBeta.getId())
                                .header("Authorization", "Bearer " + multiToken)
                                .header("X-Academy-Id", alpha.getId().toString()))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        get("/api/v1/reminders")
                                .header("Authorization", "Bearer " + multiToken)
                                .header("X-Academy-Id", alpha.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(reminderMultiAlpha.getId().toString()));
        mockMvc.perform(
                        get("/api/v1/reminders")
                                .header("Authorization", "Bearer " + multiToken)
                                .header("X-Academy-Id", beta.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(reminderMultiBeta.getId().toString()))
                .andExpect(jsonPath("$[0].title").value("Lembrete Multi Beta"))
                .andExpect(jsonPath("$[0].enabled").value(true));

        // 5. PLATFORM_ADMIN não acessa dados privados de nenhuma academia (ADR-0001)
        mockMvc.perform(
                        get("/api/v1/assessments/{id}", assessmentAlpha.getId())
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/students/me/assessments")
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/notifications")
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/reminders")
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());

        // Confirma estado final da avaliação Beta completamente intacto
        assertThat(assessmentRepository.findAll().stream()
                        .filter(a -> a.getStudentId().equals(studentBeta.getId()))
                        .count())
                .isEqualTo(1);
        Assessment reloadedBeta =
                assessmentRepository.findById(assessmentBeta.getId()).orElseThrow();
        assertThat(reloadedBeta.getWeightKg()).isEqualByComparingTo("82.00");
        assertThat(reloadedBeta.getHeightCm()).isEqualByComparingTo("180.00");
        assertThat(reloadedBeta.getBodyFatPercent()).isEqualByComparingTo("15.00");
        assertThat(reloadedBeta.getMeasurements().getWaistCm()).isNull();
        assertThat(reloadedBeta.getObservations()).isEqualTo("Obs Beta Confidencial");
        assertThat(reloadedBeta.getUpdatedAt()).isEqualTo(assessmentBeta.getUpdatedAt());
    }

    private User createUser(String email, boolean platformAdmin) {
        return userRepository.saveAndFlush(
                User.createActive(
                        "Usuário SAAS03",
                        email,
                        passwordEncoder.encode(PASSWORD),
                        platformAdmin));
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
