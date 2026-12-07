package com.fitmanager.student;

import com.fitmanager.common.exception.BadRequestException;
import com.fitmanager.common.validation.DomainText;
import com.fitmanager.identity.UserStatus;

/**
 * Parâmetros normalizados e seguros de busca, filtro e paginação de alunos no escopo da academia;
 * omite o termo buscado em {@code toString()} para evitar vazamento de PII em logs.
 */
public record StudentSearchQuery(
        String searchTerm, Boolean active, UserStatus userStatus, int page, int size) {

    public static final int DEFAULT_PAGE = 0;
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 100;
    public static final int MAX_QUERY_LENGTH = DomainText.MAX_EMAIL_LENGTH;

    public StudentSearchQuery {
        searchTerm = DomainText.normalizeOptional(searchTerm);
        if (searchTerm != null && searchTerm.length() > MAX_QUERY_LENGTH) {
            throw new BadRequestException(
                    "A busca deve ter no máximo " + MAX_QUERY_LENGTH + " caracteres.");
        }
        if (page < 0) {
            throw new BadRequestException("A página deve ser maior ou igual a zero.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BadRequestException(
                    "O tamanho da página deve estar entre 1 e " + MAX_PAGE_SIZE + ".");
        }
    }

    public static StudentSearchQuery defaults() {
        return new StudentSearchQuery(null, null, null, DEFAULT_PAGE, DEFAULT_SIZE);
    }

    @Override
    public String toString() {
        return "StudentSearchQuery[hasQuery="
                + (searchTerm != null)
                + ", active="
                + active
                + ", userStatus="
                + userStatus
                + ", page="
                + page
                + ", size="
                + size
                + "]";
    }
}
