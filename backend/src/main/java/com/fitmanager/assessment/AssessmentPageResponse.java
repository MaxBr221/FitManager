package com.fitmanager.assessment;

import java.util.List;
import java.util.Objects;
import org.springframework.data.domain.Page;

/** Página ordenada do histórico de avaliações físicas para profissionais (AVA-04). */
public record AssessmentPageResponse(
        List<AssessmentResponse> items, int page, int size, long totalElements, int totalPages) {

    public AssessmentPageResponse {
        Objects.requireNonNull(items, "items não pode ser nulo.");
        items = List.copyOf(items);
    }

    public static AssessmentPageResponse from(Page<AssessmentResponse> pageResult) {
        Objects.requireNonNull(pageResult, "pageResult não pode ser nulo.");
        return new AssessmentPageResponse(
                pageResult.getContent(),
                pageResult.getNumber(),
                pageResult.getSize(),
                pageResult.getTotalElements(),
                pageResult.getTotalPages());
    }
}
