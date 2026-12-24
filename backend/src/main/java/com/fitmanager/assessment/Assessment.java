package com.fitmanager.assessment;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.validation.DomainValidation;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * Avaliação Física opcional e privada de um Aluno dentro do Escopo de Academia (AVA-01, ADR-0001).
 *
 * <p>{@code toString()} omite autor, medidas e observações para evitar vazamento de dados de saúde
 * em logs ({@code SEG-06}).
 */
@Entity
@Table(name = "assessments")
public class Assessment {

    public static final int MAX_OBSERVATIONS_LENGTH = 2000;
    public static final BigDecimal MAX_WEIGHT_KG = new BigDecimal("500.00");
    public static final BigDecimal MAX_HEIGHT_CM = new BigDecimal("300.00");
    public static final BigDecimal MAX_BODY_FAT_PERCENT = new BigDecimal("75.00");
    public static final BigDecimal MAX_CIRCUMFERENCE_CM = new BigDecimal("300.00");

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "academy_id", nullable = false, updatable = false)
    private UUID academyId;

    @Column(name = "student_id", nullable = false, updatable = false)
    private UUID studentId;

    @Column(name = "author_user_id", nullable = false, updatable = false)
    private UUID authorUserId;

    @Column(name = "assessed_on", nullable = false)
    private LocalDate assessedOn;

    @Column(name = "weight_kg", precision = 5, scale = 2)
    private BigDecimal weightKg;

    @Column(name = "height_cm", precision = 5, scale = 2)
    private BigDecimal heightCm;

    @Column(name = "body_fat_percent", precision = 5, scale = 2)
    private BigDecimal bodyFatPercent;

    @Embedded
    private BodyMeasurements measurements;

    @Column(name = "observations", length = MAX_OBSERVATIONS_LENGTH)
    private String observations;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Assessment() {}

    private Assessment(
            UUID id,
            UUID academyId,
            UUID studentId,
            UUID authorUserId,
            LocalDate assessedOn,
            BigDecimal weightKg,
            BigDecimal heightCm,
            BigDecimal bodyFatPercent,
            BodyMeasurements measurements,
            String observations,
            Instant now) {
        this.id = id;
        this.academyId = academyId;
        this.studentId = studentId;
        this.authorUserId = authorUserId;
        this.assessedOn = assessedOn;
        this.weightKg = weightKg;
        this.heightCm = heightCm;
        this.bodyFatPercent = bodyFatPercent;
        this.measurements = measurements;
        this.observations = observations;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static Assessment createInitial(
            UUID academyId,
            UUID studentId,
            UUID authorUserId,
            LocalDate assessedOn,
            Instant now) {
        return create(
                academyId,
                studentId,
                authorUserId,
                assessedOn,
                null,
                null,
                null,
                BodyMeasurements.empty(),
                null,
                now);
    }

    public static Assessment create(
            UUID academyId,
            UUID studentId,
            UUID authorUserId,
            LocalDate assessedOn,
            BigDecimal weightKg,
            BigDecimal heightCm,
            BigDecimal bodyFatPercent,
            BodyMeasurements measurements,
            String observations,
            Instant now) {
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        Objects.requireNonNull(authorUserId, "authorUserId não pode ser nulo.");
        Objects.requireNonNull(assessedOn, "assessedOn não pode ser nulo.");
        Objects.requireNonNull(now, "now não pode ser nulo.");

        return new Assessment(
                UUID.randomUUID(),
                academyId,
                studentId,
                authorUserId,
                assessedOn,
                normalizeWeightKg(weightKg),
                normalizeHeightCm(heightCm),
                normalizeBodyFatPercent(bodyFatPercent),
                measurements != null ? measurements : BodyMeasurements.empty(),
                normalizeObservations(observations),
                now);
    }

    public void updateAssessedOn(LocalDate assessedOn, Instant now) {
        Objects.requireNonNull(assessedOn, "assessedOn não pode ser nulo.");
        validateUpdatedAt(now);
        this.assessedOn = assessedOn;
        this.updatedAt = now;
    }

    public void updateBiometrics(
            BigDecimal weightKg, BigDecimal heightCm, BigDecimal bodyFatPercent, Instant now) {
        validateUpdatedAt(now);
        BigDecimal normalizedWeight = normalizeWeightKg(weightKg);
        BigDecimal normalizedHeight = normalizeHeightCm(heightCm);
        BigDecimal normalizedBodyFat = normalizeBodyFatPercent(bodyFatPercent);
        this.weightKg = normalizedWeight;
        this.heightCm = normalizedHeight;
        this.bodyFatPercent = normalizedBodyFat;
        this.updatedAt = now;
    }

    public void updateMeasurements(BodyMeasurements measurements, Instant now) {
        validateUpdatedAt(now);
        this.measurements = measurements != null ? measurements : BodyMeasurements.empty();
        this.updatedAt = now;
    }

    public void updateObservations(String observations, Instant now) {
        validateUpdatedAt(now);
        this.observations = normalizeObservations(observations);
        this.updatedAt = now;
    }

    private void validateUpdatedAt(Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        if (now.isBefore(createdAt)) {
            throw new BusinessRuleException(
                    "Instante de atualização não pode ser anterior à criação da avaliação.");
        }
    }

    private static BigDecimal normalizeWeightKg(BigDecimal value) {
        return DomainValidation.normalizeOptionalDecimal(
                value, BigDecimal.ZERO, false, MAX_WEIGHT_KG, "Peso", "kg");
    }

    private static BigDecimal normalizeHeightCm(BigDecimal value) {
        return DomainValidation.normalizeOptionalDecimal(
                value, BigDecimal.ZERO, false, MAX_HEIGHT_CM, "Altura", "cm");
    }

    private static BigDecimal normalizeBodyFatPercent(BigDecimal value) {
        return DomainValidation.normalizeOptionalDecimal(
                value, BigDecimal.ZERO, true, MAX_BODY_FAT_PERCENT, "Percentual de gordura", "%");
    }

    private static String normalizeObservations(String observations) {
        return DomainValidation.normalizeOptionalMultilineText(
                observations,
                MAX_OBSERVATIONS_LENGTH,
                "Observações devem ter no máximo " + MAX_OBSERVATIONS_LENGTH + " caracteres.",
                "Observações não devem conter caracteres de controle inválidos.");
    }

    public UUID getId() {
        return id;
    }

    public UUID getAcademyId() {
        return academyId;
    }

    public UUID getStudentId() {
        return studentId;
    }

    public UUID getAuthorUserId() {
        return authorUserId;
    }

    public LocalDate getAssessedOn() {
        return assessedOn;
    }

    public BigDecimal getWeightKg() {
        return weightKg;
    }

    public BigDecimal getHeightCm() {
        return heightCm;
    }

    public BigDecimal getBodyFatPercent() {
        return bodyFatPercent;
    }

    public BodyMeasurements getMeasurements() {
        return measurements != null ? measurements : BodyMeasurements.empty();
    }

    public String getObservations() {
        return observations;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Assessment other)) {
            return false;
        }
        return id != null && Objects.equals(id, other.getId());
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }

    @Override
    public String toString() {
        return "Assessment[id="
                + id
                + ", academyId="
                + academyId
                + ", studentId="
                + studentId
                + ", assessedOn="
                + assessedOn
                + "]";
    }
}
