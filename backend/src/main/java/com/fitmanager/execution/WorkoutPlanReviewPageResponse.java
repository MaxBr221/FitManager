package com.fitmanager.execution;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/** Página de alertas informativos de revisão de fichas liberadas (EVO-08). */
public record WorkoutPlanReviewPageResponse(
        Instant evaluatedAt,
        List<WorkoutPlanReviewAlertResponse> items,
        int page,
        int size,
        long totalElements,
        int totalPages) {

    public WorkoutPlanReviewPageResponse {
        Objects.requireNonNull(evaluatedAt, "evaluatedAt não pode ser nulo.");
        items = List.copyOf(Objects.requireNonNull(items, "items não pode ser nulo."));
    }
}
