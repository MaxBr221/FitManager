package com.fitmanager.notification;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.validation.DomainValidation;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Notificação interna persistida por academia e destinatário (NOT-01, ADR-0001).
 *
 * <p>{@code toString()} omite título, mensagem e destinatário para evitar vazamento de dados em
 * logs ({@code SEG-06}).
 */
@Entity
@Table(name = "notifications")
public class Notification {

    public static final int MAX_REFERENCE_TYPE_LENGTH = 40;
    public static final int MAX_TITLE_LENGTH = 140;
    public static final int MAX_MESSAGE_LENGTH = 500;

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "academy_id", nullable = false, updatable = false)
    private UUID academyId;

    @Column(name = "recipient_user_id", nullable = false, updatable = false)
    private UUID recipientUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 40, updatable = false)
    private NotificationType type;

    @Column(name = "reference_type", length = MAX_REFERENCE_TYPE_LENGTH, updatable = false)
    private String referenceType;

    @Column(name = "reference_id", updatable = false)
    private UUID referenceId;

    @Column(name = "title", nullable = false, length = MAX_TITLE_LENGTH, updatable = false)
    private String title;

    @Column(name = "message", nullable = false, length = MAX_MESSAGE_LENGTH, updatable = false)
    private String message;

    @Column(name = "read_at")
    private Instant readAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Notification() {}

    private Notification(
            UUID id,
            UUID academyId,
            UUID recipientUserId,
            NotificationType type,
            String referenceType,
            UUID referenceId,
            String title,
            String message,
            Instant createdAt) {
        this.id = id;
        this.academyId = academyId;
        this.recipientUserId = recipientUserId;
        this.type = type;
        this.referenceType = referenceType;
        this.referenceId = referenceId;
        this.title = title;
        this.message = message;
        this.readAt = null;
        this.createdAt = createdAt;
    }

    public static Notification create(
            UUID academyId,
            UUID recipientUserId,
            NotificationType type,
            String referenceType,
            UUID referenceId,
            String title,
            String message,
            Instant createdAt) {
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Objects.requireNonNull(recipientUserId, "recipientUserId não pode ser nulo.");
        Objects.requireNonNull(type, "type não pode ser nulo.");
        Objects.requireNonNull(createdAt, "createdAt não pode ser nulo.");

        String normalizedRefType =
                DomainValidation.normalizeOptionalSingleLineText(
                        referenceType,
                        MAX_REFERENCE_TYPE_LENGTH,
                        "Tipo de referência deve ter no máximo "
                                + MAX_REFERENCE_TYPE_LENGTH
                                + " caracteres.",
                        "Tipo de referência não deve conter caracteres de controle.");
        if ((normalizedRefType == null) != (referenceId == null)) {
            throw new BusinessRuleException(
                    "Referência da notificação deve informar tipo e identificador em conjunto.");
        }

        String normalizedTitle =
                DomainValidation.requireSingleLineText(
                        title,
                        MAX_TITLE_LENGTH,
                        "Título da notificação é obrigatório.",
                        "Título da notificação deve ter no máximo "
                                + MAX_TITLE_LENGTH
                                + " caracteres.",
                        "Título da notificação não deve conter quebras de linha ou caracteres de"
                                + " controle.");
        String normalizedMessage =
                DomainValidation.requireSingleLineText(
                        message,
                        MAX_MESSAGE_LENGTH,
                        "Mensagem da notificação é obrigatória.",
                        "Mensagem da notificação deve ter no máximo "
                                + MAX_MESSAGE_LENGTH
                                + " caracteres.",
                        "Mensagem da notificação não deve conter quebras de linha ou caracteres de"
                                + " controle.");

        return new Notification(
                UUID.randomUUID(),
                academyId,
                recipientUserId,
                type,
                normalizedRefType,
                referenceId,
                normalizedTitle,
                normalizedMessage,
                createdAt);
    }

    public void markAsRead(Instant readAt) {
        Objects.requireNonNull(readAt, "readAt não pode ser nulo.");
        if (this.readAt != null) {
            return;
        }
        if (readAt.isBefore(this.createdAt)) {
            throw new BusinessRuleException(
                    "Instante de leitura não pode ser anterior à criação da notificação.");
        }
        this.readAt = readAt;
    }

    public boolean isRead() {
        return readAt != null;
    }

    public UUID getId() {
        return id;
    }

    public UUID getAcademyId() {
        return academyId;
    }

    public UUID getRecipientUserId() {
        return recipientUserId;
    }

    public NotificationType getType() {
        return type;
    }

    public String getReferenceType() {
        return referenceType;
    }

    public UUID getReferenceId() {
        return referenceId;
    }

    public String getTitle() {
        return title;
    }

    public String getMessage() {
        return message;
    }

    public Instant getReadAt() {
        return readAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Notification other)) {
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
        return "Notification[id="
                + id
                + ", academyId="
                + academyId
                + ", type="
                + type
                + ", read="
                + isRead()
                + "]";
    }
}
