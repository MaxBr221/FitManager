package com.fitmanager.student;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.identity.AccessProvisioningService;
import com.fitmanager.identity.ProvisionAcademyAccessCommand;
import com.fitmanager.identity.ProvisionAccessResult;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserStatus;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Casos de uso de cadastro, consulta, pesquisa paginada e atualização cadastral de alunos dentro do
 * escopo autenticado de uma academia (ALU-01 a ALU-04).
 */
@Service
@Transactional
public class StudentService {

    private final AccessProvisioningService accessProvisioningService;
    private final StudentRepository studentRepository;
    private final UserAcademyMembershipRepository membershipRepository;
    private final Clock clock;

    public StudentService(
            AccessProvisioningService accessProvisioningService,
            StudentRepository studentRepository,
            UserAcademyMembershipRepository membershipRepository,
            Clock clock) {
        this.accessProvisioningService = accessProvisioningService;
        this.studentRepository = studentRepository;
        this.membershipRepository = membershipRepository;
        this.clock = clock;
    }

    public StudentRegistrationResponse register(
            AcademyScope scope, UUID actorUserId, RegisterStudentCommand command) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        Objects.requireNonNull(command, "command não pode ser nulo.");
        requireProfessionalRole(
                scope, "Apenas profissionais ativos da academia podem cadastrar alunos.");

        ProvisionAccessResult provisioning =
                accessProvisioningService.provisionInAcademy(
                        scope,
                        actorUserId,
                        new ProvisionAcademyAccessCommand(
                                command.name(), command.email(), MembershipRole.STUDENT));

        Instant now = Instant.now(clock);
        Student student =
                studentRepository
                        .findByMembershipIdAndAcademyId(
                                provisioning.membershipId(), provisioning.academyId())
                        .map(
                                existing -> {
                                    existing.updateContactDetails(
                                            command.name(), command.email(), command.phone(), now);
                                    return existing;
                                })
                        .orElseGet(
                                () ->
                                        Student.register(
                                                provisioning.academyId(),
                                                provisioning.membershipId(),
                                                provisioning.userId(),
                                                command.name(),
                                                command.email(),
                                                command.phone(),
                                                now));

        return StudentRegistrationResponse.from(studentRepository.save(student), provisioning);
    }

    @Transactional(readOnly = true)
    public StudentPageResponse list(AcademyScope scope, StudentSearchQuery criteria) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        Objects.requireNonNull(criteria, "criteria não pode ser nulo.");
        requireProfessionalRole(
                scope, "Apenas profissionais ativos da academia podem consultar alunos.");
        return StudentPageResponse.from(
                studentRepository.searchResponses(
                        scope.academyId(), MembershipRole.STUDENT, criteria));
    }

    @Transactional(readOnly = true)
    public StudentResponse getById(AcademyScope scope, UUID studentId) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        requireProfessionalRole(
                scope, "Apenas profissionais ativos da academia podem consultar alunos.");
        return studentRepository
                .findResponseByIdAndAcademyIdAndRole(
                        studentId, scope.academyId(), MembershipRole.STUDENT)
                .orElseThrow(() -> new ResourceNotFoundException("Aluno não encontrado."));
    }

    public StudentResponse update(
            AcademyScope scope, UUID studentId, UpdateStudentCommand command) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        Objects.requireNonNull(command, "command não pode ser nulo.");
        requireProfessionalRole(
                scope, "Apenas profissionais ativos da academia podem editar alunos.");

        Student student =
                studentRepository
                        .findByIdAndAcademyId(studentId, scope.academyId())
                        .orElseThrow(() -> new ResourceNotFoundException("Aluno não encontrado."));
        UserAcademyMembership membership =
                membershipRepository
                        .findWithUserAndAcademyByIdAndAcademyIdAndRole(
                                student.getMembershipId(),
                                scope.academyId(),
                                MembershipRole.STUDENT)
                        .orElseThrow(() -> new ResourceNotFoundException("Aluno não encontrado."));

        if (!membership.getAcademy().isActive()) {
            throw new BusinessRuleException("Academia inativa não permite alterar alunos.");
        }
        if (!membership.isActive()) {
            throw new BusinessRuleException("Vínculo de aluno inativo não pode ser editado.");
        }
        if (membership.getUser().getStatus() == UserStatus.INACTIVE) {
            throw new BusinessRuleException("Conta desativada não pode ser editada.");
        }

        student.updateRegistrationDetails(command.name(), command.phone(), Instant.now(clock));
        return StudentResponse.from(studentRepository.save(student), membership);
    }

    private static void requireProfessionalRole(AcademyScope scope, String message) {
        if (!scope.hasRole(MembershipRole.PROFESSIONAL)) {
            throw new ForbiddenException(message);
        }
    }
}
