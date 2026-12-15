package com.fitmanager.student;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Repositório multi-academia para dados cadastrais privados de alunos (ADR-0001). */
public interface StudentRepository
        extends JpaRepository<Student, UUID>, StudentRepositoryCustom {

    Optional<Student> findByMembershipIdAndAcademyId(UUID membershipId, UUID academyId);

    Optional<Student> findByUserIdAndAcademyId(UUID userId, UUID academyId);

    Optional<Student> findByIdAndAcademyId(UUID id, UUID academyId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Student s WHERE s.id = :id AND s.academyId = :academyId")
    Optional<Student> findByIdAndAcademyIdForUpdate(
            @Param("id") UUID id, @Param("academyId") UUID academyId);
}
