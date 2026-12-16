package com.fitmanager.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.academy.Academy;
import com.fitmanager.academy.AcademyRepository;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.exercise.Equipment;
import com.fitmanager.exercise.Exercise;
import com.fitmanager.exercise.ExerciseRepository;
import com.fitmanager.exercise.MuscleGroup;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserRepository;
import com.fitmanager.student.Student;
import com.fitmanager.student.StudentRepository;
import com.fitmanager.support.IntegrationTest;
import com.fitmanager.support.TestDatabaseCleaner;
import com.fitmanager.support.TestPasswordHashes;
import com.fitmanager.workout.PrescribedExercise;
import com.fitmanager.workout.PrescribedExerciseRepository;
import com.fitmanager.workout.WorkoutDay;
import com.fitmanager.workout.WorkoutDayRepository;
import com.fitmanager.workout.WorkoutPlan;
import com.fitmanager.workout.WorkoutPlanRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

@IntegrationTest
class ExecutionSchemaAndRepositoryIntegrationTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-16T18:00:00Z");
    private static final UUID SEEDED_SUPINO_RETO_ID =
            UUID.fromString("10000000-0000-4000-8000-000000000001");

    @Autowired
    private Flyway flyway;

    @Autowired
    private AcademyRepository academyRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserAcademyMembershipRepository membershipRepository;

    @Autowired
    private StudentRepository studentRepository;

    @Autowired
    private ExerciseRepository exerciseRepository;

    @Autowired
    private WorkoutPlanRepository workoutPlanRepository;

    @Autowired
    private WorkoutDayRepository workoutDayRepository;

    @Autowired
    private PrescribedExerciseRepository prescribedExerciseRepository;

    @Autowired
    private WorkoutSessionRepository workoutSessionRepository;

    @Autowired
    private ExecutedExerciseRepository executedExerciseRepository;

    @Autowired
    private ExecutedSetRepository executedSetRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        TestDatabaseCleaner.cleanPreservingSeededStandardLibrary(jdbcTemplate);
    }

    @Test
    void flywayAppliesV13PersistsHierarchyWithSnapshotAndEnforcesMultiAcademyLookups() {
        assertThat(flyway.info().applied())
                .extracting(m -> m.getVersion().getVersion())
                .contains("13");

        Academy academyA = academyRepository.saveAndFlush(Academy.create("Academia Alfa"));
        Academy academyB = academyRepository.saveAndFlush(Academy.create("Academia Beta"));

        User creator = createUser("prof-evo01@fitmanager.local");
        Student studentA = createStudent(academyA, "aluno-a@fitmanager.local", "Aluno A");
        Student studentB = createStudent(academyB, "aluno-b@fitmanager.local", "Aluno B");

        Exercise customA =
                exerciseRepository.saveAndFlush(
                        Exercise.createCustom(
                                academyA.getId(),
                                "Remada Unilateral Evo",
                                MuscleGroup.BACK,
                                Equipment.DUMBBELL,
                                null,
                                null,
                                FIXED_NOW));

        WorkoutPlan planA =
                WorkoutPlan.createDraft(
                        academyA.getId(),
                        studentA.getId(),
                        creator.getId(),
                        null,
                        "Hipertrofia A",
                        "Força e volume",
                        null,
                        null,
                        null,
                        FIXED_NOW);
        planA.release(FIXED_NOW);
        workoutPlanRepository.saveAndFlush(planA);

        WorkoutDay dayA =
                workoutDayRepository.saveAndFlush(
                        WorkoutDay.create(
                                academyA.getId(),
                                planA.getId(),
                                "A",
                                "Peito e Costas",
                                1,
                                null,
                                FIXED_NOW));

        PrescribedExercise prescribedA1 =
                prescribedExerciseRepository.saveAndFlush(
                        PrescribedExercise.create(
                                academyA.getId(),
                                dayA.getId(),
                                SEEDED_SUPINO_RETO_ID,
                                1,
                                4,
                                "8-12",
                                new BigDecimal("70.00"),
                                90,
                                "Barra livre.",
                                FIXED_NOW));

        WorkoutSession completedPrior =
                WorkoutSession.start(
                        academyA.getId(),
                        studentA.getId(),
                        planA.getId(),
                        dayA.getId(),
                        "Sessão anterior",
                        FIXED_NOW.minusSeconds(7200));
        completedPrior.complete(FIXED_NOW.minusSeconds(3600));
        workoutSessionRepository.saveAndFlush(completedPrior);

        WorkoutSession cancelledPrior =
                WorkoutSession.start(
                        academyA.getId(),
                        studentA.getId(),
                        planA.getId(),
                        dayA.getId(),
                        "Sessão cancelada",
                        FIXED_NOW.minusSeconds(1800));
        cancelledPrior.cancel(FIXED_NOW.minusSeconds(1200));
        workoutSessionRepository.saveAndFlush(cancelledPrior);

        WorkoutSession activeSessionA =
                workoutSessionRepository.saveAndFlush(
                        WorkoutSession.start(
                                academyA.getId(),
                                studentA.getId(),
                                planA.getId(),
                                dayA.getId(),
                                "Sessão atual\nBoa energia.",
                                FIXED_NOW));

        WorkoutSession sessionB =
                workoutSessionRepository.saveAndFlush(
                        WorkoutSession.start(
                                academyB.getId(),
                                studentB.getId(),
                                null,
                                null,
                                "Sessão academia B",
                                FIXED_NOW));

        ExecutedExercise execFromPrescription =
                executedExerciseRepository.saveAndFlush(
                        ExecutedExercise.createFromPrescription(
                                academyA.getId(),
                                activeSessionA.getId(),
                                SEEDED_SUPINO_RETO_ID,
                                prescribedA1.getId(),
                                1,
                                prescribedA1.getSets(),
                                prescribedA1.getReps(),
                                prescribedA1.getSuggestedLoadKg(),
                                prescribedA1.getRestSeconds(),
                                "Execução firme.",
                                FIXED_NOW));
        execFromPrescription.markCompleted(FIXED_NOW.plusSeconds(300));
        executedExerciseRepository.saveAndFlush(execFromPrescription);

        ExecutedExercise execUnprescribed =
                executedExerciseRepository.saveAndFlush(
                        ExecutedExercise.createUnprescribed(
                                academyA.getId(),
                                activeSessionA.getId(),
                                customA.getId(),
                                2,
                                "Substituiu remada baixa.",
                                FIXED_NOW.plusSeconds(60)));

        ExecutedSet set1 =
                executedSetRepository.saveAndFlush(
                        ExecutedSet.create(
                                academyA.getId(),
                                execFromPrescription.getId(),
                                1,
                                10,
                                new BigDecimal("72.50"),
                                true,
                                "Série sólida.",
                                FIXED_NOW.plusSeconds(120)));
        ExecutedSet set2 =
                executedSetRepository.saveAndFlush(
                        ExecutedSet.create(
                                academyA.getId(),
                                execFromPrescription.getId(),
                                2,
                                8,
                                new BigDecimal("75.00"),
                                false,
                                null,
                                FIXED_NOW.plusSeconds(240)));

        entityManager.clear();

        WorkoutSession loadedSession =
                workoutSessionRepository
                        .findByIdAndAcademyId(activeSessionA.getId(), academyA.getId())
                        .orElseThrow();
        assertThat(loadedSession.getStatus()).isEqualTo(WorkoutSessionStatus.IN_PROGRESS);
        assertThat(loadedSession.getWorkoutPlanId()).isEqualTo(planA.getId());
        assertThat(loadedSession.getWorkoutDayId()).isEqualTo(dayA.getId());
        assertThat(loadedSession.getNotes()).isEqualTo("Sessão atual\nBoa energia.");

        assertThat(
                        workoutSessionRepository.findByIdAndAcademyId(
                                activeSessionA.getId(), academyB.getId()))
                .isEmpty();
        Optional<WorkoutSession> lockedSession =
                transactionTemplate.execute(
                        status ->
                                workoutSessionRepository.findByIdAndAcademyIdForUpdate(
                                        activeSessionA.getId(), academyA.getId()));
        assertThat(lockedSession).isPresent();
        Optional<WorkoutSession> lockedCrossAcademy =
                transactionTemplate.execute(
                        status ->
                                workoutSessionRepository.findByIdAndAcademyIdForUpdate(
                                        activeSessionA.getId(), academyB.getId()));
        assertThat(lockedCrossAcademy).isEmpty();
        assertThat(
                        workoutSessionRepository.findInProgressByStudentIdAndAcademyId(
                                studentA.getId(), academyA.getId()))
                .contains(activeSessionA);
        assertThat(
                        workoutSessionRepository.findInProgressByStudentIdAndAcademyId(
                                studentA.getId(), academyB.getId()))
                .isEmpty();
        assertThat(
                        workoutSessionRepository.existsByStudentIdAndAcademyIdAndStatus(
                                studentA.getId(),
                                academyB.getId(),
                                WorkoutSessionStatus.IN_PROGRESS))
                .isFalse();
        assertThat(
                        workoutSessionRepository
                                .findAllByStudentIdAndAcademyIdOrderByStartedAtDescIdDesc(
                                        studentA.getId(), academyB.getId()))
                .isEmpty();
        assertThat(
                        workoutSessionRepository
                                .findAllByAcademyIdAndWorkoutPlanIdOrderByStartedAtDescIdDesc(
                                        academyB.getId(), planA.getId()))
                .isEmpty();
        assertThat(
                        executedExerciseRepository.findAllByWorkoutSessionIdAndAcademyId(
                                activeSessionA.getId(), academyB.getId()))
                .isEmpty();
        assertThat(
                        executedExerciseRepository.existsByWorkoutSessionIdAndAcademyId(
                                activeSessionA.getId(), academyA.getId()))
                .isTrue();
        assertThat(
                        executedExerciseRepository.existsByWorkoutSessionIdAndAcademyId(
                                activeSessionA.getId(), academyB.getId()))
                .isFalse();
        assertThat(
                        executedExerciseRepository.findByIdAndWorkoutSessionIdAndAcademyId(
                                execFromPrescription.getId(),
                                activeSessionA.getId(),
                                academyA.getId()))
                .isPresent();
        assertThat(
                        executedExerciseRepository.findByIdAndWorkoutSessionIdAndAcademyId(
                                execFromPrescription.getId(),
                                completedPrior.getId(),
                                academyA.getId()))
                .isEmpty();
        assertThat(
                        executedSetRepository.findByIdAndAcademyId(set1.getId(), academyA.getId()))
                .isPresent();
        assertThat(
                        executedSetRepository.findByIdAndAcademyId(set1.getId(), academyB.getId()))
                .isEmpty();
        assertThat(
                        executedSetRepository.findByIdAndExecutedExerciseIdAndAcademyId(
                                set1.getId(), execFromPrescription.getId(), academyA.getId()))
                .isPresent();
        assertThat(
                        executedSetRepository.findByIdAndExecutedExerciseIdAndAcademyId(
                                set1.getId(), execUnprescribed.getId(), academyA.getId()))
                .isEmpty();
        assertThat(
                        executedSetRepository.findAllByExecutedExerciseIdAndAcademyId(
                                execFromPrescription.getId(), academyB.getId()))
                .isEmpty();
        assertThat(
                        executedSetRepository.findAllByExecutedExerciseIdInAndAcademyId(
                                null, academyA.getId()))
                .isEmpty();
        assertThat(
                        executedSetRepository.findAllByExecutedExerciseIdInAndAcademyId(
                                List.of(execFromPrescription.getId()), null))
                .isEmpty();
        assertThat(
                        executedSetRepository.findAllByExecutedExerciseIdInAndAcademyId(
                                List.of(execFromPrescription.getId()), academyB.getId()))
                .isEmpty();
        assertThat(
                        workoutSessionRepository.existsByStudentIdAndAcademyIdAndStatus(
                                studentA.getId(),
                                academyA.getId(),
                                WorkoutSessionStatus.IN_PROGRESS))
                .isTrue();
        assertThat(
                        workoutSessionRepository
                                .findAllByStudentIdAndAcademyIdOrderByStartedAtDescIdDesc(
                                        studentA.getId(), academyA.getId()))
                .extracting(WorkoutSession::getId)
                .containsExactly(
                        activeSessionA.getId(), cancelledPrior.getId(), completedPrior.getId());
        assertThat(
                        workoutSessionRepository
                                .findAllByStudentIdAndAcademyIdAndStatusOrderByStartedAtDescIdDesc(
                                        studentA.getId(),
                                        academyA.getId(),
                                        WorkoutSessionStatus.COMPLETED))
                .extracting(WorkoutSession::getId)
                .containsExactly(completedPrior.getId());
        assertThat(
                        workoutSessionRepository
                                .findAllByAcademyIdAndWorkoutPlanIdOrderByStartedAtDescIdDesc(
                                        academyA.getId(), planA.getId()))
                .hasSize(3);
        assertThat(
                        workoutSessionRepository.findAllByAcademyIdOrderByStartedAtDescIdDesc(
                                academyB.getId()))
                .extracting(WorkoutSession::getId)
                .containsExactly(sessionB.getId());

        List<ExecutedExercise> loadedExercises =
                executedExerciseRepository.findAllByWorkoutSessionIdAndAcademyId(
                        activeSessionA.getId(), academyA.getId());
        assertThat(loadedExercises)
                .extracting(ExecutedExercise::getId)
                .containsExactly(execFromPrescription.getId(), execUnprescribed.getId());
        assertThat(loadedExercises.getFirst().getPrescribedSets()).isEqualTo(4);
        assertThat(loadedExercises.getFirst().getPrescribedReps()).isEqualTo("8-12");
        assertThat(loadedExercises.getFirst().getPrescribedLoadKg())
                .isEqualByComparingTo("70.00");
        assertThat(loadedExercises.getFirst().getPrescribedRestSeconds()).isEqualTo(90);
        assertThat(loadedExercises.getFirst().getStatus())
                .isEqualTo(ExecutedExerciseStatus.COMPLETED);
        assertThat(
                        executedExerciseRepository.findByIdAndWorkoutSessionIdAndAcademyId(
                                execFromPrescription.getId(),
                                activeSessionA.getId(),
                                academyB.getId()))
                .isEmpty();

        List<ExecutedSet> loadedSets =
                executedSetRepository.findAllByExecutedExerciseIdAndAcademyId(
                        execFromPrescription.getId(), academyA.getId());
        assertThat(loadedSets).extracting(ExecutedSet::getId).containsExactly(set1.getId(), set2.getId());
        assertThat(loadedSets.getFirst().getPerformedReps()).isEqualTo(10);
        assertThat(loadedSets.getFirst().getPerformedLoadKg()).isEqualByComparingTo("72.50");
        assertThat(loadedSets.getFirst().isCompleted()).isTrue();
        assertThat(
                        executedSetRepository.findByIdAndExecutedExerciseIdAndAcademyId(
                                set1.getId(), execFromPrescription.getId(), academyB.getId()))
                .isEmpty();
        assertThat(
                        executedSetRepository.findAllByExecutedExerciseIdInAndAcademyId(
                                List.of(), academyA.getId()))
                .isEmpty();
        assertThat(
                        executedSetRepository.findAllByExecutedExerciseIdInAndAcademyId(
                                List.of(execFromPrescription.getId(), execUnprescribed.getId()),
                                academyA.getId()))
                .hasSize(2);
    }

    @Test
    void enforcesSingleInProgressSessionPerStudentCompositeMultiAcademyFksAndSnapshotPreservation() {
        Academy academyA = academyRepository.saveAndFlush(Academy.create("Academia Alfa"));
        Academy academyB = academyRepository.saveAndFlush(Academy.create("Academia Beta"));

        User creator = createUser("prof-constraints@fitmanager.local");
        Student studentA = createStudent(academyA, "aluno-a-c@fitmanager.local", "Aluno A");
        Student studentB = createStudent(academyB, "aluno-b-c@fitmanager.local", "Aluno B");

        WorkoutPlan planA =
                workoutPlanRepository.saveAndFlush(
                        WorkoutPlan.createDraft(
                                academyA.getId(),
                                studentA.getId(),
                                creator.getId(),
                                null,
                                "Plano A",
                                null,
                                null,
                                null,
                                null,
                                FIXED_NOW));
        WorkoutPlan otherPlanA =
                workoutPlanRepository.saveAndFlush(
                        WorkoutPlan.createDraft(
                                academyA.getId(),
                                studentA.getId(),
                                creator.getId(),
                                null,
                                "Outro Plano A",
                                null,
                                null,
                                null,
                                null,
                                FIXED_NOW));
        WorkoutPlan planB =
                workoutPlanRepository.saveAndFlush(
                        WorkoutPlan.createDraft(
                                academyB.getId(),
                                studentB.getId(),
                                creator.getId(),
                                null,
                                "Plano B",
                                null,
                                null,
                                null,
                                null,
                                FIXED_NOW));

        WorkoutDay dayA =
                workoutDayRepository.saveAndFlush(
                        WorkoutDay.create(
                                academyA.getId(), planA.getId(), "A", "Dia A", 1, null, FIXED_NOW));
        WorkoutDay otherDayA =
                workoutDayRepository.saveAndFlush(
                        WorkoutDay.create(
                                academyA.getId(),
                                otherPlanA.getId(),
                                "B",
                                "Dia Outro Plano",
                                1,
                                null,
                                FIXED_NOW));
        WorkoutDay dayB =
                workoutDayRepository.saveAndFlush(
                        WorkoutDay.create(
                                academyB.getId(), planB.getId(), "A", "Dia B", 1, null, FIXED_NOW));

        PrescribedExercise prescribedA =
                prescribedExerciseRepository.saveAndFlush(
                        PrescribedExercise.create(
                                academyA.getId(),
                                dayA.getId(),
                                SEEDED_SUPINO_RETO_ID,
                                1,
                                4,
                                "10",
                                new BigDecimal("55.00"),
                                75,
                                null,
                                FIXED_NOW));
        PrescribedExercise prescribedB =
                prescribedExerciseRepository.saveAndFlush(
                        PrescribedExercise.create(
                                academyB.getId(),
                                dayB.getId(),
                                SEEDED_SUPINO_RETO_ID,
                                1,
                                3,
                                "12",
                                new BigDecimal("30.00"),
                                60,
                                null,
                                FIXED_NOW));

        WorkoutSession activeA =
                workoutSessionRepository.saveAndFlush(
                        WorkoutSession.start(
                                academyA.getId(),
                                studentA.getId(),
                                planA.getId(),
                                dayA.getId(),
                                null,
                                FIXED_NOW));

        // Apenas 1 IN_PROGRESS por aluno; múltiplos alunos podem treinar simultaneamente
        assertThatThrownBy(
                        () ->
                                workoutSessionRepository.saveAndFlush(
                                        WorkoutSession.start(
                                                academyA.getId(),
                                                studentA.getId(),
                                                planA.getId(),
                                                dayA.getId(),
                                                null,
                                                FIXED_NOW.plusSeconds(10))))
                .isInstanceOf(DataIntegrityViolationException.class);

        workoutSessionRepository.saveAndFlush(
                WorkoutSession.start(
                        academyB.getId(),
                        studentB.getId(),
                        planB.getId(),
                        dayB.getId(),
                        null,
                        FIXED_NOW));

        // Encerrando a sessão anterior, novo treino IN_PROGRESS volta a ser permitido
        activeA.complete(FIXED_NOW.plusSeconds(3600));
        workoutSessionRepository.saveAndFlush(activeA);

        WorkoutSession secondActiveA =
                workoutSessionRepository.saveAndFlush(
                        WorkoutSession.start(
                                academyA.getId(),
                                studentA.getId(),
                                planA.getId(),
                                dayA.getId(),
                                null,
                                FIXED_NOW.plusSeconds(7200)));

        // FKs compostas bloqueiam vínculos cruzados entre academias ou dia de outro plano
        Timestamp ts = Timestamp.from(FIXED_NOW);
        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        """
                                        INSERT INTO workout_sessions (
                                          id, academy_id, student_id, status, started_at, created_at, updated_at
                                        ) VALUES (?, ?, ?, 'COMPLETED', ?, ?, ?)
                                        """,
                                        UUID.randomUUID(),
                                        academyA.getId(),
                                        studentB.getId(),
                                        ts,
                                        ts,
                                        ts))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(
                        () ->
                                workoutSessionRepository.saveAndFlush(
                                        WorkoutSession.start(
                                                academyA.getId(),
                                                studentA.getId(),
                                                planB.getId(),
                                                dayA.getId(),
                                                null,
                                                FIXED_NOW.plusSeconds(100))))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(
                        () ->
                                workoutSessionRepository.saveAndFlush(
                                        WorkoutSession.start(
                                                academyA.getId(),
                                                studentA.getId(),
                                                planA.getId(),
                                                otherDayA.getId(),
                                                null,
                                                FIXED_NOW.plusSeconds(100))))
                .isInstanceOf(DataIntegrityViolationException.class);

        ExecutedExercise execA =
                executedExerciseRepository.saveAndFlush(
                        ExecutedExercise.createFromPrescription(
                                academyA.getId(),
                                secondActiveA.getId(),
                                SEEDED_SUPINO_RETO_ID,
                                prescribedA.getId(),
                                1,
                                4,
                                "10",
                                new BigDecimal("55.00"),
                                75,
                                "Preservação após exclusão.",
                                FIXED_NOW.plusSeconds(7200)));

        // Cross-academy em ExecutedExercise e ExecutedSet
        assertThatThrownBy(
                        () ->
                                executedExerciseRepository.saveAndFlush(
                                        ExecutedExercise.createUnprescribed(
                                                academyB.getId(),
                                                secondActiveA.getId(),
                                                SEEDED_SUPINO_RETO_ID,
                                                2,
                                                null,
                                                FIXED_NOW.plusSeconds(7200))))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(
                        () ->
                                executedExerciseRepository.saveAndFlush(
                                        ExecutedExercise.createFromPrescription(
                                                academyA.getId(),
                                                secondActiveA.getId(),
                                                SEEDED_SUPINO_RETO_ID,
                                                prescribedB.getId(),
                                                3,
                                                3,
                                                "12",
                                                null,
                                                null,
                                                null,
                                                FIXED_NOW.plusSeconds(7200))))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(
                        () ->
                                executedSetRepository.saveAndFlush(
                                        ExecutedSet.create(
                                                academyB.getId(),
                                                execA.getId(),
                                                1,
                                                10,
                                                new BigDecimal("55.00"),
                                                true,
                                                null,
                                                FIXED_NOW.plusSeconds(7200))))
                .isInstanceOf(DataIntegrityViolationException.class);

        // Ficha de outro aluno da mesma academia não pode originar a sessão (FK aluno+ficha)
        Student otherStudentA =
                createStudent(academyA, "aluno-a2-c@fitmanager.local", "Aluno A2");
        assertThatThrownBy(
                        () ->
                                workoutSessionRepository.saveAndFlush(
                                        WorkoutSession.start(
                                                academyA.getId(),
                                                otherStudentA.getId(),
                                                planA.getId(),
                                                dayA.getId(),
                                                null,
                                                FIXED_NOW.plusSeconds(100))))
                .isInstanceOf(DataIntegrityViolationException.class);

        // Editar o item prescrito não reescreve o snapshot histórico da execução
        transactionTemplate.executeWithoutResult(
                status -> {
                    PrescribedExercise toEdit =
                            prescribedExerciseRepository
                                    .findByIdAndAcademyId(prescribedA.getId(), academyA.getId())
                                    .orElseThrow();
                    toEdit.updatePrescription(
                            SEEDED_SUPINO_RETO_ID,
                            5,
                            "6-8",
                            new BigDecimal("80.00"),
                            120,
                            "Nova prescrição",
                            FIXED_NOW.plusSeconds(8000));
                    prescribedExerciseRepository.saveAndFlush(toEdit);
                });
        entityManager.clear();
        ExecutedExercise preservedAfterEdit =
                executedExerciseRepository
                        .findByIdAndAcademyId(execA.getId(), academyA.getId())
                        .orElseThrow();
        assertThat(preservedAfterEdit.getPrescribedExerciseId()).isEqualTo(prescribedA.getId());
        assertThat(preservedAfterEdit.getPrescribedSets()).isEqualTo(4);
        assertThat(preservedAfterEdit.getPrescribedReps()).isEqualTo("10");
        assertThat(preservedAfterEdit.getPrescribedLoadKg()).isEqualByComparingTo("55.00");
        assertThat(preservedAfterEdit.getPrescribedRestSeconds()).isEqualTo(75);

        // ON DELETE SET NULL (prescribed_exercise_id): excluir item prescrito mantém histórico e snapshot
        jdbcTemplate.update("DELETE FROM prescribed_exercises WHERE id = ?", prescribedA.getId());
        entityManager.clear();

        ExecutedExercise preservedAfterDelete =
                executedExerciseRepository
                        .findByIdAndAcademyId(execA.getId(), academyA.getId())
                        .orElseThrow();
        assertThat(preservedAfterDelete.getAcademyId()).isEqualTo(academyA.getId());
        assertThat(preservedAfterDelete.getExerciseId()).isEqualTo(SEEDED_SUPINO_RETO_ID);
        assertThat(preservedAfterDelete.getPrescribedExerciseId()).isNull();
        assertThat(preservedAfterDelete.getPrescribedSets()).isEqualTo(4);
        assertThat(preservedAfterDelete.getPrescribedReps()).isEqualTo("10");
        assertThat(preservedAfterDelete.getPrescribedLoadKg()).isEqualByComparingTo("55.00");
        assertThat(preservedAfterDelete.getPrescribedRestSeconds()).isEqualTo(75);
    }

    @Test
    void enforcesDeferrableReorderingRestrictDeletesAndPostgresqlChecks() {
        Academy academy = academyRepository.saveAndFlush(Academy.create("Academia Checks"));
        User creator = createUser("prof-checks@fitmanager.local");
        Student student = createStudent(academy, "aluno-checks@fitmanager.local", "Aluno Checks");
        Exercise custom =
                exerciseRepository.saveAndFlush(
                        Exercise.createCustom(
                                academy.getId(),
                                "Desenvolvimento",
                                MuscleGroup.SHOULDERS,
                                Equipment.BARBELL,
                                null,
                                null,
                                FIXED_NOW));
        WorkoutPlan plan =
                workoutPlanRepository.saveAndFlush(
                        WorkoutPlan.createDraft(
                                academy.getId(),
                                student.getId(),
                                creator.getId(),
                                null,
                                "Plano Checks",
                                null,
                                null,
                                null,
                                null,
                                FIXED_NOW));
        WorkoutDay day =
                workoutDayRepository.saveAndFlush(
                        WorkoutDay.create(
                                academy.getId(), plan.getId(), "A", "Dia A", 1, null, FIXED_NOW));

        WorkoutSession session =
                workoutSessionRepository.saveAndFlush(
                        WorkoutSession.start(
                                academy.getId(),
                                student.getId(),
                                plan.getId(),
                                day.getId(),
                                null,
                                FIXED_NOW));

        ExecutedExercise ex1 =
                executedExerciseRepository.saveAndFlush(
                        ExecutedExercise.createUnprescribed(
                                academy.getId(),
                                session.getId(),
                                SEEDED_SUPINO_RETO_ID,
                                1,
                                null,
                                FIXED_NOW));
        ExecutedExercise ex2 =
                executedExerciseRepository.saveAndFlush(
                        ExecutedExercise.createUnprescribed(
                                academy.getId(),
                                session.getId(),
                                custom.getId(),
                                2,
                                null,
                                FIXED_NOW));

        ExecutedSet set1 =
                executedSetRepository.saveAndFlush(
                        ExecutedSet.create(
                                academy.getId(),
                                ex1.getId(),
                                1,
                                10,
                                new BigDecimal("40.00"),
                                true,
                                null,
                                FIXED_NOW));
        ExecutedSet set2 =
                executedSetRepository.saveAndFlush(
                        ExecutedSet.create(
                                academy.getId(),
                                ex1.getId(),
                                2,
                                8,
                                new BigDecimal("45.00"),
                                true,
                                null,
                                FIXED_NOW));

        // Permuta transacional garantida por DEFERRABLE INITIALLY DEFERRED
        transactionTemplate.executeWithoutResult(
                status -> {
                    ExecutedExercise e1 =
                            executedExerciseRepository.findByIdAndAcademyId(ex1.getId(), academy.getId()).orElseThrow();
                    ExecutedExercise e2 =
                            executedExerciseRepository.findByIdAndAcademyId(ex2.getId(), academy.getId()).orElseThrow();
                    e1.moveToPosition(2, FIXED_NOW.plusSeconds(30));
                    executedExerciseRepository.saveAndFlush(e1);
                    e2.moveToPosition(1, FIXED_NOW.plusSeconds(30));
                    executedExerciseRepository.saveAndFlush(e2);

                    ExecutedSet s1 = executedSetRepository.findByIdAndAcademyId(set1.getId(), academy.getId()).orElseThrow();
                    ExecutedSet s2 = executedSetRepository.findByIdAndAcademyId(set2.getId(), academy.getId()).orElseThrow();
                    s1.renumber(2, FIXED_NOW.plusSeconds(30));
                    executedSetRepository.saveAndFlush(s1);
                    s2.renumber(1, FIXED_NOW.plusSeconds(30));
                    executedSetRepository.saveAndFlush(s2);
                });

        assertThat(
                        executedExerciseRepository.findAllByWorkoutSessionIdAndAcademyId(
                                session.getId(), academy.getId()))
                .extracting(ExecutedExercise::getId)
                .containsExactly(ex2.getId(), ex1.getId());
        assertThat(
                        executedSetRepository.findAllByExecutedExerciseIdAndAcademyId(
                                ex1.getId(), academy.getId()))
                .extracting(ExecutedSet::getId)
                .containsExactly(set2.getId(), set1.getId());

        // Colisão final no commit é rejeitada
        assertThatThrownBy(
                        () ->
                                transactionTemplate.executeWithoutResult(
                                        status -> {
                                            ExecutedExercise e1 =
                                                    executedExerciseRepository
                                                            .findByIdAndAcademyId(ex1.getId(), academy.getId())
                                                            .orElseThrow();
                                            e1.moveToPosition(1, FIXED_NOW.plusSeconds(60));
                                            executedExerciseRepository.saveAndFlush(e1);
                                        }))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(
                        () ->
                                transactionTemplate.executeWithoutResult(
                                        status -> {
                                            ExecutedSet s1 =
                                                    executedSetRepository
                                                            .findByIdAndAcademyId(set1.getId(), academy.getId())
                                                            .orElseThrow();
                                            s1.renumber(1, FIXED_NOW.plusSeconds(60));
                                            executedSetRepository.saveAndFlush(s1);
                                        }))
                .isInstanceOf(DataIntegrityViolationException.class);

        // Proteção contra deleção direta (ON DELETE RESTRICT)
        assertThatThrownBy(
                        () -> jdbcTemplate.update("DELETE FROM exercises WHERE id = ?", custom.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(
                        () -> jdbcTemplate.update("DELETE FROM workout_days WHERE id = ?", day.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        "DELETE FROM workout_plans WHERE id = ?", plan.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(
                        () -> jdbcTemplate.update("DELETE FROM students WHERE id = ?", student.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        "DELETE FROM workout_sessions WHERE id = ?", session.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        "DELETE FROM executed_exercises WHERE id = ?", ex1.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);

        // CHECK constraints no PostgreSQL
        Timestamp ts = Timestamp.from(FIXED_NOW);
        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        """
                                        INSERT INTO workout_sessions (
                                          id, academy_id, student_id, workout_plan_id, workout_day_id,
                                          status, started_at, created_at, updated_at
                                        ) VALUES (?, ?, ?, ?, NULL, 'COMPLETED', ?, ?, ?)
                                        """,
                                        UUID.randomUUID(),
                                        academy.getId(),
                                        student.getId(),
                                        plan.getId(),
                                        ts,
                                        ts,
                                        ts))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        """
                                        INSERT INTO workout_sessions (
                                          id, academy_id, student_id, status, started_at, completed_at,
                                          created_at, updated_at
                                        ) VALUES (?, ?, ?, 'COMPLETED', ?, ?, ?, ?)
                                        """,
                                        UUID.randomUUID(),
                                        academy.getId(),
                                        student.getId(),
                                        ts,
                                        Timestamp.from(FIXED_NOW.minusSeconds(1)),
                                        ts,
                                        ts))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        """
                                        INSERT INTO executed_exercises (
                                          id, academy_id, workout_session_id, exercise_id, position,
                                          status, created_at, updated_at
                                        ) VALUES (?, ?, ?, ?, 0, 'PENDING', ?, ?)
                                        """,
                                        UUID.randomUUID(),
                                        academy.getId(),
                                        session.getId(),
                                        SEEDED_SUPINO_RETO_ID,
                                        ts,
                                        ts))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        """
                                        INSERT INTO executed_sets (
                                          id, academy_id, executed_exercise_id, set_number,
                                          performed_reps, performed_load_kg, completed, created_at, updated_at
                                        ) VALUES (?, ?, ?, 3, -1, 10.00, true, ?, ?)
                                        """,
                                        UUID.randomUUID(),
                                        academy.getId(),
                                        ex1.getId(),
                                        ts,
                                        ts))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        """
                                        INSERT INTO executed_sets (
                                          id, academy_id, executed_exercise_id, set_number,
                                          performed_reps, performed_load_kg, completed, created_at, updated_at
                                        ) VALUES (?, ?, ?, 3, 10, 10000.00, true, ?, ?)
                                        """,
                                        UUID.randomUUID(),
                                        academy.getId(),
                                        ex1.getId(),
                                        ts,
                                        ts))
                .isInstanceOf(DataIntegrityViolationException.class);

        String sessionInsert =
                """
                INSERT INTO workout_sessions (
                  id, academy_id, student_id, workout_plan_id, workout_day_id,
                  status, started_at, completed_at, notes, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        // Pareamento simétrico: dia sem ficha
        assertRejected(
                sessionInsert,
                UUID.randomUUID(), academy.getId(), student.getId(), null, day.getId(),
                "COMPLETED", ts, ts, null, ts, ts);
        // Status inválido
        assertRejected(
                sessionInsert,
                UUID.randomUUID(), academy.getId(), student.getId(), null, null,
                "PAUSED", ts, null, null, ts, ts);
        // Notas em branco
        assertRejected(
                sessionInsert,
                UUID.randomUUID(), academy.getId(), student.getId(), null, null,
                "COMPLETED", ts, ts, "   ", ts, ts);

        String exerciseInsert =
                """
                INSERT INTO executed_exercises (
                  id, academy_id, workout_session_id, exercise_id, position, status,
                  prescribed_sets, prescribed_reps, prescribed_load_kg, prescribed_rest_seconds,
                  created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        // Status inválido
        assertRejected(
                exerciseInsert,
                UUID.randomUUID(), academy.getId(), session.getId(), SEEDED_SUPINO_RETO_ID,
                50, "DONE", null, null, null, null, ts, ts);
        // Snapshot parcial sem séries/repetições
        assertRejected(
                exerciseInsert,
                UUID.randomUUID(), academy.getId(), session.getId(), SEEDED_SUPINO_RETO_ID,
                51, "PENDING", null, null, new BigDecimal("50.00"), null, ts, ts);
        assertRejected(
                exerciseInsert,
                UUID.randomUUID(), academy.getId(), session.getId(), SEEDED_SUPINO_RETO_ID,
                52, "PENDING", 3, null, null, null, ts, ts);
        // Faixas do snapshot
        assertRejected(
                exerciseInsert,
                UUID.randomUUID(), academy.getId(), session.getId(), SEEDED_SUPINO_RETO_ID,
                53, "PENDING", 51, "10", null, null, ts, ts);
        assertRejected(
                exerciseInsert,
                UUID.randomUUID(), academy.getId(), session.getId(), SEEDED_SUPINO_RETO_ID,
                54, "PENDING", 3, "10", new BigDecimal("-1.00"), null, ts, ts);
        assertRejected(
                exerciseInsert,
                UUID.randomUUID(), academy.getId(), session.getId(), SEEDED_SUPINO_RETO_ID,
                55, "PENDING", 3, "10", null, 601, ts, ts);
        assertRejected(
                exerciseInsert,
                UUID.randomUUID(), academy.getId(), session.getId(), SEEDED_SUPINO_RETO_ID,
                56, "PENDING", 3, "   ", null, null, ts, ts);

        // Número de série zero
        assertRejected(
                """
                INSERT INTO executed_sets (
                  id, academy_id, executed_exercise_id, set_number, completed,
                  created_at, updated_at
                ) VALUES (?, ?, ?, 0, false, ?, ?)
                """,
                UUID.randomUUID(), academy.getId(), ex1.getId(), ts, ts);
    }

    private void assertRejected(String sql, Object... args) {
        assertThatThrownBy(() -> jdbcTemplate.update(sql, args))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private User createUser(String email) {
        return userRepository.saveAndFlush(
                User.createActive(
                        "Usuário Execução", email, TestPasswordHashes.VALID_BCRYPT_HASH, false));
    }

    private Student createStudent(Academy academy, String email, String name) {
        User user = createUser(email);
        UserAcademyMembership membership =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(user, academy, MembershipRole.STUDENT));
        return studentRepository.saveAndFlush(
                Student.register(
                        academy.getId(),
                        membership.getId(),
                        user.getId(),
                        name,
                        email,
                        null,
                        FIXED_NOW));
    }
}
