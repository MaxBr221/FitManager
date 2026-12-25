package com.fitmanager.notification;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Visão de resposta de uma notificação interna sem expor {@code academyId}, {@code
 * recipientUserId} nem conteúdo textual em logs ({@code SEG-06}).
 */
public record NotificationResponse(
        UUID id,
        NotificationType type,
        String referenceType,
        UUID referenceId,
        String title,
        String message,
        Instant readAt,
        Instant createdAt) {

    public static NotificationResponse from(Notification notification) {
        Objects.requireNonNull(notification, "notification não pode ser nulo.");
        return new NotificationResponse(
                notification.getId(),
                notification.getType(),
                notification.getReferenceType(),
                notification.getReferenceId(),
                notification.getTitle(),
                notification.getMessage(),
                notification.getReadAt(),
                notification.getCreatedAt());
    }

    @Override
    public String toString() {
        return "NotificationResponse[id="
                + id
                + ", type="
                + type
                + ", read="
                + (readAt != null)
                + "]";
    }
}
