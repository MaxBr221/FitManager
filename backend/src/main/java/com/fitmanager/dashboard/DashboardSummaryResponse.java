package com.fitmanager.dashboard;

import java.time.Instant;
import java.util.Objects;

/**
 * Resumo operacional de alunos e fichas pendentes de revisão no painel do profissional, sem expor
 * identificadores internos de tenancy (DSH-01, DSH-03, ADR-0001).
 */
public record DashboardSummaryResponse(
        long activeStudentsCount,
        long totalActiveMemberships,
        long pendingActivationCount,
        long inactiveStudentsCount,
        long plansNeedingReviewCount,
        Instant generatedAt) {

    public DashboardSummaryResponse {
        Objects.requireNonNull(generatedAt, "generatedAt não pode ser nulo.");
    }
}
