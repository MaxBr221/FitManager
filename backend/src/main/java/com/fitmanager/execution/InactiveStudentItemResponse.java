package com.fitmanager.execution;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Item de aluno ativo sem sessão concluída recente, sem expor identificadores de tenancy (EVO-07). */
public record InactiveStudentItemResponse(
        UUID studentId,
        String name,
        String email,
        Instant registeredAt,
        Instant lastSessionStartedAt,
        Integer daysSinceLastSession,
        boolean neverTrained) {

    public InactiveStudentItemResponse {
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        Objects.requireNonNull(name, "name não pode ser nulo.");
        Objects.requireNonNull(email, "email não pode ser nulo.");
        Objects.requireNonNull(registeredAt, "registeredAt não pode ser nulo.");
    }

    public static InactiveStudentItemResponse from(
            InactiveStudentProjection projection, Instant asOf) {
        Objects.requireNonNull(projection, "projection não pode ser nulo.");
        Objects.requireNonNull(asOf, "asOf não pode ser nulo.");
        Instant lastStarted = projection.lastSessionStartedAt();
        boolean neverTrained = lastStarted == null;
        Integer daysSince =
                neverTrained
                        ? null
                        : Math.toIntExact(Math.max(0L, Duration.between(lastStarted, asOf).toDays()));
        return new InactiveStudentItemResponse(
                projection.studentId(),
                projection.name(),
                projection.email(),
                projection.registeredAt(),
                lastStarted,
                daysSince,
                neverTrained);
    }

    @Override
    public String toString() {
        return "InactiveStudentItemResponse[studentId="
                + studentId
                + ", daysSinceLastSession="
                + daysSinceLastSession
                + ", neverTrained="
                + neverTrained
                + "]";
    }
}
