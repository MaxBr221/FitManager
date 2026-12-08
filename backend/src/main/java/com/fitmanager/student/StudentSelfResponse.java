package com.fitmanager.student;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Visão de autoatendimento dos dados básicos do aluno autenticado na academia selecionada
 * (ALU-09); exclui observações internas do profissional e omite conteúdo pessoal em {@code
 * toString()} (SEG-06).
 */
public record StudentSelfResponse(
        UUID studentId,
        UUID membershipId,
        UUID userId,
        StudentProfileResponse.AcademySummary academy,
        StudentProfileResponse.RegistrationDetails registration,
        StudentProfileResponse.MembershipDetails membership,
        String trainingGoal,
        ExperienceLevel experienceLevel,
        String availability,
        Instant generatedAt) {

    public StudentSelfResponse {
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        Objects.requireNonNull(membershipId, "membershipId não pode ser nulo.");
        Objects.requireNonNull(userId, "userId não pode ser nulo.");
        Objects.requireNonNull(academy, "academy não pode ser nulo.");
        Objects.requireNonNull(registration, "registration não pode ser nulo.");
        Objects.requireNonNull(membership, "membership não pode ser nulo.");
        Objects.requireNonNull(generatedAt, "generatedAt não pode ser nulo.");
    }

    @Override
    public String toString() {
        return StudentProfileResponse.formatMaskedSummary(
                "StudentSelfResponse",
                studentId,
                membershipId,
                userId,
                academy.academyId(),
                membership.active(),
                membership.userStatus(),
                generatedAt);
    }
}
