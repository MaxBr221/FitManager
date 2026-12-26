package com.fitmanager.exercise;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.validation.DomainValidation;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Vídeo externo demonstrativo (YouTube ou Vimeo HTTPS) vinculado a um exercício padrão ou
 * personalizado (EXE-08). {@code toString()} omite título livre e URLs completas ({@code SEG-06}).
 */
@Entity
@Table(name = "exercise_video_assets")
public class ExerciseVideoAsset {

    public static final int MAX_TITLE_LENGTH = 120;
    public static final int MIN_DURATION_SECONDS = 1;
    public static final int MAX_DURATION_SECONDS = 3600;

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "exercise_id", nullable = false, updatable = false)
    private UUID exerciseId;

    @Column(name = "academy_id", updatable = false)
    private UUID academyId;

    @Enumerated(EnumType.STRING)
    @Column(name = "provider", nullable = false, updatable = false, length = 20)
    private VideoProvider provider;

    @Column(name = "external_video_id", nullable = false, updatable = false, length = 64)
    private String externalVideoId;

    @Column(name = "embed_url", nullable = false, updatable = false, length = 500)
    private String embedUrl;

    @Column(name = "title", length = MAX_TITLE_LENGTH)
    private String title;

    @Column(name = "duration_seconds")
    private Integer durationSeconds;

    @Column(name = "is_primary", nullable = false)
    private boolean primary;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "created_by_user_id", updatable = false)
    private UUID createdByUserId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ExerciseVideoAsset() {}

    public static ExerciseVideoAsset create(
            UUID exerciseId,
            UUID academyId,
            ExerciseVideoUrl.ParsedVideo parsed,
            String rawTitle,
            Integer durationSeconds,
            boolean primary,
            UUID createdByUserId,
            Instant now) {
        Objects.requireNonNull(exerciseId, "exerciseId não pode ser nulo.");
        Objects.requireNonNull(parsed, "parsed não pode ser nulo.");
        Objects.requireNonNull(now, "now não pode ser nulo.");

        ExerciseVideoAsset asset = new ExerciseVideoAsset();
        asset.id = UUID.randomUUID();
        asset.exerciseId = exerciseId;
        asset.academyId = academyId;
        asset.provider = parsed.provider();
        asset.externalVideoId = parsed.externalVideoId();
        asset.embedUrl = parsed.embedUrl();
        asset.title = normalizeTitle(rawTitle);
        asset.durationSeconds = normalizeDuration(durationSeconds);
        asset.primary = primary;
        asset.active = true;
        asset.createdByUserId = createdByUserId;
        asset.createdAt = now;
        asset.updatedAt = now;
        return asset;
    }

    public void updateMetadata(String rawTitle, Integer durationSeconds, Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        if (!this.active) {
            throw new BusinessRuleException("Não é possível editar um vídeo removido.");
        }
        this.title = normalizeTitle(rawTitle);
        this.durationSeconds = normalizeDuration(durationSeconds);
        this.updatedAt = now;
    }

    public void promoteToPrimary(Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        if (!this.active) {
            throw new BusinessRuleException("Não é possível definir um vídeo removido como principal.");
        }
        this.primary = true;
        this.updatedAt = now;
    }

    public void demote(Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        if (this.primary) {
            this.primary = false;
            this.updatedAt = now;
        }
    }

    public boolean deactivate(Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        if (!this.active) {
            return false;
        }
        boolean wasPrimary = this.primary;
        this.primary = false;
        this.active = false;
        this.updatedAt = now;
        return wasPrimary;
    }

    private static String normalizeTitle(String rawTitle) {
        return DomainValidation.normalizeOptionalSingleLineText(
                rawTitle,
                MAX_TITLE_LENGTH,
                "Título do vídeo deve ter no máximo 120 caracteres.",
                "Título do vídeo não deve conter quebras de linha ou caracteres de controle.");
    }

    private static Integer normalizeDuration(Integer durationSeconds) {
        if (durationSeconds != null
                && (durationSeconds < MIN_DURATION_SECONDS
                        || durationSeconds > MAX_DURATION_SECONDS)) {
            throw new BusinessRuleException(
                    "Duração do vídeo deve estar entre "
                            + MIN_DURATION_SECONDS
                            + " e "
                            + MAX_DURATION_SECONDS
                            + " segundos.");
        }
        return durationSeconds;
    }

    public UUID getId() {
        return id;
    }

    public UUID getExerciseId() {
        return exerciseId;
    }

    public UUID getAcademyId() {
        return academyId;
    }

    public VideoProvider getProvider() {
        return provider;
    }

    public String getExternalVideoId() {
        return externalVideoId;
    }

    public String getEmbedUrl() {
        return embedUrl;
    }

    public String getTitle() {
        return title;
    }

    public Integer getDurationSeconds() {
        return durationSeconds;
    }

    public boolean isPrimary() {
        return primary;
    }

    public boolean isActive() {
        return active;
    }

    public UUID getCreatedByUserId() {
        return createdByUserId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public String externalUrl() {
        return provider == VideoProvider.YOUTUBE
                ? "https://www.youtube.com/watch?v=" + externalVideoId
                : "https://vimeo.com/" + externalVideoId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ExerciseVideoAsset other)) {
            return false;
        }
        return id != null && Objects.equals(id, other.getId());
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }

    @Override
    public String toString() {
        return "ExerciseVideoAsset[id="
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
