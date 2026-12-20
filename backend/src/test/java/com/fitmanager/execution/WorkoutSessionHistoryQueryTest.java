package com.fitmanager.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.common.exception.BadRequestException;
import com.fitmanager.common.exception.BusinessRuleException;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class WorkoutSessionHistoryQueryTest {

    @Test
    void validatesDateRangeAndPaginationBoundaries() {
        Instant from = Instant.parse("2026-12-01T00:00:00Z");
        Instant to = Instant.parse("2026-12-20T23:59:59Z");
        UUID planId = UUID.fromString("11111111-1111-1111-1111-111111111111");

        WorkoutSessionHistoryQuery valid =
                new WorkoutSessionHistoryQuery(
                        WorkoutSessionStatus.COMPLETED, planId, from, to, 0, 20);
        assertThat(valid.status()).isEqualTo(WorkoutSessionStatus.COMPLETED);
        assertThat(valid.workoutPlanId()).isEqualTo(planId);
        assertThat(valid.from()).isEqualTo(from);
        assertThat(valid.to()).isEqualTo(to);
        assertThat(valid.page()).isZero();
        assertThat(valid.size()).isEqualTo(20);

        WorkoutSessionHistoryQuery sameInstant =
                new WorkoutSessionHistoryQuery(null, null, from, from, 0, 100);
        assertThat(sameInstant.from()).isEqualTo(sameInstant.to());

        assertThatThrownBy(
                        () ->
                                new WorkoutSessionHistoryQuery(
                                        null, null, to, from, 0, 20))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                new WorkoutSessionHistoryQuery(
                                        null, null, null, null, -1, 20))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(
                        () ->
                                new WorkoutSessionHistoryQuery(
                                        null, null, null, null, 0, 0))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(
                        () ->
                                new WorkoutSessionHistoryQuery(
                                        null, null, null, null, 0, 101))
                .isInstanceOf(BadRequestException.class);
    }
}
