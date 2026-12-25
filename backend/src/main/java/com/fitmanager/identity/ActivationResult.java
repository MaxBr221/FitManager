package com.fitmanager.identity;

import java.time.Instant;
import java.util.UUID;

/** Resultado público seguro após a ativação concluída de uma conta pendente. */
public record ActivationResult(
        UUID userId, String email, UserStatus status, Instant activatedAt) {

    @Override
    public String toString() {
        return "ActivationResult[userId="
                + userId
                + ", status="
                + status
                + ", activatedAt="
                + activatedAt
                + "]";
    }
}
