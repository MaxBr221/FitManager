package com.fitmanager.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class ReminderTest {

    private static final Instant T0 = Instant.parse("2026-12-24T14:00:00Z");
    private static final ZoneId SAO_PAULO = ZoneId.of("America/Sao_Paulo");

    @Test
    void maintainsEnabledNextTriggerInvariantClampAndMasksToString() {
        Reminder reminder =
                Reminder.create(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "Treino A",
                        "Hora de treinar.",
                        Set.of(DayOfWeek.MONDAY),
                        LocalTime.of(8, 30, 45),
                        SAO_PAULO,
                        true,
                        T0);

        assertThat(reminder.getTimeOfDay()).isEqualTo(LocalTime.of(8, 30));
        assertThat(reminder.isEnabled()).isTrue();
        assertThat(reminder.getNextTriggerAt()).isNotNull();
        assertThat(reminder.toString())
                .doesNotContain("Treino A")
                .doesNotContain("Hora de treinar.")
                .doesNotContain(reminder.getUserId().toString());

        // Pausar remove nextTriggerAt; update enquanto pausado preserva null
        reminder.setEnabled(false, T0.minusSeconds(10));
        assertThat(reminder.isEnabled()).isFalse();
        assertThat(reminder.getNextTriggerAt()).isNull();
        assertThat(reminder.getUpdatedAt()).isEqualTo(T0);

        reminder.update(
                "Treino B",
                "Atualizado pausado.",
                Set.of(DayOfWeek.FRIDAY),
                LocalTime.of(9, 15, 30),
                ZoneId.of("UTC"),
                false,
                T0.plusSeconds(60));
        assertThat(reminder.getNextTriggerAt()).isNull();
        assertThat(reminder.getTimeOfDay()).isEqualTo(LocalTime.of(9, 15));
        assertThat(reminder.isSendEmail()).isFalse();

        // Reativar recalcula nextTriggerAt; advanceAfterTrigger registra lastTriggeredAt
        reminder.setEnabled(true, T0.plusSeconds(120));
        assertThat(reminder.getNextTriggerAt()).isAfter(T0.plusSeconds(120));
        reminder.advanceAfterTrigger(T0.plusSeconds(300));
        assertThat(reminder.getLastTriggeredAt()).isEqualTo(T0.plusSeconds(300));
        assertThat(reminder.getNextTriggerAt()).isAfter(T0.plusSeconds(300));

        assertThat(reminder).isEqualTo(reminder);
        assertThat(reminder.hashCode()).isEqualTo(reminder.getId().hashCode());
    }
}
