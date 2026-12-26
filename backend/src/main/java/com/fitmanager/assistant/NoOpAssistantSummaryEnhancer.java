package com.fitmanager.assistant;

import java.util.Optional;

/** Implementação padrão custo zero: preserva integralmente o resumo determinístico local. */
public final class NoOpAssistantSummaryEnhancer implements AssistantSummaryEnhancer {

    @Override
    public Optional<String> enhance(AssistantUseCase useCase, String deterministicSummary) {
        return Optional.empty();
    }
}
