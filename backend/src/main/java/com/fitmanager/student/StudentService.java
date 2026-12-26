package com.fitmanager.student;

import com.fitmanager.academy.AcademyPlanLimitService;
import com.fitmanager.audit.AdministrativeAction;
import com.fitmanager.audit.AdministrativeAuditService;
import com.fitmanager.audit.AuditOrigin;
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
import java.util.function.Consumer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Casos de uso de cadastro, consulta, pesquisa paginada, atualização cadastral, objetivo e
 * contexto de treino, perfil consolidado, autoatendimento do aluno e ciclo de vida de alunos dentro
 * do escopo autenticado de uma academia (ALU-01 a ALU-09).
 */
@Service
@Transactional
public class StudentService {

    private final AccessProvisioningService accessProvisioningService;
    private final StudentRepository studentRepository;
    private final UserAcademyMembershipRepository membershipRepository;
    private final AdministrativeAuditService auditService;
    private final AcademyPlanLimitService planLimitService;
    private final Clock clock;

    public StudentService(
            AccessProvisioningService accessProvisioningService,
            StudentRepository studentRepository,
            UserAcademyMembershipRepository membershipRepository,
            AdministrativeAuditService auditService,
            AcademyPlanLimitService planLimitService,
            Clock clock) {
        this.accessProvisioningService = accessProvisioningService;
        this.studentRepository = studentRepository;
        this.membershipRepository = membershipRepository;
        this.auditService = auditService;
        this.planLimitService = planLimitService;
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

    @Transactional(readOnly = true)
    public StudentProfileResponse getProfile(AcademyScope scope, UUID studentId) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        requireProfessionalRole(
                scope, "Apenas profissionais ativos da academia podem consultar perfil de alunos.");
        return studentRepository
                .findProfileByIdAndAcademyIdAndRole(
                        studentId, scope.academyId(), MembershipRole.STUDENT)
                .map(row -> row.toResponse(Instant.now(clock)))
                .orElseThrow(() -> new ResourceNotFoundException("Aluno não encontrado."));
    }

    @Transactional(readOnly = true)
    public StudentSelfResponse getOwnProfile(UUID userId, AcademyScope scope) {
        Objects.requireNonNull(userId, "userId não pode ser nulo.");
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        requireRole(
                scope,
                MembershipRole.STUDENT,
                "Apenas alunos ativos da academia podem consultar seus próprios dados.");
        return studentRepository
                .findSelfByUserIdAndAcademyIdAndRole(
                        userId, scope.academyId(), MembershipRole.STUDENT)
                .map(row -> row.toResponse(Instant.now(clock)))
                .orElseThrow(() -> new ResourceNotFoundException("Aluno não encontrado."));
    }

    public StudentResponse update(
            AcademyScope scope, UUID studentId, UpdateStudentCommand command) {
        return editStudent(
                scope,
                studentId,
                "Apenas profissionais ativos da academia podem editar alunos.",
                command,
                student ->
                        student.updateRegistrationDetails(
                                command.name(), command.phone(), Instant.now(clock)));
    }

    public StudentResponse updateTrainingGoal(
            AcademyScope scope, UUID studentId, UpdateStudentTrainingGoalCommand command) {
        return editStudent(
                scope,
                studentId,
                "Apenas profissionais ativos da academia podem atualizar objetivo de treino.",
                command,
                student ->
                        student.updateTrainingGoal(command.trainingGoal(), Instant.now(clock)));
    }

    public StudentResponse updateTrainingContext(
            AcademyScope scope, UUID studentId, UpdateStudentTrainingContextCommand command) {
        return editStudent(
                scope,
                studentId,
                "Apenas profissionais ativos da academia podem atualizar contexto de treino.",
                command,
                student ->
                        student.updateTrainingContext(
                                command.experienceLevel(),
                                command.availability(),
                                command.observations(),
                                Instant.now(clock)));
    }

    private StudentResponse editStudent(
            AcademyScope scope,
            UUID studentId,
            String forbiddenMessage,
            Object command,
            Consumer<Student> mutation) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        Objects.requireNonNull(command, "command não pode ser nulo.");
        requireProfessionalRole(scope, forbiddenMessage);

        StudentMembership target =
                requireEditableStudentMembership(scope.academyId(), studentId);
        mutation.accept(target.student());
        return StudentResponse.from(
                studentRepository.save(target.student()), target.membership());
    }

    public StudentResponse deactivate(AcademyScope scope, UUID actorUserId, UUID studentId) {
        return transitionMembership(
                scope,
                actorUserId,
                studentId,
                "Apenas profissionais ativos da academia podem desativar alunos.",
                AdministrativeAction.STUDENT_DEACTIVATED,
                target -> target.membership().deactivate(Instant.now(clock)));
    }

    public StudentResponse reactivate(AcademyScope scope, UUID actorUserId, UUID studentId) {
        return transitionMembership(
                scope,
                actorUserId,
                studentId,
                "Apenas profissionais ativos da academia podem reativar alunos.",
                AdministrativeAction.STUDENT_REACTIVATED,
                target -> {
                    if (target.isUserInactive()) {
                        throw new BusinessRuleException(
                                "Conta desativada não pode ter vínculo de aluno reativado.");
                    }
                    if (!target.membership().isActive()) {
                        planLimitService.checkCanActivateMember(
                                scope.academyId(),
                                MembershipRole.STUDENT,
                                () ->
                                        membershipRepository.countByAcademyIdAndRoleAndActiveTrue(
                                                scope.academyId(), MembershipRole.STUDENT));
                    }
                    target.membership().reactivate(Instant.now(clock));
                });
    }

    private StudentResponse transitionMembership(
            AcademyScope scope,
            UUID actorUserId,
            UUID studentId,
            String forbiddenMessage,
            AdministrativeAction action,
            Consumer<StudentMembership> transition) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        requireProfessionalRole(scope, forbiddenMessage);

        StudentMembership target =
                requireStudentMembershipWithActiveAcademy(scope.academyId(), studentId);
        transition.accept(target);
        auditService.recordMembershipAction(
                actorUserId,
                AuditOrigin.ACADEMY_SCOPE,
                scope.academyId(),
                target.membership().getId(),
                action);
        return StudentResponse.from(target.student(), target.membership());
    }

    private StudentMembership requireEditableStudentMembership(UUID academyId, UUID studentId) {
        StudentMembership target = requireStudentMembershipWithActiveAcademy(academyId, studentId);
        if (!target.membership().isActive()) {
            throw new BusinessRuleException("Vínculo de aluno inativo não pode ser editado.");
        }
        if (target.isUserInactive()) {
            throw new BusinessRuleException("Conta desativada não pode ser editada.");
        }
        return target;
    }

    private StudentMembership requireStudentMembershipWithActiveAcademy(
            UUID academyId, UUID studentId) {
        Student student =
                studentRepository
                        .findByIdAndAcademyId(studentId, academyId)
                        .orElseThrow(() -> new ResourceNotFoundException("Aluno não encontrado."));
        UserAcademyMembership membership =
                membershipRepository
                        .findWithUserAndAcademyByIdAndAcademyIdAndRole(
                                student.getMembershipId(), academyId, MembershipRole.STUDENT)
                        .orElseThrow(() -> new ResourceNotFoundException("Aluno não encontrado."));

        if (!membership.getAcademy().isActive()) {
            throw new BusinessRuleException("Academia inativa não permite alterar alunos.");
        }
        return new StudentMembership(student, membership);
    }

    private record StudentMembership(Student student, UserAcademyMembership membership) {

        boolean isUserInactive() {
            return membership.getUser().getStatus() == UserStatus.INACTIVE;
        }
    }

    private static void requireProfessionalRole(AcademyScope scope, String message) {
        requireRole(scope, MembershipRole.PROFESSIONAL, message);
    }

    private static void requireRole(
            AcademyScope scope, MembershipRole requiredRole, String message) {
        if (!scope.hasRole(requiredRole)) {
            throw new ForbiddenException(message);
        }
    }
}
