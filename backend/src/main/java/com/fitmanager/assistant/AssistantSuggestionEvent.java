package com.fitmanager.assistant;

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
 * Evento imutável (append-only) registrando geração ou decisão humana sobre uma Sugestão Assistida
 * (IA-06). {@code toString()} omite texto livre ({@code SEG-06}).
 */
@Entity
@Table(name = "assistant_suggestion_events")
public class AssistantSuggestionEvent {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "academy_id", nullable = false, updatable = false)
    private UUID academyId;

    @Column(name = "suggestion_id", nullable = false, updatable = false)
    private UUID suggestionId;

    @Column(name = "student_id", nullable = false, updatable = false)
    private UUID studentId;

    @Column(name = "actor_user_id", nullable = false, updatable = false)
    private UUID actorUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, updatable = false, length = 20)
    private AssistantSuggestionEventType eventType;

    @Column(name = "note", updatable = false, length = AssistantSuggestion.MAX_DECISION_NOTE_LENGTH)
    private String note;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    protected AssistantSuggestionEvent() {}

    public static AssistantSuggestionEvent record(
            UUID academyId,
            UUID suggestionId,
            UUID studentId,
            UUID actorUserId,
            AssistantSuggestionEventType eventType,
            String rawNote,
            Instant occurredAt) {
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Objects.requireNonNull(suggestionId, "suggestionId não pode ser nulo.");
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        Objects.requireNonNull(eventType, "eventType não pode ser nulo.");
        Objects.requireNonNull(occurredAt, "occurredAt não pode ser nulo.");

        AssistantSuggestionEvent event = new AssistantSuggestionEvent();
        event.id = UUID.randomUUID();
        event.academyId = academyId;
        event.suggestionId = suggestionId;
        event.studentId = studentId;
        event.actorUserId = actorUserId;
        event.eventType = eventType;
        event.note =
                DomainText.normalizeOptionalWithMaxLength(
                        rawNote,
                        AssistantSuggestion.MAX_DECISION_NOTE_LENGTH,
                        "Observação do evento deve ter no máximo 500 caracteres.");
        event.occurredAt = occurredAt;
        return event;
    }

    public UUID getId() {
        return id;
    }

    public UUID getAcademyId() {
        return academyId;
    }

    public UUID getSuggestionId() {
        return suggestionId;
    }

    public UUID getStudentId() {
        return studentId;
    }

    public UUID getActorUserId() {
        return actorUserId;
    }

    public AssistantSuggestionEventType getEventType() {
        return eventType;
    }

    public String getNote() {
        return note;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof AssistantSuggestionEvent other)) {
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
        return "AssistantSuggestionEvent[id="
                + id
                + ", academyId="
                + academyId
                + ", suggestionId="
                + suggestionId
                + ", eventType="
                + eventType
                + "]";
    }
}
