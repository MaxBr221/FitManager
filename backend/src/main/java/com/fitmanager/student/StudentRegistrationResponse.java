package com.fitmanager.student;

import com.fitmanager.identity.ProvisionAccessResult;
import com.fitmanager.identity.UserStatus;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Resposta segura do cadastro de aluno; {@code activationToken} não é impresso em {@code
 * toString()}.
 */
public record StudentRegistrationResponse(
        UUID studentId,
        UUID membershipId,
        UUID userId,
        UUID academyId,
        String name,
        String email,
        String phone,
        boolean active,
        UserStatus userStatus,
        boolean activationRequired,
        String activationToken,
        Instant expiresAt,
        Instant createdAt,
        Instant updatedAt) {

    public static StudentRegistrationResponse from(
            Student student, ProvisionAccessResult provisioning) {
        Objects.requireNonNull(student, "student não pode ser nulo.");
        Objects.requireNonNull(provisioning, "provisioning não pode ser nulo.");
        return new StudentRegistrationResponse(
                student.getId(),
                student.getMembershipId(),
                student.getUserId(),
                student.getAcademyId(),
                student.getName(),
                student.getEmail(),
                student.getPhone(),
                true,
                provisioning.userStatus(),
                provisioning.activationRequired(),
                provisioning.activationToken(),
                provisioning.expiresAt(),
                student.getCreatedAt(),
                student.getUpdatedAt());
    }

    @Override
    public String toString() {
        return "StudentRegistrationResponse[studentId="
                + studentId
                + ", membershipId="
                + membershipId
                + ", userId="
                + userId
                + ", academyId="
                + academyId
                + ", active="
                + active
                + ", userStatus="
                + userStatus
                + ", activationRequired="
                + activationRequired
                + ", expiresAt="
                + expiresAt
                + "]";
    }
}
