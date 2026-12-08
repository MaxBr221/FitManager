package com.fitmanager.student;

import com.fitmanager.identity.UserStatus;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Projeção JPQL única dos dados consolidados do perfil do aluno (ALU-08); omite dados pessoais e
 * contexto de treino em {@code toString()}.
 */
public record StudentProfileRow(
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
        String availability,
        String observations) {

    public StudentProfileRow {
        validateCoreFields(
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

    public StudentProfileResponse toResponse(Instant generatedAt) {
        Objects.requireNonNull(generatedAt, "generatedAt não pode ser nulo.");
        return new StudentProfileResponse(
                studentId,
                membershipId,
                userId,
                toAcademySummary(academyId, academyName, academyActive),
                toRegistrationDetails(name, email, phone, studentCreatedAt, studentUpdatedAt),
                toMembershipDetails(
                        membershipActive,
                        userStatus,
                        membershipLinkedAt,
                        membershipUpdatedAt,
                        membershipDeactivatedAt),
                new StudentProfileResponse.TrainingProfile(
                        trainingGoal, experienceLevel, availability, observations),
                generatedAt);
    }

    @Override
    public String toString() {
        return formatMaskedRow(
                "StudentProfileRow",
                studentId,
                membershipId,
                userId,
                academyId,
                membershipActive,
                userStatus);
    }

    static void validateCoreFields(
            UUID studentId,
            UUID membershipId,
            UUID userId,
            UUID academyId,
            String academyName,
            String name,
            String email,
            Instant studentCreatedAt,
            Instant studentUpdatedAt,
            UserStatus userStatus,
            Instant membershipLinkedAt,
            Instant membershipUpdatedAt) {
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        Objects.requireNonNull(membershipId, "membershipId não pode ser nulo.");
        Objects.requireNonNull(userId, "userId não pode ser nulo.");
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Objects.requireNonNull(academyName, "academyName não pode ser nulo.");
        Objects.requireNonNull(name, "name não pode ser nulo.");
        Objects.requireNonNull(email, "email não pode ser nulo.");
        Objects.requireNonNull(studentCreatedAt, "studentCreatedAt não pode ser nulo.");
        Objects.requireNonNull(studentUpdatedAt, "studentUpdatedAt não pode ser nulo.");
        Objects.requireNonNull(userStatus, "userStatus não pode ser nulo.");
        Objects.requireNonNull(membershipLinkedAt, "membershipLinkedAt não pode ser nulo.");
        Objects.requireNonNull(membershipUpdatedAt, "membershipUpdatedAt não pode ser nulo.");
    }

    static StudentProfileResponse.AcademySummary toAcademySummary(
            UUID academyId, String academyName, boolean academyActive) {
        return new StudentProfileResponse.AcademySummary(academyId, academyName, academyActive);
    }

    static StudentProfileResponse.RegistrationDetails toRegistrationDetails(
            String name, String email, String phone, Instant createdAt, Instant updatedAt) {
        return new StudentProfileResponse.RegistrationDetails(
                name, email, phone, createdAt, updatedAt);
    }

    static StudentProfileResponse.MembershipDetails toMembershipDetails(
            boolean membershipActive,
            UserStatus userStatus,
            Instant linkedAt,
            Instant updatedAt,
            Instant deactivatedAt) {
        return new StudentProfileResponse.MembershipDetails(
                membershipActive, userStatus, linkedAt, updatedAt, deactivatedAt);
    }

    static String formatMaskedRow(
            String recordName,
            UUID studentId,
            UUID membershipId,
            UUID userId,
            UUID academyId,
            boolean membershipActive,
            UserStatus userStatus) {
        return recordName
                + "[studentId="
                + studentId
                + ", membershipId="
                + membershipId
                + ", userId="
                + userId
                + ", academyId="
                + academyId
                + ", membershipActive="
                + membershipActive
                + ", userStatus="
                + userStatus
                + "]";
    }
}
