package com.fitmanager.dashboard;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/** Resumo da ficha RELEASED atual do aluno exibido no painel do profissional (DSH-02). */
public record CurrentPlanSummaryResponse(
        UUID id,
        String title,
        LocalDate startsOn,
        LocalDate endsOn,
        Instant releasedAt,
        boolean inValidityWindow) {

    public CurrentPlanSummaryResponse {
        Objects.requireNonNull(id, "id não pode ser nulo.");
        Objects.requireNonNull(title, "title não pode ser nulo.");
    }
}
