package com.fitmanager.workout;

import com.fitmanager.common.validation.DomainText;
import com.fitmanager.common.validation.DomainValidation;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Divisão de Treino ordenada dentro de uma Ficha de Treino privada da Academia (TRE-01, ADR-0001).
 */
@Entity
@Table(name = "workout_days")
public class WorkoutDay {

    public static final int MAX_DIVISION_CODE_LENGTH = 16;
    public static final int MAX_TITLE_LENGTH = DomainText.MAX_NAME_LENGTH;
    public static final int MAX_NOTES_LENGTH = 500;

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "academy_id", nullable = false, updatable = false)
    private UUID academyId;

    @Column(name = "workout_plan_id", nullable = false, updatable = false)
    private UUID workoutPlanId;

    @Column(name = "division_code", length = MAX_DIVISION_CODE_LENGTH)
    private String divisionCode;

    @Column(name = "title", nullable = false, length = MAX_TITLE_LENGTH)
    private String title;

    @Column(name = "position", nullable = false)
    private int position;

    @Column(name = "notes", length = MAX_NOTES_LENGTH)
    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected WorkoutDay() {}

    private WorkoutDay(
            UUID id,
            UUID academyId,
            UUID workoutPlanId,
            String divisionCode,
            String title,
            int position,
            String notes,
            Instant now) {
        this.id = id;
        this.academyId = academyId;
        this.workoutPlanId = workoutPlanId;
        this.divisionCode = divisionCode;
        this.title = title;
        this.position = position;
        this.notes = notes;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static WorkoutDay create(
            UUID academyId,
            UUID workoutPlanId,
            String divisionCode,
            String title,
            int position,
            String notes,
            Instant now) {
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Objects.requireNonNull(workoutPlanId, "workoutPlanId não pode ser nulo.");
        Objects.requireNonNull(now, "now não pode ser nulo.");
        return new WorkoutDay(
                UUID.randomUUID(),
                academyId,
                workoutPlanId,
                normalizeDivisionCode(divisionCode),
                normalizeTitle(title),
                DomainValidation.requirePositivePosition(position),
                normalizeNotes(notes),
                now);
    }

    public void updateDetails(String divisionCode, String title, String notes, Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        String normalizedCode = normalizeDivisionCode(divisionCode);
        String normalizedTitle = normalizeTitle(title);
        String normalizedNotes = normalizeNotes(notes);
        this.divisionCode = normalizedCode;
        this.title = normalizedTitle;
        this.notes = normalizedNotes;
        this.updatedAt = now;
    }

    public void moveToPosition(int newPosition, Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        this.position = DomainValidation.requirePositivePosition(newPosition);
        this.updatedAt = now;
    }

    public static String normalizeDivisionCode(String rawCode) {
        return DomainValidation.normalizeOptionalSingleLineText(
                rawCode,
                MAX_DIVISION_CODE_LENGTH,
                "Código da divisão deve ter no máximo " + MAX_DIVISION_CODE_LENGTH + " caracteres.",
                "Código da divisão não deve conter quebras de linha ou caracteres de controle.");
    }

    public static String normalizeTitle(String rawTitle) {
        return DomainValidation.requireSingleLineText(
                rawTitle,
                MAX_TITLE_LENGTH,
                "Título da divisão de treino é obrigatório.",
                "Título da divisão de treino deve ter no máximo "
                        + MAX_TITLE_LENGTH
                        + " caracteres.",
                "Título da divisão de treino não deve conter quebras de linha ou caracteres de"
                        + " controle.");
    }

    public static String normalizeNotes(String rawNotes) {
        return DomainValidation.normalizeOptionalMultilineText(
                rawNotes,
                MAX_NOTES_LENGTH,
                "Observações da divisão de treino devem ter no máximo "
                        + MAX_NOTES_LENGTH
                        + " caracteres.",
                "Observações da divisão de treino contêm caracteres de controle inválidos.");
    }

    public UUID getId() {
        return id;
    }

    public UUID getAcademyId() {
        return academyId;
    }

    public UUID getWorkoutPlanId() {
        return workoutPlanId;
    }

    public String getDivisionCode() {
        return divisionCode;
    }

    public String getTitle() {
        return title;
    }

    public int getPosition() {
        return position;
    }

    public String getNotes() {
        return notes;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof WorkoutDay other)) {
            return false;
        }
        return id != null && Objects.equals(id, other.getId());
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
