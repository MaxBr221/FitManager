package com.fitmanager.exercise;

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
import java.util.Objects;
import java.util.UUID;

/**
 * Solicitação de inclusão ou substituição de exercício enviada por um aluno para revisão humana do
 * profissional (EXE-09). Nunca altera fichas automaticamente; {@code toString()} omite texto livre
 * e identificadores de pessoas ({@code SEG-06}).
 */
@Entity
@Table(name = "exercise_requests")
public class ExerciseRequest {

    public static final int MAX_NAME_LENGTH = 120;
    public static final int MAX_REASON_LENGTH = 500;
    public static final int MAX_REVIEW_NOTE_LENGTH = 500;

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "academy_id", nullable = false, updatable = false)
    private UUID academyId;

    @Column(name = "student_id", nullable = false, updatable = false)
    private UUID studentId;

    @Column(name = "current_exercise_id", updatable = false)
    private UUID currentExerciseId;

    @Enumerated(EnumType.STRING)
    @Column(name = "request_type", nullable = false, updatable = false, length = 30)
    private ExerciseRequestType requestType;

    @Column(name = "requested_exercise_name", nullable = false, updatable = false, length = MAX_NAME_LENGTH)
    private String requestedExerciseName;

    @Column(name = "reason", nullable = false, updatable = false, length = MAX_REASON_LENGTH)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ExerciseRequestStatus status;

    @Column(name = "reviewed_by_user_id")
    private UUID reviewedByUserId;

    @Column(name = "review_note", length = MAX_REVIEW_NOTE_LENGTH)
    private String reviewNote;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ExerciseRequest() {}

    public static ExerciseRequest create(
            UUID academyId,
            UUID studentId,
            UUID currentExerciseId,
            ExerciseRequestType requestType,
            String requestedExerciseName,
            String reason,
            Instant now) {
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        Objects.requireNonNull(requestType, "requestType não pode ser nulo.");
        Objects.requireNonNull(now, "now não pode ser nulo.");

        String normalizedName =
                DomainValidation.requireSingleLineText(
                        requestedExerciseName,
                        MAX_NAME_LENGTH,
                        "Nome do exercício solicitado é obrigatório.",
                        "Nome do exercício solicitado deve ter no máximo 120 caracteres.",
                        "Nome do exercício solicitado não deve conter quebras de linha ou caracteres"
                                + " de controle.");
        String normalizedReason =
                DomainText.requireNonBlankWithMaxLength(
                        reason,
                        MAX_REASON_LENGTH,
                        "Motivo da solicitação é obrigatório.",
                        "Motivo da solicitação deve ter no máximo 500 caracteres.");

        ExerciseRequest req = new ExerciseRequest();
        req.id = UUID.randomUUID();
        req.academyId = academyId;
        req.studentId = studentId;
        req.currentExerciseId = currentExerciseId;
        req.requestType = requestType;
        req.requestedExerciseName = normalizedName;
        req.reason = normalizedReason;
        req.status = ExerciseRequestStatus.PENDING;
        req.createdAt = now;
        req.updatedAt = now;
        return req;
    }

    public void review(
            ExerciseRequestStatus decision,
            UUID reviewerUserId,
            String rawNote,
            Instant now) {
        Objects.requireNonNull(decision, "decision não pode ser nulo.");
        Objects.requireNonNull(reviewerUserId, "reviewerUserId não pode ser nulo.");
        Objects.requireNonNull(now, "now não pode ser nulo.");
        if (this.status != ExerciseRequestStatus.PENDING) {
            throw new BusinessRuleException("Esta solicitação já foi analisada anteriormente.");
        }
        if (decision != ExerciseRequestStatus.APPROVED
                && decision != ExerciseRequestStatus.REJECTED) {
            throw new BusinessRuleException("Decisão deve ser APPROVED ou REJECTED.");
        }
        this.reviewNote =
                DomainText.normalizeOptionalWithMaxLength(
                        rawNote,
                        MAX_REVIEW_NOTE_LENGTH,
                        "Observação da análise deve ter no máximo 500 caracteres.");
        this.status = decision;
        this.reviewedByUserId = reviewerUserId;
        this.reviewedAt = now;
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

    public UUID getCurrentExerciseId() {
        return currentExerciseId;
    }

    public ExerciseRequestType getRequestType() {
        return requestType;
    }

    public String getRequestedExerciseName() {
        return requestedExerciseName;
    }

    public String getReason() {
        return reason;
    }

    public ExerciseRequestStatus getStatus() {
        return status;
    }

    public UUID getReviewedByUserId() {
        return reviewedByUserId;
    }

    public String getReviewNote() {
        return reviewNote;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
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
        if (!(o instanceof ExerciseRequest other)) {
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
        return "ExerciseRequest[id="
                + id
                + ", academyId="
                + academyId
                + ", requestType="
                + requestType
                + ", status="
                + status
                + "]";
    }
}
