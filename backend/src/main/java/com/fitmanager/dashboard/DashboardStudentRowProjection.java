package com.fitmanager.dashboard;

import com.fitmanager.identity.UserStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Projeção leve unindo aluno, vínculo e ficha RELEASED atual (DSH-02). */
public record DashboardStudentRowProjection(
        UUID studentId,
        String name,
        String email,
        boolean active,
        UserStatus userStatus,
        UUID releasedPlanId,
        String releasedPlanTitle,
        LocalDate releasedPlanStartsOn,
        LocalDate releasedPlanEndsOn,
        Instant releasedPlanReleasedAt) {

    @Override
    public String toString() {
        return "DashboardStudentRowProjection[studentId="
                + studentId
                + ", active="
                + active
                + ", userStatus="
                + userStatus
                + ", releasedPlanId="
                + releasedPlanId
                + "]";
    }
}
