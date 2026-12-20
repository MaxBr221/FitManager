package com.fitmanager.execution;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.springframework.data.domain.Page;

/** Página de alunos ativos sem registros recentes de treino concluído (EVO-07). */
public record InactiveStudentsPageResponse(
        int daysThreshold,
        Instant cutoffAt,
        List<InactiveStudentItemResponse> items,
        int page,
        int size,
        long totalElements,
        int totalPages) {

    public InactiveStudentsPageResponse {
        Objects.requireNonNull(cutoffAt, "cutoffAt não pode ser nulo.");
        items = List.copyOf(Objects.requireNonNull(items, "items não pode ser nulo."));
    }

    public static InactiveStudentsPageResponse from(
            int daysThreshold,
            Instant cutoffAt,
            Page<?> pageResult,
            List<InactiveStudentItemResponse> items) {
        Objects.requireNonNull(pageResult, "pageResult não pode ser nulo.");
        return new InactiveStudentsPageResponse(
                daysThreshold,
                cutoffAt,
                items,
                pageResult.getNumber(),
                pageResult.getSize(),
                pageResult.getTotalElements(),
                pageResult.getTotalPages());
    }
}
