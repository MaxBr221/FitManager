package com.fitmanager.notification;

import com.fitmanager.identity.UserAcademyMembershipRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Processa lembretes vencidos isoladamente (uma transação {@code REQUIRES_NEW} por item com {@code
 * FOR UPDATE SKIP LOCKED}) para evitar *head-of-line blocking*, gerando notificações internas
 * ({@code NOT-01}) e enfileirando e-mail opcional na outbox ({@code NOT-03}) (NOT-04).
 */
@Service
public class ReminderDispatcher {

    private static final Logger log = LoggerFactory.getLogger(ReminderDispatcher.class);

    private final ReminderRepository reminderRepository;
    private final UserAcademyMembershipRepository membershipRepository;
    private final NotificationService notificationService;
    private final ReminderProperties properties;
    private final Clock clock;
    private final TransactionTemplate transactionTemplate;

    public ReminderDispatcher(
            ReminderRepository reminderRepository,
            UserAcademyMembershipRepository membershipRepository,
            NotificationService notificationService,
            ReminderProperties properties,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.reminderRepository =
                Objects.requireNonNull(reminderRepository, "reminderRepository não pode ser nulo.");
        this.membershipRepository =
                Objects.requireNonNull(
                        membershipRepository, "membershipRepository não pode ser nulo.");
        this.notificationService =
                Objects.requireNonNull(
                        notificationService, "notificationService não pode ser nulo.");
        this.properties = Objects.requireNonNull(properties, "properties não pode ser nulo.");
        this.clock = Objects.requireNonNull(clock, "clock não pode ser nulo.");
        TransactionTemplate template =
                new TransactionTemplate(
                        Objects.requireNonNull(
                                transactionManager, "transactionManager não pode ser nulo."));
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.transactionTemplate = template;
    }

    public int dispatchDueReminders() {
        if (!properties.enabled()) {
            return 0;
        }
        Instant snapshotNow = clock.instant().truncatedTo(ChronoUnit.MICROS);
        List<UUID> dueIds =
                transactionTemplate.execute(
                        status -> reminderRepository.findDueIds(snapshotNow, properties.batchSize()));
        if (dueIds == null || dueIds.isEmpty()) {
            return 0;
        }

        int count = 0;
        for (UUID reminderId : dueIds) {
            try {
                Boolean dispatched =
                        transactionTemplate.execute(
                                status -> dispatchSingle(reminderId, snapshotNow));
                if (Boolean.TRUE.equals(dispatched)) {
                    count++;
                }
            } catch (RuntimeException ex) {
                log.warn(
                        "Failed to dispatch reminderId={} errorType={}",
                        reminderId,
                        ex.getClass().getSimpleName());
            }
        }
        return count;
    }

    private boolean dispatchSingle(UUID reminderId, Instant now) {
        Optional<Reminder> maybeReminder = reminderRepository.lockDueById(reminderId, now);
        if (maybeReminder.isEmpty()) {
            return false;
        }
        Reminder reminder = maybeReminder.get();
        boolean eligible =
                membershipRepository.existsEligibleActiveMember(
                        reminder.getUserId(), reminder.getAcademyId());
        if (!eligible) {
            reminder.setEnabled(false, now);
            reminderRepository.saveAndFlush(reminder);
            log.info("Reminder disabled for inactive user/membership/academy: {}", reminder);
            return false;
        }

        notificationService.notifyReminder(
                reminder.getAcademyId(),
                reminder.getUserId(),
                reminder.getId(),
                reminder.getTitle(),
                reminder.getMessage(),
                reminder.isSendEmail(),
                now);
        reminder.advanceAfterTrigger(now);
        reminderRepository.saveAndFlush(reminder);
        log.info("Reminder dispatched: {}", reminder);
        return true;
    }
}
