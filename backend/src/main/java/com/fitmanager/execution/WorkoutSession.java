package com.fitmanager.execution;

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
 * Sessão de Treino realizada por um Aluno dentro do escopo privado de uma Academia (EVO-01,
 * ADR-0001).
 */
@Entity
@Table(name = "workout_sessions")
public class WorkoutSession {

    public static final int MAX_NOTES_LENGTH = 500;

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "academy_id", nullable = false, updatable = false)
    private UUID academyId;

    @Column(name = "student_id", nullable = false, updatable = false)
    private UUID studentId;

    @Column(name = "workout_plan_id", updatable = false)
    private UUID workoutPlanId;

    @Column(name = "workout_day_id", updatable = false)
    private UUID workoutDayId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private WorkoutSessionStatus status;

    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "notes", length = MAX_NOTES_LENGTH)
    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected WorkoutSession() {}

    private WorkoutSession(
            UUID id,
            UUID academyId,
            UUID studentId,
            UUID workoutPlanId,
            UUID workoutDayId,
            String notes,
            Instant now) {
        this.id = id;
        this.academyId = academyId;
        this.studentId = studentId;
        this.workoutPlanId = workoutPlanId;
        this.workoutDayId = workoutDayId;
        this.status = WorkoutSessionStatus.IN_PROGRESS;
        this.startedAt = now;
        this.completedAt = null;
        this.cancelledAt = null;
        this.notes = notes;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static WorkoutSession start(
            UUID academyId,
            UUID studentId,
            UUID workoutPlanId,
            UUID workoutDayId,
            String notes,
            Instant now) {
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        Objects.requireNonNull(now, "now não pode ser nulo.");
        validatePlanAndDayPairing(workoutPlanId, workoutDayId);
        return new WorkoutSession(
                UUID.randomUUID(),
                academyId,
                studentId,
                workoutPlanId,
                workoutDayId,
                normalizeNotes(notes),
                now);
    }

    public boolean isInProgress() {
        return status == WorkoutSessionStatus.IN_PROGRESS;
    }

    public boolean isCompleted() {
        return status == WorkoutSessionStatus.COMPLETED;
    }

    public boolean isCancelled() {
        return status == WorkoutSessionStatus.CANCELLED;
    }

    public boolean isTerminal() {
        return status != WorkoutSessionStatus.IN_PROGRESS;
    }

    /** Imutabilidade do MVP (§6.8): sessões encerradas não aceitam mais alterações. */
    public void ensureMutable() {
        if (status == WorkoutSessionStatus.COMPLETED) {
            throw new BusinessRuleException(
                    "Sessão de treino já foi concluída e não pode ser alterada.");
        }
        if (status == WorkoutSessionStatus.CANCELLED) {
            throw new BusinessRuleException(
                    "Sessão de treino já foi cancelada e não pode ser alterada.");
        }
    }

    public void updateNotes(String notes, Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        ensureMutable();
        this.notes = normalizeNotes(notes);
        this.updatedAt = now;
    }

    public void complete(Instant completedAt) {
        Objects.requireNonNull(completedAt, "completedAt não pode ser nulo.");
        ensureMutable();
        if (completedAt.isBefore(startedAt)) {
            throw new BusinessRuleException(
                    "Instante de conclusão não pode ser anterior ao início da sessão.");
        }
        this.status = WorkoutSessionStatus.COMPLETED;
        this.completedAt = completedAt;
        this.updatedAt = completedAt;
    }

    public void cancel(Instant cancelledAt) {
        Objects.requireNonNull(cancelledAt, "cancelledAt não pode ser nulo.");
        ensureMutable();
        if (cancelledAt.isBefore(startedAt)) {
            throw new BusinessRuleException(
                    "Instante de cancelamento não pode ser anterior ao início da sessão.");
        }
        this.status = WorkoutSessionStatus.CANCELLED;
        this.cancelledAt = cancelledAt;
        this.updatedAt = cancelledAt;
    }

    private static void validatePlanAndDayPairing(UUID workoutPlanId, UUID workoutDayId) {
        if ((workoutPlanId == null) != (workoutDayId == null)) {
            throw new BusinessRuleException(
                    "Ficha e dia de treino devem ser informados em conjunto ou ambos omitidos.");
        }
    }

    private static String normalizeNotes(String notes) {
        return DomainValidation.normalizeOptionalMultilineText(
                notes,
                MAX_NOTES_LENGTH,
                "Observações da sessão devem ter no máximo "
                        + MAX_NOTES_LENGTH
                        + " caracteres.",
                "Observações da sessão contêm caracteres de controle inválidos.");
    }

    public UUID getId() {
        return id;
    }

    public UUID getAcademyId() {
        return academyId;
    }

    public UUID getStudentId() {
        return studentId;
    }

    public UUID getWorkoutPlanId() {
        return workoutPlanId;
    }

    public UUID getWorkoutDayId() {
        return workoutDayId;
    }

    public WorkoutSessionStatus getStatus() {
        return status;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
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
        if (!(o instanceof WorkoutSession other)) {
            return false;
        }
        return id != null && Objects.equals(id, other.getId());
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
