package com.fitmanager.student;

/**
 * Dados normalizados para registro, atualização ou remoção de nível de experiência, disponibilidade
 * e observações relevantes de um aluno (ALU-07); omite o conteúdo em {@code toString()}.
 */
public record UpdateStudentTrainingContextCommand(
        ExperienceLevel experienceLevel, String availability, String observations) {

    public UpdateStudentTrainingContextCommand {
        availability = Student.normalizeAvailability(availability);
        observations = Student.normalizeObservations(observations);
    }

    @Override
    public String toString() {
        return "UpdateStudentTrainingContextCommand[hasExperienceLevel="
                + (experienceLevel != null)
                + ", hasAvailability="
                + (availability != null)
                + ", hasObservations="
                + (observations != null)
                + "]";
    }
}
