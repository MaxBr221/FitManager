package com.fitmanager.notification;

/** Estados de entrega na outbox persistida de e-mail (NOT-03). */
public enum NotificationEmailOutboxStatus {
    PENDING,
    PROCESSING,
    SENT,
    FAILED,
    SKIPPED
}
