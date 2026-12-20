package com.fitmanager.execution;

import com.fitmanager.common.exception.BadRequestException;
import com.fitmanager.common.exception.BusinessRuleException;
import java.time.Instant;
import java.util.UUID;

/** Critérios validados de filtro e paginação para o histórico de Sessões de Treino (EVO-05). */
public record WorkoutSessionHistoryQuery(
        WorkoutSessionStatus status,
        UUID workoutPlanId,
        Instant from,
        Instant to,
        int page,
        int size) {

    public static final int DEFAULT_PAGE = 0;
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 100;

    public WorkoutSessionHistoryQuery {
        if (from != null && to != null && from.isAfter(to)) {
            throw new BusinessRuleException(
                    "Data/hora inicial (from) não pode ser posterior à data/hora final (to).");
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
