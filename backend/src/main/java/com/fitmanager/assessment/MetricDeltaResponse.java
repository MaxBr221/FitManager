package com.fitmanager.assessment;

import java.math.BigDecimal;

/**
 * Diferença determinística entre dois valores de uma métrica corporal ({@code BigDecimal} escala
 * 2), com {@code toString()} mascarado ({@code SEG-06}).
 */
public record MetricDeltaResponse(
        BigDecimal from, BigDecimal to, BigDecimal delta, BigDecimal percentChange) {

    @Override
    public String toString() {
        return "MetricDeltaResponse[hasDelta=" + (delta != null) + "]";
    }
}
