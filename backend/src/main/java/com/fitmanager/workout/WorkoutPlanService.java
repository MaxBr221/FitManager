package com.fitmanager.workout;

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
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Casos de uso de criação e leitura de Fichas de Treino vinculadas a alunos no respectivo {@link
 * AcademyScope} (Recurso Privado de Academia, ADR-0001).
 */
@Service
@Transactional
public class WorkoutPlanService {

    private static final String STUDENT_NOT_FOUND_MESSAGE = "Aluno não encontrado.";
    private static final String WORKOUT_PLAN_NOT_FOUND_MESSAGE = "Ficha de treino não encontrada.";

    private final WorkoutPlanRepository workoutPlanRepository;
    private final StudentRepository studentRepository;
    private final UserAcademyMembershipRepository membershipRepository;
    private final Clock clock;

    public WorkoutPlanService(
            WorkoutPlanRepository workoutPlanRepository,
            StudentRepository studentRepository,
            UserAcademyMembershipRepository membershipRepository,
            Clock clock) {
        this.workoutPlanRepository =
                Objects.requireNonNull(
                        workoutPlanRepository, "workoutPlanRepository não pode ser nulo.");
        this.studentRepository =
                Objects.requireNonNull(studentRepository, "studentRepository não pode ser nulo.");
        this.membershipRepository =
                Objects.requireNonNull(
                        membershipRepository, "membershipRepository não pode ser nulo.");
        this.clock = Objects.requireNonNull(clock, "clock não pode ser nulo.");
    }

    public WorkoutPlanResponse create(
            AcademyScope scope,
            UUID actorUserId,
            UUID studentId,
            CreateWorkoutPlanCommand command) {
        requireProfessionalScope(scope);
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        Objects.requireNonNull(command, "command não pode ser nulo.");

        Student student = findStudentInAcademy(studentId, scope.academyId());
        UserAcademyMembership studentMembership =
                membershipRepository
                        .findWithUserAndAcademyByIdAndAcademyIdAndRole(
                                student.getMembershipId(),
                                scope.academyId(),
                                MembershipRole.STUDENT)
                        .orElseThrow(
                                () -> new ResourceNotFoundException(STUDENT_NOT_FOUND_MESSAGE));

        validateEligibleStudentMembership(studentMembership);

        WorkoutPlan workoutPlan =
                WorkoutPlan.createDraft(
                        scope.academyId(),
                        student.getId(),
                        actorUserId,
                        null,
                        command.title(),
                        command.goal(),
                        command.notes(),
                        command.startsOn(),
                        command.endsOn(),
                        Instant.now(clock));

        return WorkoutPlanResponse.from(workoutPlanRepository.saveAndFlush(workoutPlan));
    }

    @Transactional(readOnly = true)
    public WorkoutPlanResponse getById(AcademyScope scope, UUID workoutPlanId) {
        requireProfessionalScope(scope);
        Objects.requireNonNull(workoutPlanId, "workoutPlanId não pode ser nulo.");
        WorkoutPlan workoutPlan =
                workoutPlanRepository
                        .findByIdAndAcademyId(workoutPlanId, scope.academyId())
                        .orElseThrow(
                                () ->
                                        new ResourceNotFoundException(
                                                WORKOUT_PLAN_NOT_FOUND_MESSAGE));
        return WorkoutPlanResponse.from(workoutPlan);
    }

    @Transactional(readOnly = true)
    public List<WorkoutPlanResponse> listByStudent(AcademyScope scope, UUID studentId) {
        requireProfessionalScope(scope);
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        Student student = findStudentInAcademy(studentId, scope.academyId());
        return workoutPlanRepository
                .findAllByStudentIdAndAcademyIdOrderByCreatedAtDescIdDesc(
                        student.getId(), scope.academyId())
                .stream()
                .map(WorkoutPlanResponse::from)
                .toList();
    }

    private Student findStudentInAcademy(UUID studentId, UUID academyId) {
        return studentRepository
                .findByIdAndAcademyId(studentId, academyId)
                .orElseThrow(() -> new ResourceNotFoundException(STUDENT_NOT_FOUND_MESSAGE));
    }

    private static void validateEligibleStudentMembership(UserAcademyMembership membership) {
        if (!membership.isActive()) {
            throw new BusinessRuleException(
                    "Vínculo de aluno inativo não permite criar ficha de treino.");
        }
        if (membership.getUser().getStatus() == UserStatus.INACTIVE) {
            throw new BusinessRuleException(
                    "Conta de usuário desativada não permite criar ficha de treino.");
        }
        if (!membership.getAcademy().isActive()) {
            throw new BusinessRuleException(
                    "Academia desativada não permite criar fichas de treino.");
        }
    }

    private static void requireProfessionalScope(AcademyScope scope) {
        if (scope == null || !scope.hasRole(MembershipRole.PROFESSIONAL)) {
            throw new ForbiddenException(
                    "Apenas profissionais ativos da academia podem gerenciar fichas de treino.");
        }
    }
}
