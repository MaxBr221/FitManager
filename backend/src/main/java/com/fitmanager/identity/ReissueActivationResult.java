package com.fitmanager.identity;

import java.time.Instant;
import java.util.UUID;

/** Resultado da reemissão de convite; {@code activationToken} é omitido de {@code toString()}. */
public record ReissueActivationResult(
        UUID userId, UUID academyId, String activationToken, Instant expiresAt) {

    @Override
    public String toString() {
        return "ReissueActivationResult[userId="
                + userId
                + ", academyId="
                + academyId
                + ", expiresAt="
                + expiresAt
                + "]";
    }
}
