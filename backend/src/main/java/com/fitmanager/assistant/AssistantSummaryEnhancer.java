package com.fitmanager.assistant;

import java.util.Optional;

/**
 * Porta opcional para enriquecimento textual futuro de resumos já calculados de forma
 * determinística em Java (IA-01, ADR-0003). Permanece desligada por padrão (custo \$0).
 */
public interface AssistantSummaryEnhancer {

    /**
     * Retorna um texto aprimorado opcional sem PII; {@link Optional#empty()} preserva o resumo
     * determinístico original.
     */
    Optional<String> enhance(AssistantUseCase useCase, String deterministicSummary);

    default String providerName() {
        return AssistantProperties.LOCAL_PROVIDER;
    }
}
