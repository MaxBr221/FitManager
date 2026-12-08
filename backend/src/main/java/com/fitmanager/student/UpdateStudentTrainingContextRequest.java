package com.fitmanager.student;

import com.fitmanager.common.validation.DomainText;
import jakarta.validation.constraints.Size;

/**
 * Payload de entrada para registro, atualização ou remoção de nível de experiência, disponibilidade
 * e observações relevantes de um aluno (ALU-07); omite o conteúdo em {@code toString()}.
 */
public record UpdateStudentTrainingContextRequest(
        ExperienceLevel experienceLevel,
        @Size(
                        max = Student.MAX_AVAILABILITY_LENGTH,
                        message = "Disponibilidade deve ter no máximo 200 caracteres.")
                String availability,
        @Size(
                        max = Student.MAX_OBSERVATIONS_LENGTH,
                        message = "Observações devem ter no máximo 1000 caracteres.")
                String observations) {

    public UpdateStudentTrainingContextRequest {
        availability = DomainText.normalizeOptional(availability);
        observations = DomainText.normalizeOptional(observations);
    }

    public UpdateStudentTrainingContextCommand toCommand() {
        return new UpdateStudentTrainingContextCommand(
                experienceLevel, availability, observations);
    }

    @Override
    public String toString() {
        return "UpdateStudentTrainingContextRequest[hasExperienceLevel="
                + (experienceLevel != null)
                + ", hasAvailability="
                + (availability != null)
                + ", hasObservations="
                + (observations != null)
                + "]";
    }
}
