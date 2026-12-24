package com.fitmanager.assessment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.common.exception.BusinessRuleException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class AssessmentTest {

    private static final UUID ACADEMY_ID = UUID.randomUUID();
    private static final UUID STUDENT_ID = UUID.randomUUID();
    private static final UUID AUTHOR_ID = UUID.randomUUID();
    private static final LocalDate ASSESSED_ON = LocalDate.of(2026, 12, 23);
    private static final Instant NOW = Instant.parse("2026-12-23T14:00:00Z");
    private static final Instant LATER = Instant.parse("2026-12-23T15:00:00Z");

    @Test
    void createInitialPersistsRequiredCoreFieldsWithEmptyOptionalData() {
        Assessment assessment =
                Assessment.createInitial(ACADEMY_ID, STUDENT_ID, AUTHOR_ID, ASSESSED_ON, NOW);

        assertThat(assessment.getId()).isNotNull();
        assertThat(assessment.getAcademyId()).isEqualTo(ACADEMY_ID);
        assertThat(assessment.getStudentId()).isEqualTo(STUDENT_ID);
        assertThat(assessment.getAuthorUserId()).isEqualTo(AUTHOR_ID);
        assertThat(assessment.getAssessedOn()).isEqualTo(ASSESSED_ON);
        assertThat(assessment.getWeightKg()).isNull();
        assertThat(assessment.getHeightCm()).isNull();
        assertThat(assessment.getBodyFatPercent()).isNull();
        assertThat(assessment.getMeasurements()).isEqualTo(BodyMeasurements.empty());
        assertThat(assessment.getMeasurements().isEmpty()).isTrue();
        assertThat(assessment.getObservations()).isNull();
        assertThat(assessment.getCreatedAt()).isEqualTo(NOW);
        assertThat(assessment.getUpdatedAt()).isEqualTo(NOW);
    }

    @Test
    void createNormalizesDecimalsToScaleTwoAndPreservesMultilineObservations() {
        BodyMeasurements measurements =
                BodyMeasurements.builder()
                        .neckCm(new BigDecimal("39"))
                        .chestCm(new BigDecimal("102.5"))
                        .waistCm(new BigDecimal("82.000"))
                        .abdomenCm(new BigDecimal("85.25"))
                        .hipCm(new BigDecimal("98.4"))
                        .rightArmCm(new BigDecimal("35.5"))
                        .leftArmCm(new BigDecimal("35.25"))
                        .rightThighCm(new BigDecimal("58"))
                        .leftThighCm(new BigDecimal("57.8"))
                        .rightCalfCm(new BigDecimal("38.5"))
                        .leftCalfCm(new BigDecimal("38.2"))
                        .build();

        Assessment assessment =
                Assessment.create(
                        ACADEMY_ID,
                        STUDENT_ID,
                        AUTHOR_ID,
                        ASSESSED_ON,
                        new BigDecimal("78.5"),
                        new BigDecimal("176"),
                        new BigDecimal("0"),
                        measurements,
                        "  Sem dor lombar.\nRetorno em 60 dias.  ",
                        NOW);

        assertThat(assessment.getWeightKg()).isEqualByComparingTo("78.50");
        assertThat(assessment.getWeightKg().scale()).isEqualTo(2);
        assertThat(assessment.getHeightCm()).isEqualByComparingTo("176.00");
        assertThat(assessment.getHeightCm().scale()).isEqualTo(2);
        assertThat(assessment.getBodyFatPercent()).isEqualByComparingTo("0.00");
        assertThat(assessment.getBodyFatPercent().scale()).isEqualTo(2);
        assertThat(assessment.getMeasurements().getNeckCm()).isEqualByComparingTo("39.00");
        assertThat(assessment.getMeasurements().getNeckCm().scale()).isEqualTo(2);
        assertThat(assessment.getMeasurements().getWaistCm()).isEqualByComparingTo("82.00");
        assertThat(assessment.getMeasurements().isEmpty()).isFalse();
        assertThat(assessment.getObservations())
                .isEqualTo("Sem dor lombar.\nRetorno em 60 dias.");
    }

    @Test
    void rejectsOutOfRangeOrOverlyPreciseBiometricsAndCircumferences() {
        assertThatThrownBy(
                        () ->
                                Assessment.create(
                                        ACADEMY_ID,
                                        STUDENT_ID,
                                        AUTHOR_ID,
                                        ASSESSED_ON,
                                        BigDecimal.ZERO,
                                        null,
                                        null,
                                        null,
                                        null,
                                        NOW))
                .isInstanceOf(BusinessRuleException.class);

        assertThatThrownBy(
                        () ->
                                Assessment.create(
                                        ACADEMY_ID,
                                        STUDENT_ID,
                                        AUTHOR_ID,
                                        ASSESSED_ON,
                                        new BigDecimal("500.01"),
                                        null,
                                        null,
                                        null,
                                        null,
                                        NOW))
                .isInstanceOf(BusinessRuleException.class);

        assertThatThrownBy(
                        () ->
                                Assessment.create(
                                        ACADEMY_ID,
                                        STUDENT_ID,
                                        AUTHOR_ID,
                                        ASSESSED_ON,
                                        new BigDecimal("78.125"),
                                        null,
                                        null,
                                        null,
                                        null,
                                        NOW))
                .isInstanceOf(BusinessRuleException.class);

        assertThatThrownBy(
                        () ->
                                Assessment.create(
                                        ACADEMY_ID,
                                        STUDENT_ID,
                                        AUTHOR_ID,
                                        ASSESSED_ON,
                                        null,
                                        new BigDecimal("300.01"),
                                        null,
                                        null,
                                        null,
                                        NOW))
                .isInstanceOf(BusinessRuleException.class);

        assertThatThrownBy(
                        () ->
                                Assessment.create(
                                        ACADEMY_ID,
                                        STUDENT_ID,
                                        AUTHOR_ID,
                                        ASSESSED_ON,
                                        null,
                                        null,
                                        new BigDecimal("-0.01"),
                                        null,
                                        null,
                                        NOW))
                .isInstanceOf(BusinessRuleException.class);

        assertThatThrownBy(
                        () ->
                                Assessment.create(
                                        ACADEMY_ID,
                                        STUDENT_ID,
                                        AUTHOR_ID,
                                        ASSESSED_ON,
                                        null,
                                        null,
                                        new BigDecimal("75.01"),
                                        null,
                                        null,
                                        NOW))
                .isInstanceOf(BusinessRuleException.class);

        assertThatThrownBy(
                        () ->
                                BodyMeasurements.builder()
                                        .waistCm(new BigDecimal("300.01"))
                                        .build())
                .isInstanceOf(BusinessRuleException.class);

        assertThatThrownBy(
                        () -> BodyMeasurements.builder().leftArmCm(BigDecimal.ZERO).build())
                .isInstanceOf(BusinessRuleException.class);

        assertThatThrownBy(
                        () ->
                                BodyMeasurements.builder()
                                        .rightThighCm(new BigDecimal("50.123"))
                                        .build())
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void rejectsInvalidObservationsAndTimestampBeforeCreation() {
        String tooLong = "a".repeat(Assessment.MAX_OBSERVATIONS_LENGTH + 1);
        assertThatThrownBy(
                        () ->
                                Assessment.create(
                                        ACADEMY_ID,
                                        STUDENT_ID,
                                        AUTHOR_ID,
                                        ASSESSED_ON,
                                        null,
                                        null,
                                        null,
                                        null,
                                        tooLong,
                                        NOW))
                .isInstanceOf(BusinessRuleException.class);

        assertThatThrownBy(
                        () ->
                                Assessment.create(
                                        ACADEMY_ID,
                                        STUDENT_ID,
                                        AUTHOR_ID,
                                        ASSESSED_ON,
                                        null,
                                        null,
                                        null,
                                        null,
                                        "Obs\u0000invalida",
                                        NOW))
                .isInstanceOf(BusinessRuleException.class);

        Assessment assessment =
                Assessment.createInitial(ACADEMY_ID, STUDENT_ID, AUTHOR_ID, ASSESSED_ON, NOW);

        assertThatThrownBy(
                        () ->
                                assessment.updateObservations(
                                        "texto", NOW.minusSeconds(1)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void updatesBiometricsMeasurementsAndObservationsAtomicallyWithoutMutatingOnError() {
        Assessment assessment =
                Assessment.create(
                        ACADEMY_ID,
                        STUDENT_ID,
                        AUTHOR_ID,
                        ASSESSED_ON,
                        new BigDecimal("80.00"),
                        new BigDecimal("180.00"),
                        new BigDecimal("15.50"),
                        BodyMeasurements.builder().waistCm(new BigDecimal("84.00")).build(),
                        "Nota inicial",
                        NOW);

        assertThatThrownBy(
                        () ->
                                assessment.updateBiometrics(
                                        new BigDecimal("82.00"),
                                        new BigDecimal("999.00"),
                                        new BigDecimal("16.00"),
                                        LATER))
                .isInstanceOf(BusinessRuleException.class);

        assertThat(assessment.getWeightKg()).isEqualByComparingTo("80.00");
        assertThat(assessment.getHeightCm()).isEqualByComparingTo("180.00");
        assertThat(assessment.getBodyFatPercent()).isEqualByComparingTo("15.50");
        assertThat(assessment.getUpdatedAt()).isEqualTo(NOW);

        assessment.updateBiometrics(
                new BigDecimal("79.5"), null, new BigDecimal("14.2"), LATER);
        assessment.updateMeasurements(null, LATER);
        assessment.updateObservations("   ", LATER);

        assertThat(assessment.getWeightKg()).isEqualByComparingTo("79.50");
        assertThat(assessment.getHeightCm()).isNull();
        assertThat(assessment.getBodyFatPercent()).isEqualByComparingTo("14.20");
        assertThat(assessment.getMeasurements().isEmpty()).isTrue();
        assertThat(assessment.getObservations()).isNull();
        assertThat(assessment.getUpdatedAt()).isEqualTo(LATER);
    }

    @Test
    void toStringMasksSensitiveHealthDataAndObservations() {
        BodyMeasurements measurements =
                BodyMeasurements.builder().waistCm(new BigDecimal("83.45")).build();
        Assessment assessment =
                Assessment.create(
                        ACADEMY_ID,
                        STUDENT_ID,
                        AUTHOR_ID,
                        ASSESSED_ON,
                        new BigDecimal("77.25"),
                        new BigDecimal("175.50"),
                        new BigDecimal("18.90"),
                        measurements,
                        "Hérnia de disco L4-L5",
                        NOW);

        String assessmentText = assessment.toString();
        String measurementsText = measurements.toString();

        assertThat(assessmentText)
                .doesNotContain("77.25")
                .doesNotContain("175.50")
                .doesNotContain("18.90")
                .doesNotContain("83.45")
                .doesNotContain("Hérnia")
                .doesNotContain(AUTHOR_ID.toString());
        assertThat(measurementsText).doesNotContain("83.45");
    }

    @Test
    void supportsBigDecimalBoundariesScientificNotationNegativeZeroAndMaxObservationsLength() {
        String maxNotes = "x".repeat(Assessment.MAX_OBSERVATIONS_LENGTH);
        Assessment assessment =
                Assessment.create(
                        ACADEMY_ID,
                        STUDENT_ID,
                        AUTHOR_ID,
                        ASSESSED_ON,
                        new BigDecimal("500.00"),
                        new BigDecimal("1e2"),
                        new BigDecimal("-0.00"),
                        BodyMeasurements.builder().neckCm(new BigDecimal("300.00")).build(),
                        maxNotes,
                        NOW);

        assertThat(assessment.getWeightKg()).isEqualByComparingTo("500.00");
        assertThat(assessment.getHeightCm()).isEqualByComparingTo("100.00");
        assertThat(assessment.getHeightCm().scale()).isEqualTo(2);
        assertThat(assessment.getBodyFatPercent()).isEqualByComparingTo("0.00");
        assertThat(assessment.getBodyFatPercent().scale()).isEqualTo(2);
        assertThat(assessment.getMeasurements().getNeckCm()).isEqualByComparingTo("300.00");
        assertThat(assessment.getObservations()).hasSize(Assessment.MAX_OBSERVATIONS_LENGTH);

        assessment.updateBiometrics(null, null, new BigDecimal("75.00"), LATER);
        assertThat(assessment.getBodyFatPercent()).isEqualByComparingTo("75.00");

        assessment.updateBiometrics(null, null, new BigDecimal("0.000"), LATER);
        assertThat(assessment.getBodyFatPercent()).isEqualByComparingTo("0.00");
        assertThat(assessment.getBodyFatPercent().scale()).isEqualTo(2);
    }

    @Test
    void validatesRequiredArgumentsAndUpdateAssessedOnAndUpdatedAtAcrossMutators() {
        assertThatThrownBy(
                        () ->
                                Assessment.createInitial(
                                        null, STUDENT_ID, AUTHOR_ID, ASSESSED_ON, NOW))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                Assessment.createInitial(
                                        ACADEMY_ID, null, AUTHOR_ID, ASSESSED_ON, NOW))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                Assessment.createInitial(
                                        ACADEMY_ID, STUDENT_ID, null, ASSESSED_ON, NOW))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                Assessment.createInitial(
                                        ACADEMY_ID, STUDENT_ID, AUTHOR_ID, null, NOW))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                Assessment.createInitial(
                                        ACADEMY_ID, STUDENT_ID, AUTHOR_ID, ASSESSED_ON, null))
                .isInstanceOf(NullPointerException.class);

        Assessment assessment =
                Assessment.createInitial(ACADEMY_ID, STUDENT_ID, AUTHOR_ID, ASSESSED_ON, NOW);
        LocalDate newDate = ASSESSED_ON.plusDays(1);
        assessment.updateAssessedOn(newDate, LATER);
        assertThat(assessment.getAssessedOn()).isEqualTo(newDate);
        assertThat(assessment.getUpdatedAt()).isEqualTo(LATER);

        assertThatThrownBy(() -> assessment.updateAssessedOn(null, LATER))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> assessment.updateAssessedOn(ASSESSED_ON, NOW.minusSeconds(1)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                assessment.updateBiometrics(
                                        new BigDecimal("70.00"), null, null, NOW.minusSeconds(1)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                assessment.updateMeasurements(
                                        BodyMeasurements.empty(), NOW.minusSeconds(1)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void equalityAndHashCodeMatchByIdentifier() {
        Assessment a1 =
                Assessment.createInitial(ACADEMY_ID, STUDENT_ID, AUTHOR_ID, ASSESSED_ON, NOW);
        Assessment a2 =
                Assessment.createInitial(ACADEMY_ID, STUDENT_ID, AUTHOR_ID, ASSESSED_ON, NOW);

        assertThat(a1).isEqualTo(a1);
        assertThat(a1).isNotEqualTo(a2);
        assertThat(a1.hashCode()).isEqualTo(a1.getId().hashCode());
    }
}
