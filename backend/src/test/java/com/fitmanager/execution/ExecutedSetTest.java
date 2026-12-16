package com.fitmanager.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.common.exception.BusinessRuleException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class ExecutedSetTest {

    private static final UUID ACADEMY_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID EXECUTED_EXERCISE_ID =
            UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final Instant CREATED_AT = Instant.parse("2026-12-16T18:00:00Z");
    private static final Instant UPDATED_AT = Instant.parse("2026-12-16T18:05:00Z");

    @Test
    void createsUpdatesCompletionRenumbersAndNormalizesLoadAndNotes() {
        ExecutedSet set =
                ExecutedSet.create(
                        ACADEMY_ID,
                        EXECUTED_EXERCISE_ID,
                        1,
                        10,
                        new BigDecimal("82.500"),
                        true,
                        "  Última repetição com ajuda.\nBoa postura.  ",
                        CREATED_AT);

        assertThat(set.getId()).isNotNull();
        assertThat(set.getAcademyId()).isEqualTo(ACADEMY_ID);
        assertThat(set.getExecutedExerciseId()).isEqualTo(EXECUTED_EXERCISE_ID);
        assertThat(set.getSetNumber()).isEqualTo(1);
        assertThat(set.getPerformedReps()).isEqualTo(10);
        assertThat(set.getPerformedLoadKg()).isEqualByComparingTo("82.50");
        assertThat(set.getPerformedLoadKg().scale()).isEqualTo(2);
        assertThat(set.isCompleted()).isTrue();
        assertThat(set.getNotes()).isEqualTo("Última repetição com ajuda.\nBoa postura.");
        assertThat(set.getCreatedAt()).isEqualTo(CREATED_AT);
        assertThat(set.getUpdatedAt()).isEqualTo(CREATED_AT);

        ExecutedSet boundaryZero =
                ExecutedSet.create(
                        ACADEMY_ID,
                        EXECUTED_EXERCISE_ID,
                        2,
                        0,
                        BigDecimal.ZERO,
                        false,
                        null,
                        CREATED_AT);
        assertThat(boundaryZero.getPerformedReps()).isZero();
        assertThat(boundaryZero.getPerformedLoadKg()).isEqualByComparingTo("0.00");
        assertThat(boundaryZero.getPerformedLoadKg().scale()).isEqualTo(2);
        assertThat(boundaryZero.isCompleted()).isFalse();

        ExecutedSet boundaryMaxLoad =
                ExecutedSet.create(
                        ACADEMY_ID,
                        EXECUTED_EXERCISE_ID,
                        3,
                        null,
                        new BigDecimal("9999.99"),
                        false,
                        "   ",
                        CREATED_AT);
        assertThat(boundaryMaxLoad.getPerformedReps()).isNull();
        assertThat(boundaryMaxLoad.getPerformedLoadKg()).isEqualByComparingTo("9999.99");
        assertThat(boundaryMaxLoad.getNotes()).isNull();

        set.updatePerformance(12, null, false, "   ", UPDATED_AT);
        assertThat(set.getPerformedReps()).isEqualTo(12);
        assertThat(set.getPerformedLoadKg()).isNull();
        assertThat(set.isCompleted()).isFalse();
        assertThat(set.getNotes()).isNull();
        assertThat(set.getUpdatedAt()).isEqualTo(UPDATED_AT);

        Instant completedAt = UPDATED_AT.plusSeconds(10);
        set.markCompleted(completedAt);
        assertThat(set.isCompleted()).isTrue();
        assertThat(set.getUpdatedAt()).isEqualTo(completedAt);

        Instant pendingAt = completedAt.plusSeconds(10);
        set.markPending(pendingAt);
        assertThat(set.isCompleted()).isFalse();
        assertThat(set.getUpdatedAt()).isEqualTo(pendingAt);

        Instant renumberedAt = pendingAt.plusSeconds(10);
        set.renumber(4, renumberedAt);
        assertThat(set.getSetNumber()).isEqualTo(4);
        assertThat(set.getUpdatedAt()).isEqualTo(renumberedAt);
    }

    @Test
    void rejectsOutOfBoundsSetNumberRepsLoadControlCharsAndNullGuardsAtomically() {
        assertThatThrownBy(
                        () ->
                                ExecutedSet.create(
                                        ACADEMY_ID,
                                        EXECUTED_EXERCISE_ID,
                                        0,
                                        10,
                                        null,
                                        true,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                ExecutedSet.create(
                                        ACADEMY_ID,
                                        EXECUTED_EXERCISE_ID,
                                        1,
                                        -1,
                                        null,
                                        true,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                ExecutedSet.create(
                                        ACADEMY_ID,
                                        EXECUTED_EXERCISE_ID,
                                        1,
                                        10,
                                        new BigDecimal("-0.01"),
                                        true,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                ExecutedSet.create(
                                        ACADEMY_ID,
                                        EXECUTED_EXERCISE_ID,
                                        1,
                                        10,
                                        new BigDecimal("10000.00"),
                                        true,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                ExecutedSet.create(
                                        ACADEMY_ID,
                                        EXECUTED_EXERCISE_ID,
                                        1,
                                        10,
                                        new BigDecimal("25.123"),
                                        true,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                ExecutedSet.create(
                                        ACADEMY_ID,
                                        EXECUTED_EXERCISE_ID,
                                        1,
                                        10,
                                        null,
                                        true,
                                        "a".repeat(ExecutedSet.MAX_NOTES_LENGTH + 1),
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                ExecutedSet.create(
                                        ACADEMY_ID,
                                        EXECUTED_EXERCISE_ID,
                                        1,
                                        10,
                                        null,
                                        true,
                                        "Nota\u0007inválida",
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class);

        assertThatThrownBy(
                        () ->
                                ExecutedSet.create(
                                        null,
                                        EXECUTED_EXERCISE_ID,
                                        1,
                                        10,
                                        null,
                                        true,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                ExecutedSet.create(
                                        ACADEMY_ID, null, 1, 10, null, true, null, CREATED_AT))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                ExecutedSet.create(
                                        ACADEMY_ID,
                                        EXECUTED_EXERCISE_ID,
                                        1,
                                        10,
                                        null,
                                        true,
                                        null,
                                        null))
                .isInstanceOf(NullPointerException.class);

        ExecutedSet set =
                ExecutedSet.create(
                        ACADEMY_ID,
                        EXECUTED_EXERCISE_ID,
                        2,
                        8,
                        new BigDecimal("50.00"),
                        true,
                        "Original",
                        CREATED_AT);

        assertThatThrownBy(
                        () ->
                                set.updatePerformance(
                                        -2,
                                        new BigDecimal("55.00"),
                                        false,
                                        "Alterada",
                                        UPDATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                set.updatePerformance(
                                        10,
                                        new BigDecimal("55.125"),
                                        false,
                                        "Alterada",
                                        UPDATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> set.updatePerformance(10, null, false, "Alterada", null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> set.renumber(0, UPDATED_AT))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> set.renumber(3, null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> set.markCompleted(null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> set.markPending(null)).isInstanceOf(NullPointerException.class);

        assertThat(set.getSetNumber()).isEqualTo(2);
        assertThat(set.getPerformedReps()).isEqualTo(8);
        assertThat(set.getPerformedLoadKg()).isEqualByComparingTo("50.00");
        assertThat(set.isCompleted()).isTrue();
        assertThat(set.getNotes()).isEqualTo("Original");
        assertThat(set.getUpdatedAt()).isEqualTo(CREATED_AT);

        // Marcações no mesmo estado são idempotentes e não alteram updatedAt
        set.markCompleted(UPDATED_AT);
        assertThat(set.isCompleted()).isTrue();
        assertThat(set.getUpdatedAt()).isEqualTo(CREATED_AT);
    }
}
