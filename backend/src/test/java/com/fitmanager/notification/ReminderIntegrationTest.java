package com.fitmanager.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitmanager.academy.Academy;
import com.fitmanager.academy.AcademyRepository;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserRepository;
import com.fitmanager.support.IntegrationTest;
import com.fitmanager.support.TestDatabaseCleaner;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@IntegrationTest
@TestPropertySource(
        properties = {
            "fitmanager.reminders.enabled=true",
            "fitmanager.reminders.poll-interval-ms=3600000",
            "fitmanager.notifications.email.enabled=true",
            "fitmanager.notifications.email.from-address=no-reply@fitmanager.local",
            "fitmanager.notifications.email.poll-interval-ms=3600000"
        })
class ReminderIntegrationTest {

    @Autowired private Flyway flyway;
    @Autowired private AcademyRepository academyRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserAcademyMembershipRepository membershipRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private NotificationEmailOutboxRepository outboxRepository;
    @Autowired private ReminderRepository reminderRepository;
    @Autowired private ReminderDispatcher reminderDispatcher;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbcTemplate;

    @MockitoBean private EmailSender emailSender;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        TestDatabaseCleaner.cleanPreservingSeededStandardLibrary(jdbcTemplate);
    }

    @Test
    void supportsCrudIsolationDispatchToNotificationAndOutboxAndAutoDisablesInactiveMember()
            throws Exception {
        assertThat(flyway.info().applied())
                .extracting(m -> m.getVersion().getVersion())
                .contains("19");

        String password = "Reminders!2026";
        Academy academy = academyRepository.saveAndFlush(Academy.create("Academia Lembretes"));
        User studentA =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Aluno A",
                                "aluno.a.not04@fitmanager.local",
                                passwordEncoder.encode(password),
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(studentA, academy, MembershipRole.STUDENT));
        User studentB =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Aluno B",
                                "aluno.b.not04@fitmanager.local",
                                passwordEncoder.encode(password),
                                false));
        UserAcademyMembership memB =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(studentB, academy, MembershipRole.STUDENT));

        String tokenA = login("aluno.a.not04@fitmanager.local", password);
        String tokenB = login("aluno.b.not04@fitmanager.local", password);

        // Cria lembrete com sendEmail=true para studentA e sendEmail=false para studentB
        MvcResult createdEmailRes =
                mockMvc.perform(
                                post("/api/v1/reminders")
                                        .header("Authorization", "Bearer " + tokenA)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {
                                                  "title": "Hora do treino",
                                                  "message": "Vamos treinar hoje!",
                                                  "daysOfWeek": ["MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY", "SUNDAY"],
                                                  "timeOfDay": "07:00",
                                                  "timezone": "America/Sao_Paulo",
                                                  "sendEmail": true
                                                }
                                                """))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.sendEmail").value(true))
                        .andExpect(jsonPath("$.nextTriggerAt").isNotEmpty())
                        .andReturn();
        UUID reminderEmailId =
                UUID.fromString(
                        objectMapper
                                .readTree(createdEmailRes.getResponse().getContentAsString())
                                .get("id")
                                .asText());

        MvcResult createdInAppRes =
                mockMvc.perform(
                                post("/api/v1/reminders")
                                        .header("Authorization", "Bearer " + tokenA)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {
                                                  "title": "Beber água",
                                                  "message": "Hidrate-se antes do treino.",
                                                  "daysOfWeek": ["MONDAY", "WEDNESDAY", "FRIDAY"],
                                                  "timeOfDay": "09:00",
                                                  "timezone": "America/Sao_Paulo",
                                                  "sendEmail": false
                                                }
                                                """))
                        .andExpect(status().isCreated())
                        .andReturn();
        UUID reminderInAppId =
                UUID.fromString(
                        objectMapper
                                .readTree(createdInAppRes.getResponse().getContentAsString())
                                .get("id")
                                .asText());

        MvcResult createdBRes =
                mockMvc.perform(
                                post("/api/v1/reminders")
                                        .header("Authorization", "Bearer " + tokenB)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {
                                                  "title": "Treino B",
                                                  "message": "Membro B.",
                                                  "daysOfWeek": ["MONDAY"],
                                                  "timeOfDay": "10:00",
                                                  "sendEmail": false
                                                }
                                                """))
                        .andExpect(status().isCreated())
                        .andReturn();
        UUID reminderBId =
                UUID.fromString(
                        objectMapper
                                .readTree(createdBRes.getResponse().getContentAsString())
                                .get("id")
                                .asText());

        // Anti-enumeração: aluno B não pode pausar ou excluir lembrete do aluno A
        mockMvc.perform(
                        patch("/api/v1/reminders/{id}/toggle", reminderEmailId)
                                .header("Authorization", "Bearer " + tokenB)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"enabled\": false}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        delete("/api/v1/reminders/{id}", reminderEmailId)
                                .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        // Desativa vínculo de studentB -> lembrete vencido deve ser desativado automaticamente
        memB.deactivate();
        membershipRepository.saveAndFlush(memB);

        Timestamp past = Timestamp.from(Instant.now().minusSeconds(60));
        jdbcTemplate.update(
                "UPDATE reminders SET next_trigger_at = ? WHERE id IN (?, ?, ?)",
                past,
                reminderEmailId,
                reminderInAppId,
                reminderBId);

        int dispatched = reminderDispatcher.dispatchDueReminders();
        assertThat(dispatched).isEqualTo(2);

        List<Notification> notifsA =
                notificationRepository
                        .findAllByAcademyIdAndRecipientUserIdOrderByCreatedAtDescIdDesc(
                                academy.getId(), studentA.getId());
        assertThat(notifsA).hasSize(2);
        assertThat(notifsA).allMatch(n -> n.getType() == NotificationType.REMINDER);

        // Apenas o lembrete com sendEmail=true gerou item na outbox de e-mail
        assertThat(outboxRepository.countByStatus(NotificationEmailOutboxStatus.PENDING))
                .isEqualTo(1);

        // Próximo disparo foi reagendado no futuro; segundo dispatch imediato não redispara
        assertThat(reminderRepository.findById(reminderEmailId).orElseThrow().getNextTriggerAt())
                .isAfter(Instant.now());
        assertThat(reminderDispatcher.dispatchDueReminders()).isZero();
        // Lembrete de studentB foi pausado automaticamente
        Reminder disabledB = reminderRepository.findById(reminderBId).orElseThrow();
        assertThat(disabledB.isEnabled()).isFalse();
        assertThat(disabledB.getNextTriggerAt()).isNull();

        // Exclui lembrete de studentA
        mockMvc.perform(
                        delete("/api/v1/reminders/{id}", reminderInAppId)
                                .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isNoContent());
        mockMvc.perform(
                        get("/api/v1/reminders").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        // Usuário globalmente INACTIVE também tem lembrete vencido pausado automaticamente
        User inactiveUser =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Aluno C",
                                "aluno.c.not04@fitmanager.local",
                                passwordEncoder.encode(password),
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(inactiveUser, academy, MembershipRole.STUDENT));
        Reminder cReminder =
                reminderRepository.saveAndFlush(
                        Reminder.create(
                                academy.getId(),
                                inactiveUser.getId(),
                                "Treino C",
                                "Msg C",
                                java.util.Set.of(java.time.DayOfWeek.MONDAY),
                                java.time.LocalTime.of(8, 0),
                                java.time.ZoneId.of("America/Sao_Paulo"),
                                false,
                                Instant.now().minusSeconds(60)));
        inactiveUser.deactivate();
        userRepository.saveAndFlush(inactiveUser);
        jdbcTemplate.update(
                "UPDATE reminders SET next_trigger_at = ? WHERE id = ?",
                past,
                cReminder.getId());

        assertThat(reminderDispatcher.dispatchDueReminders()).isZero();
        assertThat(reminderRepository.findById(cReminder.getId()).orElseThrow().isEnabled())
                .isFalse();
    }

    private String login(String email, String password) throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                { "email": "%s", "password": "%s" }
                                                """
                                                        .formatted(email, password)))
                        .andExpect(status().isOk())
                        .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("accessToken")
                .asText();
    }
}
