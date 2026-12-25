package com.fitmanager.dashboard;

import com.fitmanager.identity.UserStatus;
import java.util.Objects;
import java.util.UUID;

/** Item organizado de aluno e sua ficha atual no painel do profissional (DSH-02). */
public record DashboardStudentOverviewItemResponse(
        UUID studentId,
        String name,
        String email,
        boolean active,
        UserStatus userStatus,
        CurrentPlanSummaryResponse currentPlan,
        long draftPlansCount,
        long archivedPlansCount) {

    public DashboardStudentOverviewItemResponse {
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        Objects.requireNonNull(name, "name não pode ser nulo.");
        Objects.requireNonNull(email, "email não pode ser nulo.");
        Objects.requireNonNull(userStatus, "userStatus não pode ser nulo.");
    }

    @Override
    public String toString() {
        return "DashboardStudentOverviewItemResponse[studentId="
                + studentId
                + ", active="
                + active
                + ", userStatus="
                + userStatus
                + ", draftPlansCount="
                + draftPlansCount
                + ", archivedPlansCount="
                + archivedPlansCount
                + "]";
    }
}
