package com.fitmanager.student;

import com.fitmanager.common.validation.DomainText;
import jakarta.validation.constraints.Size;

/**
 * Payload de entrada para registro, atualização ou remoção do objetivo de treino de um aluno
 * (ALU-06); omite o conteúdo em {@code toString()}.
 */
public record UpdateStudentTrainingGoalRequest(
        @Size(
                        max = Student.MAX_TRAINING_GOAL_LENGTH,
                        message = "Objetivo de treino deve ter no máximo 200 caracteres.")
                String trainingGoal) {

    public UpdateStudentTrainingGoalRequest {
        trainingGoal = DomainText.normalizeOptional(trainingGoal);
    }

    public UpdateStudentTrainingGoalCommand toCommand() {
        return new UpdateStudentTrainingGoalCommand(trainingGoal);
    }

    @Override
    public String toString() {
        return "UpdateStudentTrainingGoalRequest[hasTrainingGoal="
                + (trainingGoal != null)
                + "]";
    }
}
