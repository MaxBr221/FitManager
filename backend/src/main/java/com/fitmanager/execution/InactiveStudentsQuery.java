package com.fitmanager.execution;

import com.fitmanager.common.exception.BadRequestException;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/** Critérios validados de janela e paginação para identificar alunos sem registros recentes (EVO-07). */
public record InactiveStudentsQuery(int days, int page, int size) {

    public static final int DEFAULT_DAYS = 14;
    public static final int MIN_DAYS = 1;
    public static final int MAX_DAYS = 365;
    public static final int DEFAULT_PAGE = 0;
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 100;

    public InactiveStudentsQuery {
        if (days < MIN_DAYS || days > MAX_DAYS) {
            throw new BadRequestException(
                    "Janela de dias deve estar entre " + MIN_DAYS + " e " + MAX_DAYS + ".");
        }
        if (page < 0) {
            throw new BadRequestException("Página deve ser maior ou igual a 0.");
        }
        if (size < 1 || size > MAX_SIZE) {
            throw new BadRequestException(
                    "Tamanho da página deve estar entre 1 e " + MAX_SIZE + ".");
        }
    }

    public Instant cutoffAt(Instant referenceNow) {
        Objects.requireNonNull(referenceNow, "referenceNow não pode ser nulo.");
        return referenceNow.minus(Duration.ofDays(days));
    }
}
