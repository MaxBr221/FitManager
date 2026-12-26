package com.fitmanager.exercise;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ExerciseRequestRepository extends JpaRepository<ExerciseRequest, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
            "SELECT r FROM ExerciseRequest r"
                    + " WHERE r.id = :id AND r.academyId = :academyId")
    Optional<ExerciseRequest> findByIdAndAcademyIdForUpdate(
            @Param("id") UUID id, @Param("academyId") UUID academyId);

    long countByAcademyIdAndStudentIdAndStatus(
            UUID academyId, UUID studentId, ExerciseRequestStatus status);

    List<ExerciseRequest> findAllByAcademyIdAndStudentIdOrderByCreatedAtDescIdDesc(
            UUID academyId, UUID studentId, Pageable pageable);

    List<ExerciseRequest> findAllByAcademyIdAndStudentIdAndStatusOrderByCreatedAtDescIdDesc(
            UUID academyId, UUID studentId, ExerciseRequestStatus status, Pageable pageable);

    List<ExerciseRequest> findAllByAcademyIdOrderByCreatedAtDescIdDesc(
            UUID academyId, Pageable pageable);

    List<ExerciseRequest> findAllByAcademyIdAndStatusOrderByCreatedAtDescIdDesc(
            UUID academyId, ExerciseRequestStatus status, Pageable pageable);
}
