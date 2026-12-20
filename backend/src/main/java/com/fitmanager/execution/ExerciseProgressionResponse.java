package com.fitmanager.execution;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Evolução cronológica de cargas e volume de um exercício sobre séries concluídas (EVO-06). */
public record ExerciseProgressionResponse(
        UUID exerciseId,
        Instant from,
        Instant to,
        int totalSessions,
        BigDecimal overallMaxLoadKg,
        BigDecimal firstMaxLoadKg,
        BigDecimal latestMaxLoadKg,
        BigDecimal loadDeltaKg,
        List<ExerciseProgressionPointResponse> points) {

    public ExerciseProgressionResponse {
        Objects.requireNonNull(exerciseId, "exerciseId não pode ser nulo.");
        Objects.requireNonNull(from, "from não pode ser nulo.");
        Objects.requireNonNull(to, "to não pode ser nulo.");
        points = List.copyOf(Objects.requireNonNull(points, "points não pode ser nulo."));
    }
}
