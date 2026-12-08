package com.fitmanager.student;

import com.fitmanager.common.tenancy.MembershipRole;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;

/** Consultas de leitura projetada e pesquisa paginada de alunos no escopo da academia. */
public interface StudentRepositoryCustom {

    Optional<StudentResponse> findResponseByIdAndAcademyIdAndRole(
            UUID studentId, UUID academyId, MembershipRole role);

    Optional<StudentProfileRow> findProfileByIdAndAcademyIdAndRole(
            UUID studentId, UUID academyId, MembershipRole role);

    Optional<StudentSelfRow> findSelfByUserIdAndAcademyIdAndRole(
            UUID userId, UUID academyId, MembershipRole role);

    Page<StudentResponse> searchResponses(
            UUID academyId, MembershipRole role, StudentSearchQuery criteria);
}
