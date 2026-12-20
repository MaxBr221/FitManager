package com.fitmanager.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

@Tag("unit")
class PrescriptionExecutionSummaryTest {

    private static final UUID ACADEMY_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID STUDENT_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID EXERCISE_1_ID =
            UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final UUID EXERCISE_2_ID =
            UUID.fromString("44444444-4444-4444-4444-444444444444");
    private static final UUID PRESCRIBED_ID =
            UUID.fromString("55555555-5555-5555-5555-555555555555");
    private static final Instant NOW = Instant.parse("2026-12-20T15:00:00Z");

    @Test
    void separatesPrescribedOriginAfterLinkDeletionAndComputesExactDecimalMetrics() {
        WorkoutSession session =
                WorkoutSession.start(ACADEMY_ID, STUDENT_ID, null, null, "Sessão", NOW);
        ExecutedExercise prescribed =
                ExecutedExercise.createFromPrescription(
                        ACADEMY_ID,
                        session.getId(),
                        EXERCISE_1_ID,
                        PRESCRIBED_ID,
                        1,
                        4,
                        "8-12",
                        new BigDecimal("60.00"),
                        90,
                        "Boa forma",
                        NOW);
        prescribed.markCompleted(NOW.plusSeconds(300));
        ReflectionTestUtils.setField(prescribed, "prescribedExerciseId", null);

        ExecutedSet p1 =
                ExecutedSet.create(
                        ACADEMY_ID, prescribed.getId(), 1, 3, new BigDecimal("33.33"), true, null, NOW);
        ExecutedSet p2 =
                ExecutedSet.create(
                        ACADEMY_ID, prescribed.getId(), 2, 8, new BigDecimal("70.00"), true, null, NOW);
        ExecutedSet pendingHigh =
                ExecutedSet.create(
                        ACADEMY_ID,
                        prescribed.getId(),
                        3,
                        12,
                        new BigDecimal("150.00"),
                        false,
                        null,
                        NOW);

        ExecutedExerciseResponse response =
                ExecutedExerciseResponse.from(prescribed, List.of(p1, p2, pendingHigh));
        assertThat(response.origin()).isEqualTo(ExecutedExerciseOrigin.PRESCRIBED);
        assertThat(response.prescribed().prescribedExerciseId()).isNull();
        assertThat(response.prescribed().sets()).isEqualTo(4);
        assertThat(response.prescribed().reps()).isEqualTo("8-12");
        assertThat(response.prescribed().loadKg()).isEqualByComparingTo("60.00");
        assertThat(response.prescribed().restSeconds()).isEqualTo(90);

        PerformedSummaryResponse perf = response.performed();
        assertThat(perf.status()).isEqualTo(ExecutedExerciseStatus.COMPLETED);
        assertThat(perf.notes()).isEqualTo("Boa forma");
        assertThat(perf.totalSets()).isEqualTo(3);
        assertThat(perf.completedSets()).isEqualTo(2);
        assertThat(perf.totalCompletedReps()).isEqualTo(11);
        assertThat(perf.maxCompletedLoadKg()).isEqualByComparingTo("70.00");
        assertThat(perf.maxCompletedLoadKg().scale()).isEqualTo(2);
        assertThat(perf.totalVolumeKg()).isEqualByComparingTo("659.99");
        assertThat(perf.totalVolumeKg().scale()).isEqualTo(2);
    }

    @Test
    void distinguishesMeasurableZeroVolumeFromMissingLoadOrReps() {
        WorkoutSession session =
                WorkoutSession.start(ACADEMY_ID, STUDENT_ID, null, null, null, NOW);

        ExecutedExercise bodyweight =
                ExecutedExercise.createUnprescribed(
                        ACADEMY_ID, session.getId(), EXERCISE_2_ID, 1, "Flexão", NOW);
        ExecutedSet zeroLoadSet =
                ExecutedSet.create(
                        ACADEMY_ID, bodyweight.getId(), 1, 15, BigDecimal.ZERO, true, null, NOW);
        ExecutedExerciseResponse zeroLoadResponse =
                ExecutedExerciseResponse.from(bodyweight, List.of(zeroLoadSet));
        assertThat(zeroLoadResponse.performed().maxCompletedLoadKg())
                .isEqualByComparingTo("0.00")
                .satisfies(v -> assertThat(v.scale()).isEqualTo(2));
        assertThat(zeroLoadResponse.performed().totalCompletedReps()).isEqualTo(15);
        assertThat(zeroLoadResponse.performed().totalVolumeKg())
                .isEqualByComparingTo("0.00")
                .satisfies(v -> assertThat(v.scale()).isEqualTo(2));

        // Sessão onde o único volume mensurável é 0.00 deve preservar 0.00 (não colapsar para null)
        WorkoutSessionResponse zeroSession =
                WorkoutSessionResponse.from(session, List.of(zeroLoadResponse));
        assertThat(zeroSession.summary().totalVolumeKg())
                .isEqualByComparingTo("0.00")
                .satisfies(v -> assertThat(v.scale()).isEqualTo(2));

        // Série com carga mas sem repetições -> maxLoad preenchido, reps=0, volume=null
        ExecutedExercise loadOnly =
                ExecutedExercise.createUnprescribed(
                        ACADEMY_ID, session.getId(), EXERCISE_2_ID, 2, null, NOW);
        ExecutedSet loadOnlySet =
                ExecutedSet.create(
                        ACADEMY_ID, loadOnly.getId(), 1, null, new BigDecimal("40.00"), true, null, NOW);
        ExecutedExerciseResponse loadOnlyResponse =
                ExecutedExerciseResponse.from(loadOnly, List.of(loadOnlySet));
        assertThat(loadOnlyResponse.performed().completedSets()).isEqualTo(1);
        assertThat(loadOnlyResponse.performed().totalCompletedReps()).isZero();
        assertThat(loadOnlyResponse.performed().maxCompletedLoadKg()).isEqualByComparingTo("40.00");
        assertThat(loadOnlyResponse.performed().totalVolumeKg()).isNull();

        // Série com repetições mas sem carga -> maxLoad=null, reps=20, volume=null
        ExecutedExercise repsOnly =
                ExecutedExercise.createUnprescribed(
                        ACADEMY_ID, session.getId(), EXERCISE_2_ID, 3, null, NOW);
        ExecutedSet repsOnlySet =
                ExecutedSet.create(ACADEMY_ID, repsOnly.getId(), 1, 20, null, true, null, NOW);
        ExecutedExerciseResponse repsOnlyResponse =
                ExecutedExerciseResponse.from(repsOnly, List.of(repsOnlySet));
        assertThat(repsOnlyResponse.performed().totalCompletedReps()).isEqualTo(20);
        assertThat(repsOnlyResponse.performed().maxCompletedLoadKg()).isNull();
        assertThat(repsOnlyResponse.performed().totalVolumeKg()).isNull();

        WorkoutSessionResponse noVolumeSession =
                WorkoutSessionResponse.from(session, List.of(loadOnlyResponse, repsOnlyResponse));
        assertThat(noVolumeSession.summary().totalVolumeKg()).isNull();
        assertThat(noVolumeSession.summary().completedSetsCount()).isEqualTo(2);
    }

    @Test
    void computesSessionSummaryExcludingExtraStatusesFromPrescribedCountsAndHandlesEmptySession() {
        WorkoutSession session =
                WorkoutSession.start(ACADEMY_ID, STUDENT_ID, null, null, null, NOW);
        assertThat(WorkoutSessionResponse.from(session, List.of()).summary())
                .isEqualTo(new WorkoutSessionSummaryResponse(0, 0, 0, 0, 0, null));

        ExecutedExercise prescribedDone =
                ExecutedExercise.createFromPrescription(
                        ACADEMY_ID, session.getId(), EXERCISE_1_ID, PRESCRIBED_ID, 1, 3, "10", null, null, null, NOW);
        prescribedDone.markCompleted(NOW);
        ExecutedExercise prescribedSkipped =
                ExecutedExercise.createFromPrescription(
                        ACADEMY_ID, session.getId(), EXERCISE_1_ID, PRESCRIBED_ID, 2, 3, "10", null, null, null, NOW);
        prescribedSkipped.markSkipped(NOW);
        ExecutedExercise prescribedPending =
                ExecutedExercise.createFromPrescription(
                        ACADEMY_ID, session.getId(), EXERCISE_1_ID, PRESCRIBED_ID, 3, 3, "10", null, null, null, NOW);

        ExecutedExercise extraDone =
                ExecutedExercise.createUnprescribed(
                        ACADEMY_ID, session.getId(), EXERCISE_2_ID, 4, null, NOW);
        extraDone.markCompleted(NOW);
        ExecutedSet extraSet =
                ExecutedSet.create(
                        ACADEMY_ID, extraDone.getId(), 1, 10, new BigDecimal("25.00"), true, null, NOW);

        WorkoutSessionSummaryResponse summary =
                WorkoutSessionResponse.from(
                                session,
                                List.of(
                                        ExecutedExerciseResponse.from(prescribedDone, List.of()),
                                        ExecutedExerciseResponse.from(prescribedSkipped, List.of()),
                                        ExecutedExerciseResponse.from(prescribedPending, List.of()),
                                        ExecutedExerciseResponse.from(extraDone, List.of(extraSet))))
                        .summary();

        assertThat(summary.prescribedExercisesCount()).isEqualTo(3);
        assertThat(summary.completedPrescribedExercisesCount()).isEqualTo(1);
        assertThat(summary.skippedPrescribedExercisesCount()).isEqualTo(1);
        assertThat(summary.extraExercisesCount()).isEqualTo(1);
        assertThat(summary.completedSetsCount()).isEqualTo(1);
        assertThat(summary.totalVolumeKg()).isEqualByComparingTo("250.00");
    }

    @Test
    void rejectsInconsistentOriginAndPrescribedSnapshotCombinations() {
        PerformedSummaryResponse performed =
                new PerformedSummaryResponse(
                        ExecutedExerciseStatus.PENDING, null, 0, 0, 0, null, null);
        PrescribedSnapshotResponse snapshot =
                new PrescribedSnapshotResponse(PRESCRIBED_ID, 4, "8-12", null, 90);

        assertThatThrownBy(
                        () ->
                                new ExecutedExerciseResponse(
                                        UUID.randomUUID(),
                                        EXERCISE_1_ID,
                                        1,
                                        ExecutedExerciseOrigin.PRESCRIBED,
                                        null,
                                        performed,
                                        NOW,
                                        NOW,
                                        List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () ->
                                new ExecutedExerciseResponse(
                                        UUID.randomUUID(),
                                        EXERCISE_2_ID,
                                        1,
                                        ExecutedExerciseOrigin.EXTRA,
                                        snapshot,
                                        performed,
                                        NOW,
                                        NOW,
                                        List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
