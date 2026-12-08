package com.fitmanager.student;

import com.fitmanager.identity.UserStatus;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Perfil consolidado somente leitura de um aluno dentro de uma academia (ALU-08); omite dados
 * pessoais e contexto de treino em {@code toString()} (SEG-06).
 */
public record StudentProfileResponse(
        UUID studentId,
        UUID membershipId,
        UUID userId,
        AcademySummary academy,
        RegistrationDetails registration,
        MembershipDetails membership,
        TrainingProfile trainingProfile,
        Instant generatedAt) {

    public StudentProfileResponse {
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        Objects.requireNonNull(membershipId, "membershipId não pode ser nulo.");
        Objects.requireNonNull(userId, "userId não pode ser nulo.");
        Objects.requireNonNull(academy, "academy não pode ser nulo.");
        Objects.requireNonNull(registration, "registration não pode ser nulo.");
        Objects.requireNonNull(membership, "membership não pode ser nulo.");
        Objects.requireNonNull(trainingProfile, "trainingProfile não pode ser nulo.");
        Objects.requireNonNull(generatedAt, "generatedAt não pode ser nulo.");
    }

    @Override
    public String toString() {
        return formatMaskedSummary(
                "StudentProfileResponse",
                studentId,
                membershipId,
                userId,
                academy.academyId(),
                membership.active(),
                membership.userStatus(),
                generatedAt);
    }

    static String formatMaskedSummary(
            String recordName,
            UUID studentId,
            UUID membershipId,
            UUID userId,
            UUID academyId,
            boolean active,
            UserStatus userStatus,
            Instant generatedAt) {
        return recordName
                + "[studentId="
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
                + ", generatedAt="
                + generatedAt
                + "]";
    }

    /** Resumo seguro da academia à qual o vínculo do aluno pertence. */
    public record AcademySummary(UUID academyId, String name, boolean active) {

        public AcademySummary {
            Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
            Objects.requireNonNull(name, "name não pode ser nulo.");
        }
    }

    /** Dados cadastrais privados do aluno; omite nome, e-mail e telefone em {@code toString()}. */
    public record RegistrationDetails(
            String name, String email, String phone, Instant createdAt, Instant updatedAt) {

        public RegistrationDetails {
            Objects.requireNonNull(name, "name não pode ser nulo.");
            Objects.requireNonNull(email, "email não pode ser nulo.");
            Objects.requireNonNull(createdAt, "createdAt não pode ser nulo.");
            Objects.requireNonNull(updatedAt, "updatedAt não pode ser nulo.");
        }

        @Override
        public String toString() {
            return "RegistrationDetails[hasPhone="
                    + (phone != null)
                    + ", createdAt="
                    + createdAt
                    + ", updatedAt="
                    + updatedAt
                    + "]";
        }
    }

    /** Estado e timestamps do vínculo e da conta do aluno na academia. */
    public record MembershipDetails(
            boolean active,
            UserStatus userStatus,
            Instant linkedAt,
            Instant updatedAt,
            Instant deactivatedAt) {

        public MembershipDetails {
            Objects.requireNonNull(userStatus, "userStatus não pode ser nulo.");
            Objects.requireNonNull(linkedAt, "linkedAt não pode ser nulo.");
            Objects.requireNonNull(updatedAt, "updatedAt não pode ser nulo.");
        }
    }

    /**
     * Contexto de acompanhamento de treino do aluno (ALU-06 e ALU-07); omite conteúdo em {@code
     * toString()}.
     */
    public record TrainingProfile(
            String trainingGoal,
            ExperienceLevel experienceLevel,
            String availability,
            String observations) {

        @Override
        public String toString() {
            return "TrainingProfile[hasTrainingGoal="
                    + (trainingGoal != null)
                    + ", hasExperienceLevel="
                    + (experienceLevel != null)
                    + ", hasAvailability="
                    + (availability != null)
                    + ", hasObservations="
                    + (observations != null)
                    + "]";
        }
    }
}
