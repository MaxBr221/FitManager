package com.fitmanager.exercise;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/** Payload para atualizar metadados (título/duração) de um vídeo externo vinculado. */
public record UpdateExerciseVideoAssetRequest(
        @Size(
                        max = ExerciseVideoAsset.MAX_TITLE_LENGTH,
                        message = "Título do vídeo deve ter no máximo 120 caracteres.")
                String title,
        @Min(
                        value = ExerciseVideoAsset.MIN_DURATION_SECONDS,
                        message = "Duração mínima do vídeo é 1 segundo.")
                @Max(
                        value = ExerciseVideoAsset.MAX_DURATION_SECONDS,
                        message = "Duração máxima do vídeo é 3600 segundos.")
                Integer durationSeconds) {

    @Override
    public String toString() {
        return "UpdateExerciseVideoAssetRequest[hasTitle="
                + (title != null && !title.isBlank())
                + "]";
    }
}
