package com.fitmanager.dashboard;

import java.util.List;
import java.util.Objects;
import org.springframework.data.domain.Page;

/** Página ordenada de alunos e fichas no painel do profissional (DSH-02). */
public record DashboardStudentsPageResponse(
        List<DashboardStudentOverviewItemResponse> items,
        int page,
        int size,
        long totalElements,
        int totalPages) {

    public DashboardStudentsPageResponse {
        items = List.copyOf(Objects.requireNonNull(items, "items não pode ser nulo."));
    }

    public static DashboardStudentsPageResponse from(
            Page<?> pageResult, List<DashboardStudentOverviewItemResponse> items) {
        Objects.requireNonNull(pageResult, "pageResult não pode ser nulo.");
        return new DashboardStudentsPageResponse(
                items,
                pageResult.getNumber(),
                pageResult.getSize(),
                pageResult.getTotalElements(),
                pageResult.getTotalPages());
    }
}
