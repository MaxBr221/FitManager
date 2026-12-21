package com.fitmanager.dashboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.common.exception.BadRequestException;
import com.fitmanager.execution.WorkoutSessionStatus;
import java.time.Instant;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class DashboardRecentActivityQueryTest {

    @Test
    void validatesBoundariesAndComputesCutoffAt() {
        DashboardRecentActivityQuery defaults = DashboardRecentActivityQuery.defaults();
        assertThat(defaults.status()).isNull();
        assertThat(defaults.days()).isEqualTo(7);
        assertThat(defaults.limit()).isEqualTo(10);

        Instant now = Instant.parse("2026-12-21T16:00:00Z");
        assertThat(defaults.cutoffAt(now)).isEqualTo(Instant.parse("2026-12-14T16:00:00Z"));

        DashboardRecentActivityQuery minimum =
                new DashboardRecentActivityQuery(null, 1, 1);
        assertThat(minimum.days()).isEqualTo(1);
        assertThat(minimum.limit()).isEqualTo(1);
        assertThat(minimum.cutoffAt(now)).isEqualTo(Instant.parse("2026-12-20T16:00:00Z"));

        DashboardRecentActivityQuery custom =
                new DashboardRecentActivityQuery(WorkoutSessionStatus.COMPLETED, 90, 50);
        assertThat(custom.status()).isEqualTo(WorkoutSessionStatus.COMPLETED);
        assertThat(custom.days()).isEqualTo(90);
        assertThat(custom.limit()).isEqualTo(50);

        assertThatThrownBy(() -> defaults.cutoffAt(null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new DashboardRecentActivityQuery(null, 0, 10))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> new DashboardRecentActivityQuery(null, 91, 10))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> new DashboardRecentActivityQuery(null, 7, 0))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> new DashboardRecentActivityQuery(null, 7, 51))
                .isInstanceOf(BadRequestException.class);
    }
}
