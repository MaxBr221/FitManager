package com.fitmanager.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fitmanager.identity.UserAcademyMembershipRepository;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

@Tag("unit")
class ReminderDispatcherTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-25T15:00:00Z");
    private static final int BATCH_SIZE = 10;

    private final ReminderRepository reminderRepository = mock(ReminderRepository.class);
    private final UserAcademyMembershipRepository membershipRepository =
            mock(UserAcademyMembershipRepository.class);
    private final NotificationService notificationService = mock(NotificationService.class);
    private final Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private final PlatformTransactionManager txManager = new NoOpTransactionManager();

    private ReminderDispatcher buildDispatcher(boolean enabled) {
        return new ReminderDispatcher(
                reminderRepository,
                membershipRepository,
                notificationService,
                new ReminderProperties(enabled, BATCH_SIZE, 60_000L),
                clock,
                txManager);
    }

    private Reminder buildReminder(UUID academyId, UUID userId, String title, boolean sendEmail) {
        return Reminder.create(
                academyId,
                userId,
                title,
                "Hora de treinar.",
                Set.of(DayOfWeek.FRIDAY),
                LocalTime.of(12, 0),
                ZoneId.of(Reminder.DEFAULT_TIMEZONE),
                sendEmail,
                FIXED_NOW.minusSeconds(3600));
    }

    @Test
    void returnsZeroWhenDisabledOrNoDueReminders() {
        assertThat(buildDispatcher(false).dispatchDueReminders()).isZero();
        verifyNoInteractions(reminderRepository, notificationService);

        when(reminderRepository.findDueIds(FIXED_NOW, BATCH_SIZE)).thenReturn(List.of());
        assertThat(buildDispatcher(true).dispatchDueReminders()).isZero();
        verify(reminderRepository).findDueIds(FIXED_NOW, BATCH_SIZE);
        verifyNoInteractions(notificationService);
    }

    @Test
    void dispatchesDueReminderAdvancesScheduleAndNotifiesWithEmailFlag() {
        UUID academyId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        Reminder reminder = buildReminder(academyId, userId, "Treino A", true);

        when(reminderRepository.findDueIds(FIXED_NOW, BATCH_SIZE))
                .thenReturn(List.of(reminder.getId()));
        when(reminderRepository.lockDueById(reminder.getId(), FIXED_NOW))
                .thenReturn(Optional.of(reminder));
        when(membershipRepository.existsEligibleActiveMember(userId, academyId)).thenReturn(true);

        int dispatched = buildDispatcher(true).dispatchDueReminders();

        assertThat(dispatched).isEqualTo(1);
        assertThat(reminder.getLastTriggeredAt()).isEqualTo(FIXED_NOW);
        // 2026-12-25 é sexta-feira 12:00 America/Sao_Paulo (15:00Z); próxima sexta é 2027-01-01T15:00Z.
        assertThat(reminder.getNextTriggerAt()).isEqualTo(Instant.parse("2027-01-01T15:00:00Z"));
        verify(notificationService)
                .notifyReminder(
                        eq(academyId),
                        eq(userId),
                        eq(reminder.getId()),
                        eq("Treino A"),
                        eq("Hora de treinar."),
                        eq(true),
                        eq(FIXED_NOW));
        verify(reminderRepository).saveAndFlush(reminder);
    }

    @Test
    void disablesIneligibleReminderWithoutNotifyingAndSkipsUnclaimedLock() {
        UUID academyId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID lostLockId = UUID.randomUUID();
        Reminder reminder = buildReminder(academyId, userId, "Treino B", false);

        when(reminderRepository.findDueIds(FIXED_NOW, BATCH_SIZE))
                .thenReturn(List.of(lostLockId, reminder.getId()));
        when(reminderRepository.lockDueById(lostLockId, FIXED_NOW)).thenReturn(Optional.empty());
        when(reminderRepository.lockDueById(reminder.getId(), FIXED_NOW))
                .thenReturn(Optional.of(reminder));
        when(membershipRepository.existsEligibleActiveMember(userId, academyId)).thenReturn(false);

        int dispatched = buildDispatcher(true).dispatchDueReminders();

        assertThat(dispatched).isZero();
        assertThat(reminder.isEnabled()).isFalse();
        assertThat(reminder.getNextTriggerAt()).isNull();
        verify(reminderRepository).saveAndFlush(reminder);
        verifyNoInteractions(notificationService);
    }

    @Test
    void isolatesFailurePerReminderSoSubsequentItemsStillDispatch() {
        UUID academyId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        Reminder failing = buildReminder(academyId, userId, "Falha", false);
        Reminder healthy = buildReminder(academyId, userId, "Saudável", false);

        when(reminderRepository.findDueIds(FIXED_NOW, BATCH_SIZE))
                .thenReturn(List.of(failing.getId(), healthy.getId()));
        when(reminderRepository.lockDueById(failing.getId(), FIXED_NOW))
                .thenReturn(Optional.of(failing));
        when(reminderRepository.lockDueById(healthy.getId(), FIXED_NOW))
                .thenReturn(Optional.of(healthy));
        when(membershipRepository.existsEligibleActiveMember(userId, academyId)).thenReturn(true);

        doThrow(new IllegalStateException("erro transitório"))
                .when(notificationService)
                .notifyReminder(
                        eq(academyId),
                        eq(userId),
                        eq(failing.getId()),
                        eq("Falha"),
                        any(),
                        eq(false),
                        eq(FIXED_NOW));

        int dispatched = buildDispatcher(true).dispatchDueReminders();

        assertThat(dispatched).isEqualTo(1);
        assertThat(failing.getLastTriggeredAt()).isNull();
        assertThat(healthy.getLastTriggeredAt()).isEqualTo(FIXED_NOW);
        assertThat(healthy.getNextTriggerAt()).isEqualTo(Instant.parse("2027-01-01T15:00:00Z"));
        verify(notificationService)
                .notifyReminder(
                        eq(academyId),
                        eq(userId),
                        eq(healthy.getId()),
                        eq("Saudável"),
                        eq("Hora de treinar."),
                        eq(false),
                        eq(FIXED_NOW));
        verify(reminderRepository, never()).saveAndFlush(failing);
        verify(reminderRepository).saveAndFlush(healthy);
    }
}
