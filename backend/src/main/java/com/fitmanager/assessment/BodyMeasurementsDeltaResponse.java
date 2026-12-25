package com.fitmanager.assessment;

/** Deltas determinísticos das 11 circunferências corporais em cm com {@code toString()} mascarado. */
public record BodyMeasurementsDeltaResponse(
        MetricDeltaResponse neckCm,
        MetricDeltaResponse chestCm,
        MetricDeltaResponse waistCm,
        MetricDeltaResponse abdomenCm,
        MetricDeltaResponse hipCm,
        MetricDeltaResponse rightArmCm,
        MetricDeltaResponse leftArmCm,
        MetricDeltaResponse rightThighCm,
        MetricDeltaResponse leftThighCm,
        MetricDeltaResponse rightCalfCm,
        MetricDeltaResponse leftCalfCm) {

    @Override
    public String toString() {
        boolean hasAny =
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
        return "BodyMeasurementsDeltaResponse[hasValues=" + hasAny + "]";
    }
}
