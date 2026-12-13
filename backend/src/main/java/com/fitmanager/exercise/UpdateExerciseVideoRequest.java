package com.fitmanager.exercise;

import com.fitmanager.common.validation.DomainText;
import jakarta.validation.constraints.Size;

/**
 * Payload de entrada para definir, atualizar ou remover a URL opcional de vídeo demonstrativo de
 * um Exercício Padrão (EXE-04).
 */
public record UpdateExerciseVideoRequest(
        @Size(
                        max = Exercise.MAX_VIDEO_URL_LENGTH,
                        message = "URL do vídeo demonstrativo deve ter no máximo 500 caracteres.")
                String videoUrl) {

    public UpdateExerciseVideoRequest {
        videoUrl = DomainText.normalizeOptionalPreservingControlChars(videoUrl);
    }

    public UpdateExerciseVideoCommand toCommand() {
        return new UpdateExerciseVideoCommand(videoUrl);
    }
}
