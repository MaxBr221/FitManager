package com.fitmanager.workout;

import com.fitmanager.common.validation.DomainValidation;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Exercício Prescrito dentro de uma Divisão de Treino privada da Academia (TRE-01, ADR-0001).
 */
@Entity
@Table(name = "prescribed_exercises")
public class PrescribedExercise {

    public static final int MAX_SETS = DomainValidation.MAX_PRESCRIBED_SETS;
    public static final int MAX_REPS_LENGTH = DomainValidation.MAX_PRESCRIBED_REPS_LENGTH;
    public static final int MAX_REST_SECONDS = DomainValidation.MAX_PRESCRIBED_REST_SECONDS;
    public static final int MAX_NOTES_LENGTH = 500;
    public static final BigDecimal MAX_SUGGESTED_LOAD_KG = DomainValidation.DEFAULT_MAX_LOAD_KG;

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "academy_id", nullable = false, updatable = false)
    private UUID academyId;

    @Column(name = "workout_day_id", nullable = false)
    private UUID workoutDayId;

    @Column(name = "exercise_id", nullable = false)
    private UUID exerciseId;

    @Column(name = "position", nullable = false)
    private int position;

    @Column(name = "sets", nullable = false)
    private int sets;

    @Column(name = "reps", nullable = false, length = MAX_REPS_LENGTH)
    private String reps;

    @Column(name = "suggested_load_kg", precision = 6, scale = 2)
    private BigDecimal suggestedLoadKg;

    @Column(name = "rest_seconds")
    private Integer restSeconds;

    @Column(name = "notes", length = MAX_NOTES_LENGTH)
    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PrescribedExercise() {}

    private PrescribedExercise(
            UUID id,
            UUID academyId,
            UUID workoutDayId,
            UUID exerciseId,
            int position,
            int sets,
            String reps,
            BigDecimal suggestedLoadKg,
            Integer restSeconds,
            String notes,
            Instant now) {
        this.id = id;
        this.academyId = academyId;
        this.workoutDayId = workoutDayId;
        this.exerciseId = exerciseId;
        this.position = position;
        this.sets = sets;
        this.reps = reps;
        this.suggestedLoadKg = suggestedLoadKg;
        this.restSeconds = restSeconds;
        this.notes = notes;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static PrescribedExercise create(
            UUID academyId,
            UUID workoutDayId,
            UUID exerciseId,
            int position,
            int sets,
            String reps,
            BigDecimal suggestedLoadKg,
            Integer restSeconds,
            String notes,
            Instant now) {
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Objects.requireNonNull(workoutDayId, "workoutDayId não pode ser nulo.");
        Objects.requireNonNull(exerciseId, "exerciseId não pode ser nulo.");
        Objects.requireNonNull(now, "now não pode ser nulo.");
        return new PrescribedExercise(
                UUID.randomUUID(),
                academyId,
                workoutDayId,
                exerciseId,
                DomainValidation.requirePositivePosition(position),
                validateSets(sets),
                normalizeReps(reps),
                normalizeSuggestedLoadKg(suggestedLoadKg),
                validateRestSeconds(restSeconds),
                normalizeNotes(notes),
                now);
    }

    public void updatePrescription(
            UUID exerciseId,
            int sets,
            String reps,
            BigDecimal suggestedLoadKg,
            Integer restSeconds,
            String notes,
            Instant now) {
        Objects.requireNonNull(exerciseId, "exerciseId não pode ser nulo.");
        Objects.requireNonNull(now, "now não pode ser nulo.");
        int validatedSets = validateSets(sets);
        String normalizedReps = normalizeReps(reps);
        BigDecimal normalizedLoad = normalizeSuggestedLoadKg(suggestedLoadKg);
        Integer validatedRest = validateRestSeconds(restSeconds);
        String normalizedNotes = normalizeNotes(notes);
        this.exerciseId = exerciseId;
        this.sets = validatedSets;
        this.reps = normalizedReps;
        this.suggestedLoadKg = normalizedLoad;
        this.restSeconds = validatedRest;
        this.notes = normalizedNotes;
        this.updatedAt = now;
    }

    public void moveToPosition(int newPosition, Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        this.position = DomainValidation.requirePositivePosition(newPosition);
        this.updatedAt = now;
    }

    public void moveToDay(UUID targetWorkoutDayId, int newPosition, Instant now) {
        Objects.requireNonNull(targetWorkoutDayId, "targetWorkoutDayId não pode ser nulo.");
        Objects.requireNonNull(now, "now não pode ser nulo.");
        this.position = DomainValidation.requirePositivePosition(newPosition);
        this.workoutDayId = targetWorkoutDayId;
        this.updatedAt = now;
    }

    public static int validateSets(int sets) {
        return DomainValidation.requirePrescribedSets(sets);
    }

    public static String normalizeReps(String rawReps) {
        return DomainValidation.normalizePrescribedReps(rawReps);
    }

    public static BigDecimal normalizeSuggestedLoadKg(BigDecimal rawLoad) {
        return DomainValidation.normalizeOptionalLoadKg(
                rawLoad, MAX_SUGGESTED_LOAD_KG, "Carga sugerida");
    }

    public static Integer validateRestSeconds(Integer restSeconds) {
        return DomainValidation.normalizePrescribedRestSeconds(restSeconds);
    }

    public static String normalizeNotes(String rawNotes) {
        return DomainValidation.normalizeOptionalMultilineText(
                rawNotes,
                MAX_NOTES_LENGTH,
                "Observações do exercício prescrito devem ter no máximo "
                        + MAX_NOTES_LENGTH
                        + " caracteres.",
                "Observações do exercício prescrito contêm caracteres de controle inválidos.");
    }

    public UUID getId() {
        return id;
    }

    public UUID getAcademyId() {
        return academyId;
    }

    public UUID getWorkoutDayId() {
        return workoutDayId;
    }

    public UUID getExerciseId() {
        return exerciseId;
    }

    public int getPosition() {
        return position;
    }

    public int getSets() {
        return sets;
    }

    public String getReps() {
        return reps;
    }

    public BigDecimal getSuggestedLoadKg() {
        return suggestedLoadKg;
    }

    public Integer getRestSeconds() {
        return restSeconds;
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
        if (!(o instanceof PrescribedExercise other)) {
            return false;
        }
        return id != null && Objects.equals(id, other.getId());
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
