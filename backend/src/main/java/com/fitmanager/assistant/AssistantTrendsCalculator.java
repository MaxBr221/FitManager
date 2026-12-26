package com.fitmanager.assistant;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Cálculos puros e determinísticos de tendências ({@code BigDecimal}, {@code scale=2}, {@code
 * HALF_UP}) entre duas metades de janela temporal (IA-03).
 */
final class AssistantTrendsCalculator {

    static final BigDecimal THRESHOLD_PERCENT = new BigDecimal("5.00");
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private AssistantTrendsCalculator() {}

    static StudentTrendsResponse.MetricTrend calculateMetricTrend(
            BigDecimal previousRaw, BigDecimal currentRaw, boolean sufficientData) {
        BigDecimal previous = scale(previousRaw);
        BigDecimal current = scale(currentRaw);
        BigDecimal delta = current.subtract(previous).setScale(2, RoundingMode.HALF_UP);

        if (!sufficientData) {
            return new StudentTrendsResponse.MetricTrend(
                    TrendDirection.INSUFFICIENT_DATA, previous, current, delta, null);
        }
        if (previous.compareTo(BigDecimal.ZERO) == 0) {
            TrendDirection dir =
                    current.compareTo(BigDecimal.ZERO) > 0
                            ? TrendDirection.IMPROVING
                            : TrendDirection.STABLE;
            return new StudentTrendsResponse.MetricTrend(dir, previous, current, delta, null);
        }

        BigDecimal deltaPercent =
                delta.multiply(HUNDRED).divide(previous, 2, RoundingMode.HALF_UP);
        return new StudentTrendsResponse.MetricTrend(
                classifyPercent(deltaPercent), previous, current, delta, deltaPercent);
    }

    static TrendDirection classifyPercent(BigDecimal deltaPercent) {
        if (deltaPercent.compareTo(THRESHOLD_PERCENT) >= 0) {
            return TrendDirection.IMPROVING;
        }
        if (deltaPercent.compareTo(THRESHOLD_PERCENT.negate()) <= 0) {
            return TrendDirection.DECLINING;
        }
        return TrendDirection.STABLE;
    }

    static String buildSummaryText(
            int windowDays,
            long totalSessions,
            int minRequired,
            StudentTrendsResponse.MetricTrend adherence,
            StudentTrendsResponse.MetricTrend volume,
            List<StudentTrendsResponse.ExerciseLoadTrend> exerciseTrends) {
        if (totalSessions < minRequired) {
            return "Dados insuficientes nos últimos "
                    + windowDays
                    + " dias ("
                    + totalSessions
                    + " sessão(ões) concluída(s); mínimo de "
                    + minRequired
                    + " para apontar tendências).";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("Tendências nos últimos ").append(windowDays).append(" dias (")
                .append(totalSessions).append(" sessões concluídas): ");
        sb.append("aderência ").append(label(adherence.direction()))
                .append(" e volume total ").append(label(volume.direction())).append(".");
        long improving =
                exerciseTrends.stream()
                        .filter(e -> e.direction() == TrendDirection.IMPROVING)
                        .count();
        long stable =
                exerciseTrends.stream()
                        .filter(e -> e.direction() == TrendDirection.STABLE)
                        .count();
        long declining =
                exerciseTrends.stream()
                        .filter(e -> e.direction() == TrendDirection.DECLINING)
                        .count();
        if (!exerciseTrends.isEmpty()) {
            sb.append(" Entre ")
                    .append(exerciseTrends.size())
                    .append(" exercício(s) comparados: ")
                    .append(improving)
                    .append(" em alta, ")
                    .append(stable)
                    .append(" estável(is) e ")
                    .append(declining)
                    .append(" em queda.");
        }
        return sb.toString();
    }

    private static String label(TrendDirection direction) {
        return switch (direction) {
            case IMPROVING -> "em alta";
            case STABLE -> "estável";
            case DECLINING -> "em queda";
            case INSUFFICIENT_DATA -> "sem dados suficientes";
        };
    }

    static BigDecimal scale(BigDecimal value) {
        return value == null ? ZERO : value.setScale(2, RoundingMode.HALF_UP);
    }
}
