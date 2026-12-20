package com.fitmanager.execution;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import java.time.temporal.WeekFields;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Cálculos puros e determinísticos em Java ({@link BigDecimal}) para frequência real e evolução de
 * cargas por exercício a partir de registros concluídos (EVO-06, §7.2).
 */
final class WorkoutProgressCalculator {

    private static final BigDecimal DAYS_PER_WEEK = BigDecimal.valueOf(7);

    private WorkoutProgressCalculator() {}

    static WorkoutFrequencyResponse calculateFrequency(
            WorkoutProgressQuery query, List<WorkoutSession> sessions) {
        Objects.requireNonNull(query, "query não pode ser nulo.");
        Objects.requireNonNull(sessions, "sessions não pode ser nulo.");

        LocalDate fromDate = query.fromDateUtc();
        LocalDate toDate = query.toDateUtc();
        int inclusiveDays = query.inclusiveDays();

        Map<LocalDate, WeekBucket> bucketsByWeekStart = initializeWeekBuckets(fromDate, toDate);
        Set<LocalDate> trainingDates = new HashSet<>();
        int totalCompletedSessions = 0;

        for (WorkoutSession session : sessions) {
            Objects.requireNonNull(session, "session não pode ser nulo.");
            if (!session.isCompleted()) {
                continue;
            }
            Instant startedAt = session.getStartedAt();
            if (startedAt.isBefore(query.from()) || startedAt.isAfter(query.to())) {
                continue;
            }
            LocalDate sessionDate = startedAt.atZone(ZoneOffset.UTC).toLocalDate();
            totalCompletedSessions++;
            trainingDates.add(sessionDate);

            LocalDate weekStart = sessionDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            WeekBucket bucket = bucketsByWeekStart.get(weekStart);
            if (bucket != null) {
                bucket.record(sessionDate);
            }
        }

        BigDecimal averageSessionsPerWeek =
                BigDecimal.valueOf(totalCompletedSessions)
                        .multiply(DAYS_PER_WEEK)
                        .divide(BigDecimal.valueOf(inclusiveDays), 2, RoundingMode.HALF_UP);

        int currentStreakDays = calculateCurrentStreak(trainingDates, toDate);
        List<WeeklyFrequencyItemResponse> weeklyBreakdown =
                bucketsByWeekStart.entrySet().stream()
                        .map(
                                entry ->
                                        new WeeklyFrequencyItemResponse(
                                                formatIsoWeek(entry.getKey()),
                                                entry.getKey(),
                                                entry.getValue().completedSessions,
                                                entry.getValue().distinctDates.size()))
                        .toList();

        return new WorkoutFrequencyResponse(
                query.from(),
                query.to(),
                inclusiveDays,
                totalCompletedSessions,
                trainingDates.size(),
                averageSessionsPerWeek,
                currentStreakDays,
                weeklyBreakdown);
    }

    static ExerciseProgressionResponse calculateProgression(
            UUID exerciseId,
            WorkoutProgressQuery query,
            List<WorkoutSessionExerciseProjection> projections,
            Map<UUID, List<ExecutedSet>> setsByExerciseId) {
        Objects.requireNonNull(exerciseId, "exerciseId não pode ser nulo.");
        Objects.requireNonNull(query, "query não pode ser nulo.");
        Objects.requireNonNull(projections, "projections não pode ser nulo.");
        Objects.requireNonNull(setsByExerciseId, "setsByExerciseId não pode ser nulo.");

        Map<UUID, SessionAggregate> sessionsInOrder = new LinkedHashMap<>();
        for (WorkoutSessionExerciseProjection projection : projections) {
            Objects.requireNonNull(projection, "projection não pode ser nulo.");
            SessionAggregate aggregate =
                    sessionsInOrder.computeIfAbsent(
                            projection.sessionId(),
                            id -> new SessionAggregate(id, projection.sessionStartedAt()));
            for (ExecutedSet set :
                    setsByExerciseId.getOrDefault(projection.executedExerciseId(), List.of())) {
                Objects.requireNonNull(set, "set não pode ser nulo.");
                if (set.isCompleted()) {
                    aggregate.recordCompletedSet(set);
                }
            }
        }

        List<ExerciseProgressionPointResponse> points = new ArrayList<>();
        BigDecimal overallMaxLoadKg = null;
        BigDecimal firstMaxLoadKg = null;
        BigDecimal latestMaxLoadKg = null;

        for (SessionAggregate aggregate : sessionsInOrder.values()) {
            if (aggregate.completedSets == 0) {
                continue;
            }
            ExerciseProgressionPointResponse point = aggregate.toPointResponse();
            points.add(point);

            BigDecimal pointMax = point.maxLoadKg();
            if (pointMax != null) {
                if (firstMaxLoadKg == null) {
                    firstMaxLoadKg = pointMax;
                }
                latestMaxLoadKg = pointMax;
                if (overallMaxLoadKg == null || pointMax.compareTo(overallMaxLoadKg) > 0) {
                    overallMaxLoadKg = pointMax;
                }
            }
        }

        BigDecimal loadDeltaKg =
                firstMaxLoadKg != null && latestMaxLoadKg != null
                        ? latestMaxLoadKg.subtract(firstMaxLoadKg).setScale(2, RoundingMode.UNNECESSARY)
                        : null;

        return new ExerciseProgressionResponse(
                exerciseId,
                query.from(),
                query.to(),
                points.size(),
                overallMaxLoadKg,
                firstMaxLoadKg,
                latestMaxLoadKg,
                loadDeltaKg,
                points);
    }

    private static Map<LocalDate, WeekBucket> initializeWeekBuckets(
            LocalDate fromDate, LocalDate toDate) {
        LocalDate firstWeekStart = fromDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate lastWeekStart = toDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        Map<LocalDate, WeekBucket> buckets = new LinkedHashMap<>();
        for (LocalDate cursor = firstWeekStart;
                !cursor.isAfter(lastWeekStart);
                cursor = cursor.plusWeeks(1)) {
            buckets.put(cursor, new WeekBucket());
        }
        return buckets;
    }

    private static int calculateCurrentStreak(Set<LocalDate> trainingDates, LocalDate toDate) {
        LocalDate cursor;
        if (trainingDates.contains(toDate)) {
            cursor = toDate;
        } else if (trainingDates.contains(toDate.minusDays(1))) {
            cursor = toDate.minusDays(1);
        } else {
            return 0;
        }

        int streak = 0;
        while (trainingDates.contains(cursor)) {
            streak++;
            cursor = cursor.minusDays(1);
        }
        return streak;
    }

    private static String formatIsoWeek(LocalDate weekStart) {
        int isoYear = weekStart.get(WeekFields.ISO.weekBasedYear());
        int isoWeek = weekStart.get(WeekFields.ISO.weekOfWeekBasedYear());
        return String.format(Locale.ROOT, "%04d-W%02d", isoYear, isoWeek);
    }

    private static BigDecimal scaleOrNull(BigDecimal value) {
        return value == null ? null : value.setScale(2, RoundingMode.UNNECESSARY);
    }

    private static final class WeekBucket {
        private int completedSessions;
        private final Set<LocalDate> distinctDates = new HashSet<>();

        private void record(LocalDate date) {
            completedSessions++;
            distinctDates.add(date);
        }
    }

    private static final class SessionAggregate {
        private final UUID sessionId;
        private final Instant startedAt;
        private int completedSets;
        private int totalCompletedReps;
        private BigDecimal maxLoadKg;
        private BigDecimal totalVolumeKg;
        private boolean hasBestSet;
        private BigDecimal bestSetLoadKg;
        private Integer bestSetReps;

        private SessionAggregate(UUID sessionId, Instant startedAt) {
            this.sessionId = sessionId;
            this.startedAt = startedAt;
        }

        private void recordCompletedSet(ExecutedSet set) {
            completedSets++;
            Integer reps = set.getPerformedReps();
            BigDecimal loadKg = set.getPerformedLoadKg();
            if (reps != null) {
                totalCompletedReps = Math.addExact(totalCompletedReps, reps);
            }
            if (loadKg != null && (maxLoadKg == null || loadKg.compareTo(maxLoadKg) > 0)) {
                maxLoadKg = loadKg;
            }
            if (reps != null && loadKg != null) {
                BigDecimal setVolume = loadKg.multiply(BigDecimal.valueOf(reps));
                totalVolumeKg =
                        totalVolumeKg == null ? setVolume : totalVolumeKg.add(setVolume);
            }
            if (isBetterSet(loadKg, reps)) {
                hasBestSet = true;
                bestSetLoadKg = loadKg;
                bestSetReps = reps;
            }
        }

        private boolean isBetterSet(BigDecimal candidateLoad, Integer candidateReps) {
            if (!hasBestSet) {
                return true;
            }
            if (candidateLoad != null && bestSetLoadKg == null) {
                return true;
            }
            if (candidateLoad == null && bestSetLoadKg != null) {
                return false;
            }
            if (candidateLoad != null && bestSetLoadKg != null) {
                int loadComparison = candidateLoad.compareTo(bestSetLoadKg);
                if (loadComparison != 0) {
                    return loadComparison > 0;
                }
            }
            if (candidateReps != null && bestSetReps == null) {
                return true;
            }
            if (candidateReps == null) {
                return false;
            }
            return candidateReps > bestSetReps;
        }

        private ExerciseProgressionPointResponse toPointResponse() {
            return new ExerciseProgressionPointResponse(
                    sessionId,
                    startedAt,
                    completedSets,
                    totalCompletedReps,
                    scaleOrNull(maxLoadKg),
                    scaleOrNull(totalVolumeKg),
                    scaleOrNull(bestSetLoadKg),
                    bestSetReps);
        }
    }
}
