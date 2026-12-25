package com.fitmanager.assessment;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserStatus;
import com.fitmanager.student.Student;
import com.fitmanager.student.StudentRepository;
import java.util.UUID;

/** Regras compartilhadas de escopo, busca anti-enumeração e elegibilidade para avaliações. */
final class AssessmentAccessSupport {

    static final String STUDENT_NOT_FOUND_MESSAGE = "Aluno não encontrado.";
    static final String ASSESSMENT_NOT_FOUND_MESSAGE = "Avaliação física não encontrada.";

    private AssessmentAccessSupport() {}

    static void requireProfessionalScope(AcademyScope scope) {
        if (scope == null || !scope.hasRole(MembershipRole.PROFESSIONAL)) {
            throw new ForbiddenException(
                    "Apenas profissionais ativos da academia podem gerenciar avaliações físicas.");
        }
    }

    static void requireStudentScope(AcademyScope scope) {
        if (scope == null || !scope.hasRole(MembershipRole.STUDENT)) {
            throw new ForbiddenException(
                    "Apenas alunos ativos da academia podem consultar suas avaliações físicas.");
        }
    }

    static Student findStudentInAcademy(
            StudentRepository studentRepository, UUID studentId, UUID academyId) {
        return studentRepository
                .findByIdAndAcademyId(studentId, academyId)
                .orElseThrow(() -> new ResourceNotFoundException(STUDENT_NOT_FOUND_MESSAGE));
    }

    static Assessment findAssessmentInAcademy(
            AssessmentRepository assessmentRepository, UUID assessmentId, UUID academyId) {
        return assessmentRepository
                .findByIdAndAcademyId(assessmentId, academyId)
                .orElseThrow(() -> new ResourceNotFoundException(ASSESSMENT_NOT_FOUND_MESSAGE));
    }

    static Student validateOwnStudentEligibility(
            StudentRepository studentRepository,
            UserAcademyMembershipRepository membershipRepository,
            UUID academyId,
            UUID userId) {
        Student student =
                studentRepository
                        .findByUserIdAndAcademyId(userId, academyId)
                        .orElseThrow(() -> new ResourceNotFoundException(STUDENT_NOT_FOUND_MESSAGE));
        validateMembershipEligibility(membershipRepository, student, academyId, "consultar");
        return student;
    }

    static void validateEligibleStudentMembership(
            StudentRepository studentRepository,
            UserAcademyMembershipRepository membershipRepository,
            UUID academyId,
            UUID studentId,
            String actionVerb) {
        Student student = findStudentInAcademy(studentRepository, studentId, academyId);
        validateMembershipEligibility(membershipRepository, student, academyId, actionVerb);
    }

    private static void validateMembershipEligibility(
            UserAcademyMembershipRepository membershipRepository,
            Student student,
            UUID academyId,
            String actionVerb) {
        UserAcademyMembership membership =
                membershipRepository
                        .findWithUserAndAcademyByIdAndAcademyIdAndRole(
                                student.getMembershipId(), academyId, MembershipRole.STUDENT)
                        .orElseThrow(() -> new ResourceNotFoundException(STUDENT_NOT_FOUND_MESSAGE));

        if (!membership.isActive()) {
            throw new BusinessRuleException(
                    "Vínculo de aluno inativo não permite " + actionVerb + " avaliação física.");
        }
        if (membership.getUser().getStatus() == UserStatus.INACTIVE) {
            throw new BusinessRuleException(
                    "Conta de usuário desativada não permite "
                            + actionVerb
                            + " avaliação física.");
        }
        if (!membership.getAcademy().isActive()) {
            throw new BusinessRuleException(
                    "Academia desativada não permite " + actionVerb + " avaliações físicas.");
        }
    }
}
