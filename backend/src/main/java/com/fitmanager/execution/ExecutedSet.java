package com.fitmanager.execution;

import com.fitmanager.common.exception.BusinessRuleException;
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
 * Série Executada dentro de um Exercício Executado, registrando repetições realizadas, carga e
 * conclusão (EVO-01, ADR-0001).
 */
@Entity
@Table(name = "executed_sets")
public class ExecutedSet {

    public static final BigDecimal MAX_LOAD_KG = DomainValidation.DEFAULT_MAX_LOAD_KG;
    public static final int MAX_NOTES_LENGTH = 500;

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "academy_id", nullable = false, updatable = false)
    private UUID academyId;

    @Column(name = "executed_exercise_id", nullable = false, updatable = false)
    private UUID executedExerciseId;

    @Column(name = "set_number", nullable = false)
    private int setNumber;

    @Column(name = "performed_reps")
    private Integer performedReps;

    @Column(name = "performed_load_kg", precision = 6, scale = 2)
    private BigDecimal performedLoadKg;

    @Column(name = "completed", nullable = false)
    private boolean completed;

    @Column(name = "notes", length = MAX_NOTES_LENGTH)
    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ExecutedSet() {}

    private ExecutedSet(
            UUID id,
            UUID academyId,
            UUID executedExerciseId,
            int setNumber,
            Integer performedReps,
            BigDecimal performedLoadKg,
            boolean completed,
            String notes,
            Instant now) {
        this.id = id;
        this.academyId = academyId;
        this.executedExerciseId = executedExerciseId;
        this.setNumber = setNumber;
        this.performedReps = performedReps;
        this.performedLoadKg = performedLoadKg;
        this.completed = completed;
        this.notes = notes;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static ExecutedSet create(
            UUID academyId,
            UUID executedExerciseId,
            int setNumber,
            Integer performedReps,
            BigDecimal performedLoadKg,
            boolean completed,
            String notes,
            Instant now) {
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Objects.requireNonNull(executedExerciseId, "executedExerciseId não pode ser nulo.");
        Objects.requireNonNull(now, "now não pode ser nulo.");

        int validatedSetNumber = requireSetNumber(setNumber);
        Integer validatedReps = normalizePerformedReps(performedReps);
        BigDecimal normalizedLoad = normalizePerformedLoad(performedLoadKg);
        String normalizedNotes = normalizeNotes(notes);

        return new ExecutedSet(
                UUID.randomUUID(),
                academyId,
                executedExerciseId,
                validatedSetNumber,
                validatedReps,
                normalizedLoad,
                completed,
                normalizedNotes,
                now);
    }

    public void updatePerformance(
            Integer performedReps,
            BigDecimal performedLoadKg,
            boolean completed,
            String notes,
            Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        Integer validatedReps = normalizePerformedReps(performedReps);
        BigDecimal normalizedLoad = normalizePerformedLoad(performedLoadKg);
        String normalizedNotes = normalizeNotes(notes);
        this.performedReps = validatedReps;
        this.performedLoadKg = normalizedLoad;
        this.completed = completed;
        this.notes = normalizedNotes;
        this.updatedAt = now;
    }

    public void renumber(int setNumber, Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        this.setNumber = requireSetNumber(setNumber);
        this.updatedAt = now;
    }

    public void markCompleted(Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        if (!this.completed) {
            this.completed = true;
            this.updatedAt = now;
        }
    }

    public void markPending(Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        if (this.completed) {
            this.completed = false;
            this.updatedAt = now;
        }
    }

    private static int requireSetNumber(int setNumber) {
        return DomainValidation.requirePositiveOrdinal(
                setNumber, "Número da série deve ser maior ou igual a 1.");
    }

    private static Integer normalizePerformedReps(Integer performedReps) {
        if (performedReps != null && performedReps < 0) {
            throw new BusinessRuleException(
                    "Repetições realizadas devem ser maiores ou iguais a 0.");
        }
        return performedReps;
    }

    private static BigDecimal normalizePerformedLoad(BigDecimal performedLoadKg) {
        return DomainValidation.normalizeOptionalLoadKg(
                performedLoadKg, MAX_LOAD_KG, "Carga realizada");
    }

    private static String normalizeNotes(String notes) {
        return DomainValidation.normalizeOptionalMultilineText(
                notes,
                MAX_NOTES_LENGTH,
                "Observações da série devem ter no máximo " + MAX_NOTES_LENGTH + " caracteres.",
                "Observações da série contêm caracteres de controle inválidos.");
    }

    public UUID getId() {
        return id;
    }

    public UUID getAcademyId() {
        return academyId;
    }

    public UUID getExecutedExerciseId() {
        return executedExerciseId;
    }

    public int getSetNumber() {
        return setNumber;
    }

    public Integer getPerformedReps() {
        return performedReps;
    }

    public BigDecimal getPerformedLoadKg() {
        return performedLoadKg;
    }

    public boolean isCompleted() {
        return completed;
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
        if (!(o instanceof ExecutedSet other)) {
            return false;
        }
        return id != null && Objects.equals(id, other.getId());
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
