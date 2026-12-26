package com.fitmanager.assistant;

import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssistantSuggestionEventRepository
        extends JpaRepository<AssistantSuggestionEvent, UUID> {

    List<AssistantSuggestionEvent> findAllByAcademyIdAndSuggestionIdOrderByOccurredAtAscIdAsc(
            UUID academyId, UUID suggestionId);

    List<AssistantSuggestionEvent> findAllByAcademyIdAndStudentIdOrderByOccurredAtDescIdDesc(
            UUID academyId, UUID studentId, Pageable pageable);
}
