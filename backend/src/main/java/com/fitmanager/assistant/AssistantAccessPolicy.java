package com.fitmanager.assistant;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import java.util.Objects;

/**
 * Política determinística de acesso, escopo e janela temporal do Assistente Analítico (IA-01,
 * ADR-0001, ADR-0003).
 */
public final class AssistantAccessPolicy {

    public static final String ANALYTICAL_DISCLAIMER =
            "Resumo gerado automaticamente de forma determinística a partir dos registros do"
                    + " FitManager. Não substitui avaliação profissional ou médica.";

    private AssistantAccessPolicy() {}

    /**
     * Valida se o papel no escopo da academia pode acionar o caso de uso solicitado.
     *
     * @param scope escopo resolvido no servidor (nunca nulo)
     * @param useCase caso de uso solicitado
     * @param isOwnStudentRecord {@code true} apenas quando o aluno autenticado consulta o próprio
     *     histórico
     * @return {@code true} se observações privadas de avaliações físicas devem ser ocultadas
     */
    public static boolean enforceAndShouldHidePrivateObservations(
            AcademyScope scope, AssistantUseCase useCase, boolean isOwnStudentRecord) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        Objects.requireNonNull(useCase, "useCase não pode ser nulo.");

        if (scope.hasRole(MembershipRole.PROFESSIONAL)) {
            return false;
        }
        if (scope.hasRole(MembershipRole.STUDENT)) {
            if (useCase != AssistantUseCase.HISTORY_SUMMARY) {
                throw new ForbiddenException(
                        "Alunos podem consultar apenas o resumo do próprio histórico.");
            }
            if (!isOwnStudentRecord) {
                throw new ForbiddenException(
                        "Alunos não podem consultar resumos de outros alunos.");
            }
            return true;
        }
        throw new ForbiddenException("Papel sem permissão para acessar o Assistente Analítico.");
    }

    /** Rejeita janelas temporais fora dos limites operacionais ({@code 7..180} dias). */
    public static int normalizeWindowDays(Integer requestedDays, int defaultDays) {
        int days = requestedDays == null ? defaultDays : requestedDays;
        if (days < AssistantProperties.MIN_WINDOW_DAYS
                || days > AssistantProperties.MAX_WINDOW_DAYS) {
            throw new BusinessRuleException(
                    "Janela de análise deve estar entre "
                            + AssistantProperties.MIN_WINDOW_DAYS
                            + " e "
                            + AssistantProperties.MAX_WINDOW_DAYS
                            + " dias.");
        }
        return days;
    }

    /** Bloqueia explicitamente o Administrador da Plataforma nos recursos privados de academia. */
    public static void forbidPlatformAdminWithoutAcademyScope() {
        throw new ForbiddenException(
                "Administrador da Plataforma não acessa análises privadas de alunos.");
    }
}
