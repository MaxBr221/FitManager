package com.fitmanager.audit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/**
 * Registro append-only de uma ação administrativa: guarda apenas identificadores e enums, sem dados
 * pessoais (ADR-0001 §4).
 */
@Entity
@Immutable
@Table(name = "administrative_audit_events")
public class AdministrativeAuditEvent {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @Column(name = "actor_user_id", nullable = false, updatable = false)
    private UUID actorUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "origin", nullable = false, updatable = false, length = 32)
    private AuditOrigin origin;

    @Column(name = "academy_id", nullable = false, updatable = false)
    private UUID academyId;

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, updatable = false, length = 64)
    private AdministrativeAction action;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false, updatable = false, length = 32)
    private AuditTargetType targetType;

    @Column(name = "target_id", nullable = false, updatable = false)
    private UUID targetId;

    protected AdministrativeAuditEvent() {}

    private AdministrativeAuditEvent(
            UUID id,
            Instant occurredAt,
            UUID actorUserId,
            AuditOrigin origin,
            UUID academyId,
            AdministrativeAction action,
            AuditTargetType targetType,
            UUID targetId) {
        this.id = id;
        this.occurredAt = occurredAt;
        this.actorUserId = actorUserId;
        this.origin = origin;
        this.academyId = academyId;
        this.action = action;
        this.targetType = targetType;
        this.targetId = targetId;
    }

    public static AdministrativeAuditEvent record(
            UUID actorUserId,
            AuditOrigin origin,
            UUID academyId,
            AdministrativeAction action,
            AuditTargetType targetType,
            UUID targetId,
            Instant occurredAt) {
        return new AdministrativeAuditEvent(
                UUID.randomUUID(),
                Objects.requireNonNull(occurredAt, "occurredAt não pode ser nulo."),
                Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo."),
                Objects.requireNonNull(origin, "origin não pode ser nulo."),
                Objects.requireNonNull(academyId, "academyId não pode ser nulo."),
                Objects.requireNonNull(action, "action não pode ser nulo."),
                Objects.requireNonNull(targetType, "targetType não pode ser nulo."),
                Objects.requireNonNull(targetId, "targetId não pode ser nulo."));
    }

    public UUID getId() {
        return id;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public UUID getActorUserId() {
        return actorUserId;
    }

    public AuditOrigin getOrigin() {
        return origin;
    }

    public UUID getAcademyId() {
        return academyId;
    }

    public AdministrativeAction getAction() {
        return action;
    }

    public AuditTargetType getTargetType() {
        return targetType;
    }

    public UUID getTargetId() {
        return targetId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof AdministrativeAuditEvent other)) {
            return false;
        }
        return id != null && Objects.equals(id, other.getId());
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
