package com.fitmanager.assessment;

import java.util.List;
import java.util.Objects;
import org.springframework.data.domain.Page;

/** Página ordenada do histórico próprio de avaliações físicas do aluno (AVA-04). */
public record StudentAssessmentPageResponse(
        List<StudentAssessmentResponse> items,
        int page,
        int size,
        long totalElements,
        int totalPages) {

    public StudentAssessmentPageResponse {
        Objects.requireNonNull(items, "items não pode ser nulo.");
        items = List.copyOf(items);
    }

    public static StudentAssessmentPageResponse from(Page<StudentAssessmentResponse> pageResult) {
        Objects.requireNonNull(pageResult, "pageResult não pode ser nulo.");
        return new StudentAssessmentPageResponse(
                pageResult.getContent(),
                pageResult.getNumber(),
                pageResult.getSize(),
                pageResult.getTotalElements(),
                pageResult.getTotalPages());
    }
}
