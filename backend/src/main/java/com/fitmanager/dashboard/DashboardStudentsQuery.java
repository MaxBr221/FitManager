package com.fitmanager.dashboard;

import com.fitmanager.common.exception.BadRequestException;
import com.fitmanager.common.validation.DomainText;

/** Critérios validados de busca, filtro e paginação para alunos e fichas no painel (DSH-02). */
public record DashboardStudentsQuery(
        String q,
        Boolean active,
        DashboardPlanStateFilter planState,
        int page,
        int size) {

    public static final int MAX_QUERY_LENGTH = DomainText.MAX_EMAIL_LENGTH;
    public static final int DEFAULT_PAGE = 0;
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 100;

    public DashboardStudentsQuery {
        String trimmed = q == null ? null : q.trim();
        q = (trimmed == null || trimmed.isEmpty()) ? null : trimmed;
        if (q != null && q.length() > MAX_QUERY_LENGTH) {
            throw new BadRequestException(
                    "A busca deve ter no máximo " + MAX_QUERY_LENGTH + " caracteres.");
        }
        if (page < 0) {
            throw new BadRequestException("Página deve ser maior ou igual a 0.");
        }
        if (size < 1 || size > MAX_SIZE) {
            throw new BadRequestException(
                    "Tamanho da página deve estar entre 1 e " + MAX_SIZE + ".");
        }
    }
}
