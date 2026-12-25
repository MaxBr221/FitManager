package com.fitmanager.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserRepository;
import com.fitmanager.identity.UserStatus;
import com.fitmanager.support.TestPasswordHashes;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.PlatformTransactionManager;

@Tag("unit")
class NotificationEmailDispatcherTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-25T14:00:00Z");
    private static final Duration PROCESSING_TIMEOUT = Duration.ofMinutes(5);
    private static final Instant EXPECTED_STALE_BEFORE = FIXED_NOW.minus(PROCESSING_TIMEOUT);
    private static final int BATCH_SIZE = 10;
    private static final Duration INITIAL_BACKOFF = Duration.ofMinutes(1);
    private static final String HASH = TestPasswordHashes.VALID_BCRYPT_HASH;

    private final NotificationEmailOutboxRepository outboxRepository =
            mock(NotificationEmailOutboxRepository.class);
    private final NotificationRepository notificationRepository = mock(NotificationRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final UserAcademyMembershipRepository membershipRepository =
            mock(UserAcademyMembershipRepository.class);
    @SuppressWarnings("unchecked")
    private final ObjectProvider<EmailSender> senderProvider = mock(ObjectProvider.class);
    private final EmailSender emailSender = mock(EmailSender.class);
    private final Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private final PlatformTransactionManager txManager = new NoOpTransactionManager();

    private NotificationEmailDispatcher buildDispatcher(boolean enabled, int maxAttempts) {
        NotificationEmailProperties props =
                new NotificationEmailProperties(
                        enabled,
                        "noreply@fitmanager.app",
                        "FitManager",
                        "https://app.fitmanager.app",
                        BATCH_SIZE,
                        maxAttempts,
                        INITIAL_BACKOFF,
                        Duration.ofHours(1),
                        30_000L,
                        PROCESSING_TIMEOUT);
        return new NotificationEmailDispatcher(
                outboxRepository,
                notificationRepository,
                userRepository,
                membershipRepository,
                senderProvider,
                props,
                clock,
                txManager);
    }

    private Notification createNotification(
            UUID academyId, UUID userId, NotificationType type, String title, String message) {
        return Notification.create(
                academyId,
                userId,
                type,
                type == NotificationType.REMINDER ? "REMINDER" : "WORKOUT_PLAN",
                UUID.randomUUID(),
                title,
                message,
                FIXED_NOW.minusSeconds(30));
    }

    private void stubReadyToSend(
            UUID academyId, User user, Notification notification, NotificationEmailOutbox outbox) {
        when(outboxRepository.findById(outbox.getId())).thenReturn(Optional.of(outbox));
        when(notificationRepository.findByIdAndAcademyIdAndRecipientUserId(
                        notification.getId(), academyId, user.getId()))
                .thenReturn(Optional.of(notification));
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        when(membershipRepository.existsEligibleActiveMember(user.getId(), academyId))
                .thenReturn(true);
    }

    @Test
    void returnsZeroWhenDisabledOrEmailSenderUnavailable() {
        when(senderProvider.getIfAvailable()).thenReturn(emailSender);
        assertThat(buildDispatcher(false, 3).dispatchDueEmails()).isZero();

        when(senderProvider.getIfAvailable()).thenReturn(null);
        assertThat(buildDispatcher(true, 3).dispatchDueEmails()).isZero();

        verifyNoInteractions(outboxRepository, emailSender);
    }

    @Test
    void dispatchesDueEmailRenewsLeaseBeforeSendAndMarksOutboxSent() {
        when(senderProvider.getIfAvailable()).thenReturn(emailSender);
        UUID academyId = UUID.randomUUID();
        User user = User.createActive("Ana", "ana@academia.com", HASH, false);
        Notification notification =
                createNotification(
                        academyId,
                        user.getId(),
                        NotificationType.WORKOUT_PLAN_RELEASED,
                        "Nova ficha liberada",
                        "Confira seu treino.");
        NotificationEmailOutbox outbox =
                NotificationEmailOutbox.enqueue(
                        notification.getId(), academyId, user.getId(), FIXED_NOW.minusSeconds(30));

        when(outboxRepository.lockDueBatch(FIXED_NOW, EXPECTED_STALE_BEFORE, BATCH_SIZE))
                .thenReturn(List.of(outbox));
        stubReadyToSend(academyId, user, notification, outbox);

        int processed = buildDispatcher(true, 3).dispatchDueEmails();

        assertThat(processed).isEqualTo(1);
        assertThat(outbox.getAttemptCount()).isEqualTo(1);
        assertThat(outbox.getStatus()).isEqualTo(NotificationEmailOutboxStatus.SENT);
        assertThat(outbox.getSentAt()).isEqualTo(FIXED_NOW);
        assertThat(outbox.getLockedAt()).isNull();

        ArgumentCaptor<EmailMessage> messageCaptor = ArgumentCaptor.forClass(EmailMessage.class);
        InOrder order = inOrder(outboxRepository, emailSender);
        order.verify(outboxRepository).saveAllAndFlush(List.of(outbox));
        order.verify(outboxRepository).saveAndFlush(outbox); // renewLease antes do I/O SMTP
        order.verify(emailSender).send(messageCaptor.capture());
        order.verify(outboxRepository).saveAndFlush(outbox); // markSent

        EmailMessage sent = messageCaptor.getValue();
        assertThat(sent.recipientEmail()).isEqualTo("ana@academia.com");
        assertThat(sent.subject()).contains("Nova ficha liberada");
        assertThat(sent.textBody()).contains("Confira seu treino.").contains("https://app.fitmanager.app");
    }

    @Test
    void marksExhaustedProcessingTimeoutAsFailedWithoutSending() {
        when(senderProvider.getIfAvailable()).thenReturn(emailSender);
        NotificationEmailOutbox stuck =
                NotificationEmailOutbox.enqueue(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        FIXED_NOW.minusSeconds(600));
        stuck.markProcessing(FIXED_NOW.minusSeconds(500));
        stuck.markProcessing(FIXED_NOW.minusSeconds(400));

        when(outboxRepository.lockDueBatch(FIXED_NOW, EXPECTED_STALE_BEFORE, BATCH_SIZE))
                .thenReturn(List.of(stuck));

        int processed = buildDispatcher(true, 2).dispatchDueEmails();

        assertThat(processed).isZero();
        assertThat(stuck.getStatus()).isEqualTo(NotificationEmailOutboxStatus.FAILED);
        assertThat(stuck.getLastErrorCode()).isEqualTo("PROCESSING_TIMEOUT_EXHAUSTED");
        assertThat(stuck.getLockedAt()).isNull();
        verify(outboxRepository).saveAllAndFlush(List.of(stuck));
        verifyNoInteractions(emailSender);
    }

    @Test
    void skipsWhenNotificationMissingUserMissingInactiveMembershipInactiveOrInvalidEmail() {
        when(senderProvider.getIfAvailable()).thenReturn(emailSender);
        UUID academyId = UUID.randomUUID();
        User inactiveUser = User.createActive("Beto", "beto@academia.com", HASH, false);
        inactiveUser.deactivate(FIXED_NOW.minusSeconds(10));
        User activeUser = User.createActive("Carla", "carla@academia.com", HASH, false);
        UUID invalidEmailUserId = UUID.randomUUID();
        User invalidEmailUser = mock(User.class);
        when(invalidEmailUser.getId()).thenReturn(invalidEmailUserId);
        when(invalidEmailUser.getStatus()).thenReturn(UserStatus.ACTIVE);
        when(invalidEmailUser.getEmail()).thenReturn("email-invalido");

        Notification notifMissingUser =
                createNotification(academyId, UUID.randomUUID(), NotificationType.REMINDER, "L", "M");
        Notification notifInactiveUser =
                createNotification(academyId, inactiveUser.getId(), NotificationType.REMINDER, "L", "M");
        Notification notifNoMembership =
                createNotification(academyId, activeUser.getId(), NotificationType.REMINDER, "L", "M");
        Notification notifInvalidEmail =
                createNotification(academyId, invalidEmailUserId, NotificationType.REMINDER, "L", "M");

        NotificationEmailOutbox missingNotif =
                NotificationEmailOutbox.enqueue(UUID.randomUUID(), academyId, UUID.randomUUID(), FIXED_NOW.minusSeconds(30));
        NotificationEmailOutbox missingUser =
                NotificationEmailOutbox.enqueue(notifMissingUser.getId(), academyId, notifMissingUser.getRecipientUserId(), FIXED_NOW.minusSeconds(30));
        NotificationEmailOutbox inactiveUserOutbox =
                NotificationEmailOutbox.enqueue(notifInactiveUser.getId(), academyId, inactiveUser.getId(), FIXED_NOW.minusSeconds(30));
        NotificationEmailOutbox noMembershipOutbox =
                NotificationEmailOutbox.enqueue(notifNoMembership.getId(), academyId, activeUser.getId(), FIXED_NOW.minusSeconds(30));
        NotificationEmailOutbox invalidEmailOutbox =
                NotificationEmailOutbox.enqueue(notifInvalidEmail.getId(), academyId, invalidEmailUserId, FIXED_NOW.minusSeconds(30));

        List<NotificationEmailOutbox> batch =
                List.of(missingNotif, missingUser, inactiveUserOutbox, noMembershipOutbox, invalidEmailOutbox);
        when(outboxRepository.lockDueBatch(FIXED_NOW, EXPECTED_STALE_BEFORE, BATCH_SIZE))
                .thenReturn(batch);
        batch.forEach(item -> when(outboxRepository.findById(item.getId())).thenReturn(Optional.of(item)));

        when(notificationRepository.findByIdAndAcademyIdAndRecipientUserId(
                        missingNotif.getNotificationId(), academyId, missingNotif.getRecipientUserId()))
                .thenReturn(Optional.empty());
        when(notificationRepository.findByIdAndAcademyIdAndRecipientUserId(
                        notifMissingUser.getId(), academyId, notifMissingUser.getRecipientUserId()))
                .thenReturn(Optional.of(notifMissingUser));
        when(notificationRepository.findByIdAndAcademyIdAndRecipientUserId(
                        notifInactiveUser.getId(), academyId, inactiveUser.getId()))
                .thenReturn(Optional.of(notifInactiveUser));
        when(notificationRepository.findByIdAndAcademyIdAndRecipientUserId(
                        notifNoMembership.getId(), academyId, activeUser.getId()))
                .thenReturn(Optional.of(notifNoMembership));
        when(notificationRepository.findByIdAndAcademyIdAndRecipientUserId(
                        notifInvalidEmail.getId(), academyId, invalidEmailUserId))
                .thenReturn(Optional.of(notifInvalidEmail));

        when(userRepository.findById(notifMissingUser.getRecipientUserId())).thenReturn(Optional.empty());
        when(userRepository.findById(inactiveUser.getId())).thenReturn(Optional.of(inactiveUser));
        when(userRepository.findById(activeUser.getId())).thenReturn(Optional.of(activeUser));
        when(userRepository.findById(invalidEmailUserId)).thenReturn(Optional.of(invalidEmailUser));
        when(membershipRepository.existsEligibleActiveMember(activeUser.getId(), academyId))
                .thenReturn(false);
        when(membershipRepository.existsEligibleActiveMember(invalidEmailUserId, academyId))
                .thenReturn(true);

        int processed = buildDispatcher(true, 3).dispatchDueEmails();

        assertThat(processed).isEqualTo(5);
        for (NotificationEmailOutbox item : batch) {
            assertThat(item.getStatus()).isEqualTo(NotificationEmailOutboxStatus.SKIPPED);
            assertThat(item.getLockedAt()).isNull();
        }
        assertThat(missingNotif.getLastErrorCode()).isEqualTo("MISSING_NOTIFICATION");
        assertThat(missingUser.getLastErrorCode()).isEqualTo("MISSING_USER");
        assertThat(inactiveUserOutbox.getLastErrorCode()).isEqualTo("USER_INACTIVE");
        assertThat(noMembershipOutbox.getLastErrorCode()).isEqualTo("MEMBERSHIP_INACTIVE");
        assertThat(invalidEmailOutbox.getLastErrorCode()).isEqualTo("INVALID_RECIPIENT_EMAIL");
        verifyNoInteractions(emailSender);
    }

    @Test
    void schedulesRetryOnEmailSendExceptionAndMapsUnexpectedRuntimeException() {
        when(senderProvider.getIfAvailable()).thenReturn(emailSender);
        UUID academyId = UUID.randomUUID();
        User user = User.createActive("Ana", "ana@academia.com", HASH, false);
        Notification n1 = createNotification(academyId, user.getId(), NotificationType.REMINDER, "L1", "M1");
        Notification n2 = createNotification(academyId, user.getId(), NotificationType.REMINDER, "L2", "M2");
        NotificationEmailOutbox o1 =
                NotificationEmailOutbox.enqueue(n1.getId(), academyId, user.getId(), FIXED_NOW.minusSeconds(30));
        NotificationEmailOutbox o2 =
                NotificationEmailOutbox.enqueue(n2.getId(), academyId, user.getId(), FIXED_NOW.minusSeconds(30));

        when(outboxRepository.lockDueBatch(FIXED_NOW, EXPECTED_STALE_BEFORE, BATCH_SIZE))
                .thenReturn(List.of(o1, o2));
        stubReadyToSend(academyId, user, n1, o1);
        stubReadyToSend(academyId, user, n2, o2);

        doThrow(new EmailSendException("SMTP_TIMEOUT", "timeout", null))
                .doThrow(new IllegalStateException("falha inesperada"))
                .when(emailSender)
                .send(any(EmailMessage.class));

        int processed = buildDispatcher(true, 3).dispatchDueEmails();

        assertThat(processed).isEqualTo(2);
        assertThat(o1.getStatus()).isEqualTo(NotificationEmailOutboxStatus.PENDING);
        assertThat(o1.getLastErrorCode()).isEqualTo("SMTP_TIMEOUT");
        assertThat(o1.getLockedAt()).isNull();
        assertThat(o1.getNextAttemptAt()).isEqualTo(FIXED_NOW.plus(INITIAL_BACKOFF));

        assertThat(o2.getStatus()).isEqualTo(NotificationEmailOutboxStatus.PENDING);
        assertThat(o2.getLastErrorCode()).isEqualTo("SMTP_UNEXPECTED_ERROR");
        assertThat(o2.getLockedAt()).isNull();
        assertThat(o2.getNextAttemptAt()).isEqualTo(FIXED_NOW.plus(INITIAL_BACKOFF));
    }

    @Test
    void fencesLeaseLossBeforePrepareBeforeSentAndBeforeFailure() {
        when(senderProvider.getIfAvailable()).thenReturn(emailSender);
        UUID academyId = UUID.randomUUID();
        User user = User.createActive("Ana", "ana@academia.com", HASH, false);
        Notification n = createNotification(academyId, user.getId(), NotificationType.REMINDER, "L", "M");

        // 1) Lease perdida antes de prepareOrSkip
        NotificationEmailOutbox lostBeforePrepare =
                NotificationEmailOutbox.enqueue(n.getId(), academyId, user.getId(), FIXED_NOW.minusSeconds(30));
        when(outboxRepository.lockDueBatch(FIXED_NOW, EXPECTED_STALE_BEFORE, BATCH_SIZE))
                .thenReturn(List.of(lostBeforePrepare));
        when(outboxRepository.findById(lostBeforePrepare.getId()))
                .thenAnswer(
                        inv -> {
                            lostBeforePrepare.markProcessing(FIXED_NOW.plusSeconds(10));
                            return Optional.of(lostBeforePrepare);
                        });

        buildDispatcher(true, 3).dispatchDueEmails();
        verifyNoInteractions(emailSender);
        verify(outboxRepository, times(0)).saveAndFlush(lostBeforePrepare);

        // 2) Lease perdida antes de SENT
        NotificationEmailOutbox lostBeforeSent =
                NotificationEmailOutbox.enqueue(n.getId(), academyId, user.getId(), FIXED_NOW.minusSeconds(30));
        when(outboxRepository.lockDueBatch(FIXED_NOW, EXPECTED_STALE_BEFORE, BATCH_SIZE))
                .thenReturn(List.of(lostBeforeSent));
        stubReadyToSend(academyId, user, n, lostBeforeSent);
        doAnswer(
                        inv -> {
                            lostBeforeSent.markProcessing(FIXED_NOW.plusSeconds(10));
                            return null;
                        })
                .when(emailSender)
                .send(any(EmailMessage.class));

        buildDispatcher(true, 3).dispatchDueEmails();
        assertThat(lostBeforeSent.getStatus()).isEqualTo(NotificationEmailOutboxStatus.PROCESSING);
        assertThat(lostBeforeSent.getSentAt()).isNull();
        verify(outboxRepository, times(1)).saveAndFlush(lostBeforeSent);

        // 3) Lease perdida antes de FAILURE
        NotificationEmailOutbox lostBeforeFailure =
                NotificationEmailOutbox.enqueue(n.getId(), academyId, user.getId(), FIXED_NOW.minusSeconds(30));
        when(outboxRepository.lockDueBatch(FIXED_NOW, EXPECTED_STALE_BEFORE, BATCH_SIZE))
                .thenReturn(List.of(lostBeforeFailure));
        stubReadyToSend(academyId, user, n, lostBeforeFailure);
        doAnswer(
                        inv -> {
                            lostBeforeFailure.markProcessing(FIXED_NOW.plusSeconds(10));
                            throw new EmailSendException("SMTP_ERROR", "falha", null);
                        })
                .when(emailSender)
                .send(any(EmailMessage.class));

        buildDispatcher(true, 3).dispatchDueEmails();
        assertThat(lostBeforeFailure.getStatus()).isEqualTo(NotificationEmailOutboxStatus.PROCESSING);
        assertThat(lostBeforeFailure.getLastErrorCode()).isNull();
        verify(outboxRepository, times(1)).saveAndFlush(lostBeforeFailure);
    }
}
