package com.fitmanager.execution;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Item resumido de histórico de Sessão de Treino com resumo planejado vs realizado, sem expor
 * identificadores internos de tenancy (EVO-05).
 */
public record WorkoutSessionHistoryItemResponse(
        UUID id,
        UUID studentId,
        UUID workoutPlanId,
        UUID workoutDayId,
        WorkoutSessionStatus status,
        Instant startedAt,
        Instant completedAt,
        Instant cancelledAt,
        String notes,
        WorkoutSessionSummaryResponse summary) {

    public WorkoutSessionHistoryItemResponse {
        Objects.requireNonNull(summary, "summary não pode ser nulo.");
    }

    public static WorkoutSessionHistoryItemResponse from(
            WorkoutSession session, WorkoutSessionSummaryResponse summary) {
        Objects.requireNonNull(session, "session não pode ser nulo.");
        return new WorkoutSessionHistoryItemResponse(
                session.getId(),
                session.getStudentId(),
                session.getWorkoutPlanId(),
                session.getWorkoutDayId(),
                session.getStatus(),
                session.getStartedAt(),
                session.getCompletedAt(),
                session.getCancelledAt(),
                session.getNotes(),
                summary);
    }
}
