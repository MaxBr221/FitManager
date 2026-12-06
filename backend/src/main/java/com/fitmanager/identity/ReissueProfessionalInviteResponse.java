package com.fitmanager.identity;

import java.time.Instant;
import java.util.UUID;

/**
 * Resposta da reemissão de convite de ativação para profissional; omite {@code activationToken} em
 * {@code toString()}.
 */
public record ReissueProfessionalInviteResponse(
        UUID membershipId,
        UUID userId,
        UUID academyId,
        UserStatus userStatus,
        String activationToken,
        Instant expiresAt) {

    @Override
    public String toString() {
        return "ReissueProfessionalInviteResponse[membershipId="
                + membershipId
                + ", userId="
                + userId
                + ", academyId="
                + academyId
                + ", userStatus="
                + userStatus
                + ", expiresAt="
                + expiresAt
                + "]";
    }
}
