package com.fitmanager.workout;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.validation.DomainText;
import com.fitmanager.common.validation.DomainValidation;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * Ficha de Treino prescrita para um Aluno dentro do escopo privado de uma Academia (TRE-01,
 * ADR-0001).
 */
@Entity
@Table(name = "workout_plans")
public class WorkoutPlan {

    public static final int MAX_TITLE_LENGTH = DomainText.MAX_NAME_LENGTH;
    public static final int MAX_GOAL_LENGTH = 200;
    public static final int MAX_NOTES_LENGTH = 2000;

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "academy_id", nullable = false, updatable = false)
    private UUID academyId;

    @Column(name = "student_id", nullable = false, updatable = false)
    private UUID studentId;

    @Column(name = "created_by_user_id", nullable = false, updatable = false)
    private UUID createdByUserId;

    @Column(name = "source_plan_id", updatable = false)
    private UUID sourcePlanId;

    @Column(name = "title", nullable = false, length = MAX_TITLE_LENGTH)
    private String title;

    @Column(name = "goal", length = MAX_GOAL_LENGTH)
    private String goal;

    @Column(name = "notes", length = MAX_NOTES_LENGTH)
    private String notes;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private WorkoutPlanStatus status;

    @Column(name = "starts_on")
    private LocalDate startsOn;

    @Column(name = "ends_on")
    private LocalDate endsOn;

    @Column(name = "released_at")
    private Instant releasedAt;

    @Column(name = "archived_at")
    private Instant archivedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected WorkoutPlan() {}

    private WorkoutPlan(
            UUID id,
            UUID academyId,
            UUID studentId,
            UUID createdByUserId,
            UUID sourcePlanId,
            String title,
            String goal,
            String notes,
            LocalDate startsOn,
            LocalDate endsOn,
            Instant now) {
        this.id = id;
        this.academyId = academyId;
        this.studentId = studentId;
        this.createdByUserId = createdByUserId;
        this.sourcePlanId = sourcePlanId;
        this.title = title;
        this.goal = goal;
        this.notes = notes;
        this.status = WorkoutPlanStatus.DRAFT;
        this.startsOn = startsOn;
        this.endsOn = endsOn;
        this.releasedAt = null;
        this.archivedAt = null;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static WorkoutPlan createDraft(
            UUID academyId,
            UUID studentId,
            UUID createdByUserId,
            UUID sourcePlanId,
            String title,
            String goal,
            String notes,
            LocalDate startsOn,
            LocalDate endsOn,
            Instant now) {
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        Objects.requireNonNull(createdByUserId, "createdByUserId não pode ser nulo.");
        Objects.requireNonNull(now, "now não pode ser nulo.");
        validateDateRange(startsOn, endsOn);
        return new WorkoutPlan(
                UUID.randomUUID(),
                academyId,
                studentId,
                createdByUserId,
                sourcePlanId,
                normalizeTitle(title),
                normalizeGoal(goal),
                normalizeNotes(notes),
                startsOn,
                endsOn,
                now);
    }

    public void updateDetails(
            String title,
            String goal,
            String notes,
            LocalDate startsOn,
            LocalDate endsOn,
            Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        ensureEditable();
        validateDateRange(startsOn, endsOn);
        String normalizedTitle = normalizeTitle(title);
        String normalizedGoal = normalizeGoal(goal);
        String normalizedNotes = normalizeNotes(notes);
        this.title = normalizedTitle;
        this.goal = normalizedGoal;
        this.notes = normalizedNotes;
        this.startsOn = startsOn;
        this.endsOn = endsOn;
        this.updatedAt = now;
    }

    public void release(Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        ensureReleasable();
        this.status = WorkoutPlanStatus.RELEASED;
        this.releasedAt = now;
        this.updatedAt = now;
    }

    public void ensureReleasable() {
        if (isArchived()) {
            throw new BusinessRuleException("Ficha de treino arquivada não pode ser liberada.");
        }
        if (isReleased()) {
            throw new BusinessRuleException("Ficha de treino já está liberada.");
        }
    }

    public void ensureReleasableOn(LocalDate referenceDate) {
        Objects.requireNonNull(referenceDate, "referenceDate não pode ser nulo.");
        ensureReleasable();
        if (endsOn != null && endsOn.isBefore(referenceDate)) {
            throw new BusinessRuleException(
                    "Ficha de treino com data final expirada não pode ser liberada.");
        }
    }

    public void archive(Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        if (this.status != WorkoutPlanStatus.ARCHIVED) {
            this.status = WorkoutPlanStatus.ARCHIVED;
            this.archivedAt = now;
            this.updatedAt = now;
        }
    }

    public boolean isDraft() {
        return status == WorkoutPlanStatus.DRAFT;
    }

    public boolean isReleased() {
        return status == WorkoutPlanStatus.RELEASED;
    }

    public boolean isArchived() {
        return status == WorkoutPlanStatus.ARCHIVED;
    }

    public boolean isEditable() {
        return status != WorkoutPlanStatus.ARCHIVED;
    }

    public void ensureEditable() {
        if (isArchived()) {
            throw new BusinessRuleException("Ficha de treino arquivada não pode ser alterada.");
        }
    }

    public boolean isEffectiveOn(LocalDate referenceDate) {
        Objects.requireNonNull(referenceDate, "referenceDate não pode ser nulo.");
        if (!isReleased()) {
            return false;
        }
        boolean afterOrOnStart = startsOn == null || !referenceDate.isBefore(startsOn);
        boolean beforeOrOnEnd = endsOn == null || !referenceDate.isAfter(endsOn);
        return afterOrOnStart && beforeOrOnEnd;
    }

    public static String normalizeTitle(String rawTitle) {
        return DomainValidation.requireSingleLineText(
                rawTitle,
                MAX_TITLE_LENGTH,
                "Título da ficha de treino é obrigatório.",
                "Título da ficha de treino deve ter no máximo " + MAX_TITLE_LENGTH + " caracteres.",
                "Título da ficha de treino não deve conter quebras de linha ou caracteres de"
                        + " controle.");
    }

    public static String normalizeGoal(String rawGoal) {
        return DomainValidation.normalizeOptionalSingleLineText(
                rawGoal,
                MAX_GOAL_LENGTH,
                "Objetivo da ficha de treino deve ter no máximo "
                        + MAX_GOAL_LENGTH
                        + " caracteres.",
                "Objetivo da ficha de treino não deve conter quebras de linha ou caracteres de"
                        + " controle.");
    }

    public static String normalizeNotes(String rawNotes) {
        return DomainValidation.normalizeOptionalMultilineText(
                rawNotes,
                MAX_NOTES_LENGTH,
                "Observações da ficha de treino devem ter no máximo "
                        + MAX_NOTES_LENGTH
                        + " caracteres.",
                "Observações da ficha de treino contêm caracteres de controle inválidos.");
    }

    private static void validateDateRange(LocalDate startsOn, LocalDate endsOn) {
        if (startsOn != null && endsOn != null && endsOn.isBefore(startsOn)) {
            throw new BusinessRuleException(
                    "Data final da ficha de treino não pode ser anterior à data inicial.");
        }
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

    public UUID getCreatedByUserId() {
        return createdByUserId;
    }

    public UUID getSourcePlanId() {
        return sourcePlanId;
    }

    public String getTitle() {
        return title;
    }

    public String getGoal() {
        return goal;
    }

    public String getNotes() {
        return notes;
    }

    public WorkoutPlanStatus getStatus() {
        return status;
    }

    public LocalDate getStartsOn() {
        return startsOn;
    }

    public LocalDate getEndsOn() {
        return endsOn;
    }

    public Instant getReleasedAt() {
        return releasedAt;
    }

    public Instant getArchivedAt() {
        return archivedAt;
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
        if (!(o instanceof WorkoutPlan other)) {
            return false;
        }
        return id != null && Objects.equals(id, other.getId());
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
