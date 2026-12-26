package com.fitmanager.assistant;

import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Orquestra persistência de sugestões como {@code PENDING_REVIEW} e registro de decisão humana
 * explícita pelo profissional, sem aplicar alterações automáticas em fichas (IA-05, IA-06).
 */
@Service
@Transactional
public class AssistantSuggestionWorkflowService {

    private final AssistantSuggestionsService suggestionsService;
    private final AssistantSuggestionRepository suggestionRepository;
    private final AssistantSuggestionEventRepository eventRepository;
    private final Clock clock;

    public AssistantSuggestionWorkflowService(
            AssistantSuggestionsService suggestionsService,
            AssistantSuggestionRepository suggestionRepository,
            AssistantSuggestionEventRepository eventRepository,
            Clock clock) {
        this.suggestionsService =
                Objects.requireNonNull(suggestionsService, "suggestionsService não pode ser nulo.");
        this.suggestionRepository =
                Objects.requireNonNull(
                        suggestionRepository, "suggestionRepository não pode ser nulo.");
        this.eventRepository =
                Objects.requireNonNull(eventRepository, "eventRepository não pode ser nulo.");
        this.clock = Objects.requireNonNull(clock, "clock não pode ser nulo.");
    }

    public List<AssistantSuggestionRecordResponse> generateAndSavePending(
            AcademyScope scope, UUID actorUserId, UUID studentId, Integer requestedWindowDays) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        AssistantAccessPolicy.enforceAndShouldHidePrivateObservations(
                scope, AssistantUseCase.REVIEW_SUGGESTIONS, false);

        StudentReviewSuggestionsResponse generated =
                suggestionsService.suggestForProfessional(scope, studentId, requestedWindowDays);
        Instant now = Instant.now(clock);

        List<AssistantSuggestion> entities = new ArrayList<>();
        for (StudentReviewSuggestionsResponse.ReviewSuggestionItem item : generated.suggestions()) {
            entities.add(
                    AssistantSuggestion.createPending(
                            scope.academyId(),
                            studentId,
                            item.referenceExerciseId(),
                            item.category(),
                            item.severity(),
                            item.title(),
                            item.rationale(),
                            generated.windowDays(),
                            actorUserId,
                            now));
        }
        List<AssistantSuggestion> saved = suggestionRepository.saveAllAndFlush(entities);
        List<AssistantSuggestionEvent> events = new ArrayList<>(saved.size());
        for (AssistantSuggestion s : saved) {
            events.add(
                    AssistantSuggestionEvent.record(
                            scope.academyId(),
                            s.getId(),
                            s.getStudentId(),
                            actorUserId,
                            AssistantSuggestionEventType.CREATED,
                            null,
                            now));
        }
        eventRepository.saveAllAndFlush(events);
        return saved.stream().map(AssistantSuggestionRecordResponse::from).toList();
    }

    public AssistantSuggestionRecordResponse decide(
            AcademyScope scope,
            UUID reviewerUserId,
            UUID suggestionId,
            DecideAssistantSuggestionRequest body) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        Objects.requireNonNull(reviewerUserId, "reviewerUserId não pode ser nulo.");
        Objects.requireNonNull(suggestionId, "suggestionId não pode ser nulo.");
        Objects.requireNonNull(body, "body não pode ser nulo.");
        AssistantAccessPolicy.enforceAndShouldHidePrivateObservations(
                scope, AssistantUseCase.REVIEW_SUGGESTIONS, false);

        AssistantSuggestion suggestion =
                suggestionRepository
                        .findByIdAndAcademyIdForUpdate(suggestionId, scope.academyId())
                        .orElseThrow(
                                () -> new ResourceNotFoundException("Sugestão não encontrada."));
        Instant now = Instant.now(clock);
        suggestion.decide(
                body.decision(),
                Boolean.TRUE.equals(body.explicitConfirmation()),
                reviewerUserId,
                body.note(),
                now);
        AssistantSuggestion saved = suggestionRepository.saveAndFlush(suggestion);
        AssistantSuggestionEventType eventType =
                saved.getStatus() == AssistantSuggestionStatus.APPROVED
                        ? AssistantSuggestionEventType.APPROVED
                        : AssistantSuggestionEventType.REJECTED;
        eventRepository.saveAndFlush(
                AssistantSuggestionEvent.record(
                        scope.academyId(),
                        saved.getId(),
                        saved.getStudentId(),
                        reviewerUserId,
                        eventType,
                        saved.getDecisionNote(),
                        now));
        return AssistantSuggestionRecordResponse.from(saved);
    }
}
