package com.fitmanager.identity;

import com.fitmanager.common.tenancy.MembershipRole;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Visão segura de um profissional vinculado a uma academia, sem expor credenciais. */
public record ProfessionalResponse(
        UUID membershipId,
        UUID userId,
        UUID academyId,
        String name,
        String email,
        MembershipRole role,
        boolean active,
        UserStatus userStatus,
        Instant createdAt,
        Instant updatedAt,
        Instant deactivatedAt) {

    public static ProfessionalResponse from(UserAcademyMembership membership) {
        Objects.requireNonNull(membership, "membership não pode ser nulo.");
        User user = membership.getUser();
        return new ProfessionalResponse(
                membership.getId(),
                user.getId(),
                membership.getAcademy().getId(),
                user.getName(),
                user.getEmail(),
                membership.getRole(),
                membership.isActive(),
                user.getStatus(),
                membership.getCreatedAt(),
                membership.getUpdatedAt(),
                membership.getDeactivatedAt());
    }

    @Override
    public String toString() {
        return "ProfessionalResponse[membershipId="
                + membershipId
                + ", userId="
                + userId
                + ", academyId="
                + academyId
                + ", role="
                + role
                + ", active="
                + active
                + ", userStatus="
                + userStatus
                + "]";
    }
}
