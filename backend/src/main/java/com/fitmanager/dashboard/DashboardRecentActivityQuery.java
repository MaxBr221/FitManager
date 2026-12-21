package com.fitmanager.dashboard;

import com.fitmanager.common.exception.BadRequestException;
import com.fitmanager.execution.WorkoutSessionStatus;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/** Critérios validados de filtro, janela e limite para atividade recente no painel (DSH-04). */
public record DashboardRecentActivityQuery(WorkoutSessionStatus status, int days, int limit) {

    public static final int DEFAULT_DAYS = 7;
    public static final int MIN_DAYS = 1;
    public static final int MAX_DAYS = 90;
    public static final int DEFAULT_LIMIT = 10;
    public static final int MIN_LIMIT = 1;
    public static final int MAX_LIMIT = 50;

    public DashboardRecentActivityQuery {
        if (days < MIN_DAYS || days > MAX_DAYS) {
            throw new BadRequestException(
                    "Janela de dias deve estar entre " + MIN_DAYS + " e " + MAX_DAYS + ".");
        }
        if (limit < MIN_LIMIT || limit > MAX_LIMIT) {
            throw new BadRequestException(
                    "Limite deve estar entre " + MIN_LIMIT + " e " + MAX_LIMIT + ".");
        }
    }

    public static DashboardRecentActivityQuery defaults() {
        return new DashboardRecentActivityQuery(null, DEFAULT_DAYS, DEFAULT_LIMIT);
    }

    public Instant cutoffAt(Instant referenceNow) {
        Objects.requireNonNull(referenceNow, "referenceNow não pode ser nulo.");
        return referenceNow.minus(Duration.ofDays(days));
    }
}
