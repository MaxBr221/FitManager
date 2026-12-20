package com.fitmanager.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.common.exception.BadRequestException;
import java.time.Instant;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class InactiveStudentsQueryTest {

    @Test
    void validatesBoundariesAndComputesCutoffAt() {
        InactiveStudentsQuery valid = new InactiveStudentsQuery(14, 0, 20);
        assertThat(valid.days()).isEqualTo(14);
        assertThat(valid.page()).isZero();
        assertThat(valid.size()).isEqualTo(20);

        Instant now = Instant.parse("2026-12-20T18:00:00Z");
        assertThat(valid.cutoffAt(now)).isEqualTo(Instant.parse("2026-12-06T18:00:00Z"));

        InactiveStudentsQuery min = new InactiveStudentsQuery(1, 0, 1);
        assertThat(min.days()).isEqualTo(1);
        InactiveStudentsQuery max = new InactiveStudentsQuery(365, 2, 100);
        assertThat(max.days()).isEqualTo(365);

        assertThatThrownBy(() -> new InactiveStudentsQuery(0, 0, 20))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> new InactiveStudentsQuery(366, 0, 20))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> new InactiveStudentsQuery(14, -1, 20))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> new InactiveStudentsQuery(14, 0, 0))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> new InactiveStudentsQuery(14, 0, 101))
                .isInstanceOf(BadRequestException.class);
    }
}
