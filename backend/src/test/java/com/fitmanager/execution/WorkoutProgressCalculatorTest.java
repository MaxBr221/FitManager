package com.fitmanager.execution;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class WorkoutProgressCalculatorTest {

    private static final UUID ACADEMY_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID STUDENT_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID EXERCISE_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");

    @Test
    void calculatesFrequencyMetricsWeeklyBreakdownIsoYearBoundaryAndStreak() {
        WorkoutProgressQuery query =
                new WorkoutProgressQuery(
                        Instant.parse("2025-12-29T00:00:00Z"),
                        Instant.parse("2026-01-11T23:59:59Z")); // 14 dias (2 semanas ISO: 2026-W01 e 2026-W02)

        WorkoutSession s1 = completedSession("2025-12-29T08:00:00Z"); // 2026-W01 (segunda)
        WorkoutSession s2 = completedSession("2025-12-29T18:00:00Z"); // mesmo dia
        WorkoutSession s3 = completedSession("2026-01-09T10:00:00Z"); // 2026-W02 (sexta)
        WorkoutSession s4 = completedSession("2026-01-10T10:00:00Z"); // 2026-W02 (sábado = toDate - 1)
        // Sessão cancelada e em andamento não devem entrar (defesa caso caller passe lista mista)
        WorkoutSession cancelled =
                WorkoutSession.start(
                        ACADEMY_ID, STUDENT_ID, null, null, null, Instant.parse("2026-01-11T09:00:00Z"));
        cancelled.cancel(Instant.parse("2026-01-11T09:10:00Z"));

        WorkoutFrequencyResponse response =
                WorkoutProgressCalculator.calculateFrequency(
                        query, List.of(s1, s2, s3, s4, cancelled));

        assertThat(response.inclusiveDays()).isEqualTo(14);
        assertThat(response.totalCompletedSessions()).isEqualTo(4);
        assertThat(response.distinctTrainingDays()).isEqualTo(3);
        assertThat(response.averageSessionsPerWeek()).isEqualByComparingTo("2.00");
        // Âncora perdoa ausência no próprio dia 2026-01-11 se houve treino em 2026-01-10 e 2026-01-09
        assertThat(response.currentStreakDays()).isEqualTo(2);
        assertThat(response.weeklyBreakdown())
                .containsExactly(
                        new WeeklyFrequencyItemResponse(
                                "2026-W01", LocalDate.of(2025, 12, 29), 2, 1),
                        new WeeklyFrequencyItemResponse(
                                "2026-W02", LocalDate.of(2026, 1, 5), 2, 2));
    }

    @Test
    void fillsEmptyWeeksWithZerosAndReturnsZeroStreakWhenInactive() {
        WorkoutProgressQuery query =
                new WorkoutProgressQuery(
                        Instant.parse("2026-12-01T00:00:00Z"),
                        Instant.parse("2026-12-20T23:59:59Z")); // W49, W50, W51

        WorkoutSession early = completedSession("2026-12-02T10:00:00Z");
        WorkoutFrequencyResponse response =
                WorkoutProgressCalculator.calculateFrequency(query, List.of(early));

        assertThat(response.totalCompletedSessions()).isEqualTo(1);
        assertThat(response.distinctTrainingDays()).isEqualTo(1);
        assertThat(response.averageSessionsPerWeek()).isEqualByComparingTo("0.35"); // 1 * 7 / 20 = 0.35
        assertThat(response.currentStreakDays()).isZero();
        assertThat(response.weeklyBreakdown())
                .hasSize(3)
                .extracting(WeeklyFrequencyItemResponse::completedSessions)
                .containsExactly(1, 0, 0);
    }

    @Test
    void calculatesExerciseProgressionAcrossMultipleOccurrencesBodyweightAndPendingSets() {
        WorkoutProgressQuery query =
                new WorkoutProgressQuery(
                        Instant.parse("2026-12-01T00:00:00Z"),
                        Instant.parse("2026-12-20T23:59:59Z"));

        UUID session1Id = UUID.fromString("aaaaaaaa-0000-4000-8000-000000000001");
        UUID session2Id = UUID.fromString("aaaaaaaa-0000-4000-8000-000000000002");
        UUID session3Id = UUID.fromString("aaaaaaaa-0000-4000-8000-000000000003");
        UUID session4Id = UUID.fromString("aaaaaaaa-0000-4000-8000-000000000004");

        UUID ex1a = UUID.fromString("bbbbbbbb-0000-4000-8000-000000000001");
        UUID ex1b = UUID.fromString("bbbbbbbb-0000-4000-8000-000000000002");
        UUID ex2OnlyPending = UUID.fromString("bbbbbbbb-0000-4000-8000-000000000003");
        UUID ex3Bodyweight = UUID.fromString("bbbbbbbb-0000-4000-8000-000000000004");
        UUID ex4Latest = UUID.fromString("bbbbbbbb-0000-4000-8000-000000000005");

        Instant t1 = Instant.parse("2026-12-01T10:00:00Z");
        Instant t2 = Instant.parse("2026-12-05T10:00:00Z");
        Instant t3 = Instant.parse("2026-12-10T10:00:00Z");
        Instant t4 = Instant.parse("2026-12-15T10:00:00Z");

        List<WorkoutSessionExerciseProjection> projections =
                List.of(
                        new WorkoutSessionExerciseProjection(session1Id, t1, ex1a),
                        new WorkoutSessionExerciseProjection(session1Id, t1, ex1b),
                        new WorkoutSessionExerciseProjection(session2Id, t2, ex2OnlyPending),
                        new WorkoutSessionExerciseProjection(session3Id, t3, ex3Bodyweight),
                        new WorkoutSessionExerciseProjection(session4Id, t4, ex4Latest));

        Map<UUID, List<ExecutedSet>> setsByExerciseId =
                Map.of(
                        ex1a,
                        List.of(
                                ExecutedSet.create(
                                        ACADEMY_ID, ex1a, 1, 10, new BigDecimal("60.00"), true, null, t1),
                                ExecutedSet.create(
                                        ACADEMY_ID, ex1a, 2, 12, new BigDecimal("99.00"), false, null, t1)),
                        ex1b,
                        List.of(
                                ExecutedSet.create(
                                        ACADEMY_ID, ex1b, 1, 8, new BigDecimal("65.50"), true, null, t1),
                                ExecutedSet.create(
                                        ACADEMY_ID, ex1b, 2, 10, new BigDecimal("65.50"), true, null, t1)),
                        ex2OnlyPending,
                        List.of(
                                ExecutedSet.create(
                                        ACADEMY_ID, ex2OnlyPending, 1, 10, new BigDecimal("80.00"), false, null, t2)),
                        ex3Bodyweight,
                        List.of(
                                ExecutedSet.create(
                                        ACADEMY_ID, ex3Bodyweight, 1, 15, null, true, null, t3)),
                        ex4Latest,
                        List.of(
                                ExecutedSet.create(
                                        ACADEMY_ID, ex4Latest, 1, 6, new BigDecimal("70.50"), true, null, t4)));

        ExerciseProgressionResponse response =
                WorkoutProgressCalculator.calculateProgression(
                        EXERCISE_ID, query, projections, setsByExerciseId);

        assertThat(response.exerciseId()).isEqualTo(EXERCISE_ID);
        assertThat(response.totalSessions()).isEqualTo(3); // session2 sem série concluída é ignorada
        assertThat(response.overallMaxLoadKg()).isEqualByComparingTo("70.50");
        assertThat(response.firstMaxLoadKg()).isEqualByComparingTo("65.50");
        assertThat(response.latestMaxLoadKg()).isEqualByComparingTo("70.50");
        assertThat(response.loadDeltaKg()).isEqualByComparingTo("5.00");

        ExerciseProgressionPointResponse p1 = response.points().get(0);
        assertThat(p1.sessionId()).isEqualTo(session1Id);
        assertThat(p1.completedSets()).isEqualTo(3);
        assertThat(p1.totalCompletedReps()).isEqualTo(28);
        assertThat(p1.maxLoadKg()).isEqualByComparingTo("65.50");
        // 10*60 + 8*65.5 + 10*65.5 = 600 + 524 + 655 = 1779.00
        assertThat(p1.totalVolumeKg()).isEqualByComparingTo("1779.00");
        assertThat(p1.bestSetLoadKg()).isEqualByComparingTo("65.50");
        assertThat(p1.bestSetReps()).isEqualTo(10); // empate em carga -> maior reps

        ExerciseProgressionPointResponse p2 = response.points().get(1);
        assertThat(p2.sessionId()).isEqualTo(session3Id);
        assertThat(p2.completedSets()).isEqualTo(1);
        assertThat(p2.totalCompletedReps()).isEqualTo(15);
        assertThat(p2.maxLoadKg()).isNull();
        assertThat(p2.totalVolumeKg()).isNull();
        assertThat(p2.bestSetLoadKg()).isNull();
        assertThat(p2.bestSetReps()).isEqualTo(15);

        ExerciseProgressionPointResponse p3 = response.points().get(2);
        assertThat(p3.sessionId()).isEqualTo(session4Id);
        assertThat(p3.maxLoadKg()).isEqualByComparingTo("70.50");
    }

    @Test
    void returnsEmptyProgressionWhenNoCompletedSetsExist() {
        WorkoutProgressQuery query =
                new WorkoutProgressQuery(
                        Instant.parse("2026-12-01T00:00:00Z"),
                        Instant.parse("2026-12-20T23:59:59Z"));
        ExerciseProgressionResponse response =
                WorkoutProgressCalculator.calculateProgression(
                        EXERCISE_ID, query, List.of(), Map.of());

        assertThat(response.totalSessions()).isZero();
        assertThat(response.overallMaxLoadKg()).isNull();
        assertThat(response.firstMaxLoadKg()).isNull();
        assertThat(response.latestMaxLoadKg()).isNull();
        assertThat(response.loadDeltaKg()).isNull();
        assertThat(response.points()).isEmpty();
    }

    private static WorkoutSession completedSession(String startedAtIso) {
        Instant started = Instant.parse(startedAtIso);
        WorkoutSession session =
                WorkoutSession.start(ACADEMY_ID, STUDENT_ID, null, null, null, started);
        session.complete(started.plusSeconds(3600));
        return session;
    }
}
