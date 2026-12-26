package com.fitmanager.assistant;

import com.fitmanager.common.exception.BusinessRuleException;
import java.util.Locale;
import java.util.Set;

/**
 * Guardrail determinístico que impede ações autônomas e alegações médicas/clínicas nas saídas do
 * Assistente Analítico (IA-01, ADR-0003).
 */
public final class AssistantSafetyGuard {

    private static final Set<String> PROHIBITED_TERMS =
            Set.of(
                    "diagnóstico médico",
                    "diagnostico medico",
                    "prescrevo medicamento",
                    "receito",
                    "ficha alterada automaticamente",
                    "suspender tratamento");

    private AssistantSafetyGuard() {}

    /** Garante que nenhuma sugestão ou texto gerado viole os limites éticos/operacionais. */
    public static void assertSafeGeneratedText(String text) {
        if (text == null || text.isBlank()) {
            return;
        }
        String lowered = text.toLowerCase(Locale.ROOT);
        for (String term : PROHIBITED_TERMS) {
            if (lowered.contains(term)) {
                throw new BusinessRuleException(
                        "Conteúdo bloqueado pelos limites de segurança do Assistente Analítico.");
            }
        }
    }

    /** Toda mudança operacional exige ação explícita de um humano autenticado (IA-05). */
    public static boolean requiresExplicitHumanApproval(AssistantUseCase useCase) {
        return useCase == AssistantUseCase.REVIEW_SUGGESTIONS;
    }
}
