package com.fitmanager.identity;

import com.fitmanager.common.tenancy.MembershipRole;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Resposta da criação de vínculo profissional com uma academia; {@code activationToken} não é
 * impresso em {@code toString()}.
 */
public record ProfessionalMembershipResponse(
        UUID membershipId,
        UUID userId,
        UUID academyId,
        MembershipRole role,
        UserStatus userStatus,
        boolean activationRequired,
        String activationToken,
        Instant expiresAt) {

    public static ProfessionalMembershipResponse from(ProvisionAccessResult result) {
        Objects.requireNonNull(result, "result não pode ser nulo.");
        return new ProfessionalMembershipResponse(
                result.membershipId(),
                result.userId(),
                result.academyId(),
                result.role(),
                result.userStatus(),
                result.activationRequired(),
                result.activationToken(),
                result.expiresAt());
    }

    @Override
    public String toString() {
        return "ProfessionalMembershipResponse[membershipId="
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
