package com.fitmanager.student;

/**
 * Dados normalizados para registro, atualização ou remoção do objetivo de treino de um aluno
 * (ALU-06); omite o conteúdo em {@code toString()}.
 */
public record UpdateStudentTrainingGoalCommand(String trainingGoal) {

    public UpdateStudentTrainingGoalCommand {
        trainingGoal = Student.normalizeTrainingGoal(trainingGoal);
    }

    @Override
    public String toString() {
        return "UpdateStudentTrainingGoalCommand[hasTrainingGoal=" + (trainingGoal != null) + "]";
    }
}
