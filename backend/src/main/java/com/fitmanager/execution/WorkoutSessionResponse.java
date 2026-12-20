package com.fitmanager.execution;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Visão de resposta de uma Sessão de Treino com resumo planejado vs realizado, sem expor
 * identificadores internos de tenancy (EVO-04).
 */
public record WorkoutSessionResponse(
        UUID id,
        UUID studentId,
        UUID workoutPlanId,
        UUID workoutDayId,
        WorkoutSessionStatus status,
        Instant startedAt,
        Instant completedAt,
        Instant cancelledAt,
        String notes,
        Instant createdAt,
        Instant updatedAt,
        WorkoutSessionSummaryResponse summary,
        List<ExecutedExerciseResponse> exercises) {

    public WorkoutSessionResponse {
        Objects.requireNonNull(summary, "summary não pode ser nulo.");
        exercises = List.copyOf(Objects.requireNonNull(exercises, "exercises não pode ser nulo."));
    }

    public static WorkoutSessionResponse from(
            WorkoutSession session, List<ExecutedExerciseResponse> exercises) {
        Objects.requireNonNull(session, "session não pode ser nulo.");
        Objects.requireNonNull(exercises, "exercises não pode ser nulo.");
        return new WorkoutSessionResponse(
                session.getId(),
                session.getStudentId(),
                session.getWorkoutPlanId(),
                session.getWorkoutDayId(),
                session.getStatus(),
                session.getStartedAt(),
                session.getCompletedAt(),
                session.getCancelledAt(),
                session.getNotes(),
                session.getCreatedAt(),
                session.getUpdatedAt(),
                WorkoutSessionSummaryResponse.from(exercises),
                exercises);
    }
}
