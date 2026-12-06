package com.fitmanager.identity;

import com.fitmanager.common.tenancy.MembershipRole;
import java.time.Instant;
import java.util.UUID;

/** Resultado do provisionamento; {@code activationToken} não é impresso em {@code toString()}. */
public record ProvisionAccessResult(
        UUID membershipId,
        UUID userId,
        UUID academyId,
        MembershipRole role,
        UserStatus userStatus,
        boolean activationRequired,
        String activationToken,
        Instant expiresAt) {

    @Override
    public String toString() {
        return "ProvisionAccessResult[membershipId="
                + membershipId
                + ", userId="
                + userId
                + ", academyId="
                + academyId
                + ", role="
                + role
                + ", userStatus="
                + userStatus
                + ", activationRequired="
                + activationRequired
                + ", expiresAt="
                + expiresAt
                + "]";
    }
}
