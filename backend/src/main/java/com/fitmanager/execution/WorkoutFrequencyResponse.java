package com.fitmanager.execution;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/** Indicador consolidado de frequência real de sessões concluídas no período UTC (EVO-06). */
public record WorkoutFrequencyResponse(
        Instant from,
        Instant to,
        int inclusiveDays,
        int totalCompletedSessions,
        int distinctTrainingDays,
        BigDecimal averageSessionsPerWeek,
        int currentStreakDays,
        List<WeeklyFrequencyItemResponse> weeklyBreakdown) {

    public WorkoutFrequencyResponse {
        Objects.requireNonNull(from, "from não pode ser nulo.");
        Objects.requireNonNull(to, "to não pode ser nulo.");
        Objects.requireNonNull(averageSessionsPerWeek, "averageSessionsPerWeek não pode ser nulo.");
        weeklyBreakdown =
                List.copyOf(Objects.requireNonNull(weeklyBreakdown, "weeklyBreakdown não pode ser nulo."));
    }
}
