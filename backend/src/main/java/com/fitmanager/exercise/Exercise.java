package com.fitmanager.exercise;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.validation.DomainText;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.net.URI;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Exercício catalogado no FitManager, modelando tanto Exercício Padrão global ({@code academyId ==
 * null}) quanto Exercício Personalizado privado de uma academia (ADR-0001).
 */
@Entity
@Table(name = "exercises")
public class Exercise {

    public static final int MAX_NAME_LENGTH = DomainText.MAX_NAME_LENGTH;
    public static final int MAX_DESCRIPTION_LENGTH = 1000;
    public static final int MAX_VIDEO_URL_LENGTH = 500;

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "academy_id", updatable = false)
    private UUID academyId;

    @Column(name = "name", nullable = false, length = MAX_NAME_LENGTH)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "muscle_group", length = 30)
    private MuscleGroup muscleGroup;

    @Enumerated(EnumType.STRING)
    @Column(name = "equipment", length = 30)
    private Equipment equipment;

    @Column(name = "description", length = MAX_DESCRIPTION_LENGTH)
    private String description;

    @Column(name = "video_url", length = MAX_VIDEO_URL_LENGTH)
    private String videoUrl;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "deactivated_at")
    private Instant deactivatedAt;

    protected Exercise() {}

    private Exercise(
            UUID id,
            UUID academyId,
            String name,
            MuscleGroup muscleGroup,
            Equipment equipment,
            String description,
            String videoUrl,
            Instant now) {
        this.id = id;
        this.academyId = academyId;
        this.name = name;
        this.muscleGroup = muscleGroup;
        this.equipment = equipment;
        this.description = description;
        this.videoUrl = videoUrl;
        this.active = true;
        this.createdAt = now;
        this.updatedAt = now;
        this.deactivatedAt = null;
    }

    public static Exercise createGlobal(
            String name,
            MuscleGroup muscleGroup,
            Equipment equipment,
            String description,
            String videoUrl,
            Instant now) {
        return create(null, name, muscleGroup, equipment, description, videoUrl, now);
    }

    public static Exercise createCustom(
            UUID academyId,
            String name,
            MuscleGroup muscleGroup,
            Equipment equipment,
            String description,
            String videoUrl,
            Instant now) {
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        return create(academyId, name, muscleGroup, equipment, description, videoUrl, now);
    }

    private static Exercise create(
            UUID academyId,
            String name,
            MuscleGroup muscleGroup,
            Equipment equipment,
            String description,
            String videoUrl,
            Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        return new Exercise(
                UUID.randomUUID(),
                academyId,
                normalizeName(name),
                muscleGroup,
                equipment,
                normalizeDescription(description),
                normalizeVideoUrl(videoUrl),
                now);
    }

    public void updateDetails(
            String name,
            MuscleGroup muscleGroup,
            Equipment equipment,
            String description,
            String videoUrl,
            Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        String normalizedName = normalizeName(name);
        String normalizedDescription = normalizeDescription(description);
        String normalizedVideoUrl = normalizeVideoUrl(videoUrl);
        this.name = normalizedName;
        this.muscleGroup = muscleGroup;
        this.equipment = equipment;
        this.description = normalizedDescription;
        this.videoUrl = normalizedVideoUrl;
        this.updatedAt = now;
    }

    public void deactivate(Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        if (this.active) {
            this.active = false;
            this.deactivatedAt = now;
            this.updatedAt = now;
        }
    }

    public void reactivate(Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        if (!this.active) {
            this.active = true;
            this.deactivatedAt = null;
            this.updatedAt = now;
        }
    }

    public static String normalizeName(String rawName) {
        DomainText.rejectControlCharacters(
                rawName,
                false,
                "Nome do exercício não deve conter quebras de linha ou caracteres de controle.");
        return DomainText.requireNonBlankWithMaxLength(
                rawName,
                MAX_NAME_LENGTH,
                "Nome do exercício é obrigatório.",
                "Nome do exercício deve ter no máximo 120 caracteres.");
    }

    public static String normalizeDescription(String rawDescription) {
        DomainText.rejectControlCharacters(
                rawDescription,
                true,
                "Descrição do exercício contém caracteres de controle inválidos.");
        return DomainText.normalizeOptionalWithMaxLength(
                rawDescription,
                MAX_DESCRIPTION_LENGTH,
                "Descrição do exercício deve ter no máximo 1000 caracteres.");
    }

    public static String normalizeVideoUrl(String rawVideoUrl) {
        String normalized =
                DomainText.normalizeOptionalWithMaxLength(
                        rawVideoUrl,
                        MAX_VIDEO_URL_LENGTH,
                        "URL do vídeo demonstrativo deve ter no máximo 500 caracteres.");
        if (normalized == null) {
            return null;
        }
        try {
            URI uri = URI.create(normalized);
            if (!"https".equalsIgnoreCase(uri.getScheme())
                    || uri.getHost() == null
                    || uri.getHost().isBlank()
                    || uri.getRawUserInfo() != null) {
                throw new BusinessRuleException("URL do vídeo demonstrativo deve usar HTTPS válido.");
            }
            return normalized;
        } catch (IllegalArgumentException ex) {
            throw new BusinessRuleException("URL do vídeo demonstrativo deve usar HTTPS válido.");
        }
    }

    public boolean isGlobal() {
        return academyId == null;
    }

    public boolean isCustom() {
        return academyId != null;
    }

    public UUID getId() {
        return id;
    }

    public UUID getAcademyId() {
        return academyId;
    }

    public String getName() {
        return name;
    }

    public MuscleGroup getMuscleGroup() {
        return muscleGroup;
    }

    public Equipment getEquipment() {
        return equipment;
    }

    public String getDescription() {
        return description;
    }

    public String getVideoUrl() {
        return videoUrl;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getDeactivatedAt() {
        return deactivatedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Exercise other)) {
            return false;
        }
        return id != null && Objects.equals(id, other.getId());
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
