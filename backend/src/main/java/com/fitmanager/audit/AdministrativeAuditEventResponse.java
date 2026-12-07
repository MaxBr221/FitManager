package com.fitmanager.audit;

import java.time.Instant;
import java.util.UUID;

/** Representação pública de um registro administrativo, restrita a identificadores e enums. */
public record AdministrativeAuditEventResponse(
        UUID id,
        Instant occurredAt,
        UUID actorUserId,
        AuditOrigin origin,
        UUID academyId,
        AdministrativeAction action,
        AuditTargetType targetType,
        UUID targetId) {

    public static AdministrativeAuditEventResponse from(AdministrativeAuditEvent event) {
        return new AdministrativeAuditEventResponse(
                event.getId(),
                event.getOccurredAt(),
                event.getActorUserId(),
                event.getOrigin(),
                event.getAcademyId(),
                event.getAction(),
                event.getTargetType(),
                event.getTargetId());
    }
}
