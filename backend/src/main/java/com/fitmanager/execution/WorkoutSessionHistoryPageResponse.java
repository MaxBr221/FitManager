package com.fitmanager.execution;

import java.util.List;
import java.util.Objects;
import org.springframework.data.domain.Page;

/** Página ordenada das sessões mais recentes para as mais antigas (EVO-05). */
public record WorkoutSessionHistoryPageResponse(
        List<WorkoutSessionHistoryItemResponse> items,
        int page,
        int size,
        long totalElements,
        int totalPages) {

    public WorkoutSessionHistoryPageResponse {
        items = List.copyOf(Objects.requireNonNull(items, "items não pode ser nulo."));
    }

    public static WorkoutSessionHistoryPageResponse from(
            Page<?> pageResult, List<WorkoutSessionHistoryItemResponse> items) {
        Objects.requireNonNull(pageResult, "pageResult não pode ser nulo.");
        return new WorkoutSessionHistoryPageResponse(
                items,
                pageResult.getNumber(),
                pageResult.getSize(),
                pageResult.getTotalElements(),
                pageResult.getTotalPages());
    }
}
