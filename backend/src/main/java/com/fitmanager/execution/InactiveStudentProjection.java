package com.fitmanager.execution;

import java.time.Instant;
import java.util.UUID;

/** Projeção leve para listagem de alunos elegíveis sem registros recentes (EVO-07). */
public record InactiveStudentProjection(
        UUID studentId,
        String name,
        String email,
        Instant registeredAt,
        Instant lastSessionStartedAt) {

    @Override
    public String toString() {
        return "InactiveStudentProjection[studentId="
                + studentId
                + ", registeredAt="
                + registeredAt
                + ", lastSessionStartedAt="
                + lastSessionStartedAt
                + "]";
    }
}
