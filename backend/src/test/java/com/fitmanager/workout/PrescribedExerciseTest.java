package com.fitmanager.workout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.common.exception.BusinessRuleException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class PrescribedExerciseTest {

    private static final UUID ACADEMY_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID DAY_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID OTHER_DAY_ID =
            UUID.fromString("55555555-5555-5555-5555-555555555555");
    private static final UUID EXERCISE_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final UUID OTHER_EXERCISE_ID =
            UUID.fromString("44444444-4444-4444-4444-444444444444");
    private static final Instant CREATED_AT = Instant.parse("2026-12-13T12:00:00Z");
    private static final Instant UPDATED_AT = Instant.parse("2026-12-13T13:00:00Z");

    @Test
    void createsUpdatesAndReordersPrescribedExerciseWithExactBoundariesAndAtomicity() {
        PrescribedExercise item =
                PrescribedExercise.create(
                        ACADEMY_ID,
                        DAY_ID,
                        EXERCISE_ID,
                        1,
                        4,
                        "  8-12  ",
                        new BigDecimal("42.500"),
                        90,
                        "  Cadência 2-0-2.\nSem quicar a barra.  ",
                        CREATED_AT);

        assertThat(item.getId()).isNotNull();
        assertThat(item.getAcademyId()).isEqualTo(ACADEMY_ID);
        assertThat(item.getWorkoutDayId()).isEqualTo(DAY_ID);
        assertThat(item.getExerciseId()).isEqualTo(EXERCISE_ID);
        assertThat(item.getPosition()).isEqualTo(1);
        assertThat(item.getSets()).isEqualTo(4);
        assertThat(item.getReps()).isEqualTo("8-12");
        assertThat(item.getSuggestedLoadKg()).isEqualByComparingTo("42.50");
        assertThat(item.getSuggestedLoadKg().scale()).isEqualTo(2);
        assertThat(item.getRestSeconds()).isEqualTo(90);
        assertThat(item.getNotes()).isEqualTo("Cadência 2-0-2.\nSem quicar a barra.");
        assertThat(item.getCreatedAt()).isEqualTo(CREATED_AT);
        assertThat(item.getUpdatedAt()).isEqualTo(CREATED_AT);

        // Fronteiras inclusivas válidas: sets 1 e 50, carga 0 e 9999.99, descanso 0 e 600
        PrescribedExercise minBoundary =
                PrescribedExercise.create(
                        ACADEMY_ID,
                        DAY_ID,
                        EXERCISE_ID,
                        2,
                        1,
                        "1",
                        BigDecimal.ZERO,
                        0,
                        null,
                        CREATED_AT);
        assertThat(minBoundary.getSets()).isEqualTo(1);
        assertThat(minBoundary.getSuggestedLoadKg()).isEqualByComparingTo("0.00");
        assertThat(minBoundary.getSuggestedLoadKg().scale()).isEqualTo(2);
        assertThat(minBoundary.getRestSeconds()).isZero();

        PrescribedExercise maxBoundary =
                PrescribedExercise.create(
                        ACADEMY_ID,
                        DAY_ID,
                        EXERCISE_ID,
                        3,
                        50,
                        "Falha",
                        new BigDecimal("9999.99"),
                        600,
                        null,
                        CREATED_AT);
        assertThat(maxBoundary.getSets()).isEqualTo(50);
        assertThat(maxBoundary.getSuggestedLoadKg()).isEqualByComparingTo("9999.99");
        assertThat(maxBoundary.getRestSeconds()).isEqualTo(600);

        item.updatePrescription(
                OTHER_EXERCISE_ID, 3, "Falha", null, null, "   ", UPDATED_AT);
        assertThat(item.getExerciseId()).isEqualTo(OTHER_EXERCISE_ID);
        assertThat(item.getSets()).isEqualTo(3);
        assertThat(item.getReps()).isEqualTo("Falha");
        assertThat(item.getSuggestedLoadKg()).isNull();
        assertThat(item.getRestSeconds()).isNull();
        assertThat(item.getNotes()).isNull();
        assertThat(item.getUpdatedAt()).isEqualTo(UPDATED_AT);

        assertThatThrownBy(
                        () ->
                                item.updatePrescription(
                                        EXERCISE_ID,
                                        51,
                                        "10",
                                        new BigDecimal("50.00"),
                                        60,
                                        "Nota",
                                        UPDATED_AT.plusSeconds(10)))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(item.getExerciseId()).isEqualTo(OTHER_EXERCISE_ID);
        assertThat(item.getSets()).isEqualTo(3);
        assertThat(item.getReps()).isEqualTo("Falha");
        assertThat(item.getUpdatedAt()).isEqualTo(UPDATED_AT);

        assertThatThrownBy(
                        () ->
                                item.updatePrescription(
                                        null, 3, "10", null, null, null, UPDATED_AT.plusSeconds(10)))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () -> item.updatePrescription(EXERCISE_ID, 3, "10", null, null, null, null))
                .isInstanceOf(NullPointerException.class);

        Instant reorderedAt = UPDATED_AT.plusSeconds(30);
        item.moveToPosition(3, reorderedAt);
        assertThat(item.getPosition()).isEqualTo(3);
        assertThat(item.getUpdatedAt()).isEqualTo(reorderedAt);

        assertThatThrownBy(() -> item.moveToPosition(0, reorderedAt.plusSeconds(10)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> item.moveToPosition(4, null))
                .isInstanceOf(NullPointerException.class);
        assertThat(item.getPosition()).isEqualTo(3);
        assertThat(item.getUpdatedAt()).isEqualTo(reorderedAt);

        Instant movedDayAt = reorderedAt.plusSeconds(30);
        item.moveToDay(OTHER_DAY_ID, 2, movedDayAt);
        assertThat(item.getWorkoutDayId()).isEqualTo(OTHER_DAY_ID);
        assertThat(item.getPosition()).isEqualTo(2);
        assertThat(item.getUpdatedAt()).isEqualTo(movedDayAt);

        assertThatThrownBy(() -> item.moveToDay(null, 1, movedDayAt.plusSeconds(10)))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> item.moveToDay(DAY_ID, 0, movedDayAt.plusSeconds(10)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> item.moveToDay(DAY_ID, 1, null))
                .isInstanceOf(NullPointerException.class);
        assertThat(item.getWorkoutDayId()).isEqualTo(OTHER_DAY_ID);
        assertThat(item.getPosition()).isEqualTo(2);
        assertThat(item.getUpdatedAt()).isEqualTo(movedDayAt);
    }

    @Test
    void rejectsOutOfBoundsSetsRepsLoadRestPositionControlCharsAndNullGuards() {
        assertThatThrownBy(
                        () ->
                                PrescribedExercise.create(
                                        ACADEMY_ID,
                                        DAY_ID,
                                        EXERCISE_ID,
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
                                PrescribedExercise.create(
                                        ACADEMY_ID,
                                        DAY_ID,
                                        EXERCISE_ID,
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
                                PrescribedExercise.create(
                                        ACADEMY_ID,
                                        DAY_ID,
                                        EXERCISE_ID,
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
                                PrescribedExercise.create(
                                        ACADEMY_ID,
                                        DAY_ID,
                                        EXERCISE_ID,
                                        1,
                                        3,
                                        "   ",
                                        null,
                                        null,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                PrescribedExercise.create(
                                        ACADEMY_ID,
                                        DAY_ID,
                                        EXERCISE_ID,
                                        1,
                                        3,
                                        "10\n12",
                                        null,
                                        null,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                PrescribedExercise.create(
                                        ACADEMY_ID,
                                        DAY_ID,
                                        EXERCISE_ID,
                                        1,
                                        3,
                                        "r".repeat(41),
                                        null,
                                        null,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                PrescribedExercise.create(
                                        ACADEMY_ID,
                                        DAY_ID,
                                        EXERCISE_ID,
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
                                PrescribedExercise.create(
                                        ACADEMY_ID,
                                        DAY_ID,
                                        EXERCISE_ID,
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
                                PrescribedExercise.create(
                                        ACADEMY_ID,
                                        DAY_ID,
                                        EXERCISE_ID,
                                        1,
                                        3,
                                        "10",
                                        new BigDecimal("10.123"),
                                        null,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                PrescribedExercise.create(
                                        ACADEMY_ID,
                                        DAY_ID,
                                        EXERCISE_ID,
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
                                PrescribedExercise.create(
                                        ACADEMY_ID,
                                        DAY_ID,
                                        EXERCISE_ID,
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
                                PrescribedExercise.create(
                                        ACADEMY_ID,
                                        DAY_ID,
                                        EXERCISE_ID,
                                        1,
                                        3,
                                        "10",
                                        null,
                                        60,
                                        "n".repeat(501),
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                PrescribedExercise.create(
                                        ACADEMY_ID,
                                        DAY_ID,
                                        EXERCISE_ID,
                                        1,
                                        3,
                                        "10",
                                        null,
                                        60,
                                        "Obs\u0000proibida",
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);

        assertThatThrownBy(
                        () ->
                                PrescribedExercise.create(
                                        null, DAY_ID, EXERCISE_ID, 1, 3, "10", null, null, null, CREATED_AT))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                PrescribedExercise.create(
                                        ACADEMY_ID, null, EXERCISE_ID, 1, 3, "10", null, null, null, CREATED_AT))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                PrescribedExercise.create(
                                        ACADEMY_ID, DAY_ID, null, 1, 3, "10", null, null, null, CREATED_AT))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                PrescribedExercise.create(
                                        ACADEMY_ID, DAY_ID, EXERCISE_ID, 1, 3, "10", null, null, null, null))
                .isInstanceOf(NullPointerException.class);
    }
}
