package com.fitmanager.notification;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Registro de entrega na outbox de e-mail vinculado a uma notificação interna (NOT-03).
 *
 * <p>Não duplica e-mail, título ou mensagem do destinatário; esses dados são resolvidos no momento
 * do envio a partir de {@code users} e {@code notifications} ({@code SEG-06}).
 */
@Entity
@Table(name = "notification_email_outbox")
public class NotificationEmailOutbox {

    public static final int MAX_ERROR_CODE_LENGTH = 80;
    private static final Pattern SAFE_ERROR_CODE_PATTERN = Pattern.compile("^[A-Z0-9_]+$");

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "notification_id", nullable = false, updatable = false)
    private UUID notificationId;

    @Column(name = "academy_id", nullable = false, updatable = false)
    private UUID academyId;

    @Column(name = "recipient_user_id", nullable = false, updatable = false)
    private UUID recipientUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private NotificationEmailOutboxStatus status;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    @Column(name = "locked_at")
    private Instant lockedAt;

    @Column(name = "sent_at")
    private Instant sentAt;

    @Column(name = "last_error_code", length = MAX_ERROR_CODE_LENGTH)
    private String lastErrorCode;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected NotificationEmailOutbox() {}

    private NotificationEmailOutbox(
            UUID id,
            UUID notificationId,
            UUID academyId,
            UUID recipientUserId,
            Instant now) {
        this.id = id;
        this.notificationId = notificationId;
        this.academyId = academyId;
        this.recipientUserId = recipientUserId;
        this.status = NotificationEmailOutboxStatus.PENDING;
        this.attemptCount = 0;
        this.nextAttemptAt = now;
        this.lockedAt = null;
        this.sentAt = null;
        this.lastErrorCode = null;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static NotificationEmailOutbox enqueue(
            UUID notificationId, UUID academyId, UUID recipientUserId, Instant now) {
        Objects.requireNonNull(notificationId, "notificationId não pode ser nulo.");
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Objects.requireNonNull(recipientUserId, "recipientUserId não pode ser nulo.");
        Objects.requireNonNull(now, "now não pode ser nulo.");
        return new NotificationEmailOutbox(
                UUID.randomUUID(), notificationId, academyId, recipientUserId, now);
    }

    public void markProcessing(Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        if (this.status != NotificationEmailOutboxStatus.PENDING
                && this.status != NotificationEmailOutboxStatus.PROCESSING) {
            throw new IllegalStateException(
                    "Transição inválida para PROCESSING a partir de " + this.status + ".");
        }
        Instant safeNow = clampUpdatedAt(now);
        this.status = NotificationEmailOutboxStatus.PROCESSING;
        this.attemptCount += 1;
        this.lockedAt = safeNow;
        this.sentAt = null;
        this.updatedAt = safeNow;
    }

    public void renewLease(Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        requireProcessing("renovar lease");
        Instant safeNow = clampUpdatedAt(now);
        this.lockedAt = safeNow;
        this.updatedAt = safeNow;
    }

    public boolean matchesLease(int expectedAttemptCount, Instant expectedLockedAt) {
        return this.status == NotificationEmailOutboxStatus.PROCESSING
                && this.attemptCount == expectedAttemptCount
                && Objects.equals(this.lockedAt, expectedLockedAt);
    }

    public void markExhaustedProcessing(String errorCode, Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        requireProcessing("encerrar por timeout esgotado");
        Instant safeNow = clampUpdatedAt(now);
        this.status = NotificationEmailOutboxStatus.FAILED;
        this.lockedAt = null;
        this.sentAt = null;
        this.lastErrorCode = sanitizeCode(errorCode, "PROCESSING_TIMEOUT_EXHAUSTED");
        this.updatedAt = safeNow;
    }

    public void markSent(Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        requireProcessing("marcar como SENT");
        Instant safeNow = clampUpdatedAt(now);
        this.status = NotificationEmailOutboxStatus.SENT;
        this.lockedAt = null;
        this.sentAt = safeNow;
        this.lastErrorCode = null;
        this.updatedAt = safeNow;
    }

    public void markSkipped(String reasonCode, Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        requireProcessing("marcar como SKIPPED");
        this.status = NotificationEmailOutboxStatus.SKIPPED;
        this.lockedAt = null;
        this.sentAt = null;
        this.lastErrorCode = sanitizeCode(reasonCode, "SKIPPED");
        this.updatedAt = clampUpdatedAt(now);
    }

    public void markRetryOrFailed(
            String errorCode,
            int maxAttempts,
            Duration initialBackoff,
            Duration maxBackoff,
            Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        Objects.requireNonNull(initialBackoff, "initialBackoff não pode ser nulo.");
        Objects.requireNonNull(maxBackoff, "maxBackoff não pode ser nulo.");
        requireProcessing("registrar falha");
        Instant safeNow = clampUpdatedAt(now);

        this.lockedAt = null;
        this.sentAt = null;
        this.lastErrorCode = sanitizeCode(errorCode, "SMTP_SEND_FAILED");
        this.updatedAt = safeNow;

        if (this.attemptCount >= maxAttempts) {
            this.status = NotificationEmailOutboxStatus.FAILED;
            return;
        }

        this.status = NotificationEmailOutboxStatus.PENDING;
        this.nextAttemptAt =
                safeNow.plus(computeBackoff(this.attemptCount, initialBackoff, maxBackoff));
    }

    private void requireProcessing(String action) {
        if (this.status != NotificationEmailOutboxStatus.PROCESSING) {
            throw new IllegalStateException(
                    "Não é possível " + action + " a partir do estado " + this.status + ".");
        }
    }

    static Duration computeBackoff(int attemptCount, Duration initialBackoff, Duration maxBackoff) {
        int exponent = Math.max(0, Math.min(attemptCount - 1, 20));
        long multiplier = 1L << exponent;
        try {
            Duration candidate = initialBackoff.multipliedBy(multiplier);
            return candidate.compareTo(maxBackoff) > 0 ? maxBackoff : candidate;
        } catch (ArithmeticException ex) {
            return maxBackoff;
        }
    }

    private Instant clampUpdatedAt(Instant now) {
        return now.isBefore(this.createdAt) ? this.createdAt : now;
    }

    private static String sanitizeCode(String rawCode, String fallback) {
        if (rawCode == null || rawCode.isBlank()) {
            return fallback;
        }
        String trimmed = rawCode.strip();
        String truncated =
                trimmed.length() > MAX_ERROR_CODE_LENGTH
                        ? trimmed.substring(0, MAX_ERROR_CODE_LENGTH)
                        : trimmed;
        return SAFE_ERROR_CODE_PATTERN.matcher(truncated).matches() ? truncated : fallback;
    }

    public UUID getId() {
        return id;
    }

    public UUID getNotificationId() {
        return notificationId;
    }

    public UUID getAcademyId() {
        return academyId;
    }

    public UUID getRecipientUserId() {
        return recipientUserId;
    }

    public NotificationEmailOutboxStatus getStatus() {
        return status;
    }

    public int getAttemptCount() {
        return attemptCount;
    }

    public Instant getNextAttemptAt() {
        return nextAttemptAt;
    }

    public Instant getLockedAt() {
        return lockedAt;
    }

    public Instant getSentAt() {
        return sentAt;
    }

    public String getLastErrorCode() {
        return lastErrorCode;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof NotificationEmailOutbox other)) {
            return false;
        }
        return id != null && Objects.equals(id, other.getId());
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }

    @Override
    public String toString() {
        return "NotificationEmailOutbox[id="
                + id
                + ", notificationId="
                + notificationId
                + ", academyId="
                + academyId
                + ", status="
                + status
                + ", attemptCount="
                + attemptCount
                + "]";
    }
}
