package com.fitmanager.execution;

import com.fitmanager.common.exception.BusinessRuleException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/** Janela temporal UTC validada para consultas de frequência e evolução de cargas (EVO-06). */
public record WorkoutProgressQuery(Instant from, Instant to) {

    public static final int DEFAULT_RANGE_DAYS = 30;
    public static final int MAX_RANGE_DAYS = 366;

    public WorkoutProgressQuery {
        Objects.requireNonNull(from, "from não pode ser nulo.");
        Objects.requireNonNull(to, "to não pode ser nulo.");
        if (from.isAfter(to)) {
            throw new BusinessRuleException(
                    "Data/hora inicial (from) não pode ser posterior à data/hora final (to).");
        }
        long inclusiveDays = computeInclusiveDays(from, to);
        if (inclusiveDays > MAX_RANGE_DAYS) {
            throw new BusinessRuleException(
                    "O intervalo máximo permitido para indicadores é de "
                            + MAX_RANGE_DAYS
                            + " dias inclusivos.");
        }
    }

    public static WorkoutProgressQuery resolve(Instant from, Instant to, Clock clock) {
        Objects.requireNonNull(clock, "clock não pode ser nulo.");
        Instant resolvedTo = to != null ? to : Instant.now(clock);
        Instant resolvedFrom =
                from != null
                        ? from
                        : resolvedTo
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                                .minusDays(DEFAULT_RANGE_DAYS - 1L)
                                .atStartOfDay(ZoneOffset.UTC)
                                .toInstant();
        return new WorkoutProgressQuery(resolvedFrom, resolvedTo);
    }

    public LocalDate fromDateUtc() {
        return from.atZone(ZoneOffset.UTC).toLocalDate();
    }

    public LocalDate toDateUtc() {
        return to.atZone(ZoneOffset.UTC).toLocalDate();
    }

    public int inclusiveDays() {
        return Math.toIntExact(computeInclusiveDays(from, to));
    }

    private static long computeInclusiveDays(Instant from, Instant to) {
        LocalDate start = from.atZone(ZoneOffset.UTC).toLocalDate();
        LocalDate end = to.atZone(ZoneOffset.UTC).toLocalDate();
        return ChronoUnit.DAYS.between(start, end) + 1L;
    }
}
