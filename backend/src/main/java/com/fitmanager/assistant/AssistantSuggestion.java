package com.fitmanager.assistant;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.validation.DomainText;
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
 * Sugestão Assistida persistida com garantia estrutural de aprovação humana explícita e ausência de
 * aplicação automática (IA-05, IA-06, ADR-0003). {@code toString()} omite texto livre ({@code
 * SEG-06}).
 */
@Entity
@Table(name = "assistant_suggestions")
public class AssistantSuggestion {

    public static final int MAX_TITLE_LENGTH = 160;
    public static final int MAX_RATIONALE_LENGTH = 600;
    public static final int MAX_DECISION_NOTE_LENGTH = 500;

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "academy_id", nullable = false, updatable = false)
    private UUID academyId;

    @Column(name = "student_id", nullable = false, updatable = false)
    private UUID studentId;

    @Column(name = "reference_exercise_id", updatable = false)
    private UUID referenceExerciseId;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, updatable = false, length = 40)
    private SuggestionCategory category;

    @Enumerated(EnumType.STRING)
    @Column(name = "severity", nullable = false, updatable = false, length = 20)
    private SuggestionSeverity severity;

    @Column(name = "title", nullable = false, updatable = false, length = MAX_TITLE_LENGTH)
    private String title;

    @Column(name = "rationale", nullable = false, updatable = false, length = MAX_RATIONALE_LENGTH)
    private String rationale;

    @Column(name = "window_days", nullable = false, updatable = false)
    private int windowDays;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private AssistantSuggestionStatus status;

    @Column(name = "requires_human_approval", nullable = false, updatable = false)
    private boolean requiresHumanApproval;

    @Column(name = "auto_applied", nullable = false, updatable = false)
    private boolean autoApplied;

    @Column(name = "generated_by_user_id", nullable = false, updatable = false)
    private UUID generatedByUserId;

    @Column(name = "decided_by_user_id")
    private UUID decidedByUserId;

    @Column(name = "decision_note", length = MAX_DECISION_NOTE_LENGTH)
    private String decisionNote;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AssistantSuggestion() {}

    public static AssistantSuggestion createPending(
            UUID academyId,
            UUID studentId,
            UUID referenceExerciseId,
            SuggestionCategory category,
            SuggestionSeverity severity,
            String rawTitle,
            String rawRationale,
            int windowDays,
            UUID generatedByUserId,
            Instant now) {
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        Objects.requireNonNull(category, "category não pode ser nulo.");
        Objects.requireNonNull(severity, "severity não pode ser nulo.");
        Objects.requireNonNull(generatedByUserId, "generatedByUserId não pode ser nulo.");
        Objects.requireNonNull(now, "now não pode ser nulo.");

        String normalizedTitle =
                DomainText.requireNonBlankWithMaxLength(
                        rawTitle,
                        MAX_TITLE_LENGTH,
                        "Título da sugestão é obrigatório.",
                        "Título da sugestão deve ter no máximo 160 caracteres.");
        String normalizedRationale =
                DomainText.requireNonBlankWithMaxLength(
                        rawRationale,
                        MAX_RATIONALE_LENGTH,
                        "Justificativa da sugestão é obrigatória.",
                        "Justificativa da sugestão deve ter no máximo 600 caracteres.");
        AssistantSafetyGuard.assertSafeGeneratedText(normalizedTitle);
        AssistantSafetyGuard.assertSafeGeneratedText(normalizedRationale);
        int validWindow = AssistantAccessPolicy.normalizeWindowDays(windowDays, windowDays);

        AssistantSuggestion s = new AssistantSuggestion();
        s.id = UUID.randomUUID();
        s.academyId = academyId;
        s.studentId = studentId;
        s.referenceExerciseId = referenceExerciseId;
        s.category = category;
        s.severity = severity;
        s.title = normalizedTitle;
        s.rationale = normalizedRationale;
        s.windowDays = validWindow;
        s.status = AssistantSuggestionStatus.PENDING_REVIEW;
        s.requiresHumanApproval = true;
        s.autoApplied = false;
        s.generatedByUserId = generatedByUserId;
        s.createdAt = now;
        s.updatedAt = now;
        return s;
    }

    public void decide(
            AssistantSuggestionStatus decision,
            boolean explicitConfirmation,
            UUID decidedByUserId,
            String rawNote,
            Instant now) {
        Objects.requireNonNull(decision, "decision não pode ser nulo.");
        Objects.requireNonNull(decidedByUserId, "decidedByUserId não pode ser nulo.");
        Objects.requireNonNull(now, "now não pode ser nulo.");
        if (!explicitConfirmation) {
            throw new BusinessRuleException(
                    "Confirmação explícita do profissional é obrigatória para registrar a decisão.");
        }
        if (this.status != AssistantSuggestionStatus.PENDING_REVIEW) {
            throw new BusinessRuleException("Esta sugestão já recebeu decisão final.");
        }
        if (decision != AssistantSuggestionStatus.APPROVED
                && decision != AssistantSuggestionStatus.REJECTED) {
            throw new BusinessRuleException("Decisão deve ser APPROVED ou REJECTED.");
        }
        this.decisionNote =
                DomainText.normalizeOptionalWithMaxLength(
                        rawNote,
                        MAX_DECISION_NOTE_LENGTH,
                        "Observação da decisão deve ter no máximo 500 caracteres.");
        this.status = decision;
        this.decidedByUserId = decidedByUserId;
        this.decidedAt = now;
        this.updatedAt = now;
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

    public UUID getReferenceExerciseId() {
        return referenceExerciseId;
    }

    public SuggestionCategory getCategory() {
        return category;
    }

    public SuggestionSeverity getSeverity() {
        return severity;
    }

    public String getTitle() {
        return title;
    }

    public String getRationale() {
        return rationale;
    }

    public int getWindowDays() {
        return windowDays;
    }

    public AssistantSuggestionStatus getStatus() {
        return status;
    }

    public boolean isRequiresHumanApproval() {
        return requiresHumanApproval;
    }

    public boolean isAutoApplied() {
        return autoApplied;
    }

    public UUID getGeneratedByUserId() {
        return generatedByUserId;
    }

    public UUID getDecidedByUserId() {
        return decidedByUserId;
    }

    public String getDecisionNote() {
        return decisionNote;
    }

    public Instant getDecidedAt() {
        return decidedAt;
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
        if (!(o instanceof AssistantSuggestion other)) {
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
        return "AssistantSuggestion[id="
                + id
                + ", academyId="
                + academyId
                + ", category="
                + category
                + ", status="
                + status
                + ", autoApplied="
                + autoApplied
                + "]";
    }
}
