package com.fitmanager.workout;

import com.fitmanager.common.exception.BusinessRuleException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Exercício Prescrito dentro de uma Divisão de Treino privada da Academia (TRE-01, ADR-0001).
 */
@Entity
@Table(name = "prescribed_exercises")
public class PrescribedExercise {

    public static final int MAX_SETS = 50;
    public static final int MAX_REPS_LENGTH = 40;
    public static final int MAX_REST_SECONDS = 600;
    public static final int MAX_NOTES_LENGTH = 500;
    public static final BigDecimal MAX_SUGGESTED_LOAD_KG = new BigDecimal("9999.99");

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
                WorkoutDomainValidation.requirePositivePosition(position),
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
        this.position = WorkoutDomainValidation.requirePositivePosition(newPosition);
        this.updatedAt = now;
    }

    public void moveToDay(UUID targetWorkoutDayId, int newPosition, Instant now) {
        Objects.requireNonNull(targetWorkoutDayId, "targetWorkoutDayId não pode ser nulo.");
        Objects.requireNonNull(now, "now não pode ser nulo.");
        this.position = WorkoutDomainValidation.requirePositivePosition(newPosition);
        this.workoutDayId = targetWorkoutDayId;
        this.updatedAt = now;
    }

    public static int validateSets(int sets) {
        if (sets < 1 || sets > MAX_SETS) {
            throw new BusinessRuleException(
                    "Quantidade de séries deve estar entre 1 e " + MAX_SETS + ".");
        }
        return sets;
    }

    public static String normalizeReps(String rawReps) {
        return WorkoutDomainValidation.requireSingleLineText(
                rawReps,
                MAX_REPS_LENGTH,
                "Repetições prescritas são obrigatórias.",
                "Repetições prescritas devem ter no máximo " + MAX_REPS_LENGTH + " caracteres.",
                "Repetições prescritas não devem conter quebras de linha ou caracteres de"
                        + " controle.");
    }

    public static BigDecimal normalizeSuggestedLoadKg(BigDecimal rawLoad) {
        if (rawLoad == null) {
            return null;
        }
        if (rawLoad.compareTo(BigDecimal.ZERO) < 0
                || rawLoad.compareTo(MAX_SUGGESTED_LOAD_KG) > 0) {
            throw new BusinessRuleException(
                    "Carga sugerida deve estar entre 0 e 9999,99 kg.");
        }
        if (rawLoad.stripTrailingZeros().scale() > 2) {
            throw new BusinessRuleException(
                    "Carga sugerida deve ter no máximo 2 casas decimais.");
        }
        return rawLoad.setScale(2, RoundingMode.UNNECESSARY);
    }

    public static Integer validateRestSeconds(Integer restSeconds) {
        if (restSeconds == null) {
            return null;
        }
        if (restSeconds < 0 || restSeconds > MAX_REST_SECONDS) {
            throw new BusinessRuleException(
                    "Tempo de descanso deve estar entre 0 e " + MAX_REST_SECONDS + " segundos.");
        }
        return restSeconds;
    }

    public static String normalizeNotes(String rawNotes) {
        return WorkoutDomainValidation.normalizeOptionalMultilineText(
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
