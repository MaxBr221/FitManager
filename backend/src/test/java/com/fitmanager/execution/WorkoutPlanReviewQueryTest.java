package com.fitmanager.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.common.exception.BadRequestException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class WorkoutPlanReviewQueryTest {

    @Test
    void validatesThresholdsPaginationAndOptionalReason() {
        WorkoutPlanReviewQuery defaults = WorkoutPlanReviewQuery.defaults();
        assertThat(defaults.reason()).isNull();
        assertThat(defaults.expiringSoonDays()).isEqualTo(7);
        assertThat(defaults.planAgeDays()).isEqualTo(42);
        assertThat(defaults.completedSessionsThreshold()).isEqualTo(20);
        assertThat(defaults.inactivityDays()).isEqualTo(14);
        assertThat(defaults.page()).isZero();
        assertThat(defaults.size()).isEqualTo(20);

        WorkoutPlanReviewQuery custom =
                new WorkoutPlanReviewQuery(WorkoutPlanReviewReason.EXPIRED, 1, 7, 1, 1, 2, 100);
        assertThat(custom.reason()).isEqualTo(WorkoutPlanReviewReason.EXPIRED);

        assertThatThrownBy(() -> new WorkoutPlanReviewQuery(null, 0, 42, 20, 14, 0, 20))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> new WorkoutPlanReviewQuery(null, 91, 42, 20, 14, 0, 20))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> new WorkoutPlanReviewQuery(null, 7, 6, 20, 14, 0, 20))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> new WorkoutPlanReviewQuery(null, 7, 366, 20, 14, 0, 20))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> new WorkoutPlanReviewQuery(null, 7, 42, 0, 14, 0, 20))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> new WorkoutPlanReviewQuery(null, 7, 42, 201, 14, 0, 20))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> new WorkoutPlanReviewQuery(null, 7, 42, 20, 0, 0, 20))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> new WorkoutPlanReviewQuery(null, 7, 42, 20, 366, 0, 20))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> new WorkoutPlanReviewQuery(null, 7, 42, 20, 14, -1, 20))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> new WorkoutPlanReviewQuery(null, 7, 42, 20, 14, 0, 0))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> new WorkoutPlanReviewQuery(null, 7, 42, 20, 14, 0, 101))
                .isInstanceOf(BadRequestException.class);
    }
}
