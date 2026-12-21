package com.fitmanager.dashboard;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/** Resposta do feed de atividade recente do painel do profissional (DSH-04). */
public record DashboardRecentActivityResponse(
        int daysWindow,
        Instant cutoffAt,
        int limit,
        List<DashboardRecentActivityItemResponse> items) {

    public DashboardRecentActivityResponse {
        Objects.requireNonNull(cutoffAt, "cutoffAt não pode ser nulo.");
        items = List.copyOf(Objects.requireNonNull(items, "items não pode ser nulo."));
    }
}
