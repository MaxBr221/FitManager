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
 * Registro append-only de auditoria para ações administrativas, alterações relevantes em fichas e
 * mudanças em contas/permissões: guarda apenas identificadores e enums, sem dados pessoais
 * (ADR-0001 §4, SEG-10).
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

    @Column(name = "academy_id", nullable = true, updatable = false)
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
        Objects.requireNonNull(origin, "origin não pode ser nulo.");
        Objects.requireNonNull(action, "action não pode ser nulo.");
        Objects.requireNonNull(targetType, "targetType não pode ser nulo.");
        boolean globalTarget =
                targetType == AuditTargetType.USER || targetType == AuditTargetType.PLAN;
        if (globalTarget && academyId != null) {
            throw new IllegalArgumentException(
                    "Eventos de auditoria de " + targetType + " não devem possuir academyId.");
        }
        if (!globalTarget && academyId == null) {
            throw new IllegalArgumentException(
                    "academyId é obrigatório para eventos de auditoria do tipo " + targetType + ".");
        }
        validateActionAndOrigin(targetType, action, origin);
        return new AdministrativeAuditEvent(
                UUID.randomUUID(),
                Objects.requireNonNull(occurredAt, "occurredAt não pode ser nulo."),
                Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo."),
                origin,
                academyId,
                action,
                targetType,
                Objects.requireNonNull(targetId, "targetId não pode ser nulo."));
    }

    private static void validateActionAndOrigin(
            AuditTargetType targetType, AdministrativeAction action, AuditOrigin origin) {
        boolean valid =
                switch (targetType) {
                    case ACADEMY ->
                            origin == AuditOrigin.PLATFORM_ADMIN
                                    && switch (action) {
                                        case ACADEMY_CREATED,
                                                ACADEMY_UPDATED,
                                                ACADEMY_DEACTIVATED,
                                                ACADEMY_REACTIVATED,
                                                ACADEMY_PLAN_ASSIGNED ->
                                                true;
                                        default -> false;
                                    };
                    case MEMBERSHIP ->
                            switch (action) {
                                case PROFESSIONAL_LINKED,
                                        STUDENT_LINKED,
                                        PROFESSIONAL_UPDATED,
                                        PROFESSIONAL_INVITE_REISSUED,
                                        PROFESSIONAL_DEACTIVATED,
                                        PROFESSIONAL_REACTIVATED,
                                        STUDENT_DEACTIVATED,
                                        STUDENT_REACTIVATED ->
                                        true;
                                default -> false;
                            };
                    case WORKOUT_PLAN ->
                            origin == AuditOrigin.ACADEMY_SCOPE
                                    && switch (action) {
                                        case WORKOUT_PLAN_CREATED,
                                                WORKOUT_PLAN_UPDATED,
                                                WORKOUT_PLAN_RELEASED,
                                                WORKOUT_PLAN_ARCHIVED,
                                                WORKOUT_PLAN_DUPLICATED ->
                                                true;
                                        default -> false;
                                    };
                    case USER ->
                            origin == AuditOrigin.PLATFORM_ADMIN
                                    && (action == AdministrativeAction.USER_DEACTIVATED
                                            || action == AdministrativeAction.USER_REACTIVATED);
                    case PLAN ->
                            origin == AuditOrigin.PLATFORM_ADMIN
                                    && switch (action) {
                                        case PLAN_CREATED,
                                                PLAN_UPDATED,
                                                PLAN_DEACTIVATED,
                                                PLAN_REACTIVATED ->
                                                true;
                                        default -> false;
                                    };
                    case SUBSCRIPTION ->
                            origin == AuditOrigin.PLATFORM_ADMIN
                                    && switch (action) {
                                        case SUBSCRIPTION_CREATED,
                                                SUBSCRIPTION_ACTIVATED,
                                                SUBSCRIPTION_MARKED_PAST_DUE,
                                                SUBSCRIPTION_CANCELLED,
                                                SUBSCRIPTION_EXPIRED ->
                                                true;
                                        default -> false;
                                    };
                };
        if (!valid) {
            throw new IllegalArgumentException(
                    "Combinação inválida de auditoria: targetType="
                            + targetType
                            + ", action="
                            + action
                            + ", origin="
                            + origin
                            + ".");
        }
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
