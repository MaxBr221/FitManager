package com.fitmanager.notification;

import com.fitmanager.common.exception.BadRequestException;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * Cálculo determinístico de recorrência semanal por dias da semana, horário local e fuso IANA
 * (NOT-04).
 */
final class ReminderScheduleCalculator {

    private static final int ALL_DAYS_MASK = 127;

    private ReminderScheduleCalculator() {}

    static short toMask(Collection<DayOfWeek> days) {
        if (days == null || days.isEmpty()) {
            throw new BadRequestException("Selecione ao menos um dia da semana para o lembrete.");
        }
        int mask = 0;
        for (DayOfWeek day : days) {
            if (day == null) {
                throw new BadRequestException("Dia da semana inválido.");
            }
            mask |= 1 << (day.getValue() - 1);
        }
        if (mask < 1 || mask > ALL_DAYS_MASK) {
            throw new BadRequestException("Dias da semana inválidos.");
        }
        return (short) mask;
    }

    static List<DayOfWeek> fromMask(short mask) {
        List<DayOfWeek> result = new ArrayList<>(7);
        for (DayOfWeek day : DayOfWeek.values()) {
            if ((mask & (1 << (day.getValue() - 1))) != 0) {
                result.add(day);
            }
        }
        return List.copyOf(result);
    }

    static Instant nextTriggerAfter(
            short daysMask, LocalTime timeOfDay, ZoneId zoneId, Instant referenceInstant) {
        Objects.requireNonNull(timeOfDay, "timeOfDay não pode ser nulo.");
        Objects.requireNonNull(zoneId, "zoneId não pode ser nulo.");
        Objects.requireNonNull(referenceInstant, "referenceInstant não pode ser nulo.");
        if (daysMask < 1 || daysMask > ALL_DAYS_MASK) {
            throw new IllegalArgumentException("daysMask inválido: " + daysMask);
        }

        LocalTime normalizedTime = timeOfDay.truncatedTo(ChronoUnit.MINUTES);
        LocalDate baseDate = referenceInstant.atZone(zoneId).toLocalDate();

        for (int offset = 0; offset <= 7; offset++) {
            LocalDate candidateDate = baseDate.plusDays(offset);
            int bit = 1 << (candidateDate.getDayOfWeek().getValue() - 1);
            if ((daysMask & bit) == 0) {
                continue;
            }
            Instant candidate =
                    ZonedDateTime.of(candidateDate, normalizedTime, zoneId)
                            .toInstant()
                            .truncatedTo(ChronoUnit.MICROS);
            if (candidate.isAfter(referenceInstant)) {
                return candidate;
            }
        }

        throw new IllegalStateException("Não foi possível calcular o próximo disparo do lembrete.");
    }
}
