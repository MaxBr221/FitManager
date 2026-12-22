package com.fitmanager.workout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fitmanager.academy.Academy;
import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.exercise.Equipment;
import com.fitmanager.exercise.Exercise;
import com.fitmanager.exercise.ExerciseOrigin;
import com.fitmanager.exercise.ExerciseRepository;
import com.fitmanager.exercise.MuscleGroup;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.student.Student;
import com.fitmanager.student.StudentRepository;
import com.fitmanager.support.TestPasswordHashes;
import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class PrescribedExerciseServiceTest {

    private static final UUID ACTOR_USER_ID =
            UUID.fromString("aaaaaaaa-0000-0000-0000-000000000001");
    private static final Instant FIXED_NOW = Instant.parse("2026-12-14T11:35:00Z");

    private final WorkoutPlanRepository workoutPlanRepository = mock(WorkoutPlanRepository.class);
    private final WorkoutDayRepository workoutDayRepository = mock(WorkoutDayRepository.class);
    private final PrescribedExerciseRepository prescribedExerciseRepository =
            mock(PrescribedExerciseRepository.class);
    private final ExerciseRepository exerciseRepository = mock(ExerciseRepository.class);
    private final StudentRepository studentRepository = mock(StudentRepository.class);
    private final UserAcademyMembershipRepository membershipRepository =
            mock(UserAcademyMembershipRepository.class);
    private final Clock clock = Clock.fixed(FIXED_NOW, java.time.ZoneOffset.UTC);
    private final PrescribedExerciseService service =
            new PrescribedExerciseService(
                    workoutPlanRepository,
                    workoutDayRepository,
                    prescribedExerciseRepository,
                    exerciseRepository,
                    studentRepository,
                    membershipRepository,
                    clock);

    @Test
    void listsOrderedExercisesInBatchIncludingArchivedPlanAndDeactivatedExercisesWithoutExposingAcademyId() {
        UUID academyId = UUID.randomUUID();
        AcademyScope professionalScope =
                new AcademyScope(academyId, Set.of(MembershipRole.PROFESSIONAL));
        WorkoutPlan archivedPlan =
                WorkoutPlan.createDraft(
                        academyId,
                        UUID.randomUUID(),
                        ACTOR_USER_ID,
                        null,
                        "Ficha Arquivada",
                        null,
                        null,
                        null,
                        null,
                        FIXED_NOW.minusSeconds(600));
        archivedPlan.archive(FIXED_NOW.minusSeconds(300));
        WorkoutDay day =
                WorkoutDay.create(
                        academyId,
                        archivedPlan.getId(),
                        "A",
                        "Peito",
                        1,
                        null,
                        FIXED_NOW.minusSeconds(500));

        when(workoutPlanRepository.findByIdAndAcademyId(archivedPlan.getId(), academyId))
                .thenReturn(Optional.of(archivedPlan));
        when(workoutDayRepository.findByIdAndWorkoutPlanIdAndAcademyId(
                        day.getId(), archivedPlan.getId(), academyId))
                .thenReturn(Optional.of(day));

        // Divisão vazia retorna [] sem consultar ExerciseRepository
        when(prescribedExerciseRepository.findAllByWorkoutDayIdAndAcademyId(
                        day.getId(), academyId))
                .thenReturn(List.of());
        assertThat(service.list(professionalScope, archivedPlan.getId(), day.getId())).isEmpty();
        verifyNoInteractions(exerciseRepository);

        // Divisão populada carrega exercícios em uma única consulta em lote (inclusive inativos)
        Exercise globalExercise =
                Exercise.createGlobal(
                        "Supino Reto",
                        MuscleGroup.CHEST,
                        Equipment.BARBELL,
                        null,
                        "https://www.youtube.com/embed/rT7DgCr-3pg",
                        FIXED_NOW.minusSeconds(800));
        globalExercise.deactivate(FIXED_NOW.minusSeconds(100));
        Exercise customExercise =
                Exercise.createCustom(
                        academyId,
                        "Crucifixo Máquina Alpha",
                        MuscleGroup.CHEST,
                        Equipment.MACHINE,
                        "Banco regulado",
                        null,
                        FIXED_NOW.minusSeconds(700));

        PrescribedExercise first =
                PrescribedExercise.create(
                        academyId,
                        day.getId(),
                        globalExercise.getId(),
                        1,
                        4,
                        "8-12",
                        new BigDecimal("60.00"),
                        90,
                        "Aquecer antes",
                        FIXED_NOW.minusSeconds(400));
        PrescribedExercise second =
                PrescribedExercise.create(
                        academyId,
                        day.getId(),
                        customExercise.getId(),
                        2,
                        3,
                        "12-15",
                        null,
                        60,
                        null,
                        FIXED_NOW.minusSeconds(350));

        when(prescribedExerciseRepository.findAllByWorkoutDayIdAndAcademyId(
                        day.getId(), academyId))
                .thenReturn(List.of(first, second));
        when(exerciseRepository.findAllReadableByIdInAndAcademyId(
                        Set.of(globalExercise.getId(), customExercise.getId()), academyId))
                .thenReturn(List.of(globalExercise, customExercise));

        List<PrescribedExerciseResponse> listed =
                service.list(professionalScope, archivedPlan.getId(), day.getId());

        assertThat(listed).hasSize(2);
        assertThat(listed.get(0).id()).isEqualTo(first.getId());
        assertThat(listed.get(0).workoutDayId()).isEqualTo(day.getId());
        assertThat(listed.get(0).exerciseId()).isEqualTo(globalExercise.getId());
        assertThat(listed.get(0).position()).isEqualTo(1);
        assertThat(listed.get(0).sets()).isEqualTo(4);
        assertThat(listed.get(0).reps()).isEqualTo("8-12");
        assertThat(listed.get(0).suggestedLoadKg()).isEqualByComparingTo("60.00");
        assertThat(listed.get(0).restSeconds()).isEqualTo(90);
        assertThat(listed.get(0).notes()).isEqualTo("Aquecer antes");
        assertThat(listed.get(0).exercise().id()).isEqualTo(globalExercise.getId());
        assertThat(listed.get(0).exercise().name()).isEqualTo("Supino Reto");
        assertThat(listed.get(0).exercise().origin()).isEqualTo(ExerciseOrigin.GLOBAL);
        assertThat(listed.get(0).exercise().active()).isFalse();
        assertThat(listed.get(0).exercise().videoUrl())
                .isEqualTo("https://www.youtube.com/embed/rT7DgCr-3pg");

        assertThat(listed.get(1).id()).isEqualTo(second.getId());
        assertThat(listed.get(1).position()).isEqualTo(2);
        assertThat(listed.get(1).exercise().origin()).isEqualTo(ExerciseOrigin.CUSTOM);
        assertThat(listed.get(1).exercise().active()).isTrue();
        assertThat(listed.get(1).suggestedLoadKg()).isNull();

        verify(exerciseRepository, times(1))
                .findAllReadableByIdInAndAcademyId(any(), any());
        verify(exerciseRepository, never()).findReadableById(any(), any());

        assertThat(PrescribedExerciseResponse.class.getRecordComponents())
                .extracting(RecordComponent::getName)
                .doesNotContain("academyId");
        assertThat(PrescribedExerciseResponse.ExerciseSummary.class.getRecordComponents())
                .extracting(RecordComponent::getName)
                .doesNotContain("academyId");
    }

    @Test
    void addsSequentialExercisesFromGlobalAndCustomCatalogIncludingRepeatedEntries() {
        Instant initialCreatedAt = FIXED_NOW.minusSeconds(600);
        Academy academy = Academy.create("Academia Alpha", null, null, null, initialCreatedAt);
        UUID academyId = academy.getId();
        AcademyScope professionalScope =
                new AcademyScope(academyId, Set.of(MembershipRole.PROFESSIONAL));

        User pendingUser =
                User.createPendingActivation(
                        "Aluno Pendente", "pendente.pe@fitmanager.com", false, initialCreatedAt);
        UserAcademyMembership membership =
                UserAcademyMembership.grant(
                        pendingUser, academy, MembershipRole.STUDENT, initialCreatedAt);
        Student student =
                Student.register(
                        academyId,
                        membership.getId(),
                        pendingUser.getId(),
                        pendingUser.getName(),
                        pendingUser.getEmail(),
                        null,
                        initialCreatedAt);
        WorkoutPlan draftPlan =
                WorkoutPlan.createDraft(
                        academyId,
                        student.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Hipertrofia",
                        null,
                        null,
                        null,
                        null,
                        initialCreatedAt);
        WorkoutDay day =
                WorkoutDay.create(
                        academyId,
                        draftPlan.getId(),
                        "A",
                        "Superiores",
                        1,
                        null,
                        initialCreatedAt);

        Exercise globalExercise =
                Exercise.createGlobal(
                        "Supino Reto",
                        MuscleGroup.CHEST,
                        Equipment.BARBELL,
                        null,
                        null,
                        initialCreatedAt);
        Exercise customExercise =
                Exercise.createCustom(
                        academyId,
                        "Supino Articulado Alpha",
                        MuscleGroup.CHEST,
                        Equipment.MACHINE,
                        null,
                        null,
                        initialCreatedAt);

        when(workoutPlanRepository.findByIdAndAcademyIdForUpdate(draftPlan.getId(), academyId))
                .thenReturn(Optional.of(draftPlan));
        when(studentRepository.findByIdAndAcademyId(student.getId(), academyId))
                .thenReturn(Optional.of(student));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        membership.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(membership));
        when(workoutDayRepository.findByIdAndWorkoutPlanIdAndAcademyId(
                        day.getId(), draftPlan.getId(), academyId))
                .thenReturn(Optional.of(day));
        when(exerciseRepository.findReadableById(globalExercise.getId(), academyId))
                .thenReturn(Optional.of(globalExercise));
        when(exerciseRepository.findReadableById(customExercise.getId(), academyId))
                .thenReturn(Optional.of(customExercise));
        when(prescribedExerciseRepository.saveAndFlush(any(PrescribedExercise.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        // 1) Adição em ficha DRAFT com exercício global (position = 1)
        when(prescribedExerciseRepository.findAllByWorkoutDayIdAndAcademyId(
                        day.getId(), academyId))
                .thenReturn(List.of());
        PrescribedExerciseResponse firstAdded =
                service.add(
                        professionalScope,
                        draftPlan.getId(),
                        day.getId(),
                        new SavePrescribedExerciseCommand(
                                globalExercise.getId(),
                                4,
                                "  8-12  ",
                                new BigDecimal("50"),
                                90,
                                "  Linha 1\n  Linha 2  "));

        assertThat(firstAdded.id()).isNotNull();
        assertThat(firstAdded.workoutDayId()).isEqualTo(day.getId());
        assertThat(firstAdded.exerciseId()).isEqualTo(globalExercise.getId());
        assertThat(firstAdded.position()).isEqualTo(1);
        assertThat(firstAdded.sets()).isEqualTo(4);
        assertThat(firstAdded.reps()).isEqualTo("8-12");
        assertThat(firstAdded.suggestedLoadKg()).isEqualByComparingTo("50.00");
        assertThat(firstAdded.restSeconds()).isEqualTo(90);
        assertThat(firstAdded.notes()).isEqualTo("Linha 1\n  Linha 2");
        assertThat(firstAdded.exercise().origin()).isEqualTo(ExerciseOrigin.GLOBAL);
        assertThat(firstAdded.createdAt()).isEqualTo(FIXED_NOW);
        assertThat(firstAdded.updatedAt()).isEqualTo(FIXED_NOW);

        // 2) Repetir mesmo exerciseId em ficha RELEASED e também adicionar exercício personalizado (position = 2 e 3)
        draftPlan.release(initialCreatedAt.plusSeconds(30));
        PrescribedExercise existing1 =
                PrescribedExercise.create(
                        academyId,
                        day.getId(),
                        globalExercise.getId(),
                        1,
                        4,
                        "8-12",
                        new BigDecimal("50.00"),
                        90,
                        null,
                        initialCreatedAt);
        when(prescribedExerciseRepository.findAllByWorkoutDayIdAndAcademyId(
                        day.getId(), academyId))
                .thenReturn(List.of(existing1));
        PrescribedExerciseResponse repeatedAdded =
                service.add(
                        professionalScope,
                        draftPlan.getId(),
                        day.getId(),
                        new SavePrescribedExerciseCommand(
                                globalExercise.getId(), 2, "15-20", null, null, "   "));

        assertThat(repeatedAdded.position()).isEqualTo(2);
        assertThat(repeatedAdded.exerciseId()).isEqualTo(globalExercise.getId());
        assertThat(repeatedAdded.suggestedLoadKg()).isNull();
        assertThat(repeatedAdded.restSeconds()).isNull();
        assertThat(repeatedAdded.notes()).isNull();

        PrescribedExercise existing2 =
                PrescribedExercise.create(
                        academyId,
                        day.getId(),
                        globalExercise.getId(),
                        2,
                        2,
                        "15-20",
                        null,
                        null,
                        null,
                        initialCreatedAt);
        when(prescribedExerciseRepository.findAllByWorkoutDayIdAndAcademyId(
                        day.getId(), academyId))
                .thenReturn(List.of(existing1, existing2));
        PrescribedExerciseResponse customAdded =
                service.add(
                        professionalScope,
                        draftPlan.getId(),
                        day.getId(),
                        new SavePrescribedExerciseCommand(
                                customExercise.getId(), 3, "10", new BigDecimal("32.5"), 60, null));

        assertThat(customAdded.position()).isEqualTo(3);
        assertThat(customAdded.exercise().origin()).isEqualTo(ExerciseOrigin.CUSTOM);
        assertThat(customAdded.exercise().name()).isEqualTo("Supino Articulado Alpha");
        assertThat(customAdded.suggestedLoadKg()).isEqualByComparingTo("32.50");
    }

    @Test
    void rejectsAddAndListWhenScopePlanDayExerciseArchivedStudentOrDomainRulesFail() {
        Instant initialCreatedAt = FIXED_NOW.minusSeconds(600);
        Academy academy = Academy.create("Academia Alpha", null, null, null, initialCreatedAt);
        UUID academyId = academy.getId();
        AcademyScope professionalScope =
                new AcademyScope(academyId, Set.of(MembershipRole.PROFESSIONAL));
        AcademyScope studentOnlyScope = new AcademyScope(academyId, Set.of(MembershipRole.STUDENT));
        UUID planId = UUID.randomUUID();
        UUID dayId = UUID.randomUUID();
        UUID exerciseId = UUID.randomUUID();
        SavePrescribedExerciseCommand validCmd =
                new SavePrescribedExerciseCommand(exerciseId, 3, "10", null, null, null);

        // Nulidades de construtor e PrescribedExerciseResponse.from
        assertThatThrownBy(
                        () ->
                                new PrescribedExerciseService(
                                        null,
                                        workoutDayRepository,
                                        prescribedExerciseRepository,
                                        exerciseRepository,
                                        studentRepository,
                                        membershipRepository,
                                        clock))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                new PrescribedExerciseService(
                                        workoutPlanRepository,
                                        null,
                                        prescribedExerciseRepository,
                                        exerciseRepository,
                                        studentRepository,
                                        membershipRepository,
                                        clock))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                new PrescribedExerciseService(
                                        workoutPlanRepository,
                                        workoutDayRepository,
                                        null,
                                        exerciseRepository,
                                        studentRepository,
                                        membershipRepository,
                                        clock))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                new PrescribedExerciseService(
                                        workoutPlanRepository,
                                        workoutDayRepository,
                                        prescribedExerciseRepository,
                                        null,
                                        studentRepository,
                                        membershipRepository,
                                        clock))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                new PrescribedExerciseService(
                                        workoutPlanRepository,
                                        workoutDayRepository,
                                        prescribedExerciseRepository,
                                        exerciseRepository,
                                        null,
                                        membershipRepository,
                                        clock))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                new PrescribedExerciseService(
                                        workoutPlanRepository,
                                        workoutDayRepository,
                                        prescribedExerciseRepository,
                                        exerciseRepository,
                                        studentRepository,
                                        null,
                                        clock))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                new PrescribedExerciseService(
                                        workoutPlanRepository,
                                        workoutDayRepository,
                                        prescribedExerciseRepository,
                                        exerciseRepository,
                                        studentRepository,
                                        membershipRepository,
                                        null))
                .isInstanceOf(NullPointerException.class);
        Exercise sampleExercise =
                Exercise.createGlobal(
                        "Agachamento", MuscleGroup.QUADRICEPS, Equipment.BARBELL, null, null, initialCreatedAt);
        PrescribedExercise samplePe =
                PrescribedExercise.create(
                        academyId, dayId, sampleExercise.getId(), 1, 3, "10", null, null, null, initialCreatedAt);
        assertThatThrownBy(() -> PrescribedExerciseResponse.from(null, sampleExercise))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> PrescribedExerciseResponse.from(samplePe, null))
                .isInstanceOf(NullPointerException.class);

        // Escopo e nulidades
        assertThatThrownBy(() -> service.list(studentOnlyScope, planId, dayId))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.list(null, planId, dayId))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.add(studentOnlyScope, planId, dayId, validCmd))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.add(null, planId, dayId, validCmd))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.list(professionalScope, null, dayId))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.list(professionalScope, planId, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.add(professionalScope, null, dayId, validCmd))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.add(professionalScope, planId, null, validCmd))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.add(professionalScope, planId, dayId, null))
                .isInstanceOf(NullPointerException.class);
        verifyNoInteractions(
                workoutPlanRepository,
                workoutDayRepository,
                prescribedExerciseRepository,
                exerciseRepository);

        // 404 ficha ausente
        when(workoutPlanRepository.findByIdAndAcademyId(planId, academyId))
                .thenReturn(Optional.empty());
        when(workoutPlanRepository.findByIdAndAcademyIdForUpdate(planId, academyId))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.list(professionalScope, planId, dayId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Ficha de treino não encontrada.");
        assertThatThrownBy(() -> service.add(professionalScope, planId, dayId, validCmd))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Ficha de treino não encontrada.");

        // 422 ficha ARCHIVED no POST
        WorkoutPlan archivedPlan =
                WorkoutPlan.createDraft(
                        academyId,
                        UUID.randomUUID(),
                        ACTOR_USER_ID,
                        null,
                        "Arquivada",
                        null,
                        null,
                        null,
                        null,
                        initialCreatedAt);
        archivedPlan.archive(FIXED_NOW.minusSeconds(100));
        when(workoutPlanRepository.findByIdAndAcademyIdForUpdate(archivedPlan.getId(), academyId))
                .thenReturn(Optional.of(archivedPlan));
        assertThatThrownBy(
                        () ->
                                service.add(
                                        professionalScope, archivedPlan.getId(), dayId, validCmd))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Ficha de treino arquivada não pode ser alterada.");

        // Aluno com conta INACTIVE bloqueia POST (422)
        User inactiveUser =
                User.createActive(
                        "Aluno Inativo",
                        "inativo.pe@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        inactiveUser.deactivate();
        UserAcademyMembership inactiveUserMembership =
                UserAcademyMembership.grant(
                        inactiveUser, academy, MembershipRole.STUDENT, initialCreatedAt);
        Student studentOfInactiveUser =
                Student.register(
                        academyId,
                        inactiveUserMembership.getId(),
                        inactiveUser.getId(),
                        inactiveUser.getName(),
                        inactiveUser.getEmail(),
                        null,
                        initialCreatedAt);
        WorkoutPlan planOfInactiveUser =
                WorkoutPlan.createDraft(
                        academyId,
                        studentOfInactiveUser.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Ficha",
                        null,
                        null,
                        null,
                        null,
                        initialCreatedAt);
        when(workoutPlanRepository.findByIdAndAcademyIdForUpdate(
                        planOfInactiveUser.getId(), academyId))
                .thenReturn(Optional.of(planOfInactiveUser));
        when(studentRepository.findByIdAndAcademyId(studentOfInactiveUser.getId(), academyId))
                .thenReturn(Optional.of(studentOfInactiveUser));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        inactiveUserMembership.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(inactiveUserMembership));
        assertThatThrownBy(
                        () ->
                                service.add(
                                        professionalScope,
                                        planOfInactiveUser.getId(),
                                        dayId,
                                        validCmd))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Conta de usuário desativada não permite alterar ficha de treino.");

        // Vínculo inativo e academia desativada também bloqueiam POST (422)
        User activeUser =
                User.createActive(
                        "Aluno Ativo",
                        "ativo.pe@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        UserAcademyMembership deactivatedMembership =
                UserAcademyMembership.grant(
                        activeUser, academy, MembershipRole.STUDENT, initialCreatedAt);
        deactivatedMembership.deactivate(FIXED_NOW.minusSeconds(50));
        Student studentOfInactiveMembership =
                Student.register(
                        academyId,
                        deactivatedMembership.getId(),
                        activeUser.getId(),
                        activeUser.getName(),
                        activeUser.getEmail(),
                        null,
                        initialCreatedAt);
        WorkoutPlan planOfInactiveMembership =
                WorkoutPlan.createDraft(
                        academyId,
                        studentOfInactiveMembership.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Ficha",
                        null,
                        null,
                        null,
                        null,
                        initialCreatedAt);
        when(workoutPlanRepository.findByIdAndAcademyIdForUpdate(
                        planOfInactiveMembership.getId(), academyId))
                .thenReturn(Optional.of(planOfInactiveMembership));
        when(studentRepository.findByIdAndAcademyId(
                        studentOfInactiveMembership.getId(), academyId))
                .thenReturn(Optional.of(studentOfInactiveMembership));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        deactivatedMembership.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(deactivatedMembership));
        assertThatThrownBy(
                        () ->
                                service.add(
                                        professionalScope,
                                        planOfInactiveMembership.getId(),
                                        dayId,
                                        validCmd))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Vínculo de aluno inativo não permite alterar ficha de treino.");

        Academy deactivatedAcademy =
                Academy.create("Academia Desativada", null, null, null, initialCreatedAt);
        deactivatedAcademy.deactivate(FIXED_NOW.minusSeconds(30));
        AcademyScope deactivatedScope =
                new AcademyScope(deactivatedAcademy.getId(), Set.of(MembershipRole.PROFESSIONAL));
        UserAcademyMembership membershipInDeactivatedAcademy =
                UserAcademyMembership.grant(
                        activeUser, deactivatedAcademy, MembershipRole.STUDENT, initialCreatedAt);
        Student studentInDeactivatedAcademy =
                Student.register(
                        deactivatedAcademy.getId(),
                        membershipInDeactivatedAcademy.getId(),
                        activeUser.getId(),
                        activeUser.getName(),
                        activeUser.getEmail(),
                        null,
                        initialCreatedAt);
        WorkoutPlan planInDeactivatedAcademy =
                WorkoutPlan.createDraft(
                        deactivatedAcademy.getId(),
                        studentInDeactivatedAcademy.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Ficha Acad Inativa",
                        null,
                        null,
                        null,
                        null,
                        initialCreatedAt);
        when(workoutPlanRepository.findByIdAndAcademyIdForUpdate(
                        planInDeactivatedAcademy.getId(), deactivatedAcademy.getId()))
                .thenReturn(Optional.of(planInDeactivatedAcademy));
        when(studentRepository.findByIdAndAcademyId(
                        studentInDeactivatedAcademy.getId(), deactivatedAcademy.getId()))
                .thenReturn(Optional.of(studentInDeactivatedAcademy));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        membershipInDeactivatedAcademy.getId(),
                        deactivatedAcademy.getId(),
                        MembershipRole.STUDENT))
                .thenReturn(Optional.of(membershipInDeactivatedAcademy));
        assertThatThrownBy(
                        () ->
                                service.add(
                                        deactivatedScope,
                                        planInDeactivatedAcademy.getId(),
                                        dayId,
                                        validCmd))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Academia desativada não permite alterar fichas de treino.");

        // Ficha e aluno ativos para checar divisão inexistente, exercício estrangeiro/inativo e domínio
        UserAcademyMembership activeMembership =
                UserAcademyMembership.grant(
                        activeUser, academy, MembershipRole.STUDENT, initialCreatedAt);
        Student activeStudent =
                Student.register(
                        academyId,
                        activeMembership.getId(),
                        activeUser.getId(),
                        activeUser.getName(),
                        activeUser.getEmail(),
                        null,
                        initialCreatedAt);
        WorkoutPlan activePlan =
                WorkoutPlan.createDraft(
                        academyId,
                        activeStudent.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Ficha Editável",
                        null,
                        null,
                        null,
                        null,
                        initialCreatedAt);
        when(workoutPlanRepository.findByIdAndAcademyId(activePlan.getId(), academyId))
                .thenReturn(Optional.of(activePlan));
        when(workoutPlanRepository.findByIdAndAcademyIdForUpdate(activePlan.getId(), academyId))
                .thenReturn(Optional.of(activePlan));
        when(studentRepository.findByIdAndAcademyId(activeStudent.getId(), academyId))
                .thenReturn(Optional.of(activeStudent));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        activeMembership.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(activeMembership));

        // 404 divisão ausente ou de outra ficha
        when(workoutDayRepository.findByIdAndWorkoutPlanIdAndAcademyId(
                        dayId, activePlan.getId(), academyId))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.list(professionalScope, activePlan.getId(), dayId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Divisão de treino não encontrada.");
        assertThatThrownBy(() -> service.add(professionalScope, activePlan.getId(), dayId, validCmd))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Divisão de treino não encontrada.");

        // Divisão válida: exercício ausente ou de outra academia -> 404
        WorkoutDay day =
                WorkoutDay.create(
                        academyId, activePlan.getId(), "A", "Peito", 1, null, initialCreatedAt);
        when(workoutDayRepository.findByIdAndWorkoutPlanIdAndAcademyId(
                        day.getId(), activePlan.getId(), academyId))
                .thenReturn(Optional.of(day));
        when(exerciseRepository.findReadableById(exerciseId, academyId)).thenReturn(Optional.empty());
        assertThatThrownBy(
                        () -> service.add(professionalScope, activePlan.getId(), day.getId(), validCmd))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Exercício não encontrado.");

        // Exercício desativado -> 422
        Exercise inactiveExercise =
                Exercise.createCustom(
                        academyId,
                        "Remada Desativada",
                        MuscleGroup.BACK,
                        Equipment.CABLE,
                        null,
                        null,
                        initialCreatedAt);
        inactiveExercise.deactivate(FIXED_NOW.minusSeconds(10));
        when(exerciseRepository.findReadableById(inactiveExercise.getId(), academyId))
                .thenReturn(Optional.of(inactiveExercise));
        assertThatThrownBy(
                        () ->
                                service.add(
                                        professionalScope,
                                        activePlan.getId(),
                                        day.getId(),
                                        new SavePrescribedExerciseCommand(
                                                inactiveExercise.getId(),
                                                3,
                                                "10",
                                                null,
                                                null,
                                                null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Exercício desativado não pode ser adicionado à divisão de treino.");

        // Erros de domínio (422) sem persistir
        Exercise activeExercise =
                Exercise.createGlobal(
                        "Agachamento",
                        MuscleGroup.QUADRICEPS,
                        Equipment.BARBELL,
                        null,
                        null,
                        initialCreatedAt);
        when(exerciseRepository.findReadableById(activeExercise.getId(), academyId))
                .thenReturn(Optional.of(activeExercise));
        when(prescribedExerciseRepository.findAllByWorkoutDayIdAndAcademyId(day.getId(), academyId))
                .thenReturn(List.of());

        assertThatThrownBy(
                        () ->
                                service.add(
                                        professionalScope,
                                        activePlan.getId(),
                                        day.getId(),
                                        new SavePrescribedExerciseCommand(
                                                activeExercise.getId(), 0, "10", null, null, null)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                service.add(
                                        professionalScope,
                                        activePlan.getId(),
                                        day.getId(),
                                        new SavePrescribedExerciseCommand(
                                                activeExercise.getId(),
                                                3,
                                                "10\n12",
                                                null,
                                                null,
                                                null)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                service.add(
                                        professionalScope,
                                        activePlan.getId(),
                                        day.getId(),
                                        new SavePrescribedExerciseCommand(
                                                activeExercise.getId(),
                                                3,
                                                "10",
                                                new BigDecimal("10.123"),
                                                null,
                                                null)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                service.add(
                                        professionalScope,
                                        activePlan.getId(),
                                        day.getId(),
                                        new SavePrescribedExerciseCommand(
                                                activeExercise.getId(), 3, "10", null, 601, null)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                service.add(
                                        professionalScope,
                                        activePlan.getId(),
                                        day.getId(),
                                        new SavePrescribedExerciseCommand(
                                                activeExercise.getId(),
                                                3,
                                                "10",
                                                null,
                                                null,
                                                "Obs\u0000")))
                .isInstanceOf(BusinessRuleException.class);

        verify(prescribedExerciseRepository, never()).saveAndFlush(any());
    }

    @Test
    void getsUpdatesAndRepositionsPrescribedExercisePreservingSameInactiveExerciseAndValidations() {
        Instant initialCreatedAt = FIXED_NOW.minusSeconds(600);
        Academy academy = Academy.create("Academia Alpha", null, null, null, initialCreatedAt);
        UUID academyId = academy.getId();
        AcademyScope professionalScope =
                new AcademyScope(academyId, Set.of(MembershipRole.PROFESSIONAL));
        AcademyScope studentScope = new AcademyScope(academyId, Set.of(MembershipRole.STUDENT));

        User studentUser =
                User.createActive(
                        "Aluno Alpha",
                        "aluno.update.pe@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        UserAcademyMembership membership =
                UserAcademyMembership.grant(
                        studentUser, academy, MembershipRole.STUDENT, initialCreatedAt);
        Student student =
                Student.register(
                        academyId,
                        membership.getId(),
                        studentUser.getId(),
                        studentUser.getName(),
                        studentUser.getEmail(),
                        null,
                        initialCreatedAt);
        WorkoutPlan plan =
                WorkoutPlan.createDraft(
                        academyId,
                        student.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Hipertrofia Push/Pull",
                        null,
                        null,
                        null,
                        null,
                        initialCreatedAt);
        plan.release(initialCreatedAt.plusSeconds(30));
        WorkoutDay day =
                WorkoutDay.create(
                        academyId,
                        plan.getId(),
                        "A",
                        "Empurrar",
                        1,
                        null,
                        initialCreatedAt);

        Exercise activeGlobal =
                Exercise.createGlobal(
                        "Supino Reto",
                        MuscleGroup.CHEST,
                        Equipment.BARBELL,
                        null,
                        null,
                        initialCreatedAt);
        Exercise customActive =
                Exercise.createCustom(
                        academyId,
                        "Supino Inclinado Máquina",
                        MuscleGroup.CHEST,
                        Equipment.MACHINE,
                        null,
                        null,
                        initialCreatedAt);
        Exercise deactivatedAlreadyLinked =
                Exercise.createCustom(
                        academyId,
                        "Crossover Antigo",
                        MuscleGroup.CHEST,
                        Equipment.CABLE,
                        null,
                        null,
                        initialCreatedAt);
        deactivatedAlreadyLinked.deactivate(initialCreatedAt.plusSeconds(40));
        Exercise otherInactive =
                Exercise.createGlobal(
                        "Desenvolvimento Arquivado",
                        MuscleGroup.SHOULDERS,
                        Equipment.DUMBBELL,
                        null,
                        null,
                        initialCreatedAt);
        otherInactive.deactivate(initialCreatedAt.plusSeconds(40));

        PrescribedExercise item1 =
                PrescribedExercise.create(
                        academyId,
                        day.getId(),
                        activeGlobal.getId(),
                        1,
                        4,
                        "8-10",
                        new BigDecimal("60.00"),
                        90,
                        "Cadência controlada",
                        initialCreatedAt);
        PrescribedExercise item2 =
                PrescribedExercise.create(
                        academyId,
                        day.getId(),
                        deactivatedAlreadyLinked.getId(),
                        2,
                        3,
                        "12",
                        new BigDecimal("25.00"),
                        60,
                        "Pico de contração",
                        initialCreatedAt);

        when(workoutPlanRepository.findByIdAndAcademyId(plan.getId(), academyId))
                .thenReturn(Optional.of(plan));
        when(workoutPlanRepository.findByIdAndAcademyIdForUpdate(plan.getId(), academyId))
                .thenReturn(Optional.of(plan));
        when(studentRepository.findByIdAndAcademyId(student.getId(), academyId))
                .thenReturn(Optional.of(student));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        membership.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(membership));
        when(workoutDayRepository.findByIdAndWorkoutPlanIdAndAcademyId(
                        day.getId(), plan.getId(), academyId))
                .thenReturn(Optional.of(day));
        when(prescribedExerciseRepository.findByIdAndWorkoutDayIdAndAcademyId(
                        item1.getId(), day.getId(), academyId))
                .thenReturn(Optional.of(item1));
        when(prescribedExerciseRepository.findByIdAndWorkoutDayIdAndAcademyId(
                        item2.getId(), day.getId(), academyId))
                .thenReturn(Optional.of(item2));
        when(exerciseRepository.findReadableById(activeGlobal.getId(), academyId))
                .thenReturn(Optional.of(activeGlobal));
        when(exerciseRepository.findReadableById(customActive.getId(), academyId))
                .thenReturn(Optional.of(customActive));
        when(exerciseRepository.findReadableById(deactivatedAlreadyLinked.getId(), academyId))
                .thenReturn(Optional.of(deactivatedAlreadyLinked));
        when(exerciseRepository.findReadableById(otherInactive.getId(), academyId))
                .thenReturn(Optional.of(otherInactive));
        when(prescribedExerciseRepository.saveAndFlush(any(PrescribedExercise.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(prescribedExerciseRepository.saveAllAndFlush(any()))
                .thenAnswer(inv -> inv.getArgument(0));

        // 1) Consulta unitária preservando exercício desativado e sem expor academyId
        PrescribedExerciseResponse single =
                service.getById(professionalScope, plan.getId(), day.getId(), item2.getId());
        assertThat(single.id()).isEqualTo(item2.getId());
        assertThat(single.position()).isEqualTo(2);
        assertThat(single.exercise().id()).isEqualTo(deactivatedAlreadyLinked.getId());
        assertThat(single.exercise().active()).isFalse();

        // 2) Inserção na posição 1 desloca [item1, item2] -> [inserted(1), item1(2), item2(3)]
        when(prescribedExerciseRepository.findAllByWorkoutDayIdAndAcademyId(day.getId(), academyId))
                .thenReturn(List.of(item1, item2));
        PrescribedExerciseResponse insertedFirst =
                service.add(
                        professionalScope,
                        plan.getId(),
                        day.getId(),
                        new SavePrescribedExerciseCommand(
                                customActive.getId(), 1, 3, "15", null, 45, "Aquecimento"));
        assertThat(insertedFirst.position()).isEqualTo(1);
        assertThat(item1.getPosition()).isEqualTo(2);
        assertThat(item2.getPosition()).isEqualTo(3);

        // 3) Rejeita adição com position > size + 1 (422) sem alterar irmãos
        assertThatThrownBy(
                        () ->
                                service.add(
                                        professionalScope,
                                        plan.getId(),
                                        day.getId(),
                                        new SavePrescribedExerciseCommand(
                                                customActive.getId(),
                                                4,
                                                3,
                                                "10",
                                                null,
                                                null,
                                                null)))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(item1.getPosition()).isEqualTo(2);
        assertThat(item2.getPosition()).isEqualTo(3);

        // 4) Atualiza parâmetros mantendo position quando position = null e mantendo mesmo exercício desativado
        PrescribedExerciseResponse updatedSamePosInactive =
                service.update(
                        professionalScope,
                        plan.getId(),
                        day.getId(),
                        item2.getId(),
                        new SavePrescribedExerciseCommand(
                                deactivatedAlreadyLinked.getId(),
                                null,
                                5,
                                "  10-12  ",
                                null,
                                null,
                                "   "));
        assertThat(updatedSamePosInactive.position()).isEqualTo(3);
        assertThat(updatedSamePosInactive.sets()).isEqualTo(5);
        assertThat(updatedSamePosInactive.reps()).isEqualTo("10-12");
        assertThat(updatedSamePosInactive.suggestedLoadKg()).isNull();
        assertThat(updatedSamePosInactive.restSeconds()).isNull();
        assertThat(updatedSamePosInactive.notes()).isNull();
        assertThat(updatedSamePosInactive.exercise().active()).isFalse();

        // 5) Move item2 da posição 3 -> 1 deslocando os irmãos continuamente (1..3) e trocando para exercício ativo
        PrescribedExercise itemInserted =
                PrescribedExercise.create(
                        academyId,
                        day.getId(),
                        customActive.getId(),
                        1,
                        3,
                        "15",
                        null,
                        45,
                        "Aquecimento",
                        initialCreatedAt);
        when(prescribedExerciseRepository.findAllByWorkoutDayIdAndAcademyId(day.getId(), academyId))
                .thenReturn(List.of(itemInserted, item1, item2));

        PrescribedExerciseResponse movedAndSwapped =
                service.update(
                        professionalScope,
                        plan.getId(),
                        day.getId(),
                        item2.getId(),
                        new SavePrescribedExerciseCommand(
                                customActive.getId(),
                                1,
                                4,
                                "8-12",
                                new BigDecimal("45.5"),
                                90,
                                "  Foco excêntrico  "));
        assertThat(movedAndSwapped.position()).isEqualTo(1);
        assertThat(movedAndSwapped.exerciseId()).isEqualTo(customActive.getId());
        assertThat(movedAndSwapped.suggestedLoadKg()).isEqualByComparingTo("45.50");
        assertThat(movedAndSwapped.notes()).isEqualTo("Foco excêntrico");
        assertThat(item2.getPosition()).isEqualTo(1);
        assertThat(itemInserted.getPosition()).isEqualTo(2);
        assertThat(item1.getPosition()).isEqualTo(3);

        // 6) Trocar para OUTRO exercício desativado é bloqueado (422) e position > size é bloqueado (422)
        assertThatThrownBy(
                        () ->
                                service.update(
                                        professionalScope,
                                        plan.getId(),
                                        day.getId(),
                                        item1.getId(),
                                        new SavePrescribedExerciseCommand(
                                                otherInactive.getId(), null, 3, "10", null, null, null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Exercício desativado não pode ser vinculado à divisão de treino.");
        assertThatThrownBy(
                        () ->
                                service.update(
                                        professionalScope,
                                        plan.getId(),
                                        day.getId(),
                                        item1.getId(),
                                        new SavePrescribedExerciseCommand(
                                                activeGlobal.getId(), 4, 3, "10", null, null, null)))
                .isInstanceOf(BusinessRuleException.class);

        // 7) Escopo, 404 anti-enumeração e nulidades em getById/update
        assertThatThrownBy(() -> service.getById(studentScope, plan.getId(), day.getId(), item1.getId()))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(
                        () ->
                                service.update(
                                        studentScope,
                                        plan.getId(),
                                        day.getId(),
                                        item1.getId(),
                                        new SavePrescribedExerciseCommand(
                                                activeGlobal.getId(), null, 3, "10", null, null, null)))
                .isInstanceOf(ForbiddenException.class);

        UUID unknownPeId = UUID.randomUUID();
        when(prescribedExerciseRepository.findByIdAndWorkoutDayIdAndAcademyId(
                        unknownPeId, day.getId(), academyId))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getById(professionalScope, plan.getId(), day.getId(), unknownPeId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Exercício prescrito não encontrado.");
        assertThatThrownBy(
                        () ->
                                service.update(
                                        professionalScope,
                                        plan.getId(),
                                        day.getId(),
                                        unknownPeId,
                                        new SavePrescribedExerciseCommand(
                                                activeGlobal.getId(), null, 3, "10", null, null, null)))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Exercício prescrito não encontrado.");

        assertThatThrownBy(() -> service.getById(professionalScope, plan.getId(), day.getId(), null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                service.update(
                                        professionalScope,
                                        plan.getId(),
                                        day.getId(),
                                        item1.getId(),
                                        null))
                .isInstanceOf(NullPointerException.class);

        // Ficha ARCHIVED permite getById, mas bloqueia update (422)
        plan.archive(FIXED_NOW.plusSeconds(10));
        assertThat(service.getById(professionalScope, plan.getId(), day.getId(), item1.getId()).id())
                .isEqualTo(item1.getId());
        assertThatThrownBy(
                        () ->
                                service.update(
                                        professionalScope,
                                        plan.getId(),
                                        day.getId(),
                                        item1.getId(),
                                        new SavePrescribedExerciseCommand(
                                                activeGlobal.getId(), null, 3, "10", null, null, null)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void reordersMovesAcrossDaysAndDeletesPrescribedExercisesEnforcingRules() {
        Instant initialCreatedAt = FIXED_NOW.minusSeconds(600);
        Academy academy = Academy.create("Academia Alpha", null, null, null, initialCreatedAt);
        UUID academyId = academy.getId();
        AcademyScope professionalScope =
                new AcademyScope(academyId, Set.of(MembershipRole.PROFESSIONAL));
        AcademyScope studentScope = new AcademyScope(academyId, Set.of(MembershipRole.STUDENT));

        User studentUser =
                User.createActive(
                        "Aluno Reorg",
                        "aluno.reorg.pe@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        UserAcademyMembership membership =
                UserAcademyMembership.grant(
                        studentUser, academy, MembershipRole.STUDENT, initialCreatedAt);
        Student student =
                Student.register(
                        academyId,
                        membership.getId(),
                        studentUser.getId(),
                        studentUser.getName(),
                        studentUser.getEmail(),
                        null,
                        initialCreatedAt);
        WorkoutPlan plan =
                WorkoutPlan.createDraft(
                        academyId,
                        student.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Hipertrofia AB",
                        null,
                        null,
                        null,
                        null,
                        initialCreatedAt);
        WorkoutDay dayA =
                WorkoutDay.create(
                        academyId, plan.getId(), "A", "Peito", 1, null, initialCreatedAt);
        WorkoutDay dayB =
                WorkoutDay.create(
                        academyId, plan.getId(), "B", "Costas", 2, null, initialCreatedAt);

        Exercise activeGlobal =
                Exercise.createGlobal(
                        "Supino Reto",
                        MuscleGroup.CHEST,
                        Equipment.BARBELL,
                        null,
                        null,
                        initialCreatedAt);
        Exercise inactiveCustom =
                Exercise.createCustom(
                        academyId,
                        "Crucifixo Antigo",
                        MuscleGroup.CHEST,
                        Equipment.MACHINE,
                        null,
                        null,
                        initialCreatedAt);
        inactiveCustom.deactivate(initialCreatedAt.plusSeconds(30));

        PrescribedExercise a1 =
                PrescribedExercise.create(
                        academyId, dayA.getId(), activeGlobal.getId(), 1, 4, "8", null, 90, null, initialCreatedAt);
        PrescribedExercise a2 =
                PrescribedExercise.create(
                        academyId, dayA.getId(), inactiveCustom.getId(), 2, 3, "12", null, 60, null, initialCreatedAt);
        PrescribedExercise a3 =
                PrescribedExercise.create(
                        academyId, dayA.getId(), activeGlobal.getId(), 3, 3, "15", null, 45, null, initialCreatedAt);
        PrescribedExercise b1 =
                PrescribedExercise.create(
                        academyId, dayB.getId(), activeGlobal.getId(), 1, 4, "10", null, 90, null, initialCreatedAt);

        when(workoutPlanRepository.findByIdAndAcademyIdForUpdate(plan.getId(), academyId))
                .thenReturn(Optional.of(plan));
        when(studentRepository.findByIdAndAcademyId(student.getId(), academyId))
                .thenReturn(Optional.of(student));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        membership.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(membership));
        when(workoutDayRepository.findByIdAndWorkoutPlanIdAndAcademyId(
                        dayA.getId(), plan.getId(), academyId))
                .thenReturn(Optional.of(dayA));
        when(workoutDayRepository.findByIdAndWorkoutPlanIdAndAcademyId(
                        dayB.getId(), plan.getId(), academyId))
                .thenReturn(Optional.of(dayB));
        when(prescribedExerciseRepository.findByIdAndWorkoutDayIdAndAcademyId(
                        a1.getId(), dayA.getId(), academyId))
                .thenReturn(Optional.of(a1));
        when(prescribedExerciseRepository.findByIdAndWorkoutDayIdAndAcademyId(
                        a2.getId(), dayA.getId(), academyId))
                .thenReturn(Optional.of(a2));
        when(prescribedExerciseRepository.findByIdAndWorkoutDayIdAndAcademyId(
                        a3.getId(), dayA.getId(), academyId))
                .thenReturn(Optional.of(a3));
        when(exerciseRepository.findReadableById(activeGlobal.getId(), academyId))
                .thenReturn(Optional.of(activeGlobal));
        when(exerciseRepository.findReadableById(inactiveCustom.getId(), academyId))
                .thenReturn(Optional.of(inactiveCustom));
        when(exerciseRepository.findAllReadableByIdInAndAcademyId(
                        Set.of(activeGlobal.getId(), inactiveCustom.getId()), academyId))
                .thenReturn(List.of(activeGlobal, inactiveCustom));
        when(exerciseRepository.findAllReadableByIdInAndAcademyId(
                        Set.of(activeGlobal.getId()), academyId))
                .thenReturn(List.of(activeGlobal));
        when(prescribedExerciseRepository.saveAllAndFlush(any()))
                .thenAnswer(inv -> inv.getArgument(0));
        when(prescribedExerciseRepository.saveAndFlush(any(PrescribedExercise.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        // 1) Reordenação em lote (preserva exercício inativo sem N+1)
        when(prescribedExerciseRepository.findAllByWorkoutDayIdAndAcademyId(dayA.getId(), academyId))
                .thenReturn(List.of(a1, a2, a3));
        List<PrescribedExerciseResponse> reordered =
                service.reorder(
                        professionalScope,
                        plan.getId(),
                        dayA.getId(),
                        new ReorderPrescribedExercisesCommand(
                                List.of(a3.getId(), a1.getId(), a2.getId())));
        assertThat(reordered)
                .extracting(PrescribedExerciseResponse::id, PrescribedExerciseResponse::position)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(a3.getId(), 1),
                        org.assertj.core.groups.Tuple.tuple(a1.getId(), 2),
                        org.assertj.core.groups.Tuple.tuple(a2.getId(), 3));
        assertThat(reordered.get(2).exercise().active()).isFalse();

        // Rejeições 422 no reorder (vazia, nula, elemento nulo, duplicata, falta/estrangeiro)
        assertThatThrownBy(
                        () ->
                                service.reorder(
                                        professionalScope,
                                        plan.getId(),
                                        dayA.getId(),
                                        new ReorderPrescribedExercisesCommand(List.of())))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                service.reorder(
                                        professionalScope,
                                        plan.getId(),
                                        dayA.getId(),
                                        new ReorderPrescribedExercisesCommand(
                                                Arrays.asList(a1.getId(), null))))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                service.reorder(
                                        professionalScope,
                                        plan.getId(),
                                        dayA.getId(),
                                        new ReorderPrescribedExercisesCommand(
                                                List.of(a1.getId(), a1.getId(), a2.getId()))))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                service.reorder(
                                        professionalScope,
                                        plan.getId(),
                                        dayA.getId(),
                                        new ReorderPrescribedExercisesCommand(
                                                List.of(a1.getId(), a2.getId()))))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                service.reorder(
                                        professionalScope,
                                        plan.getId(),
                                        dayA.getId(),
                                        new ReorderPrescribedExercisesCommand(
                                                List.of(a1.getId(), a2.getId(), b1.getId()))))
                .isInstanceOf(BusinessRuleException.class);

        // 2) Move na mesma divisão: idempotente (null e mesma posição explícita) e reposicionamento (position=1)
        when(prescribedExerciseRepository.findAllByWorkoutDayIdAndAcademyId(dayA.getId(), academyId))
                .thenReturn(List.of(a3, a1, a2));
        PrescribedExerciseResponse idempotentSameDay =
                service.move(
                        professionalScope,
                        plan.getId(),
                        dayA.getId(),
                        a2.getId(),
                        new MovePrescribedExerciseCommand(dayA.getId(), null));
        assertThat(idempotentSameDay.workoutDayId()).isEqualTo(dayA.getId());
        assertThat(idempotentSameDay.position()).isEqualTo(3);

        PrescribedExerciseResponse idempotentExplicitSamePos =
                service.move(
                        professionalScope,
                        plan.getId(),
                        dayA.getId(),
                        a2.getId(),
                        new MovePrescribedExerciseCommand(dayA.getId(), 3));
        assertThat(idempotentExplicitSamePos.workoutDayId()).isEqualTo(dayA.getId());
        assertThat(idempotentExplicitSamePos.position()).isEqualTo(3);

        PrescribedExerciseResponse repositionedSameDay =
                service.move(
                        professionalScope,
                        plan.getId(),
                        dayA.getId(),
                        a2.getId(),
                        new MovePrescribedExerciseCommand(dayA.getId(), 1));
        assertThat(repositionedSameDay.workoutDayId()).isEqualTo(dayA.getId());
        assertThat(repositionedSameDay.position()).isEqualTo(1);
        assertThat(a3.getPosition()).isEqualTo(2);
        assertThat(a1.getPosition()).isEqualTo(3);

        // 3) Move entre divisões (dayA -> dayB) com position = 1 deslocando b1 -> 2 e recompactando dayA ([a3(1), a1(2)])
        when(prescribedExerciseRepository.findAllByWorkoutDayIdAndAcademyId(dayA.getId(), academyId))
                .thenReturn(List.of(a2, a3, a1));
        when(prescribedExerciseRepository.findAllByWorkoutDayIdAndAcademyId(dayB.getId(), academyId))
                .thenReturn(List.of(b1));

        PrescribedExerciseResponse movedToDayB =
                service.move(
                        professionalScope,
                        plan.getId(),
                        dayA.getId(),
                        a2.getId(),
                        new MovePrescribedExerciseCommand(dayB.getId(), 1));
        assertThat(movedToDayB.workoutDayId()).isEqualTo(dayB.getId());
        assertThat(movedToDayB.position()).isEqualTo(1);
        assertThat(movedToDayB.exercise().active()).isFalse();
        assertThat(b1.getPosition()).isEqualTo(2);
        assertThat(a3.getPosition()).isEqualTo(1);
        assertThat(a1.getPosition()).isEqualTo(2);

        // Move append (position = null) de dayA -> dayB vai para posição 3 em dayB e deixa [a1(1)] em dayA
        when(prescribedExerciseRepository.findAllByWorkoutDayIdAndAcademyId(dayA.getId(), academyId))
                .thenReturn(List.of(a3, a1));
        when(prescribedExerciseRepository.findAllByWorkoutDayIdAndAcademyId(dayB.getId(), academyId))
                .thenReturn(List.of(a2, b1));
        PrescribedExerciseResponse movedAppend =
                service.move(
                        professionalScope,
                        plan.getId(),
                        dayA.getId(),
                        a3.getId(),
                        new MovePrescribedExerciseCommand(dayB.getId(), null));
        assertThat(movedAppend.workoutDayId()).isEqualTo(dayB.getId());
        assertThat(movedAppend.position()).isEqualTo(3);
        assertThat(a1.getPosition()).isEqualTo(1);

        // Rejeição 422 position fora da faixa no destino e 404 para targetWorkoutDayId estrangeiro
        assertThatThrownBy(
                        () ->
                                service.move(
                                        professionalScope,
                                        plan.getId(),
                                        dayA.getId(),
                                        a1.getId(),
                                        new MovePrescribedExerciseCommand(dayB.getId(), 4)))
                .isInstanceOf(BusinessRuleException.class);
        UUID foreignDayId = UUID.randomUUID();
        when(workoutDayRepository.findByIdAndWorkoutPlanIdAndAcademyId(
                        foreignDayId, plan.getId(), academyId))
                .thenReturn(Optional.empty());
        assertThatThrownBy(
                        () ->
                                service.move(
                                        professionalScope,
                                        plan.getId(),
                                        dayA.getId(),
                                        a1.getId(),
                                        new MovePrescribedExerciseCommand(foreignDayId, null)))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Divisão de treino não encontrada.");

        // 4) Delete remove item e recompacta posições restantes
        PrescribedExercise d1 =
                PrescribedExercise.create(
                        academyId, dayB.getId(), activeGlobal.getId(), 1, 3, "10", null, null, null, initialCreatedAt);
        PrescribedExercise d2 =
                PrescribedExercise.create(
                        academyId, dayB.getId(), activeGlobal.getId(), 2, 3, "10", null, null, null, initialCreatedAt);
        PrescribedExercise d3 =
                PrescribedExercise.create(
                        academyId, dayB.getId(), activeGlobal.getId(), 3, 3, "10", null, null, null, initialCreatedAt);
        when(prescribedExerciseRepository.findByIdAndWorkoutDayIdAndAcademyId(
                        d2.getId(), dayB.getId(), academyId))
                .thenReturn(Optional.of(d2));
        when(prescribedExerciseRepository.findAllByWorkoutDayIdAndAcademyId(dayB.getId(), academyId))
                .thenReturn(List.of(d1, d3));
        service.delete(professionalScope, plan.getId(), dayB.getId(), d2.getId());
        verify(prescribedExerciseRepository).delete(d2);
        verify(prescribedExerciseRepository).flush();
        assertThat(d1.getPosition()).isEqualTo(1);
        assertThat(d3.getPosition()).isEqualTo(2);

        // Escopo, 404, nulidades e ARCHIVED (422)
        assertThatThrownBy(
                        () ->
                                service.reorder(
                                        studentScope,
                                        plan.getId(),
                                        dayA.getId(),
                                        new ReorderPrescribedExercisesCommand(List.of(a1.getId()))))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(
                        () ->
                                service.move(
                                        studentScope,
                                        plan.getId(),
                                        dayA.getId(),
                                        a1.getId(),
                                        new MovePrescribedExerciseCommand(dayB.getId(), null)))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.delete(studentScope, plan.getId(), dayA.getId(), a1.getId()))
                .isInstanceOf(ForbiddenException.class);

        assertThatThrownBy(() -> service.reorder(professionalScope, plan.getId(), dayA.getId(), null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.move(professionalScope, plan.getId(), dayA.getId(), a1.getId(), null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.delete(professionalScope, plan.getId(), dayA.getId(), null))
                .isInstanceOf(NullPointerException.class);

        UUID unknownPeId = UUID.randomUUID();
        when(prescribedExerciseRepository.findByIdAndWorkoutDayIdAndAcademyId(
                        unknownPeId, dayA.getId(), academyId))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.delete(professionalScope, plan.getId(), dayA.getId(), unknownPeId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Exercício prescrito não encontrado.");

        plan.archive(FIXED_NOW.plusSeconds(10));
        assertThatThrownBy(
                        () ->
                                service.reorder(
                                        professionalScope,
                                        plan.getId(),
                                        dayA.getId(),
                                        new ReorderPrescribedExercisesCommand(List.of(a1.getId()))))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                service.move(
                                        professionalScope,
                                        plan.getId(),
                                        dayA.getId(),
                                        a1.getId(),
                                        new MovePrescribedExerciseCommand(dayB.getId(), null)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> service.delete(professionalScope, plan.getId(), dayA.getId(), a1.getId()))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void listsOwnCurrentDayExercisesInBatchAndThrowsNotFoundWhenPlanOrDayIsUnavailable() {
        Instant createdAt = FIXED_NOW.minusSeconds(600);
        Academy academy = Academy.create("Academia Alpha", null, null, null, createdAt);
        UUID academyId = academy.getId();
        AcademyScope studentScope = new AcademyScope(academyId, Set.of(MembershipRole.STUDENT));
        User studentUser =
                User.createActive(
                        "Ana", "ana@fit.com", TestPasswordHashes.VALID_BCRYPT_HASH, false);
        UserAcademyMembership membership =
                UserAcademyMembership.grant(studentUser, academy, MembershipRole.STUDENT, createdAt);
        Student student =
                Student.register(
                        academyId,
                        membership.getId(),
                        studentUser.getId(),
                        studentUser.getName(),
                        studentUser.getEmail(),
                        null,
                        createdAt);

        WorkoutPlan releasedPlan =
                WorkoutPlan.createDraft(
                        academyId,
                        student.getId(),
                        ACTOR_USER_ID,
                        null,
                        "Hipertrofia A",
                        null,
                        null,
                        java.time.LocalDate.of(2026, 12, 1),
                        java.time.LocalDate.of(2027, 1, 31),
                        createdAt);
        releasedPlan.release(FIXED_NOW.minusSeconds(300));
        WorkoutDay day =
                WorkoutDay.create(
                        academyId, releasedPlan.getId(), "A", "Superiores", 1, null, createdAt);
        Exercise exercise =
                Exercise.createGlobal(
                        "Supino Reto",
                        MuscleGroup.CHEST,
                        Equipment.BARBELL,
                        null,
                        null,
                        createdAt);
        PrescribedExercise item =
                PrescribedExercise.create(
                        academyId,
                        day.getId(),
                        exercise.getId(),
                        1,
                        4,
                        "8-10",
                        new BigDecimal("60.00"),
                        90,
                        "Cadência controlada",
                        createdAt);

        when(studentRepository.findByUserIdAndAcademyId(studentUser.getId(), academyId))
                .thenReturn(Optional.of(student));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        membership.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(membership));
        when(workoutPlanRepository.findReleasedByStudentIdAndAcademyId(student.getId(), academyId))
                .thenReturn(Optional.of(releasedPlan));
        when(workoutDayRepository.findByIdAndWorkoutPlanIdAndAcademyId(
                        day.getId(), releasedPlan.getId(), academyId))
                .thenReturn(Optional.of(day));
        when(prescribedExerciseRepository.findAllByWorkoutDayIdAndAcademyId(day.getId(), academyId))
                .thenReturn(List.of(item));
        when(exerciseRepository.findAllReadableByIdInAndAcademyId(
                        Set.of(exercise.getId()), academyId))
                .thenReturn(List.of(exercise));

        List<PrescribedExerciseResponse> responses =
                service.listOwnCurrentDayExercises(studentScope, studentUser.getId(), day.getId());

        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).exercise().name()).isEqualTo("Supino Reto");
        assertThat(responses.get(0).sets()).isEqualTo(4);
        assertThat(responses.get(0).reps()).isEqualTo("8-10");
        assertThat(responses.get(0).suggestedLoadKg()).isEqualByComparingTo("60.00");
        assertThat(responses.get(0).restSeconds()).isEqualTo(90);
        assertThat(responses.get(0).notes()).isEqualTo("Cadência controlada");

        UUID otherDayId = UUID.randomUUID();
        when(workoutDayRepository.findByIdAndWorkoutPlanIdAndAcademyId(
                        otherDayId, releasedPlan.getId(), academyId))
                .thenReturn(Optional.empty());
        assertThatThrownBy(
                        () ->
                                service.listOwnCurrentDayExercises(
                                        studentScope, studentUser.getId(), otherDayId))
                .isInstanceOf(ResourceNotFoundException.class);

        when(workoutPlanRepository.findReleasedByStudentIdAndAcademyId(student.getId(), academyId))
                .thenReturn(Optional.empty());
        assertThatThrownBy(
                        () ->
                                service.listOwnCurrentDayExercises(
                                        studentScope, studentUser.getId(), day.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
