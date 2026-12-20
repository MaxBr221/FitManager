package com.fitmanager.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.common.exception.BusinessRuleException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class WorkoutProgressQueryTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-20T15:30:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);

    @Test
    void resolvesDefaultThirtyDayWindowAndPartialBoundsUsingClock() {
        WorkoutProgressQuery defaults = WorkoutProgressQuery.resolve(null, null, FIXED_CLOCK);
        assertThat(defaults.from()).isEqualTo(Instant.parse("2026-11-21T00:00:00Z"));
        assertThat(defaults.to()).isEqualTo(FIXED_NOW);
        assertThat(defaults.inclusiveDays()).isEqualTo(30);

        Instant explicitTo = Instant.parse("2026-12-10T18:00:00Z");
        WorkoutProgressQuery fromOmitted =
                WorkoutProgressQuery.resolve(null, explicitTo, FIXED_CLOCK);
        assertThat(fromOmitted.from()).isEqualTo(Instant.parse("2026-11-11T00:00:00Z"));
        assertThat(fromOmitted.to()).isEqualTo(explicitTo);
        assertThat(fromOmitted.inclusiveDays()).isEqualTo(30);

        Instant explicitFrom = Instant.parse("2026-12-15T00:00:00Z");
        WorkoutProgressQuery toOmitted =
                WorkoutProgressQuery.resolve(explicitFrom, null, FIXED_CLOCK);
        assertThat(toOmitted.from()).isEqualTo(explicitFrom);
        assertThat(toOmitted.to()).isEqualTo(FIXED_NOW);
        assertThat(toOmitted.inclusiveDays()).isEqualTo(6);
    }

    @Test
    void acceptsBoundaryRangeAndRejectsInvertedOrExcessiveRanges() {
        Instant start = Instant.parse("2026-01-01T00:00:00Z");
        Instant maxInclusiveEnd = Instant.parse("2027-01-01T23:59:59Z"); // 366 dias inclusivos
        WorkoutProgressQuery maxValid =
                WorkoutProgressQuery.resolve(start, maxInclusiveEnd, FIXED_CLOCK);
        assertThat(maxValid.inclusiveDays()).isEqualTo(366);

        WorkoutProgressQuery sameInstant =
                WorkoutProgressQuery.resolve(start, start, FIXED_CLOCK);
        assertThat(sameInstant.inclusiveDays()).isEqualTo(1);

        assertThatThrownBy(
                        () ->
                                WorkoutProgressQuery.resolve(
                                        Instant.parse("2026-12-21T00:00:00Z"),
                                        Instant.parse("2026-12-20T00:00:00Z"),
                                        FIXED_CLOCK))
                .isInstanceOf(BusinessRuleException.class);

        // from no futuro com to omitido (now) -> 422
        assertThatThrownBy(
                        () ->
                                WorkoutProgressQuery.resolve(
                                        FIXED_NOW.plusSeconds(1), null, FIXED_CLOCK))
                .isInstanceOf(BusinessRuleException.class);

        // 367 dias inclusivos -> 422
        assertThatThrownBy(
                        () ->
                                WorkoutProgressQuery.resolve(
                                        start,
                                        Instant.parse("2027-01-02T00:00:00Z"),
                                        FIXED_CLOCK))
                .isInstanceOf(BusinessRuleException.class);
    }
}
