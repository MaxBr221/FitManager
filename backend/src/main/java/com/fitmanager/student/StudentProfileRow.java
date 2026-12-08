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

    public StudentProfileResponse toResponse(Instant generatedAt) {
        Objects.requireNonNull(generatedAt, "generatedAt não pode ser nulo.");
        return new StudentProfileResponse(
                studentId,
                membershipId,
                userId,
                new StudentProfileResponse.AcademySummary(academyId, academyName, academyActive),
                new StudentProfileResponse.RegistrationDetails(
                        name, email, phone, studentCreatedAt, studentUpdatedAt),
                new StudentProfileResponse.MembershipDetails(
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
        return "StudentProfileRow[studentId="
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
