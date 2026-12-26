package com.fitmanager.assistant;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AssistantSuggestionRepository extends JpaRepository<AssistantSuggestion, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
            "SELECT s FROM AssistantSuggestion s"
                    + " WHERE s.id = :id AND s.academyId = :academyId")
    Optional<AssistantSuggestion> findByIdAndAcademyIdForUpdate(
            @Param("id") UUID id, @Param("academyId") UUID academyId);

    List<AssistantSuggestion> findAllByAcademyIdAndStudentIdOrderByCreatedAtDescIdDesc(
            UUID academyId, UUID studentId, Pageable pageable);

    List<AssistantSuggestion> findAllByAcademyIdAndStudentIdAndStatusOrderByCreatedAtDescIdDesc(
            UUID academyId, UUID studentId, AssistantSuggestionStatus status, Pageable pageable);

    List<AssistantSuggestion> findAllByAcademyIdOrderByCreatedAtDescIdDesc(
            UUID academyId, Pageable pageable);

    List<AssistantSuggestion> findAllByAcademyIdAndStatusOrderByCreatedAtDescIdDesc(
            UUID academyId, AssistantSuggestionStatus status, Pageable pageable);
}
