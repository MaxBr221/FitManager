package com.fitmanager.assessment;

import com.fitmanager.common.validation.DomainValidation;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.math.BigDecimal;
import java.util.Objects;

/**
 * Medidas corporais opcionais em centímetros de uma Avaliação Física (AVA-01, AVA-03).
 *
 * <p>{@code toString()} omite valores numéricos para evitar vazamento de dados de saúde em logs
 * ({@code SEG-06}).
 */
@Embeddable
public class BodyMeasurements {

    @Column(name = "neck_cm", precision = 5, scale = 2)
    private BigDecimal neckCm;

    @Column(name = "chest_cm", precision = 5, scale = 2)
    private BigDecimal chestCm;

    @Column(name = "waist_cm", precision = 5, scale = 2)
    private BigDecimal waistCm;

    @Column(name = "abdomen_cm", precision = 5, scale = 2)
    private BigDecimal abdomenCm;

    @Column(name = "hip_cm", precision = 5, scale = 2)
    private BigDecimal hipCm;

    @Column(name = "right_arm_cm", precision = 5, scale = 2)
    private BigDecimal rightArmCm;

    @Column(name = "left_arm_cm", precision = 5, scale = 2)
    private BigDecimal leftArmCm;

    @Column(name = "right_thigh_cm", precision = 5, scale = 2)
    private BigDecimal rightThighCm;

    @Column(name = "left_thigh_cm", precision = 5, scale = 2)
    private BigDecimal leftThighCm;

    @Column(name = "right_calf_cm", precision = 5, scale = 2)
    private BigDecimal rightCalfCm;

    @Column(name = "left_calf_cm", precision = 5, scale = 2)
    private BigDecimal leftCalfCm;

    protected BodyMeasurements() {}

    private BodyMeasurements(Builder builder) {
        this.neckCm = normalizeCircumference(builder.neckCm, "Pescoço");
        this.chestCm = normalizeCircumference(builder.chestCm, "Peitoral");
        this.waistCm = normalizeCircumference(builder.waistCm, "Cintura");
        this.abdomenCm = normalizeCircumference(builder.abdomenCm, "Abdômen");
        this.hipCm = normalizeCircumference(builder.hipCm, "Quadril");
        this.rightArmCm = normalizeCircumference(builder.rightArmCm, "Braço direito");
        this.leftArmCm = normalizeCircumference(builder.leftArmCm, "Braço esquerdo");
        this.rightThighCm = normalizeCircumference(builder.rightThighCm, "Coxa direita");
        this.leftThighCm = normalizeCircumference(builder.leftThighCm, "Coxa esquerda");
        this.rightCalfCm = normalizeCircumference(builder.rightCalfCm, "Panturrilha direita");
        this.leftCalfCm = normalizeCircumference(builder.leftCalfCm, "Panturrilha esquerda");
    }

    public static BodyMeasurements empty() {
        return new BodyMeasurements(new Builder());
    }

    public static Builder builder() {
        return new Builder();
    }

    private static BigDecimal normalizeCircumference(BigDecimal value, String fieldLabel) {
        return DomainValidation.normalizeOptionalDecimal(
                value, BigDecimal.ZERO, false, Assessment.MAX_CIRCUMFERENCE_CM, fieldLabel, "cm");
    }

    public boolean isEmpty() {
        return neckCm == null
                && chestCm == null
                && waistCm == null
                && abdomenCm == null
                && hipCm == null
                && rightArmCm == null
                && leftArmCm == null
                && rightThighCm == null
                && leftThighCm == null
                && rightCalfCm == null
                && leftCalfCm == null;
    }

    public BigDecimal getNeckCm() {
        return neckCm;
    }

    public BigDecimal getChestCm() {
        return chestCm;
    }

    public BigDecimal getWaistCm() {
        return waistCm;
    }

    public BigDecimal getAbdomenCm() {
        return abdomenCm;
    }

    public BigDecimal getHipCm() {
        return hipCm;
    }

    public BigDecimal getRightArmCm() {
        return rightArmCm;
    }

    public BigDecimal getLeftArmCm() {
        return leftArmCm;
    }

    public BigDecimal getRightThighCm() {
        return rightThighCm;
    }

    public BigDecimal getLeftThighCm() {
        return leftThighCm;
    }

    public BigDecimal getRightCalfCm() {
        return rightCalfCm;
    }

    public BigDecimal getLeftCalfCm() {
        return leftCalfCm;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof BodyMeasurements that)) {
            return false;
        }
        return Objects.equals(neckCm, that.neckCm)
                && Objects.equals(chestCm, that.chestCm)
                && Objects.equals(waistCm, that.waistCm)
                && Objects.equals(abdomenCm, that.abdomenCm)
                && Objects.equals(hipCm, that.hipCm)
                && Objects.equals(rightArmCm, that.rightArmCm)
                && Objects.equals(leftArmCm, that.leftArmCm)
                && Objects.equals(rightThighCm, that.rightThighCm)
                && Objects.equals(leftThighCm, that.leftThighCm)
                && Objects.equals(rightCalfCm, that.rightCalfCm)
                && Objects.equals(leftCalfCm, that.leftCalfCm);
    }

    @Override
    public int hashCode() {
        return Objects.hash(
                neckCm,
                chestCm,
                waistCm,
                abdomenCm,
                hipCm,
                rightArmCm,
                leftArmCm,
                rightThighCm,
                leftThighCm,
                rightCalfCm,
                leftCalfCm);
    }

    @Override
    public String toString() {
        return "BodyMeasurements[hasValues=" + !isEmpty() + "]";
    }

    public static final class Builder {

        private BigDecimal neckCm;
        private BigDecimal chestCm;
        private BigDecimal waistCm;
        private BigDecimal abdomenCm;
        private BigDecimal hipCm;
        private BigDecimal rightArmCm;
        private BigDecimal leftArmCm;
        private BigDecimal rightThighCm;
        private BigDecimal leftThighCm;
        private BigDecimal rightCalfCm;
        private BigDecimal leftCalfCm;

        private Builder() {}

        public Builder neckCm(BigDecimal neckCm) {
            this.neckCm = neckCm;
            return this;
        }

        public Builder chestCm(BigDecimal chestCm) {
            this.chestCm = chestCm;
            return this;
        }

        public Builder waistCm(BigDecimal waistCm) {
            this.waistCm = waistCm;
            return this;
        }

        public Builder abdomenCm(BigDecimal abdomenCm) {
            this.abdomenCm = abdomenCm;
            return this;
        }

        public Builder hipCm(BigDecimal hipCm) {
            this.hipCm = hipCm;
            return this;
        }

        public Builder rightArmCm(BigDecimal rightArmCm) {
            this.rightArmCm = rightArmCm;
            return this;
        }

        public Builder leftArmCm(BigDecimal leftArmCm) {
            this.leftArmCm = leftArmCm;
            return this;
        }

        public Builder rightThighCm(BigDecimal rightThighCm) {
            this.rightThighCm = rightThighCm;
            return this;
        }

        public Builder leftThighCm(BigDecimal leftThighCm) {
            this.leftThighCm = leftThighCm;
            return this;
        }

        public Builder rightCalfCm(BigDecimal rightCalfCm) {
            this.rightCalfCm = rightCalfCm;
            return this;
        }

        public Builder leftCalfCm(BigDecimal leftCalfCm) {
            this.leftCalfCm = leftCalfCm;
            return this;
        }

        public BodyMeasurements build() {
            return new BodyMeasurements(this);
        }
    }
}
