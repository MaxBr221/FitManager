package com.fitmanager.execution;

import java.util.UUID;
import org.springframework.data.domain.Page;

/** Consultas dinâmicas paginadas para histórico de Sessões de Treino (EVO-05). */
public interface WorkoutSessionRepositoryCustom {

    Page<WorkoutSession> searchHistory(
            UUID academyId, UUID studentId, WorkoutSessionHistoryQuery query);
}
