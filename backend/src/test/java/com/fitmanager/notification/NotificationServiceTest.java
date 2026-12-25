package com.fitmanager.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class NotificationServiceTest {

    private static final UUID ACADEMY_ID = UUID.randomUUID();
    private static final UUID RECIPIENT_ID = UUID.randomUUID();
    private static final UUID PLAN_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-24T15:00:00Z");

    @Test
    void persistsReleasedAndUpdatedWorkoutPlanNotificationsWithFallbackTitle() {
        NotificationRepository repository = mock(NotificationRepository.class);
        NotificationEmailOutboxRepository outboxRepository =
                mock(NotificationEmailOutboxRepository.class);
        when(repository.saveAndFlush(any(Notification.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        NotificationService service =
                new NotificationService(
                        repository, outboxRepository, NotificationEmailProperties.disabled());

        Notification released =
                service.notifyWorkoutPlanReleased(
                        ACADEMY_ID, RECIPIENT_ID, PLAN_ID, "Hipertrofia A/B", NOW);
        assertThat(released.getType()).isEqualTo(NotificationType.WORKOUT_PLAN_RELEASED);
        assertThat(released.getReferenceType()).isEqualTo("WORKOUT_PLAN");
        assertThat(released.getReferenceId()).isEqualTo(PLAN_ID);
        assertThat(released.getMessage()).contains("Hipertrofia A/B");
        assertThat(released.isRead()).isFalse();

        Notification updated =
                service.notifyWorkoutPlanUpdated(ACADEMY_ID, RECIPIENT_ID, PLAN_ID, "   ", NOW);
        assertThat(updated.getType()).isEqualTo(NotificationType.WORKOUT_PLAN_UPDATED);
        assertThat(updated.getMessage()).contains("Treino");
        verify(outboxRepository, never()).saveAndFlush(any());
    }

    @Test
    void enqueuesEmailOutboxWhenEmailNotificationsAreEnabled() {
        NotificationRepository repository = mock(NotificationRepository.class);
        NotificationEmailOutboxRepository outboxRepository =
                mock(NotificationEmailOutboxRepository.class);
        when(repository.saveAndFlush(any(Notification.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        NotificationEmailProperties enabledProps =
                new NotificationEmailProperties(
                        true,
                        "no-reply@fitmanager.local",
                        "FitManager",
                        "https://app.fitmanager.local",
                        null,
                        null,
                        null,
                        null,
                        null,
                        null);
        NotificationService service =
                new NotificationService(repository, outboxRepository, enabledProps);

        service.notifyWorkoutPlanReleased(ACADEMY_ID, RECIPIENT_ID, PLAN_ID, "Ficha A", NOW);
        verify(outboxRepository).saveAndFlush(any(NotificationEmailOutbox.class));
    }

    @Test
    void enqueuesEmailForReminderOnlyWhenBothSendEmailAndEmailNotificationsAreEnabled() {
        NotificationRepository repository = mock(NotificationRepository.class);
        NotificationEmailOutboxRepository outboxRepository =
                mock(NotificationEmailOutboxRepository.class);
        when(repository.saveAndFlush(any(Notification.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        UUID reminderId = UUID.randomUUID();

        // MAIL_ENABLED=false com sendEmail=true -> cria notificação interna, zero outbox
        NotificationService disabledEmail =
                new NotificationService(
                        repository, outboxRepository, NotificationEmailProperties.disabled());
        Notification notif =
                disabledEmail.notifyReminder(
                        ACADEMY_ID, RECIPIENT_ID, reminderId, "Treino", "Hora de treinar.", true, NOW);
        assertThat(notif.getType()).isEqualTo(NotificationType.REMINDER);
        verify(outboxRepository, never()).saveAndFlush(any());

        // MAIL_ENABLED=true com sendEmail=false -> zero outbox
        NotificationEmailProperties enabledProps =
                new NotificationEmailProperties(
                        true,
                        "no-reply@fitmanager.local",
                        "FitManager",
                        "https://app.fitmanager.local",
                        null,
                        null,
                        null,
                        null,
                        null,
                        null);
        NotificationService enabledEmail =
                new NotificationService(repository, outboxRepository, enabledProps);
        enabledEmail.notifyReminder(
                ACADEMY_ID, RECIPIENT_ID, reminderId, "Água", "Hidrate-se.", false, NOW);
        verify(outboxRepository, never()).saveAndFlush(any());

        // MAIL_ENABLED=true com sendEmail=true -> enfileira na outbox
        enabledEmail.notifyReminder(
                ACADEMY_ID, RECIPIENT_ID, reminderId, "Treino", "Vamos!", true, NOW);
        verify(outboxRepository).saveAndFlush(any(NotificationEmailOutbox.class));
    }
}
