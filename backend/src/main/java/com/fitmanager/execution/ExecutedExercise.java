package com.fitmanager.execution;

import com.fitmanager.common.validation.DomainValidation;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Exercício Executado em uma Sessão de Treino, preservando um snapshot imutável dos parâmetros
 * prescritos quando originado de um item de ficha (EVO-01, ADR-0001).
 */
@Entity
@Table(name = "executed_exercises")
public class ExecutedExercise {

    public static final int MAX_PRESCRIBED_SETS = DomainValidation.MAX_PRESCRIBED_SETS;
    public static final int MAX_PRESCRIBED_REPS_LENGTH =
            DomainValidation.MAX_PRESCRIBED_REPS_LENGTH;
    public static final BigDecimal MAX_PRESCRIBED_LOAD_KG = DomainValidation.DEFAULT_MAX_LOAD_KG;
    public static final int MAX_PRESCRIBED_REST_SECONDS =
            DomainValidation.MAX_PRESCRIBED_REST_SECONDS;
    public static final int MAX_NOTES_LENGTH = 500;

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "academy_id", nullable = false, updatable = false)
    private UUID academyId;

    @Column(name = "workout_session_id", nullable = false, updatable = false)
    private UUID workoutSessionId;

    @Column(name = "exercise_id", nullable = false, updatable = false)
    private UUID exerciseId;

    @Column(name = "prescribed_exercise_id", updatable = false)
    private UUID prescribedExerciseId;

    @Column(name = "position", nullable = false)
    private int position;

    @Column(name = "prescribed_sets", updatable = false)
    private Integer prescribedSets;

    @Column(name = "prescribed_reps", updatable = false, length = MAX_PRESCRIBED_REPS_LENGTH)
    private String prescribedReps;

    @Column(name = "prescribed_load_kg", updatable = false, precision = 6, scale = 2)
    private BigDecimal prescribedLoadKg;

    @Column(name = "prescribed_rest_seconds", updatable = false)
    private Integer prescribedRestSeconds;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ExecutedExerciseStatus status;

    @Column(name = "notes", length = MAX_NOTES_LENGTH)
    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ExecutedExercise() {}

    private ExecutedExercise(
            UUID id,
            UUID academyId,
            UUID workoutSessionId,
            UUID exerciseId,
            UUID prescribedExerciseId,
            int position,
            Integer prescribedSets,
            String prescribedReps,
            BigDecimal prescribedLoadKg,
            Integer prescribedRestSeconds,
            String notes,
            Instant now) {
        this.id = id;
        this.academyId = academyId;
        this.workoutSessionId = workoutSessionId;
        this.exerciseId = exerciseId;
        this.prescribedExerciseId = prescribedExerciseId;
        this.position = position;
        this.prescribedSets = prescribedSets;
        this.prescribedReps = prescribedReps;
        this.prescribedLoadKg = prescribedLoadKg;
        this.prescribedRestSeconds = prescribedRestSeconds;
        this.status = ExecutedExerciseStatus.PENDING;
        this.notes = notes;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static ExecutedExercise createFromPrescription(
            UUID academyId,
            UUID workoutSessionId,
            UUID exerciseId,
            UUID prescribedExerciseId,
            int position,
            int prescribedSets,
            String prescribedReps,
            BigDecimal prescribedLoadKg,
            Integer prescribedRestSeconds,
            String notes,
            Instant now) {
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Objects.requireNonNull(workoutSessionId, "workoutSessionId não pode ser nulo.");
        Objects.requireNonNull(exerciseId, "exerciseId não pode ser nulo.");
        Objects.requireNonNull(prescribedExerciseId, "prescribedExerciseId não pode ser nulo.");
        Objects.requireNonNull(now, "now não pode ser nulo.");

        int validatedPosition = DomainValidation.requirePositivePosition(position);
        int validatedSets = DomainValidation.requirePrescribedSets(prescribedSets);
        String normalizedReps = DomainValidation.normalizePrescribedReps(prescribedReps);
        BigDecimal normalizedLoad =
                DomainValidation.normalizeOptionalLoadKg(
                        prescribedLoadKg, MAX_PRESCRIBED_LOAD_KG, "Carga prescrita");
        Integer validatedRest =
                DomainValidation.normalizePrescribedRestSeconds(prescribedRestSeconds);
        String normalizedNotes = normalizeNotes(notes);

        return new ExecutedExercise(
                UUID.randomUUID(),
                academyId,
                workoutSessionId,
                exerciseId,
                prescribedExerciseId,
                validatedPosition,
                validatedSets,
                normalizedReps,
                normalizedLoad,
                validatedRest,
                normalizedNotes,
                now);
    }

    public static ExecutedExercise createUnprescribed(
            UUID academyId,
            UUID workoutSessionId,
            UUID exerciseId,
            int position,
            String notes,
            Instant now) {
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Objects.requireNonNull(workoutSessionId, "workoutSessionId não pode ser nulo.");
        Objects.requireNonNull(exerciseId, "exerciseId não pode ser nulo.");
        Objects.requireNonNull(now, "now não pode ser nulo.");

        return new ExecutedExercise(
                UUID.randomUUID(),
                academyId,
                workoutSessionId,
                exerciseId,
                null,
                DomainValidation.requirePositivePosition(position),
                null,
                null,
                null,
                null,
                normalizeNotes(notes),
                now);
    }

    public boolean isFromPrescription() {
        return prescribedExerciseId != null || prescribedSets != null;
    }

    public ExecutedExerciseOrigin getOrigin() {
        return isFromPrescription()
                ? ExecutedExerciseOrigin.PRESCRIBED
                : ExecutedExerciseOrigin.EXTRA;
    }

    public void moveToPosition(int position, Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        this.position = DomainValidation.requirePositivePosition(position);
        this.updatedAt = now;
    }

    public void updateNotes(String notes, Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        String normalized = normalizeNotes(notes);
        if (!Objects.equals(this.notes, normalized)) {
            this.notes = normalized;
            this.updatedAt = now;
        }
    }

    public void markCompleted(Instant now) {
        transitionStatus(ExecutedExerciseStatus.COMPLETED, now);
    }

    public void markSkipped(Instant now) {
        transitionStatus(ExecutedExerciseStatus.SKIPPED, now);
    }

    public void markPending(Instant now) {
        transitionStatus(ExecutedExerciseStatus.PENDING, now);
    }

    private void transitionStatus(ExecutedExerciseStatus targetStatus, Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        if (this.status != targetStatus) {
            this.status = targetStatus;
            this.updatedAt = now;
        }
    }

    private static String normalizeNotes(String notes) {
        return DomainValidation.normalizeOptionalMultilineText(
                notes,
                MAX_NOTES_LENGTH,
                "Observações do exercício executado devem ter no máximo "
                        + MAX_NOTES_LENGTH
                        + " caracteres.",
                "Observações do exercício executado contêm caracteres de controle inválidos.");
    }

    public UUID getId() {
        return id;
    }

    public UUID getAcademyId() {
        return academyId;
    }

    public UUID getWorkoutSessionId() {
        return workoutSessionId;
    }

    public UUID getExerciseId() {
        return exerciseId;
    }

    public UUID getPrescribedExerciseId() {
        return prescribedExerciseId;
    }

    public int getPosition() {
        return position;
    }

    public Integer getPrescribedSets() {
        return prescribedSets;
    }

    public String getPrescribedReps() {
        return prescribedReps;
    }

    public BigDecimal getPrescribedLoadKg() {
        return prescribedLoadKg;
    }

    public Integer getPrescribedRestSeconds() {
        return prescribedRestSeconds;
    }

    public ExecutedExerciseStatus getStatus() {
        return status;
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
        if (!(o instanceof ExecutedExercise other)) {
            return false;
        }
        return id != null && Objects.equals(id, other.getId());
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
