package com.fitmanager.execution;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Ponto cronológico da evolução real de um exercício em uma sessão concluída (EVO-06). */
public record ExerciseProgressionPointResponse(
        UUID sessionId,
        Instant startedAt,
        int completedSets,
        int totalCompletedReps,
        BigDecimal maxLoadKg,
        BigDecimal totalVolumeKg,
        BigDecimal bestSetLoadKg,
        Integer bestSetReps) {

    public ExerciseProgressionPointResponse {
        Objects.requireNonNull(sessionId, "sessionId não pode ser nulo.");
        Objects.requireNonNull(startedAt, "startedAt não pode ser nulo.");
    }
}
