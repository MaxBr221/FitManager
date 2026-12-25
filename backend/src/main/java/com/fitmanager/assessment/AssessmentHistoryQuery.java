package com.fitmanager.assessment;

import com.fitmanager.common.exception.BadRequestException;
import com.fitmanager.common.exception.BusinessRuleException;
import java.time.LocalDate;

/** Parâmetros validados de filtro e paginação do histórico de avaliações físicas (AVA-04). */
public record AssessmentHistoryQuery(LocalDate from, LocalDate to, int page, int size) {

    public static final int DEFAULT_PAGE = 0;
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 100;

    public AssessmentHistoryQuery {
        if (page < 0) {
            throw new BadRequestException("O parâmetro 'page' deve ser maior ou igual a 0.");
        }
        if (size < 1 || size > MAX_SIZE) {
            throw new BadRequestException(
                    "O parâmetro 'size' deve estar entre 1 e " + MAX_SIZE + ".");
        }
        if ((long) page * size > Integer.MAX_VALUE) {
            throw new BadRequestException("A paginação solicitada excede o limite permitido.");
        }
        if (from != null && to != null && from.isAfter(to)) {
            throw new BusinessRuleException(
                    "A data inicial não pode ser posterior à data final.");
        }
    }

    public int offset() {
        return page * size;
    }

    public static AssessmentHistoryQuery of(
            LocalDate from, LocalDate to, Integer page, Integer size) {
        return new AssessmentHistoryQuery(
                from, to, page != null ? page : DEFAULT_PAGE, size != null ? size : DEFAULT_SIZE);
    }
}
