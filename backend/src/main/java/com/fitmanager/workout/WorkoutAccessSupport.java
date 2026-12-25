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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Regras compartilhadas de escopo por papel, busca multi-academia anti-enumeração e elegibilidade
 * do aluno para operações em Fichas de Treino e suas divisões.
 */
final class WorkoutAccessSupport {

    static final String STUDENT_NOT_FOUND_MESSAGE = "Aluno não encontrado.";
    static final String WORKOUT_PLAN_NOT_FOUND_MESSAGE = "Ficha de treino não encontrada.";
    static final String WORKOUT_DAY_NOT_FOUND_MESSAGE = "Divisão de treino não encontrada.";

    private WorkoutAccessSupport() {}

    static void requireProfessionalScope(AcademyScope scope) {
        requireScopeRole(
                scope,
                MembershipRole.PROFESSIONAL,
                "Apenas profissionais ativos da academia podem gerenciar fichas de treino.");
    }

    static void requireStudentScope(AcademyScope scope) {
        requireScopeRole(
                scope,
                MembershipRole.STUDENT,
                "Apenas alunos ativos da academia podem consultar sua ficha atual.");
    }

    private static void requireScopeRole(
            AcademyScope scope, MembershipRole requiredRole, String forbiddenMessage) {
        if (scope == null || !scope.hasRole(requiredRole)) {
            throw new ForbiddenException(forbiddenMessage);
        }
    }

    static WorkoutPlan findEditablePlanForUpdate(
            WorkoutPlanRepository workoutPlanRepository,
            StudentRepository studentRepository,
            UserAcademyMembershipRepository membershipRepository,
            UUID workoutPlanId,
            UUID academyId) {
        WorkoutPlan workoutPlan =
                findPlanInAcademyForUpdate(workoutPlanRepository, workoutPlanId, academyId);
        requireEditablePlanAndStudent(
                workoutPlan, studentRepository, membershipRepository, academyId);
        return workoutPlan;
    }

    static Student requireEditablePlanAndStudent(
            WorkoutPlan workoutPlan,
            StudentRepository studentRepository,
            UserAcademyMembershipRepository membershipRepository,
            UUID academyId) {
        workoutPlan.ensureEditable();
        return validateEligibleStudentMembership(
                studentRepository,
                membershipRepository,
                academyId,
                workoutPlan.getStudentId(),
                StudentPlanAction.UPDATE);
    }

    static WorkoutPlan findPlanInAcademy(
            WorkoutPlanRepository repository, UUID workoutPlanId, UUID academyId) {
        return repository
                .findByIdAndAcademyId(workoutPlanId, academyId)
                .orElseThrow(
                        () -> new ResourceNotFoundException(WORKOUT_PLAN_NOT_FOUND_MESSAGE));
    }

    static WorkoutPlan findPlanInAcademyForUpdate(
            WorkoutPlanRepository repository, UUID workoutPlanId, UUID academyId) {
        return repository
                .findByIdAndAcademyIdForUpdate(workoutPlanId, academyId)
                .orElseThrow(
                        () -> new ResourceNotFoundException(WORKOUT_PLAN_NOT_FOUND_MESSAGE));
    }

    static Student findStudentInAcademy(
            StudentRepository repository, UUID studentId, UUID academyId) {
        return repository
                .findByIdAndAcademyId(studentId, academyId)
                .orElseThrow(() -> new ResourceNotFoundException(STUDENT_NOT_FOUND_MESSAGE));
    }

    static WorkoutDay findDayInPlan(
            WorkoutDayRepository repository,
            UUID workoutDayId,
            UUID workoutPlanId,
            UUID academyId) {
        return repository
                .findByIdAndWorkoutPlanIdAndAcademyId(workoutDayId, workoutPlanId, academyId)
                .orElseThrow(
                        () -> new ResourceNotFoundException(WORKOUT_DAY_NOT_FOUND_MESSAGE));
    }

    static <T> List<T> resolveOrderedPermutation(
            List<UUID> orderedIds,
            Supplier<List<T>> existingSupplier,
            Function<T, UUID> idExtractor,
            String emptyOrNullMessage,
            String duplicateMessage,
            String mismatchMessage) {
        if (orderedIds == null || orderedIds.isEmpty() || orderedIds.stream().anyMatch(Objects::isNull)) {
            throw new BusinessRuleException(emptyOrNullMessage);
        }
        Set<UUID> uniqueIds = new LinkedHashSet<>(orderedIds);
        if (uniqueIds.size() != orderedIds.size()) {
            throw new BusinessRuleException(duplicateMessage);
        }
        List<T> existing = existingSupplier.get();
        Map<UUID, T> existingById =
                existing.stream().collect(Collectors.toMap(idExtractor, Function.identity()));
        if (uniqueIds.size() != existingById.size() || !existingById.keySet().containsAll(uniqueIds)) {
            throw new BusinessRuleException(mismatchMessage);
        }
        return orderedIds.stream().map(existingById::get).toList();
    }

    static Student validateOwnStudentEligibility(
            StudentRepository studentRepository,
            UserAcademyMembershipRepository membershipRepository,
            UUID academyId,
            UUID userId) {
        Student student =
                studentRepository
                        .findByUserIdAndAcademyId(userId, academyId)
                        .orElseThrow(
                                () -> new ResourceNotFoundException(STUDENT_NOT_FOUND_MESSAGE));
        validateStudentMembership(
                membershipRepository, student, academyId, StudentPlanAction.VIEW_OWN, true);
        return student;
    }

    static Student validateEligibleStudentMembership(
            StudentRepository studentRepository,
            UserAcademyMembershipRepository membershipRepository,
            UUID academyId,
            UUID studentId,
            StudentPlanAction action) {
        Student student = findStudentInAcademy(studentRepository, studentId, academyId);
        validateStudentMembership(membershipRepository, student, academyId, action, true);
        return student;
    }

    static Student lockAndValidateEligibleStudentMembership(
            StudentRepository studentRepository,
            UserAcademyMembershipRepository membershipRepository,
            UUID academyId,
            UUID studentId,
            StudentPlanAction action) {
        return lockAndValidateStudentMembership(
                studentRepository, membershipRepository, academyId, studentId, action, true);
    }

    static void lockAndValidateActiveAcademyForStudent(
            StudentRepository studentRepository,
            UserAcademyMembershipRepository membershipRepository,
            UUID academyId,
            UUID studentId,
            StudentPlanAction action) {
        lockAndValidateStudentMembership(
                studentRepository, membershipRepository, academyId, studentId, action, false);
    }

    private static Student lockAndValidateStudentMembership(
            StudentRepository studentRepository,
            UserAcademyMembershipRepository membershipRepository,
            UUID academyId,
            UUID studentId,
            StudentPlanAction action,
            boolean requireActiveStudent) {
        Student student =
                studentRepository
                        .findByIdAndAcademyIdForUpdate(studentId, academyId)
                        .orElseThrow(
                                () -> new ResourceNotFoundException(STUDENT_NOT_FOUND_MESSAGE));
        validateStudentMembership(
                membershipRepository, student, academyId, action, requireActiveStudent);
        return student;
    }

    private static void validateStudentMembership(
            UserAcademyMembershipRepository membershipRepository,
            Student student,
            UUID academyId,
            StudentPlanAction action,
            boolean requireActiveStudent) {
        UserAcademyMembership studentMembership =
                membershipRepository
                        .findWithUserAndAcademyByIdAndAcademyIdAndRole(
                                student.getMembershipId(), academyId, MembershipRole.STUDENT)
                        .orElseThrow(
                                () -> new ResourceNotFoundException(STUDENT_NOT_FOUND_MESSAGE));

        if (requireActiveStudent && !studentMembership.isActive()) {
            throw new BusinessRuleException(action.inactiveMembershipMessage());
        }
        if (requireActiveStudent && studentMembership.getUser().getStatus() == UserStatus.INACTIVE) {
            throw new BusinessRuleException(action.inactiveUserMessage());
        }
        if (!studentMembership.getAcademy().isActive()) {
            throw new BusinessRuleException(action.inactiveAcademyMessage());
        }
    }

    enum StudentPlanAction {
        CREATE("criar"),
        UPDATE("alterar"),
        RELEASE("liberar"),
        ARCHIVE("arquivar"),
        DUPLICATE("duplicar"),
        VIEW_OWN("consultar");

        private final String verb;

        StudentPlanAction(String verb) {
            this.verb = verb;
        }

        private String inactiveMembershipMessage() {
            return "Vínculo de aluno inativo não permite " + verb + " ficha de treino.";
        }

        private String inactiveUserMessage() {
            return "Conta de usuário desativada não permite " + verb + " ficha de treino.";
        }

        private String inactiveAcademyMessage() {
            return "Academia desativada não permite " + verb + " fichas de treino.";
        }
    }
}
