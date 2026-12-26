package com.fitmanager.assistant;

import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.student.StudentRepository;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consultas somente leitura e paginadas para o histórico de Sugestões Assistidas e trilha de
 * decisões humanas da academia autenticada (IA-06).
 */
@Service
@Transactional(readOnly = true)
public class AssistantSuggestionQueryService {

    public static final int MAX_PAGE_SIZE = 100;

    private final AssistantSuggestionRepository suggestionRepository;
    private final AssistantSuggestionEventRepository eventRepository;
    private final StudentRepository studentRepository;

    public AssistantSuggestionQueryService(
            AssistantSuggestionRepository suggestionRepository,
            AssistantSuggestionEventRepository eventRepository,
            StudentRepository studentRepository) {
        this.suggestionRepository =
                Objects.requireNonNull(
                        suggestionRepository, "suggestionRepository não pode ser nulo.");
        this.eventRepository =
                Objects.requireNonNull(eventRepository, "eventRepository não pode ser nulo.");
        this.studentRepository =
                Objects.requireNonNull(studentRepository, "studentRepository não pode ser nulo.");
    }

    public List<AssistantSuggestionRecordResponse> listForAcademy(
            AcademyScope scope, AssistantSuggestionStatus status, int page, int size) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        AssistantAccessPolicy.enforceAndShouldHidePrivateObservations(
                scope, AssistantUseCase.REVIEW_SUGGESTIONS, false);
        Pageable pageable = boundedPageable(page, size);
        List<AssistantSuggestion> rows =
                status == null
                        ? suggestionRepository.findAllByAcademyIdOrderByCreatedAtDescIdDesc(
                                scope.academyId(), pageable)
                        : suggestionRepository
                                .findAllByAcademyIdAndStatusOrderByCreatedAtDescIdDesc(
                                        scope.academyId(), status, pageable);
        return rows.stream().map(AssistantSuggestionRecordResponse::from).toList();
    }

    public List<AssistantSuggestionRecordResponse> listForStudent(
            AcademyScope scope,
            UUID studentId,
            AssistantSuggestionStatus status,
            int page,
            int size) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        AssistantAccessPolicy.enforceAndShouldHidePrivateObservations(
                scope, AssistantUseCase.REVIEW_SUGGESTIONS, false);
        requireStudentInAcademy(studentId, scope.academyId());
        Pageable pageable = boundedPageable(page, size);
        List<AssistantSuggestion> rows =
                status == null
                        ? suggestionRepository
                                .findAllByAcademyIdAndStudentIdOrderByCreatedAtDescIdDesc(
                                        scope.academyId(), studentId, pageable)
                        : suggestionRepository
                                .findAllByAcademyIdAndStudentIdAndStatusOrderByCreatedAtDescIdDesc(
                                        scope.academyId(), studentId, status, pageable);
        return rows.stream().map(AssistantSuggestionRecordResponse::from).toList();
    }

    public List<AssistantSuggestionEventResponse> listEventsForSuggestion(
            AcademyScope scope, UUID suggestionId) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        Objects.requireNonNull(suggestionId, "suggestionId não pode ser nulo.");
        AssistantAccessPolicy.enforceAndShouldHidePrivateObservations(
                scope, AssistantUseCase.REVIEW_SUGGESTIONS, false);
        suggestionRepository
                .findById(suggestionId)
                .filter(s -> s.getAcademyId().equals(scope.academyId()))
                .orElseThrow(() -> new ResourceNotFoundException("Sugestão não encontrada."));
        return eventRepository
                .findAllByAcademyIdAndSuggestionIdOrderByOccurredAtAscIdAsc(
                        scope.academyId(), suggestionId)
                .stream()
                .map(AssistantSuggestionEventResponse::from)
                .toList();
    }

    public List<AssistantSuggestionEventResponse> listEventsForStudent(
            AcademyScope scope, UUID studentId, int page, int size) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        AssistantAccessPolicy.enforceAndShouldHidePrivateObservations(
                scope, AssistantUseCase.REVIEW_SUGGESTIONS, false);
        requireStudentInAcademy(studentId, scope.academyId());
        Pageable pageable = boundedPageable(page, size);
        return eventRepository
                .findAllByAcademyIdAndStudentIdOrderByOccurredAtDescIdDesc(
                        scope.academyId(), studentId, pageable)
                .stream()
                .map(AssistantSuggestionEventResponse::from)
                .toList();
    }

    private void requireStudentInAcademy(UUID studentId, UUID academyId) {
        studentRepository
                .findByIdAndAcademyId(studentId, academyId)
                .orElseThrow(() -> new ResourceNotFoundException("Aluno não encontrado."));
    }

    private static Pageable boundedPageable(int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(MAX_PAGE_SIZE, Math.max(1, size));
        return PageRequest.of(safePage, safeSize);
    }
}
