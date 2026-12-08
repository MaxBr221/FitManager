package com.fitmanager.student;

import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserStatus;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Visão cadastral segura de um aluno vinculado a uma academia; omite dados pessoais e credenciais
 * em {@code toString()}.
 */
public record StudentResponse(
        UUID studentId,
        UUID membershipId,
        UUID userId,
        UUID academyId,
        String name,
        String email,
        String phone,
        String trainingGoal,
        ExperienceLevel experienceLevel,
        String availability,
        String observations,
        boolean active,
        UserStatus userStatus,
        Instant createdAt,
        Instant updatedAt,
        Instant deactivatedAt) {

    public static StudentResponse from(Student student, UserAcademyMembership membership) {
        Objects.requireNonNull(student, "student não pode ser nulo.");
        Objects.requireNonNull(membership, "membership não pode ser nulo.");
        return new StudentResponse(
                student.getId(),
                student.getMembershipId(),
                student.getUserId(),
                student.getAcademyId(),
                student.getName(),
                student.getEmail(),
                student.getPhone(),
                student.getTrainingGoal(),
                student.getExperienceLevel(),
                student.getAvailability(),
                student.getObservations(),
                membership.isActive(),
                membership.getUser().getStatus(),
                student.getCreatedAt(),
                student.getUpdatedAt(),
                membership.getDeactivatedAt());
    }

    @Override
    public String toString() {
        return "StudentResponse[studentId="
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
                + ", deactivatedAt="
                + deactivatedAt
                + "]";
    }
}
