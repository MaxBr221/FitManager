package com.fitmanager.execution;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class WorkoutPlanReviewEvaluatorTest {

    private static final Instant NOW = Instant.parse("2026-12-20T12:00:00Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 20);

    @Test
    void detectsAllReasonsSortsByUrgencyAndExcludesHealthyPlans() {
        WorkoutPlanReviewQuery query = WorkoutPlanReviewQuery.defaults();

        WorkoutPlanReviewProjection healthy =
                projection(1, TODAY.plusDays(30), NOW.minus(Duration.ofDays(10)), 5, NOW.minus(Duration.ofDays(2)));
        WorkoutPlanReviewProjection expiredWithExtras =
                projection(2, TODAY.minusDays(1), NOW.minus(Duration.ofDays(50)), 25, NOW.minus(Duration.ofDays(20)));
        WorkoutPlanReviewProjection expiringSoon =
                projection(3, TODAY.plusDays(7), NOW.minus(Duration.ofDays(10)), 3, NOW.minus(Duration.ofDays(1)));
        WorkoutPlanReviewProjection noRecent =
                projection(4, null, NOW.minus(Duration.ofDays(15)), 0, null);
        WorkoutPlanReviewProjection staleAge =
                projection(5, null, NOW.minus(Duration.ofDays(42)), 10, NOW.minus(Duration.ofDays(1)));
        WorkoutPlanReviewProjection highUsage =
                projection(6, null, NOW.minus(Duration.ofDays(20)), 20, NOW.minus(Duration.ofDays(1)));

        WorkoutPlanReviewPageResponse page =
                WorkoutPlanReviewEvaluator.evaluateAndPage(
                        List.of(healthy, highUsage, staleAge, noRecent, expiringSoon, expiredWithExtras),
                        query,
                        NOW);

        assertThat(page.totalElements()).isEqualTo(5);
        assertThat(page.totalPages()).isEqualTo(1);
        assertThat(page.items())
                .extracting(WorkoutPlanReviewAlertResponse::workoutPlanId)
                .containsExactly(
                        planId(2), planId(3), planId(4), planId(5), planId(6));

        WorkoutPlanReviewAlertResponse expiredAlert = page.items().get(0);
        assertThat(expiredAlert.primaryReason()).isEqualTo(WorkoutPlanReviewReason.EXPIRED);
        assertThat(expiredAlert.reasons())
                .containsExactly(
                        WorkoutPlanReviewReason.EXPIRED,
                        WorkoutPlanReviewReason.NO_RECENT_ACTIVITY,
                        WorkoutPlanReviewReason.STALE_AGE,
                        WorkoutPlanReviewReason.HIGH_USAGE);
        assertThat(expiredAlert.daysSinceRelease()).isEqualTo(50);
        assertThat(expiredAlert.daysSinceLastSession()).isEqualTo(20);

        WorkoutPlanReviewAlertResponse noRecentAlert = page.items().get(2);
        assertThat(noRecentAlert.daysSinceLastSession()).isNull();
        assertThat(noRecentAlert.reasons()).containsExactly(WorkoutPlanReviewReason.NO_RECENT_ACTIVITY);
    }

    @Test
    void filtersByReasonAndPaginatesSafelyIncludingOverflowOffset() {
        WorkoutPlanReviewProjection stale1 =
                projection(1, null, NOW.minus(Duration.ofDays(50)), 22, NOW.minus(Duration.ofDays(1)));
        WorkoutPlanReviewProjection stale2 =
                projection(2, null, NOW.minus(Duration.ofDays(45)), 25, NOW.minus(Duration.ofDays(1)));
        WorkoutPlanReviewProjection onlyExpiring =
                projection(3, TODAY.plusDays(3), NOW.minus(Duration.ofDays(5)), 2, NOW.minus(Duration.ofDays(1)));

        WorkoutPlanReviewQuery filtered =
                new WorkoutPlanReviewQuery(WorkoutPlanReviewReason.HIGH_USAGE, 7, 42, 20, 14, 1, 1);
        WorkoutPlanReviewPageResponse page =
                WorkoutPlanReviewEvaluator.evaluateAndPage(
                        List.of(stale1, stale2, onlyExpiring), filtered, NOW);

        assertThat(page.totalElements()).isEqualTo(2);
        assertThat(page.totalPages()).isEqualTo(2);
        assertThat(page.page()).isEqualTo(1);
        assertThat(page.size()).isEqualTo(1);
        assertThat(page.items()).hasSize(1);
        assertThat(page.items().get(0).workoutPlanId()).isEqualTo(planId(2));

        WorkoutPlanReviewProjection emptyOverflow =
                projection(4, TODAY.plusDays(8), NOW.minus(Duration.ofDays(5)), 2, NOW.minus(Duration.ofDays(1)));
        WorkoutPlanReviewProjection dueToday =
                projection(5, TODAY, NOW.minus(Duration.ofDays(5)), 2, NOW.minus(Duration.ofDays(1)));

        WorkoutPlanReviewPageResponse boundaryPage =
                WorkoutPlanReviewEvaluator.evaluateAndPage(
                        List.of(emptyOverflow, dueToday), WorkoutPlanReviewQuery.defaults(), NOW);
        assertThat(boundaryPage.items()).hasSize(1);
        assertThat(boundaryPage.items().get(0).workoutPlanId()).isEqualTo(planId(5));
        assertThat(boundaryPage.items().get(0).reasons())
                .containsExactly(WorkoutPlanReviewReason.EXPIRING_SOON);

        WorkoutPlanReviewQuery overflow =
                new WorkoutPlanReviewQuery(null, 7, 42, 20, 14, 107374183, 20);
        WorkoutPlanReviewPageResponse overflowPage =
                WorkoutPlanReviewEvaluator.evaluateAndPage(
                        List.of(stale1, stale2, onlyExpiring), overflow, NOW);
        assertThat(overflowPage.items()).isEmpty();
        assertThat(overflowPage.totalElements()).isEqualTo(3);
    }

    private static WorkoutPlanReviewProjection projection(
            int index,
            LocalDate endsOn,
            Instant releasedAt,
            long completedSessions,
            Instant lastCompletedAt) {
        return new WorkoutPlanReviewProjection(
                planId(index),
                "Ficha " + index,
                UUID.fromString("20000000-0000-4000-8000-00000000000" + index),
                "Aluno " + index,
                "aluno" + index + "@fit.com",
                TODAY.minusDays(30),
                endsOn,
                releasedAt,
                completedSessions,
                lastCompletedAt);
    }

    private static UUID planId(int index) {
        return UUID.fromString("10000000-0000-4000-8000-00000000000" + index);
    }
}
