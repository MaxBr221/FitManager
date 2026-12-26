package com.fitmanager.exercise;

import java.time.Instant;
import java.util.UUID;

/** Representação pública de um vídeo externo demonstrativo vinculado ao exercício (EXE-08). */
public record ExerciseVideoAssetResponse(
        UUID id,
        UUID exerciseId,
        VideoProvider provider,
        String externalVideoId,
        String embedUrl,
        String externalUrl,
        String title,
        Integer durationSeconds,
        boolean primary,
        boolean active,
        Instant createdAt,
        Instant updatedAt) {

    public static ExerciseVideoAssetResponse from(ExerciseVideoAsset asset) {
        return new ExerciseVideoAssetResponse(
                asset.getId(),
                asset.getExerciseId(),
                asset.getProvider(),
                asset.getExternalVideoId(),
                asset.getEmbedUrl(),
                asset.externalUrl(),
                asset.getTitle(),
                asset.getDurationSeconds(),
                asset.isPrimary(),
                asset.isActive(),
                asset.getCreatedAt(),
                asset.getUpdatedAt());
    }

    @Override
    public String toString() {
        return "ExerciseVideoAssetResponse[id="
                + id
                + ", exerciseId="
                + exerciseId
                + ", provider="
                + provider
                + ", primary="
                + primary
                + ", active="
                + active
                + "]";
    }
}
