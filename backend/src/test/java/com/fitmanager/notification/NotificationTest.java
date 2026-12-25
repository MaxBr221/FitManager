package com.fitmanager.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.common.exception.BusinessRuleException;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class NotificationTest {

    private static final UUID ACADEMY_ID = UUID.randomUUID();
    private static final UUID RECIPIENT_ID = UUID.randomUUID();
    private static final UUID PLAN_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-24T15:00:00Z");

    @Test
    void createsUnreadNotificationMarksReadIdempotentlyAndMasksToString() {
        Notification notification =
                Notification.create(
                        ACADEMY_ID,
                        RECIPIENT_ID,
                        NotificationType.WORKOUT_PLAN_RELEASED,
                        "WORKOUT_PLAN",
                        PLAN_ID,
                        "  Nova ficha liberada  ",
                        "  A ficha \"Hipertrofia\" foi liberada.  ",
                        NOW);

        assertThat(notification.getId()).isNotNull();
        assertThat(notification.getAcademyId()).isEqualTo(ACADEMY_ID);
        assertThat(notification.getRecipientUserId()).isEqualTo(RECIPIENT_ID);
        assertThat(notification.getType()).isEqualTo(NotificationType.WORKOUT_PLAN_RELEASED);
        assertThat(notification.getReferenceType()).isEqualTo("WORKOUT_PLAN");
        assertThat(notification.getReferenceId()).isEqualTo(PLAN_ID);
        assertThat(notification.getTitle()).isEqualTo("Nova ficha liberada");
        assertThat(notification.getMessage()).isEqualTo("A ficha \"Hipertrofia\" foi liberada.");
        assertThat(notification.isRead()).isFalse();
        assertThat(notification.getReadAt()).isNull();

        String text = notification.toString();
        assertThat(text)
                .doesNotContain("Nova ficha liberada")
                .doesNotContain("Hipertrofia")
                .doesNotContain(RECIPIENT_ID.toString());

        Instant firstRead = NOW.plusSeconds(30);
        Instant secondRead = NOW.plusSeconds(90);
        notification.markAsRead(firstRead);
        notification.markAsRead(secondRead);
        assertThat(notification.isRead()).isTrue();
        assertThat(notification.getReadAt()).isEqualTo(firstRead);
    }

    @Test
    void validatesReferencePairingBlankContentAndReadTimestamp() {
        assertThatThrownBy(
                        () ->
                                Notification.create(
                                        ACADEMY_ID,
                                        RECIPIENT_ID,
                                        NotificationType.WORKOUT_PLAN_RELEASED,
                                        "WORKOUT_PLAN",
                                        null,
                                        "Título",
                                        "Mensagem",
                                        NOW))
                .isInstanceOf(BusinessRuleException.class);

        assertThatThrownBy(
                        () ->
                                Notification.create(
                                        ACADEMY_ID,
                                        RECIPIENT_ID,
                                        NotificationType.WORKOUT_PLAN_UPDATED,
                                        null,
                                        PLAN_ID,
                                        "Título",
                                        "Mensagem",
                                        NOW))
                .isInstanceOf(BusinessRuleException.class);

        assertThatThrownBy(
                        () ->
                                Notification.create(
                                        ACADEMY_ID,
                                        RECIPIENT_ID,
                                        NotificationType.WORKOUT_PLAN_RELEASED,
                                        null,
                                        null,
                                        "   ",
                                        "Mensagem",
                                        NOW))
                .isInstanceOf(BusinessRuleException.class);

        assertThatThrownBy(
                        () ->
                                Notification.create(
                                        ACADEMY_ID,
                                        RECIPIENT_ID,
                                        NotificationType.WORKOUT_PLAN_RELEASED,
                                        null,
                                        null,
                                        "Título",
                                        "Mensagem\ninvalida",
                                        NOW))
                .isInstanceOf(BusinessRuleException.class);

        Notification valid =
                Notification.create(
                        ACADEMY_ID,
                        RECIPIENT_ID,
                        NotificationType.WORKOUT_PLAN_RELEASED,
                        null,
                        null,
                        "Título",
                        "Mensagem",
                        NOW);
        assertThatThrownBy(() -> valid.markAsRead(NOW.minusSeconds(1)))
                .isInstanceOf(BusinessRuleException.class);
    }
}
