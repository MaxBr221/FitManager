package com.fitmanager.notification;

import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserRepository;
import com.fitmanager.identity.UserStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Despachante da outbox persistida de notificações por e-mail (NOT-03).
 *
 * <p>Mantém transações JDBC curtas e isoladas ({@code REQUIRES_NEW}) separadas do I/O SMTP, aplica
 * *fencing* por lease ({@code attemptCount} + {@code lockedAt}), impede retry infinito de itens
 * travados em {@code PROCESSING}, verifica vínculo ativo na academia e nunca expõe PII em logs
 * ({@code SEG-06}).
 */
@Service
public class NotificationEmailDispatcher {

    private static final Logger log = LoggerFactory.getLogger(NotificationEmailDispatcher.class);

    private final NotificationEmailOutboxRepository outboxRepository;
    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final UserAcademyMembershipRepository membershipRepository;
    private final ObjectProvider<EmailSender> emailSenderProvider;
    private final NotificationEmailProperties properties;
    private final Clock clock;
    private final TransactionTemplate transactionTemplate;

    public NotificationEmailDispatcher(
            NotificationEmailOutboxRepository outboxRepository,
            NotificationRepository notificationRepository,
            UserRepository userRepository,
            UserAcademyMembershipRepository membershipRepository,
            ObjectProvider<EmailSender> emailSenderProvider,
            NotificationEmailProperties properties,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.outboxRepository =
                Objects.requireNonNull(outboxRepository, "outboxRepository não pode ser nulo.");
        this.notificationRepository =
                Objects.requireNonNull(
                        notificationRepository, "notificationRepository não pode ser nulo.");
        this.userRepository =
                Objects.requireNonNull(userRepository, "userRepository não pode ser nulo.");
        this.membershipRepository =
                Objects.requireNonNull(
                        membershipRepository, "membershipRepository não pode ser nulo.");
        this.emailSenderProvider =
                Objects.requireNonNull(
                        emailSenderProvider, "emailSenderProvider não pode ser nulo.");
        this.properties = Objects.requireNonNull(properties, "properties não pode ser nulo.");
        this.clock = Objects.requireNonNull(clock, "clock não pode ser nulo.");
        TransactionTemplate template =
                new TransactionTemplate(
                        Objects.requireNonNull(
                                transactionManager, "transactionManager não pode ser nulo."));
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.transactionTemplate = template;
    }

    public int dispatchDueEmails() {
        EmailSender emailSender = emailSenderProvider.getIfAvailable();
        if (!properties.enabled() || emailSender == null) {
            return 0;
        }

        List<ClaimedItem> claimedItems = claimDueBatch();
        int processed = 0;
        for (ClaimedItem claimed : claimedItems) {
            processSingle(claimed, emailSender);
            processed++;
        }
        return processed;
    }

    private List<ClaimedItem> claimDueBatch() {
        List<ClaimedItem> claimed =
                transactionTemplate.execute(
                        status -> {
                            Instant now = nowMicros();
                            Instant staleBefore = now.minus(properties.processingTimeout());
                            List<NotificationEmailOutbox> batch =
                                    outboxRepository.lockDueBatch(
                                            now, staleBefore, properties.batchSize());
                            List<ClaimedItem> readyToProcess = new ArrayList<>();
                            for (NotificationEmailOutbox item : batch) {
                                if (item.getStatus() == NotificationEmailOutboxStatus.PROCESSING
                                        && item.getAttemptCount() >= properties.maxAttempts()) {
                                    item.markExhaustedProcessing(
                                            "PROCESSING_TIMEOUT_EXHAUSTED", now);
                                    log.warn(
                                            "Notification email exhausted after processing timeout:"
                                                    + " {}",
                                            item);
                                    continue;
                                }
                                item.markProcessing(now);
                                readyToProcess.add(
                                        new ClaimedItem(
                                                item.getId(),
                                                item.getAttemptCount(),
                                                item.getLockedAt()));
                            }
                            outboxRepository.saveAllAndFlush(batch);
                            return readyToProcess;
                        });
        return claimed != null ? claimed : List.of();
    }

    private void processSingle(ClaimedItem claimed, EmailSender emailSender) {
        PrepareResult prepared =
                transactionTemplate.execute(status -> prepareOrSkip(claimed));
        if (prepared == null || prepared.message() == null) {
            return;
        }

        ClaimedItem activeLease = prepared.lease();
        try {
            emailSender.send(prepared.message());
            finishSent(activeLease);
        } catch (EmailSendException ex) {
            finishFailure(activeLease, ex.getErrorCode());
        } catch (RuntimeException ex) {
            finishFailure(activeLease, "SMTP_UNEXPECTED_ERROR");
        }
    }

    private PrepareResult prepareOrSkip(ClaimedItem claimed) {
        Optional<NotificationEmailOutbox> maybeOutbox = outboxRepository.findById(claimed.id());
        if (maybeOutbox.isEmpty()) {
            return PrepareResult.none();
        }
        NotificationEmailOutbox outbox = maybeOutbox.get();
        if (!outbox.matchesLease(claimed.attemptCount(), claimed.lockedAt())) {
            log.warn("Notification email lease lost before prepare: {}", outbox);
            return PrepareResult.none();
        }

        Instant now = nowMicros();
        Optional<Notification> maybeNotification =
                notificationRepository.findByIdAndAcademyIdAndRecipientUserId(
                        outbox.getNotificationId(),
                        outbox.getAcademyId(),
                        outbox.getRecipientUserId());
        if (maybeNotification.isEmpty()) {
            return skipAndLog(outbox, "MISSING_NOTIFICATION", now);
        }

        Optional<User> maybeUser = userRepository.findById(outbox.getRecipientUserId());
        if (maybeUser.isEmpty()) {
            return skipAndLog(outbox, "MISSING_USER", now);
        }
        User user = maybeUser.get();
        if (user.getStatus() != UserStatus.ACTIVE) {
            return skipAndLog(outbox, "USER_INACTIVE", now);
        }
        if (!membershipRepository.existsEligibleActiveMember(
                user.getId(), outbox.getAcademyId())) {
            return skipAndLog(outbox, "MEMBERSHIP_INACTIVE", now);
        }
        if (!NotificationEmailProperties.isValidEmailAddress(user.getEmail())) {
            return skipAndLog(outbox, "INVALID_RECIPIENT_EMAIL", now);
        }

        // Renova locked_at imediatamente antes do I/O SMTP para evitar expiração em lotes longos.
        outbox.renewLease(now);
        outboxRepository.saveAndFlush(outbox);

        EmailMessage message =
                NotificationEmailTemplate.compose(
                        user.getEmail(), maybeNotification.get(), properties.publicAppUrl());
        return PrepareResult.ready(
                message,
                new ClaimedItem(outbox.getId(), outbox.getAttemptCount(), outbox.getLockedAt()));
    }

    private PrepareResult skipAndLog(
            NotificationEmailOutbox outbox, String reasonCode, Instant now) {
        outbox.markSkipped(reasonCode, now);
        outboxRepository.saveAndFlush(outbox);
        log.info("Notification email skipped reason={}: {}", outbox.getLastErrorCode(), outbox);
        return PrepareResult.none();
    }

    private void finishSent(ClaimedItem lease) {
        transactionTemplate.executeWithoutResult(
                status ->
                        outboxRepository
                                .findById(lease.id())
                                .ifPresent(
                                        outbox -> {
                                            if (!outbox.matchesLease(
                                                    lease.attemptCount(), lease.lockedAt())) {
                                                log.warn(
                                                        "Notification email lease lost before"
                                                                + " SENT: {}",
                                                        outbox);
                                                return;
                                            }
                                            outbox.markSent(nowMicros());
                                            outboxRepository.saveAndFlush(outbox);
                                            log.info("Notification email delivered: {}", outbox);
                                        }));
    }

    private void finishFailure(ClaimedItem lease, String errorCode) {
        transactionTemplate.executeWithoutResult(
                status ->
                        outboxRepository
                                .findById(lease.id())
                                .ifPresent(
                                        outbox -> {
                                            if (!outbox.matchesLease(
                                                    lease.attemptCount(), lease.lockedAt())) {
                                                log.warn(
                                                        "Notification email lease lost before"
                                                                + " FAILURE: {}",
                                                        outbox);
                                                return;
                                            }
                                            outbox.markRetryOrFailed(
                                                    errorCode,
                                                    properties.maxAttempts(),
                                                    properties.initialBackoff(),
                                                    properties.maxBackoff(),
                                                    nowMicros());
                                            outboxRepository.saveAndFlush(outbox);
                                            log.warn(
                                                    "Notification email failed errorCode={}: {}",
                                                    outbox.getLastErrorCode(),
                                                    outbox);
                                        }));
    }

    private Instant nowMicros() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    record ClaimedItem(UUID id, int attemptCount, Instant lockedAt) {}

    private record PrepareResult(EmailMessage message, ClaimedItem lease) {
        static PrepareResult none() {
            return new PrepareResult(null, null);
        }

        static PrepareResult ready(EmailMessage message, ClaimedItem lease) {
            return new PrepareResult(message, lease);
        }
    }
}
