package com.fitmanager.exercise;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Payload para vincular um vídeo externo gratuito (YouTube ou Vimeo HTTPS) ao exercício. */
public record CreateExerciseVideoAssetRequest(
        @NotBlank(message = "URL do vídeo demonstrativo é obrigatória.")
                @Size(
                        max = Exercise.MAX_VIDEO_URL_LENGTH,
                        message = "URL do vídeo demonstrativo deve ter no máximo 500 caracteres.")
                String videoUrl,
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
                Integer durationSeconds,
        Boolean setPrimary) {

    @Override
    public String toString() {
        return "CreateExerciseVideoAssetRequest[hasTitle="
                + (title != null && !title.isBlank())
                + ", setPrimary="
                + Boolean.TRUE.equals(setPrimary)
                + "]";
    }
}
