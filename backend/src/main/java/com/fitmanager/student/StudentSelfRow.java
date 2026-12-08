package com.fitmanager.student;

import com.fitmanager.identity.UserStatus;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Projeção JPQL única dos dados básicos acessíveis ao próprio aluno (ALU-09); omite {@code
 * observations} desde o SELECT e mascara dados pessoais em {@code toString()} (SEG-06).
 */
public record StudentSelfRow(
        UUID studentId,
        UUID membershipId,
        UUID userId,
        UUID academyId,
        String academyName,
        boolean academyActive,
        String name,
        String email,
        String phone,
        Instant studentCreatedAt,
        Instant studentUpdatedAt,
        boolean membershipActive,
        UserStatus userStatus,
        Instant membershipLinkedAt,
        Instant membershipUpdatedAt,
        Instant membershipDeactivatedAt,
        String trainingGoal,
        ExperienceLevel experienceLevel,
        String availability) {

    public StudentSelfRow {
        StudentProfileRow.validateCoreFields(
                studentId,
                membershipId,
                userId,
                academyId,
                academyName,
                name,
                email,
                studentCreatedAt,
                studentUpdatedAt,
                userStatus,
                membershipLinkedAt,
                membershipUpdatedAt);
    }

    public StudentSelfResponse toResponse(Instant generatedAt) {
        Objects.requireNonNull(generatedAt, "generatedAt não pode ser nulo.");
        return new StudentSelfResponse(
                studentId,
                membershipId,
                userId,
                StudentProfileRow.toAcademySummary(academyId, academyName, academyActive),
                StudentProfileRow.toRegistrationDetails(
                        name, email, phone, studentCreatedAt, studentUpdatedAt),
                StudentProfileRow.toMembershipDetails(
                        membershipActive,
                        userStatus,
                        membershipLinkedAt,
                        membershipUpdatedAt,
                        membershipDeactivatedAt),
                trainingGoal,
                experienceLevel,
                availability,
                generatedAt);
    }

    @Override
    public String toString() {
        return StudentProfileRow.formatMaskedRow(
                "StudentSelfRow",
                studentId,
                membershipId,
                userId,
                academyId,
                membershipActive,
                userStatus);
    }
}
