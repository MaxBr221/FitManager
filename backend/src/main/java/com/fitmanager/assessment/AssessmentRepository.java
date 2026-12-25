package com.fitmanager.assessment;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Repositório JPA de avaliações físicas estritamente isolado por {@code academyId} (AVA-01). */
public interface AssessmentRepository
        extends JpaRepository<Assessment, UUID>, AssessmentRepositoryCustom {

    Optional<Assessment> findByIdAndAcademyId(UUID id, UUID academyId);

    Optional<Assessment> findByIdAndStudentIdAndAcademyId(
            UUID id, UUID studentId, UUID academyId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Assessment a WHERE a.id = :id AND a.academyId = :academyId")
    Optional<Assessment> findByIdAndAcademyIdForUpdate(
            @Param("id") UUID id, @Param("academyId") UUID academyId);

    List<Assessment> findAllByStudentIdAndAcademyIdOrderByAssessedOnDescCreatedAtDescIdDesc(
            UUID studentId, UUID academyId);
}
