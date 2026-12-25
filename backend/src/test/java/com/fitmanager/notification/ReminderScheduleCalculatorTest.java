package com.fitmanager.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.common.exception.BadRequestException;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class ReminderScheduleCalculatorTest {

    private static final ZoneId SAO_PAULO = ZoneId.of("America/Sao_Paulo");

    @Test
    void convertsMasksAndComputesNextTriggerAcrossDaysAndTimezones() {
        short mask =
                ReminderScheduleCalculator.toMask(
                        Set.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.SUNDAY));
        assertThat(ReminderScheduleCalculator.fromMask(mask))
                .containsExactly(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.SUNDAY);

        // 2026-12-24 é quinta-feira 14:00 UTC -> 11:00 em São Paulo (UTC-3)
        Instant thursday = Instant.parse("2026-12-24T14:00:00Z");
        Instant nextSunday =
                ReminderScheduleCalculator.nextTriggerAfter(
                        mask, LocalTime.of(8, 30), SAO_PAULO, thursday);
        // Domingo 2026-12-27 08:30 BRT == 11:30 UTC
        assertThat(nextSunday).isEqualTo(Instant.parse("2026-12-27T11:30:00Z"));

        // Mesmo dia antes do horário dispara no próprio dia
        short thursdayMask = ReminderScheduleCalculator.toMask(Set.of(DayOfWeek.THURSDAY));
        assertThat(
                        ReminderScheduleCalculator.nextTriggerAfter(
                                thursdayMask, LocalTime.of(12, 0), SAO_PAULO, thursday))
                .isEqualTo(Instant.parse("2026-12-24T15:00:00Z"));

        // Mesmo dia no exato instante ou depois pula para a semana seguinte
        assertThat(
                        ReminderScheduleCalculator.nextTriggerAfter(
                                thursdayMask, LocalTime.of(11, 0), SAO_PAULO, thursday))
                .isEqualTo(Instant.parse("2026-12-31T14:00:00Z"));

        // Truncamento de segundos em timeOfDay
        assertThat(
                        ReminderScheduleCalculator.nextTriggerAfter(
                                thursdayMask, LocalTime.of(12, 0, 59), SAO_PAULO, thursday))
                .isEqualTo(Instant.parse("2026-12-24T15:00:00Z"));

        // Virada de ano (2026-12-31 -> 2027-01-01)
        short fridayMask = ReminderScheduleCalculator.toMask(Set.of(DayOfWeek.FRIDAY));
        assertThat(
                        ReminderScheduleCalculator.nextTriggerAfter(
                                fridayMask,
                                LocalTime.of(8, 0),
                                SAO_PAULO,
                                Instant.parse("2026-12-31T20:00:00Z")))
                .isEqualTo(Instant.parse("2027-01-01T11:00:00Z"));

        // DST spring-forward em America/New_York (2026-03-08 02:30 não existe -> 03:30 EDT == 07:30Z)
        ZoneId newYork = ZoneId.of("America/New_York");
        Instant beforeSpringDst = Instant.parse("2026-03-08T06:00:00Z"); // 01:00 EST
        assertThat(
                        ReminderScheduleCalculator.nextTriggerAfter(
                                ReminderScheduleCalculator.toMask(Set.of(DayOfWeek.SUNDAY)),
                                LocalTime.of(2, 30),
                                newYork,
                                beforeSpringDst))
                .isEqualTo(Instant.parse("2026-03-08T07:30:00Z"));

        // DST fall-back em America/New_York (2026-11-01 01:30 EDT == 05:30Z, após 05:30Z pula p/ semana seguinte)
        Instant firstOverlapPassed = Instant.parse("2026-11-01T05:45:00Z");
        assertThat(
                        ReminderScheduleCalculator.nextTriggerAfter(
                                ReminderScheduleCalculator.toMask(Set.of(DayOfWeek.SUNDAY)),
                                LocalTime.of(1, 30),
                                newYork,
                                firstOverlapPassed))
                .isEqualTo(Instant.parse("2026-11-08T06:30:00Z"));

        assertThatThrownBy(() -> ReminderScheduleCalculator.toMask(List.of()))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> ReminderScheduleCalculator.toMask(null))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(
                        () ->
                                ReminderScheduleCalculator.toMask(
                                        java.util.Arrays.asList(DayOfWeek.MONDAY, null)))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(
                        () ->
                                ReminderScheduleCalculator.nextTriggerAfter(
                                        (short) 0, LocalTime.of(8, 0), SAO_PAULO, thursday))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () ->
                                ReminderScheduleCalculator.nextTriggerAfter(
                                        (short) 128, LocalTime.of(8, 0), SAO_PAULO, thursday))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
