package com.fitmanager.dashboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.common.exception.BadRequestException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class DashboardStudentsQueryTest {

    @Test
    void normalizesBlankQueryAndValidatesBoundaries() {
        DashboardStudentsQuery blank = new DashboardStudentsQuery("   ", null, null, 0, 20);
        assertThat(blank.q()).isNull();
        assertThat(blank.active()).isNull();
        assertThat(blank.planState()).isNull();
        assertThat(blank.page()).isZero();
        assertThat(blank.size()).isEqualTo(20);

        DashboardStudentsQuery valid =
                new DashboardStudentsQuery(
                        "  Ana  ", true, DashboardPlanStateFilter.WITH_RELEASED, 1, 100);
        assertThat(valid.q()).isEqualTo("Ana");
        assertThat(valid.active()).isTrue();
        assertThat(valid.planState()).isEqualTo(DashboardPlanStateFilter.WITH_RELEASED);

        assertThatThrownBy(
                        () ->
                                new DashboardStudentsQuery(
                                        "a".repeat(DashboardStudentsQuery.MAX_QUERY_LENGTH + 1),
                                        null,
                                        null,
                                        0,
                                        20))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> new DashboardStudentsQuery(null, null, null, -1, 20))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> new DashboardStudentsQuery(null, null, null, 0, 0))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> new DashboardStudentsQuery(null, null, null, 0, 101))
                .isInstanceOf(BadRequestException.class);
    }
}
