package com.fitmanager.assessment;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Representação de saída das medidas corporais opcionais em centímetros sem expor valores em logs
 * ({@code SEG-06}).
 */
public record BodyMeasurementsResponse(
        BigDecimal neckCm,
        BigDecimal chestCm,
        BigDecimal waistCm,
        BigDecimal abdomenCm,
        BigDecimal hipCm,
        BigDecimal rightArmCm,
        BigDecimal leftArmCm,
        BigDecimal rightThighCm,
        BigDecimal leftThighCm,
        BigDecimal rightCalfCm,
        BigDecimal leftCalfCm) {

    public static BodyMeasurementsResponse from(BodyMeasurements measurements) {
        Objects.requireNonNull(measurements, "measurements não pode ser nulo.");
        return new BodyMeasurementsResponse(
                measurements.getNeckCm(),
                measurements.getChestCm(),
                measurements.getWaistCm(),
                measurements.getAbdomenCm(),
                measurements.getHipCm(),
                measurements.getRightArmCm(),
                measurements.getLeftArmCm(),
                measurements.getRightThighCm(),
                measurements.getLeftThighCm(),
                measurements.getRightCalfCm(),
                measurements.getLeftCalfCm());
    }

    @Override
    public String toString() {
        boolean hasValues =
                neckCm != null
                        || chestCm != null
                        || waistCm != null
                        || abdomenCm != null
                        || hipCm != null
                        || rightArmCm != null
                        || leftArmCm != null
                        || rightThighCm != null
                        || leftThighCm != null
                        || rightCalfCm != null
                        || leftCalfCm != null;
        return "BodyMeasurementsResponse[hasValues=" + hasValues + "]";
    }
}
