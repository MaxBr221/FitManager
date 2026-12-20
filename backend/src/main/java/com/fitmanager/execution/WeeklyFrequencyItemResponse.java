package com.fitmanager.execution;

import java.time.LocalDate;
import java.util.Objects;

/** Resumo de frequência de uma semana ISO UTC (EVO-06). */
public record WeeklyFrequencyItemResponse(
        String week, LocalDate weekStartDate, int completedSessions, int distinctTrainingDays) {

    public WeeklyFrequencyItemResponse {
        Objects.requireNonNull(week, "week não pode ser nulo.");
        Objects.requireNonNull(weekStartDate, "weekStartDate não pode ser nulo.");
    }
}
