package com.fitmanager.exercise;

import com.fitmanager.common.validation.DomainText;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Payload para criação e atualização de Exercício Personalizado por Profissional da academia. */
public record SaveCustomExerciseRequest(
        @NotBlank(message = "Nome do exercício é obrigatório.")
                @Size(
                        max = Exercise.MAX_NAME_LENGTH,
                        message = "Nome do exercício deve ter no máximo 120 caracteres.")
                String name,
        MuscleGroup muscleGroup,
        Equipment equipment,
        @Size(
                        max = Exercise.MAX_DESCRIPTION_LENGTH,
                        message = "Descrição do exercício deve ter no máximo 1000 caracteres.")
                String description,
        @Size(
                        max = Exercise.MAX_VIDEO_URL_LENGTH,
                        message = "URL do vídeo demonstrativo deve ter no máximo 500 caracteres.")
                String videoUrl) {

    public SaveCustomExerciseRequest {
        name = DomainText.normalizeOptionalPreservingControlChars(name);
        description = DomainText.stripOptional(description);
        videoUrl = DomainText.normalizeOptionalPreservingControlChars(videoUrl);
    }

    public SaveCustomExerciseCommand toCommand() {
        return new SaveCustomExerciseCommand(
                name, muscleGroup, equipment, description, videoUrl);
    }
}
