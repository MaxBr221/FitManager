package com.fitmanager.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.common.exception.BusinessRuleException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

@Tag("unit")
class ExecutedExerciseTest {

    private static final UUID ACADEMY_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID SESSION_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID EXERCISE_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final UUID PRESCRIBED_EXERCISE_ID =
            UUID.fromString("44444444-4444-4444-4444-444444444444");
    private static final Instant CREATED_AT = Instant.parse("2026-12-16T18:00:00Z");
    private static final Instant UPDATED_AT = Instant.parse("2026-12-16T18:10:00Z");

    @Test
    void createsFromPrescriptionAndUnprescribedHandlingStatusesPositionsAndNotes() {
        ExecutedExercise prescribed =
                ExecutedExercise.createFromPrescription(
                        ACADEMY_ID,
                        SESSION_ID,
                        EXERCISE_ID,
                        PRESCRIBED_EXERCISE_ID,
                        1,
                        4,
                        "  8-12  ",
                        new BigDecimal("60.500"),
                        90,
                        "  Aqueceu antes.\nBoa amplitude.  ",
                        CREATED_AT);

        assertThat(prescribed.getId()).isNotNull();
        assertThat(prescribed.getAcademyId()).isEqualTo(ACADEMY_ID);
        assertThat(prescribed.getWorkoutSessionId()).isEqualTo(SESSION_ID);
        assertThat(prescribed.getExerciseId()).isEqualTo(EXERCISE_ID);
        assertThat(prescribed.getPrescribedExerciseId()).isEqualTo(PRESCRIBED_EXERCISE_ID);
        assertThat(prescribed.getPosition()).isEqualTo(1);
        assertThat(prescribed.getPrescribedSets()).isEqualTo(4);
        assertThat(prescribed.getPrescribedReps()).isEqualTo("8-12");
        assertThat(prescribed.getPrescribedLoadKg()).isEqualByComparingTo("60.50");
        assertThat(prescribed.getPrescribedLoadKg().scale()).isEqualTo(2);
        assertThat(prescribed.getPrescribedRestSeconds()).isEqualTo(90);
        assertThat(prescribed.isFromPrescription()).isTrue();
        assertThat(prescribed.getStatus()).isEqualTo(ExecutedExerciseStatus.PENDING);

        // Mesmo após ON DELETE SET NULL limpar prescribedExerciseId, o snapshot mantém origem prescrita
        ReflectionTestUtils.setField(prescribed, "prescribedExerciseId", null);
        assertThat(prescribed.isFromPrescription()).isTrue();
        assertThat(prescribed.getNotes()).isEqualTo("Aqueceu antes.\nBoa amplitude.");
        assertThat(prescribed.getCreatedAt()).isEqualTo(CREATED_AT);
        assertThat(prescribed.getUpdatedAt()).isEqualTo(CREATED_AT);

        prescribed.markCompleted(UPDATED_AT);
        assertThat(prescribed.getStatus()).isEqualTo(ExecutedExerciseStatus.COMPLETED);
        assertThat(prescribed.getUpdatedAt()).isEqualTo(UPDATED_AT);

        Instant skippedAt = UPDATED_AT.plusSeconds(10);
        prescribed.markSkipped(skippedAt);
        assertThat(prescribed.getStatus()).isEqualTo(ExecutedExerciseStatus.SKIPPED);
        assertThat(prescribed.getUpdatedAt()).isEqualTo(skippedAt);

        Instant reopenedAt = skippedAt.plusSeconds(10);
        prescribed.markPending(reopenedAt);
        assertThat(prescribed.isFromPrescription()).isTrue();
        assertThat(prescribed.getStatus()).isEqualTo(ExecutedExerciseStatus.PENDING);

        // Mesmo após ON DELETE SET NULL limpar prescribedExerciseId, o snapshot mantém origem prescrita
        ReflectionTestUtils.setField(prescribed, "prescribedExerciseId", null);
        assertThat(prescribed.isFromPrescription()).isTrue();
        assertThat(prescribed.getUpdatedAt()).isEqualTo(reopenedAt);

        Instant movedAt = reopenedAt.plusSeconds(10);
        prescribed.moveToPosition(3, movedAt);
        assertThat(prescribed.getPosition()).isEqualTo(3);
        assertThat(prescribed.getUpdatedAt()).isEqualTo(movedAt);

        Instant notedAt = movedAt.plusSeconds(10);
        prescribed.updateNotes("   ", notedAt);
        assertThat(prescribed.getNotes()).isNull();
        assertThat(prescribed.getUpdatedAt()).isEqualTo(notedAt);

        ExecutedExercise prescribedNullableMetrics =
                ExecutedExercise.createFromPrescription(
                        ACADEMY_ID,
                        SESSION_ID,
                        EXERCISE_ID,
                        PRESCRIBED_EXERCISE_ID,
                        2,
                        1,
                        "Máximo",
                        null,
                        null,
                        null,
                        CREATED_AT);
        assertThat(prescribedNullableMetrics.getPrescribedSets()).isEqualTo(1);
        assertThat(prescribedNullableMetrics.getPrescribedLoadKg()).isNull();
        assertThat(prescribedNullableMetrics.getPrescribedRestSeconds()).isNull();

        ExecutedExercise unprescribed =
                ExecutedExercise.createUnprescribed(
                        ACADEMY_ID, SESSION_ID, EXERCISE_ID, 4, "  Exercício extra  ", CREATED_AT);
        assertThat(unprescribed.isFromPrescription()).isFalse();
        assertThat(unprescribed.getPrescribedExerciseId()).isNull();
        assertThat(unprescribed.getPrescribedSets()).isNull();
        assertThat(unprescribed.getPrescribedReps()).isNull();
        assertThat(unprescribed.getPrescribedLoadKg()).isNull();
        assertThat(unprescribed.getPrescribedRestSeconds()).isNull();
        assertThat(unprescribed.getPosition()).isEqualTo(4);
        assertThat(unprescribed.getStatus()).isEqualTo(ExecutedExerciseStatus.PENDING);
        assertThat(unprescribed.getNotes()).isEqualTo("Exercício extra");
    }

    @Test
    void rejectsOutOfBoundsSnapshotFieldsPositionControlCharsAndNullGuards() {
        assertThatThrownBy(
                        () ->
                                ExecutedExercise.createFromPrescription(
                                        ACADEMY_ID,
                                        SESSION_ID,
                                        EXERCISE_ID,
                                        PRESCRIBED_EXERCISE_ID,
                                        0,
                                        3,
                                        "10",
                                        null,
                                        null,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                ExecutedExercise.createFromPrescription(
                                        ACADEMY_ID,
                                        SESSION_ID,
                                        EXERCISE_ID,
                                        PRESCRIBED_EXERCISE_ID,
                                        1,
                                        0,
                                        "10",
                                        null,
                                        null,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                ExecutedExercise.createFromPrescription(
                                        ACADEMY_ID,
                                        SESSION_ID,
                                        EXERCISE_ID,
                                        PRESCRIBED_EXERCISE_ID,
                                        1,
                                        51,
                                        "10",
                                        null,
                                        null,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                ExecutedExercise.createFromPrescription(
                                        ACADEMY_ID,
                                        SESSION_ID,
                                        EXERCISE_ID,
                                        PRESCRIBED_EXERCISE_ID,
                                        1,
                                        3,
                                        "  ",
                                        null,
                                        null,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                ExecutedExercise.createFromPrescription(
                                        ACADEMY_ID,
                                        SESSION_ID,
                                        EXERCISE_ID,
                                        PRESCRIBED_EXERCISE_ID,
                                        1,
                                        3,
                                        "8\n12",
                                        null,
                                        null,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                ExecutedExercise.createFromPrescription(
                                        ACADEMY_ID,
                                        SESSION_ID,
                                        EXERCISE_ID,
                                        PRESCRIBED_EXERCISE_ID,
                                        1,
                                        3,
                                        "x".repeat(ExecutedExercise.MAX_PRESCRIBED_REPS_LENGTH + 1),
                                        null,
                                        null,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                ExecutedExercise.createFromPrescription(
                                        ACADEMY_ID,
                                        SESSION_ID,
                                        EXERCISE_ID,
                                        PRESCRIBED_EXERCISE_ID,
                                        1,
                                        3,
                                        "10",
                                        new BigDecimal("-0.01"),
                                        null,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                ExecutedExercise.createFromPrescription(
                                        ACADEMY_ID,
                                        SESSION_ID,
                                        EXERCISE_ID,
                                        PRESCRIBED_EXERCISE_ID,
                                        1,
                                        3,
                                        "10",
                                        new BigDecimal("10000.00"),
                                        null,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                ExecutedExercise.createFromPrescription(
                                        ACADEMY_ID,
                                        SESSION_ID,
                                        EXERCISE_ID,
                                        PRESCRIBED_EXERCISE_ID,
                                        1,
                                        3,
                                        "10",
                                        new BigDecimal("12.345"),
                                        null,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                ExecutedExercise.createFromPrescription(
                                        ACADEMY_ID,
                                        SESSION_ID,
                                        EXERCISE_ID,
                                        PRESCRIBED_EXERCISE_ID,
                                        1,
                                        3,
                                        "10",
                                        null,
                                        -1,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                ExecutedExercise.createFromPrescription(
                                        ACADEMY_ID,
                                        SESSION_ID,
                                        EXERCISE_ID,
                                        PRESCRIBED_EXERCISE_ID,
                                        1,
                                        3,
                                        "10",
                                        null,
                                        601,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                ExecutedExercise.createUnprescribed(
                                        ACADEMY_ID,
                                        SESSION_ID,
                                        EXERCISE_ID,
                                        0,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                ExecutedExercise.createUnprescribed(
                                        ACADEMY_ID,
                                        SESSION_ID,
                                        EXERCISE_ID,
                                        1,
                                        "a".repeat(ExecutedExercise.MAX_NOTES_LENGTH + 1),
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                ExecutedExercise.createUnprescribed(
                                        ACADEMY_ID,
                                        SESSION_ID,
                                        EXERCISE_ID,
                                        1,
                                        "Nota\u0007inválida",
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);

        assertThatThrownBy(
                        () ->
                                ExecutedExercise.createFromPrescription(
                                        ACADEMY_ID,
                                        SESSION_ID,
                                        EXERCISE_ID,
                                        null,
                                        1,
                                        3,
                                        "10",
                                        null,
                                        null,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                ExecutedExercise.createUnprescribed(
                                        null, SESSION_ID, EXERCISE_ID, 1, null, CREATED_AT))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                ExecutedExercise.createUnprescribed(
                                        ACADEMY_ID, null, EXERCISE_ID, 1, null, CREATED_AT))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                ExecutedExercise.createUnprescribed(
                                        ACADEMY_ID, SESSION_ID, null, 1, null, CREATED_AT))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                ExecutedExercise.createUnprescribed(
                                        ACADEMY_ID, SESSION_ID, EXERCISE_ID, 1, null, null))
                .isInstanceOf(NullPointerException.class);

        ExecutedExercise item =
                ExecutedExercise.createUnprescribed(
                        ACADEMY_ID, SESSION_ID, EXERCISE_ID, 1, "Inicial", CREATED_AT);
        assertThatThrownBy(() -> item.moveToPosition(0, UPDATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> item.moveToPosition(2, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> item.updateNotes("Texto\u0007", UPDATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                item.updateNotes(
                                        "a".repeat(ExecutedExercise.MAX_NOTES_LENGTH + 1),
                                        UPDATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> item.updateNotes("Nota", null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> item.markCompleted(null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> item.markSkipped(null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> item.markPending(null))
                .isInstanceOf(NullPointerException.class);
        assertThat(item.getPosition()).isEqualTo(1);
        assertThat(item.getNotes()).isEqualTo("Inicial");
        assertThat(item.getUpdatedAt()).isEqualTo(CREATED_AT);

        // Transição para o mesmo estado e nota idêntica não alteram updatedAt
        item.markPending(UPDATED_AT);
        item.updateNotes("Inicial", UPDATED_AT);
        assertThat(item.getStatus()).isEqualTo(ExecutedExerciseStatus.PENDING);
        assertThat(item.getUpdatedAt()).isEqualTo(CREATED_AT);
    }
}
