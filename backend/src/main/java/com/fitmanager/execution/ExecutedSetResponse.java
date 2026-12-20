package com.fitmanager.execution;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Visão de resposta de uma Série Executada sem expor identificadores internos de tenancy. */
public record ExecutedSetResponse(
        UUID id,
        int setNumber,
        Integer performedReps,
        BigDecimal performedLoadKg,
        boolean completed,
        String notes,
        Instant createdAt,
        Instant updatedAt) {

    public static ExecutedSetResponse from(ExecutedSet set) {
        Objects.requireNonNull(set, "set não pode ser nulo.");
        return new ExecutedSetResponse(
                set.getId(),
                set.getSetNumber(),
                set.getPerformedReps(),
                set.getPerformedLoadKg(),
                set.isCompleted(),
                set.getNotes(),
                set.getCreatedAt(),
                set.getUpdatedAt());
    }
}
