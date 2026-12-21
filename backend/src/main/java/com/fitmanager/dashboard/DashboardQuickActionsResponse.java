package com.fitmanager.dashboard;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Resposta consolidada de atalhos rápidos do painel do profissional, sem expor {@code academyId}
 * (DSH-05, ADR-0001).
 */
public record DashboardQuickActionsResponse(
        Instant generatedAt, List<DashboardQuickActionItemResponse> items) {

    public DashboardQuickActionsResponse {
        Objects.requireNonNull(generatedAt, "generatedAt não pode ser nulo.");
        items = List.copyOf(Objects.requireNonNull(items, "items não pode ser nulo."));
    }
}
