package com.fitmanager.identity;

import com.fitmanager.security.AuthenticatedUser;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Resumo seguro da identidade autenticada e seus vínculos ativos em academias ativas. */
public record AuthenticatedUserResponse(
        UUID id,
        String name,
        String email,
        boolean platformAdmin,
        List<AuthenticatedUser.ActiveMembershipSummary> memberships) {

    public static AuthenticatedUserResponse from(AuthenticatedUser user) {
        Objects.requireNonNull(user, "user não pode ser nulo.");
        return new AuthenticatedUserResponse(
                user.getUserId(),
                user.getName(),
                user.getUsername(),
                user.isPlatformAdmin(),
                user.getActiveMemberships());
    }

    @Override
    public String toString() {
        return "AuthenticatedUserResponse[id="
                + id
                + ", platformAdmin="
                + platformAdmin
                + ", membershipCount="
                + (memberships != null ? memberships.size() : 0)
                + "]";
    }
}
