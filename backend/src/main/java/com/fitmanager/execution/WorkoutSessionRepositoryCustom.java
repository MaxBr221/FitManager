package com.fitmanager.execution;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Page;

/** Consultas dinâmicas paginadas para histórico e acompanhamento de Sessões de Treino (EVO-05, EVO-07). */
public interface WorkoutSessionRepositoryCustom {

    Page<WorkoutSession> searchHistory(
            UUID academyId, UUID studentId, WorkoutSessionHistoryQuery query);

    Page<InactiveStudentProjection> findInactiveStudents(
            UUID academyId, Instant cutoffAt, InactiveStudentsQuery query);
}
