package com.fitmanager.identity;

import java.time.Instant;
import java.util.UUID;

/** Resposta pública após ativação concluída de acesso sem expor credenciais. */
public record ActivationResponse(
        UUID userId, String email, UserStatus status, Instant activatedAt) {

    public static ActivationResponse from(ActivationResult result) {
        return new ActivationResponse(
                result.userId(), result.email(), result.status(), result.activatedAt());
    }

    @Override
    public String toString() {
        return "ActivationResponse[userId="
                + userId
                + ", status="
                + status
                + ", activatedAt="
                + activatedAt
                + "]";
    }
}
