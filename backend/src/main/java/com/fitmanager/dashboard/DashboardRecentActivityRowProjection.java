package com.fitmanager.dashboard;

import com.fitmanager.execution.WorkoutSessionStatus;
import java.time.Instant;
import java.util.UUID;

/** Projeção leve de sessão recente com nome do aluno e título opcional da ficha (DSH-04). */
public record DashboardRecentActivityRowProjection(
        UUID sessionId,
        UUID studentId,
        String studentName,
        UUID workoutPlanId,
        String workoutPlanTitle,
        WorkoutSessionStatus status,
        Instant startedAt,
        Instant completedAt,
        Instant cancelledAt) {

    @Override
    public String toString() {
        return "DashboardRecentActivityRowProjection[sessionId="
                + sessionId
                + ", studentId="
                + studentId
                + ", workoutPlanId="
                + workoutPlanId
                + ", status="
                + status
                + ", startedAt="
                + startedAt
                + "]";
    }
}
