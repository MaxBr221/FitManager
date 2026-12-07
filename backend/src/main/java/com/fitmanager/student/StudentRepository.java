package com.fitmanager.student;

import com.fitmanager.common.tenancy.MembershipRole;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Repositório multi-academia para dados cadastrais privados de alunos (ADR-0001). */
public interface StudentRepository extends JpaRepository<Student, UUID> {

    Optional<Student> findByMembershipIdAndAcademyId(UUID membershipId, UUID academyId);

    Optional<Student> findByIdAndAcademyId(UUID id, UUID academyId);

    @Query(
            "SELECT new com.fitmanager.student.StudentResponse("
                    + "s.id, s.membershipId, s.userId, s.academyId, "
                    + "s.name, s.email, s.phone, m.active, u.status, "
                    + "s.createdAt, s.updatedAt, m.deactivatedAt) "
                    + "FROM Student s "
                    + "JOIN UserAcademyMembership m ON m.id = s.membershipId "
                    + "JOIN m.user u "
                    + "WHERE s.academyId = :academyId "
                    + "AND m.academy.id = :academyId "
                    + "AND m.role = :role "
                    + "ORDER BY LOWER(s.name) ASC, s.name ASC, s.id ASC")
    List<StudentResponse> findAllResponsesByAcademyIdAndRoleOrderByName(
            @Param("academyId") UUID academyId, @Param("role") MembershipRole role);

    @Query(
            "SELECT new com.fitmanager.student.StudentResponse("
                    + "s.id, s.membershipId, s.userId, s.academyId, "
                    + "s.name, s.email, s.phone, m.active, u.status, "
                    + "s.createdAt, s.updatedAt, m.deactivatedAt) "
                    + "FROM Student s "
                    + "JOIN UserAcademyMembership m ON m.id = s.membershipId "
                    + "JOIN m.user u "
                    + "WHERE s.id = :studentId "
                    + "AND s.academyId = :academyId "
                    + "AND m.academy.id = :academyId "
                    + "AND m.role = :role")
    Optional<StudentResponse> findResponseByIdAndAcademyIdAndRole(
            @Param("studentId") UUID studentId,
            @Param("academyId") UUID academyId,
            @Param("role") MembershipRole role);
}
