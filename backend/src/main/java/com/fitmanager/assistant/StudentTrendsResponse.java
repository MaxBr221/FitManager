package com.fitmanager.assistant;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Relatório determinístico de tendências de treino para análise do profissional (IA-03). */
public record StudentTrendsResponse(
        UUID studentId,
        int windowDays,
        Instant windowStart,
        Instant windowEnd,
        long totalCompletedSessions,
        int minSessionsRequired,
        MetricTrend adherenceTrend,
        MetricTrend volumeTrend,
        List<ExerciseLoadTrend> exerciseTrends,
        String summaryText,
        String disclaimer,
        Instant generatedAt) {

    public record MetricTrend(
            TrendDirection direction,
            BigDecimal previousValue,
            BigDecimal currentValue,
            BigDecimal deltaValue,
            BigDecimal deltaPercent) {}

    public record ExerciseLoadTrend(
            UUID exerciseId,
            String exerciseName,
            TrendDirection direction,
            BigDecimal previousMaxLoadKg,
            BigDecimal currentMaxLoadKg,
            BigDecimal deltaLoadKg,
            BigDecimal deltaPercent) {

        @Override
        public String toString() {
            return "ExerciseLoadTrend[exerciseId="
                    + exerciseId
                    + ", direction="
                    + direction
                    + "]";
        }
    }

    @Override
    public String toString() {
        return "StudentTrendsResponse[studentId="
                + studentId
                + ", windowDays="
                + windowDays
                + ", totalCompletedSessions="
                + totalCompletedSessions
                + ", volumeDirection="
                + volumeTrend.direction()
                + "]";
    }
}
