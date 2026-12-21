package com.fitmanager.execution;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Avaliador puro e determinístico de fichas liberadas candidatas à revisão humana, sem alterar
 * nenhuma ficha automaticamente (EVO-08, REGRAS_DE_NEGOCIO §§7.3–7.4).
 */
final class WorkoutPlanReviewEvaluator {

    private static final Comparator<WorkoutPlanReviewAlertResponse> ALERT_ORDER =
            Comparator.comparingInt((WorkoutPlanReviewAlertResponse a) -> a.primaryReason().priority())
                    .thenComparing(
                            WorkoutPlanReviewAlertResponse::releasedAt,
                            Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(WorkoutPlanReviewAlertResponse::workoutPlanId);

    private WorkoutPlanReviewEvaluator() {}

    static WorkoutPlanReviewPageResponse evaluateAndPage(
            List<WorkoutPlanReviewProjection> candidates,
            WorkoutPlanReviewQuery query,
            Instant evaluatedAt) {
        Objects.requireNonNull(candidates, "candidates não pode ser nulo.");
        Objects.requireNonNull(query, "query não pode ser nulo.");
        Objects.requireNonNull(evaluatedAt, "evaluatedAt não pode ser nulo.");

        LocalDate todayUtc = evaluatedAt.atZone(ZoneOffset.UTC).toLocalDate();
        LocalDate expiringSoonLimit = todayUtc.plusDays(query.expiringSoonDays());
        Instant inactivityCutoff = evaluatedAt.minus(Duration.ofDays(query.inactivityDays()));
        Instant staleCutoff = evaluatedAt.minus(Duration.ofDays(query.planAgeDays()));

        List<WorkoutPlanReviewAlertResponse> alerts = new ArrayList<>();
        for (WorkoutPlanReviewProjection candidate : candidates) {
            List<WorkoutPlanReviewReason> reasons =
                    detectReasons(
                            candidate,
                            todayUtc,
                            expiringSoonLimit,
                            inactivityCutoff,
                            staleCutoff,
                            query.completedSessionsThreshold());
            if (reasons.isEmpty()) {
                continue;
            }
            if (query.reason() != null && !reasons.contains(query.reason())) {
                continue;
            }
            alerts.add(toAlertResponse(candidate, reasons, evaluatedAt));
        }

        alerts.sort(ALERT_ORDER);

        long totalElements = alerts.size();
        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / query.size());
        long startOffset = (long) query.page() * query.size();
        List<WorkoutPlanReviewAlertResponse> pageItems;
        if (startOffset >= totalElements) {
            pageItems = List.of();
        } else {
            int startIndex = Math.toIntExact(startOffset);
            int endIndex = (int) Math.min(totalElements, startOffset + query.size());
            pageItems = alerts.subList(startIndex, endIndex);
        }

        return new WorkoutPlanReviewPageResponse(
                evaluatedAt, pageItems, query.page(), query.size(), totalElements, totalPages);
    }

    private static List<WorkoutPlanReviewReason> detectReasons(
            WorkoutPlanReviewProjection candidate,
            LocalDate todayUtc,
            LocalDate expiringSoonLimit,
            Instant inactivityCutoff,
            Instant staleCutoff,
            int completedSessionsThreshold) {
        List<WorkoutPlanReviewReason> reasons = new ArrayList<>(4);
        LocalDate endsOn = candidate.endsOn();
        if (endsOn != null) {
            if (endsOn.isBefore(todayUtc)) {
                reasons.add(WorkoutPlanReviewReason.EXPIRED);
            } else if (!endsOn.isAfter(expiringSoonLimit)) {
                reasons.add(WorkoutPlanReviewReason.EXPIRING_SOON);
            }
        }

        Instant releasedAt = candidate.releasedAt();
        Instant lastSessionAt = candidate.lastSessionStartedAt();
        if (releasedAt != null
                && !releasedAt.isAfter(inactivityCutoff)
                && (lastSessionAt == null || lastSessionAt.isBefore(inactivityCutoff))) {
            reasons.add(WorkoutPlanReviewReason.NO_RECENT_ACTIVITY);
        }
        if (releasedAt != null && !releasedAt.isAfter(staleCutoff)) {
            reasons.add(WorkoutPlanReviewReason.STALE_AGE);
        }
        if (candidate.completedSessionsCount() >= completedSessionsThreshold) {
            reasons.add(WorkoutPlanReviewReason.HIGH_USAGE);
        }
        return reasons;
    }

    private static WorkoutPlanReviewAlertResponse toAlertResponse(
            WorkoutPlanReviewProjection candidate,
            List<WorkoutPlanReviewReason> reasons,
            Instant evaluatedAt) {
        return new WorkoutPlanReviewAlertResponse(
                candidate.workoutPlanId(),
                candidate.title(),
                candidate.studentId(),
                candidate.studentName(),
                candidate.studentEmail(),
                candidate.startsOn(),
                candidate.endsOn(),
                candidate.releasedAt(),
                elapsedDays(candidate.releasedAt(), evaluatedAt),
                candidate.completedSessionsCount(),
                candidate.lastSessionStartedAt(),
                elapsedDays(candidate.lastSessionStartedAt(), evaluatedAt),
                reasons.getFirst(),
                reasons);
    }

    private static Integer elapsedDays(Instant timestamp, Instant evaluatedAt) {
        if (timestamp == null) {
            return null;
        }
        return Math.toIntExact(Math.max(0L, Duration.between(timestamp, evaluatedAt).toDays()));
    }
}
