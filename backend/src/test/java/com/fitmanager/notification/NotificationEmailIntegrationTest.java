package com.fitmanager.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.fitmanager.academy.Academy;
import com.fitmanager.academy.AcademyRepository;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserRepository;
import com.fitmanager.support.IntegrationTest;
import com.fitmanager.support.TestDatabaseCleaner;
import com.fitmanager.support.TestPasswordHashes;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

@IntegrationTest
@TestPropertySource(
        properties = {
            "fitmanager.notifications.email.enabled=true",
            "fitmanager.notifications.email.from-address=no-reply@fitmanager.local",
            "fitmanager.notifications.email.public-app-url=https://app.fitmanager.local",
            "fitmanager.notifications.email.max-attempts=2",
            "fitmanager.notifications.email.initial-backoff=10s",
            "fitmanager.notifications.email.processing-timeout=1m",
            "fitmanager.notifications.email.poll-interval-ms=3600000"
        })
class NotificationEmailIntegrationTest {

    @Autowired private Flyway flyway;
    @Autowired private AcademyRepository academyRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserAcademyMembershipRepository membershipRepository;
    @Autowired private NotificationService notificationService;
    @Autowired private NotificationEmailOutboxRepository outboxRepository;
    @Autowired private NotificationEmailDispatcher dispatcher;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private JdbcTemplate jdbcTemplate;

    @MockitoBean private EmailSender emailSender;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        reset(emailSender);
        TestDatabaseCleaner.cleanPreservingSeededStandardLibrary(jdbcTemplate);
    }

    @Test
    void enqueuesAtomicallyDispatchesActiveUsersSkipsInactiveAndRetriesUntilFailed() {
        assertThat(flyway.info().applied())
                .extracting(m -> m.getVersion().getVersion())
                .contains("18");

        Academy academy = academyRepository.saveAndFlush(Academy.create("Academia Email"));
        User activeUser =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Aluno Ativo",
                                "ativo.not03@fitmanager.local",
                                TestPasswordHashes.VALID_BCRYPT_HASH,
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(activeUser, academy, MembershipRole.STUDENT));

        User inactiveUser =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Aluno Inativo",
                                "inativo.not03@fitmanager.local",
                                TestPasswordHashes.VALID_BCRYPT_HASH,
                                false));
        inactiveUser.deactivate();
        userRepository.saveAndFlush(inactiveUser);

        User revokedMember =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Aluno Revogado",
                                "revogado.not03@fitmanager.local",
                                TestPasswordHashes.VALID_BCRYPT_HASH,
                                false));
        UserAcademyMembership revokedMembership =
                UserAcademyMembership.grant(revokedMember, academy, MembershipRole.STUDENT);
        revokedMembership.deactivate();
        membershipRepository.saveAndFlush(revokedMembership);

        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS).minusSeconds(120);
        Notification[] created = new Notification[3];
        transactionTemplate.executeWithoutResult(
                status -> {
                    created[0] =
                            notificationService.notifyWorkoutPlanReleased(
                                    academy.getId(),
                                    activeUser.getId(),
                                    UUID.randomUUID(),
                                    "Hipertrofia",
                                    now);
                    created[1] =
                            notificationService.notifyWorkoutPlanUpdated(
                                    academy.getId(),
                                    inactiveUser.getId(),
                                    UUID.randomUUID(),
                                    "Resistência",
                                    now);
                    created[2] =
                            notificationService.notifyWorkoutPlanUpdated(
                                    academy.getId(),
                                    revokedMember.getId(),
                                    UUID.randomUUID(),
                                    "Mobilidade",
                                    now);
                });

        // Rollback atômico: nem notification nem outbox permanecem
        assertThatThrownBy(
                        () ->
                                transactionTemplate.executeWithoutResult(
                                        status -> {
                                            notificationService.notifyWorkoutPlanReleased(
                                                    academy.getId(),
                                                    activeUser.getId(),
                                                    UUID.randomUUID(),
                                                    "Rollback",
                                                    now);
                                            status.setRollbackOnly();
                                            throw new RuntimeException("force rollback");
                                        }))
                .isInstanceOf(RuntimeException.class);
        assertThat(outboxRepository.countByStatus(NotificationEmailOutboxStatus.PENDING))
                .isEqualTo(3);

        // 1º dispatch: envia para ativo e marca inativo / vínculo revogado como SKIPPED
        int processed = dispatcher.dispatchDueEmails();
        assertThat(processed).isEqualTo(3);

        ArgumentCaptor<EmailMessage> captor = ArgumentCaptor.forClass(EmailMessage.class);
        verify(emailSender, times(1)).send(captor.capture());
        assertThat(captor.getValue().recipientEmail()).isEqualTo("ativo.not03@fitmanager.local");
        assertThat(captor.getValue().subject()).contains("Nova ficha liberada");
        assertThat(captor.getValue().textBody())
                .contains("https://app.fitmanager.local/aluno/ficha");

        NotificationEmailOutbox sentOutbox =
                outboxRepository.findByNotificationId(created[0].getId()).orElseThrow();
        assertThat(sentOutbox.getStatus()).isEqualTo(NotificationEmailOutboxStatus.SENT);
        assertThat(sentOutbox.getSentAt()).isNotNull();
        assertThat(sentOutbox.getLockedAt()).isNull();

        NotificationEmailOutbox skippedUser =
                outboxRepository.findByNotificationId(created[1].getId()).orElseThrow();
        assertThat(skippedUser.getStatus()).isEqualTo(NotificationEmailOutboxStatus.SKIPPED);
        assertThat(skippedUser.getLastErrorCode()).isEqualTo("USER_INACTIVE");
        assertThat(skippedUser.getLockedAt()).isNull();

        NotificationEmailOutbox skippedMembership =
                outboxRepository.findByNotificationId(created[2].getId()).orElseThrow();
        assertThat(skippedMembership.getStatus()).isEqualTo(NotificationEmailOutboxStatus.SKIPPED);
        assertThat(skippedMembership.getLastErrorCode()).isEqualTo("MEMBERSHIP_INACTIVE");
        assertThat(skippedMembership.getLockedAt()).isNull();

        // Retry (RuntimeException -> SMTP_UNEXPECTED_ERROR) + FAILED após maxAttempts=2
        Notification[] retryNotif = new Notification[1];
        transactionTemplate.executeWithoutResult(
                status ->
                        retryNotif[0] =
                                notificationService.notifyWorkoutPlanUpdated(
                                        academy.getId(),
                                        activeUser.getId(),
                                        UUID.randomUUID(),
                                        "Força",
                                        now));

        reset(emailSender);
        doThrow(new RuntimeException("boom"))
                .when(emailSender)
                .send(any(EmailMessage.class));

        assertThat(dispatcher.dispatchDueEmails()).isEqualTo(1);
        NotificationEmailOutbox afterFirstFailure =
                outboxRepository.findByNotificationId(retryNotif[0].getId()).orElseThrow();
        assertThat(afterFirstFailure.getStatus()).isEqualTo(NotificationEmailOutboxStatus.PENDING);
        assertThat(afterFirstFailure.getAttemptCount()).isEqualTo(1);
        assertThat(afterFirstFailure.getLastErrorCode()).isEqualTo("SMTP_UNEXPECTED_ERROR");
        assertThat(afterFirstFailure.getLockedAt()).isNull();

        // Dentro do backoff -> não reprocessa imediatamente
        assertThat(dispatcher.dispatchDueEmails()).isZero();

        // Vence next_attempt_at -> 2ª tentativa -> FAILED
        jdbcTemplate.update(
                "UPDATE notification_email_outbox SET next_attempt_at = ? WHERE id = ?",
                Timestamp.from(Instant.now().minusSeconds(5)),
                afterFirstFailure.getId());
        assertThat(dispatcher.dispatchDueEmails()).isEqualTo(1);

        NotificationEmailOutbox afterSecondFailure =
                outboxRepository.findByNotificationId(retryNotif[0].getId()).orElseThrow();
        assertThat(afterSecondFailure.getStatus()).isEqualTo(NotificationEmailOutboxStatus.FAILED);
        assertThat(afterSecondFailure.getAttemptCount()).isEqualTo(2);
        assertThat(afterSecondFailure.getLockedAt()).isNull();

        // Poison-pill: item travado em PROCESSING com attempt_count == maxAttempts encerra como
        // FAILED sem chamar emailSender
        Notification[] staleExhausted = new Notification[1];
        transactionTemplate.executeWithoutResult(
                status ->
                        staleExhausted[0] =
                                notificationService.notifyWorkoutPlanReleased(
                                        academy.getId(),
                                        activeUser.getId(),
                                        UUID.randomUUID(),
                                        "Stale",
                                        now));
        NotificationEmailOutbox staleRow =
                outboxRepository.findByNotificationId(staleExhausted[0].getId()).orElseThrow();
        jdbcTemplate.update(
                "UPDATE notification_email_outbox SET status = 'PROCESSING', attempt_count = 2,"
                        + " locked_at = ? WHERE id = ?",
                Timestamp.from(Instant.now().minusSeconds(120)),
                staleRow.getId());

        reset(emailSender);
        assertThat(dispatcher.dispatchDueEmails()).isZero();
        verify(emailSender, times(0)).send(any());
        NotificationEmailOutbox exhaustedRow =
                outboxRepository.findByNotificationId(staleExhausted[0].getId()).orElseThrow();
        assertThat(exhaustedRow.getStatus()).isEqualTo(NotificationEmailOutboxStatus.FAILED);
        assertThat(exhaustedRow.getLastErrorCode()).isEqualTo("PROCESSING_TIMEOUT_EXHAUSTED");
        assertThat(exhaustedRow.getLockedAt()).isNull();
    }
}
