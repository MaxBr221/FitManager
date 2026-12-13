package com.fitmanager.exercise;

import java.util.List;
import java.util.Objects;
import org.springframework.data.domain.Page;

/** Resposta paginada da pesquisa de catálogo de exercícios visíveis à academia. */
public record ExercisePageResponse(
        List<ExerciseResponse> items,
        int page,
        int size,
        long totalElements,
        int totalPages) {

    public ExercisePageResponse {
        items = items == null ? List.of() : List.copyOf(items);
    }

    public static ExercisePageResponse from(Page<Exercise> exercisePage) {
        Objects.requireNonNull(exercisePage, "exercisePage não pode ser nulo.");
        return new ExercisePageResponse(
                exercisePage.getContent().stream().map(ExerciseResponse::from).toList(),
                exercisePage.getNumber(),
                exercisePage.getSize(),
                exercisePage.getTotalElements(),
                exercisePage.getTotalPages());
    }
}
