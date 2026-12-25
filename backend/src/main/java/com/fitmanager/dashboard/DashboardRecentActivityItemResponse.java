package com.fitmanager.dashboard;

import com.fitmanager.execution.WorkoutSessionStatus;
import com.fitmanager.execution.WorkoutSessionSummaryResponse;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Item do feed de atividade recente do painel do profissional, sem expor academyId (DSH-04). */
public record DashboardRecentActivityItemResponse(
        UUID sessionId,
        UUID studentId,
        String studentName,
        UUID workoutPlanId,
        String workoutPlanTitle,
        WorkoutSessionStatus status,
        Instant startedAt,
        Instant completedAt,
        Instant cancelledAt,
        WorkoutSessionSummaryResponse summary) {

    public DashboardRecentActivityItemResponse {
        Objects.requireNonNull(sessionId, "sessionId não pode ser nulo.");
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        Objects.requireNonNull(studentName, "studentName não pode ser nulo.");
        Objects.requireNonNull(status, "status não pode ser nulo.");
        Objects.requireNonNull(startedAt, "startedAt não pode ser nulo.");
        Objects.requireNonNull(summary, "summary não pode ser nulo.");
    }

    @Override
    public String toString() {
        return "DashboardRecentActivityItemResponse[sessionId="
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
