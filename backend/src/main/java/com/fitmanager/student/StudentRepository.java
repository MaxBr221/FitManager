package com.fitmanager.student;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Repositório multi-academia para dados cadastrais privados de alunos (ADR-0001). */
public interface StudentRepository
        extends JpaRepository<Student, UUID>, StudentRepositoryCustom {

    Optional<Student> findByMembershipIdAndAcademyId(UUID membershipId, UUID academyId);

    Optional<Student> findByIdAndAcademyId(UUID id, UUID academyId);
}
