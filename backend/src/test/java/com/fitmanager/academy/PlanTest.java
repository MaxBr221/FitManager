package com.fitmanager.academy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.common.exception.BusinessRuleException;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class PlanTest {

    private static final Instant NOW = Instant.parse("2026-12-25T20:00:00Z");

    @Test
    void normalizesCodeAndScalesPriceWithHalfUp() {
        Plan plan =
                Plan.create(
                        "  pro-plus_2027  ",
                        "  Pro Plus  ",
                        "  Plano avançado  ",
                        new BigDecimal("199.905"),
                        100,
                        8,
                        null,
                        NOW);

        assertThat(plan.getCode()).isEqualTo("PRO-PLUS_2027");
        assertThat(plan.getName()).isEqualTo("Pro Plus");
        assertThat(plan.getDescription()).isEqualTo("Plano avançado");
        assertThat(plan.getMonthlyPriceBrl()).isEqualByComparingTo("199.91");
        assertThat(plan.getMaxActiveStudents()).isEqualTo(100);
        assertThat(plan.getMaxActiveProfessionals()).isEqualTo(8);
        assertThat(plan.getMaxCustomExercises()).isNull();
        assertThat(plan.isActive()).isTrue();
    }

    @Test
    void rejectsInvalidCodeNegativePriceAndNegativeLimits() {
        assertThatThrownBy(
                        () ->
                                Plan.create(
                                        "bad code!",
                                        "Plano",
                                        null,
                                        BigDecimal.ZERO,
                                        10,
                                        1,
                                        5,
                                        NOW))
                .isInstanceOf(BusinessRuleException.class);

        assertThatThrownBy(
                        () ->
                                Plan.create(
                                        "NEG",
                                        "Negativo",
                                        null,
                                        new BigDecimal("-1.00"),
                                        10,
                                        1,
                                        5,
                                        NOW))
                .isInstanceOf(BusinessRuleException.class);

        assertThatThrownBy(
                        () ->
                                Plan.create(
                                        "LIM",
                                        "Limite",
                                        null,
                                        BigDecimal.TEN,
                                        -1,
                                        1,
                                        5,
                                        NOW))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void togglesActiveStateIdempotently() {
        Plan plan =
                Plan.create("BASIC", "Basic", null, new BigDecimal("49.90"), 10, 1, 10, NOW);
        Instant t2 = NOW.plusSeconds(60);
        Instant t3 = NOW.plusSeconds(120);

        plan.deactivate(t2);
        assertThat(plan.isActive()).isFalse();
        assertThat(plan.getUpdatedAt()).isEqualTo(t2);

        plan.deactivate(t3);
        assertThat(plan.getUpdatedAt()).isEqualTo(t2);

        plan.reactivate(t3);
        assertThat(plan.isActive()).isTrue();
        assertThat(plan.getUpdatedAt()).isEqualTo(t3);
    }
}
