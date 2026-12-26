package com.fitmanager.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.common.exception.BusinessRuleException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class SubscriptionTest {

    private static final Instant NOW = Instant.parse("2026-12-25T22:00:00Z");

    @Test
    void transitionsThroughPendingActivePastDueAndCancelled() {
        Subscription sub =
                Subscription.createPending(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "NOOP_SANDBOX",
                        "sbx_1",
                        null,
                        new BigDecimal("99.905"),
                        NOW);

        assertThat(sub.getStatus()).isEqualTo(SubscriptionStatus.PENDING_PAYMENT);
        assertThat(sub.getAmountBrl()).isEqualByComparingTo("99.91");

        Instant end = NOW.plusSeconds(30L * 86400L);
        sub.activate(NOW, end, NOW);
        assertThat(sub.getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(sub.getCurrentPeriodEnd()).isEqualTo(end);

        sub.markPastDue(NOW.plusSeconds(60));
        assertThat(sub.getStatus()).isEqualTo(SubscriptionStatus.PAST_DUE);

        sub.cancel(NOW.plusSeconds(120));
        assertThat(sub.getStatus()).isEqualTo(SubscriptionStatus.CANCELLED);
        assertThat(sub.getCancelledAt()).isNotNull();

        assertThatThrownBy(() -> sub.activate(NOW, end, NOW))
                .isInstanceOf(BusinessRuleException.class);
    }
}
