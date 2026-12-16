package com.fitmanager.workout;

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
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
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
class WorkoutSchemaAndRepositoryIntegrationTest {

    private static final UUID SEEDED_SUPINO_RETO_ID =
            UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final Instant FIXED_NOW = Instant.parse("2026-12-13T12:00:00Z");

    @Autowired
    private Flyway flyway;

    @Autowired
    private WorkoutPlanRepository workoutPlanRepository;

    @Autowired
    private WorkoutDayRepository workoutDayRepository;

    @Autowired
    private PrescribedExerciseRepository prescribedExerciseRepository;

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
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private EntityManager entityManager;

    @BeforeEach
    @AfterEach
    void cleanDatabasePreservingSeededStandardLibrary() {
        TestDatabaseCleaner.cleanPreservingSeededStandardLibrary(jdbcTemplate);
    }

    @Test
    void flywayAppliesV12PersistsHierarchyWithExactAttributesAndEnforcesScopedLookups() {
        assertThat(flyway.info().applied())
                .extracting(m -> m.getVersion().getVersion())
                .contains("12");

        Academy academyA = academyRepository.saveAndFlush(Academy.create("Academia Treino A"));
        Academy academyB = academyRepository.saveAndFlush(Academy.create("Academia Treino B"));

        User creator = createUser("prof.tre01@fitmanager.com");
        Student studentA = createStudent(academyA, "alunoA.tre01@fitmanager.com", "Aluno A");
        Student studentB = createStudent(academyB, "alunoB.tre01@fitmanager.com", "Aluno B");

        Exercise customExerciseA =
                exerciseRepository.saveAndFlush(
                        Exercise.createCustom(
                                academyA.getId(),
                                "Supino Convergente Academia A",
                                MuscleGroup.CHEST,
                                Equipment.MACHINE,
                                null,
                                null,
                                FIXED_NOW));

        // Múltiplas fichas ARCHIVED e múltiplos DRAFT permitidos para o mesmo aluno
        WorkoutPlan archivedPlan1 =
                WorkoutPlan.createDraft(
                        academyA.getId(),
                        studentA.getId(),
                        creator.getId(),
                        null,
                        "Adaptação Inicial",
                        "Condicionamento",
                        null,
                        LocalDate.of(2026, 9, 1),
                        LocalDate.of(2026, 10, 31),
                        FIXED_NOW.minusSeconds(400));
        archivedPlan1.release(FIXED_NOW.minusSeconds(360));
        archivedPlan1.archive(FIXED_NOW.minusSeconds(320));
        workoutPlanRepository.saveAndFlush(archivedPlan1);

        WorkoutPlan archivedPlan2 =
                WorkoutPlan.createDraft(
                        academyA.getId(),
                        studentA.getId(),
                        creator.getId(),
                        archivedPlan1.getId(),
                        "Base Força",
                        "Força",
                        null,
                        LocalDate.of(2026, 11, 1),
                        LocalDate.of(2026, 11, 30),
                        FIXED_NOW.minusSeconds(280));
        archivedPlan2.archive(FIXED_NOW.minusSeconds(240));
        workoutPlanRepository.saveAndFlush(archivedPlan2);

        WorkoutPlan releasedPlan =
                WorkoutPlan.createDraft(
                        academyA.getId(),
                        studentA.getId(),
                        creator.getId(),
                        archivedPlan1.getId(),
                        "Hipertrofia AB",
                        "Ganho de massa magra",
                        "Controlar fase excêntrica.",
                        LocalDate.of(2026, 12, 1),
                        LocalDate.of(2027, 1, 31),
                        FIXED_NOW.minusSeconds(120));
        releasedPlan.release(FIXED_NOW.minusSeconds(60));
        workoutPlanRepository.saveAndFlush(releasedPlan);

        WorkoutPlan draftPlan1 =
                WorkoutPlan.createDraft(
                        academyA.getId(),
                        studentA.getId(),
                        creator.getId(),
                        releasedPlan.getId(),
                        "Próximo Ciclo ABC",
                        null,
                        null,
                        null,
                        null,
                        FIXED_NOW.minusSeconds(10));
        workoutPlanRepository.saveAndFlush(draftPlan1);

        WorkoutPlan draftPlan2 =
                WorkoutPlan.createDraft(
                        academyA.getId(),
                        studentA.getId(),
                        creator.getId(),
                        releasedPlan.getId(),
                        "Variação Metabólica",
                        null,
                        null,
                        null,
                        null,
                        FIXED_NOW);
        workoutPlanRepository.saveAndFlush(draftPlan2);

        WorkoutPlan releasedPlanB =
                WorkoutPlan.createDraft(
                        academyB.getId(),
                        studentB.getId(),
                        creator.getId(),
                        null,
                        "Ficha Exclusiva B",
                        null,
                        null,
                        null,
                        null,
                        FIXED_NOW);
        releasedPlanB.release(FIXED_NOW);
        workoutPlanRepository.saveAndFlush(releasedPlanB);

        WorkoutDay dayA =
                workoutDayRepository.saveAndFlush(
                        WorkoutDay.create(
                                academyA.getId(),
                                releasedPlan.getId(),
                                "A",
                                "Treino A - Empurrar",
                                1,
                                "Aquecimento no manguito.",
                                FIXED_NOW));
        WorkoutDay dayB =
                workoutDayRepository.saveAndFlush(
                        WorkoutDay.create(
                                academyA.getId(),
                                releasedPlan.getId(),
                                "B",
                                "Treino B - Puxar",
                                2,
                                null,
                                FIXED_NOW));
        WorkoutDay otherPlanDayA =
                workoutDayRepository.saveAndFlush(
                        WorkoutDay.create(
                                academyA.getId(),
                                draftPlan1.getId(),
                                "C",
                                "Dia de Outro Plano",
                                1,
                                null,
                                FIXED_NOW));

        PrescribedExercise prescribedStandard =
                prescribedExerciseRepository.saveAndFlush(
                        PrescribedExercise.create(
                                academyA.getId(),
                                dayA.getId(),
                                SEEDED_SUPINO_RETO_ID,
                                1,
                                4,
                                "8-10",
                                new BigDecimal("62.50"),
                                90,
                                "Barra livre.",
                                FIXED_NOW));
        PrescribedExercise prescribedCustom =
                prescribedExerciseRepository.saveAndFlush(
                        PrescribedExercise.create(
                                academyA.getId(),
                                dayA.getId(),
                                customExerciseA.getId(),
                                2,
                                3,
                                "12",
                                new BigDecimal("40"),
                                60,
                                null,
                                FIXED_NOW));

        // Limpa o cache L1 JPA para comprovar leitura real de colunas no PostgreSQL
        entityManager.clear();

        WorkoutPlan reloadedReleased =
                workoutPlanRepository
                        .findByIdAndAcademyId(releasedPlan.getId(), academyA.getId())
                        .orElseThrow();
        assertThat(reloadedReleased.getAcademyId()).isEqualTo(academyA.getId());
        assertThat(reloadedReleased.getStudentId()).isEqualTo(studentA.getId());
        assertThat(reloadedReleased.getCreatedByUserId()).isEqualTo(creator.getId());
        assertThat(reloadedReleased.getSourcePlanId()).isEqualTo(archivedPlan1.getId());
        assertThat(reloadedReleased.getTitle()).isEqualTo("Hipertrofia AB");
        assertThat(reloadedReleased.getGoal()).isEqualTo("Ganho de massa magra");
        assertThat(reloadedReleased.getNotes()).isEqualTo("Controlar fase excêntrica.");
        assertThat(reloadedReleased.getStatus()).isEqualTo(WorkoutPlanStatus.RELEASED);
        assertThat(reloadedReleased.getStartsOn()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(reloadedReleased.getEndsOn()).isEqualTo(LocalDate.of(2027, 1, 31));
        assertThat(reloadedReleased.getReleasedAt()).isEqualTo(FIXED_NOW.minusSeconds(60));
        assertThat(reloadedReleased.getArchivedAt()).isNull();
        assertThat(reloadedReleased.getCreatedAt()).isEqualTo(FIXED_NOW.minusSeconds(120));
        assertThat(reloadedReleased.getUpdatedAt()).isEqualTo(FIXED_NOW.minusSeconds(60));

        assertThat(workoutPlanRepository.findByIdAndAcademyId(releasedPlan.getId(), academyB.getId()))
                .isEmpty();
        assertThat(
                        workoutPlanRepository.findReleasedByStudentIdAndAcademyId(
                                studentA.getId(), academyA.getId()))
                .contains(releasedPlan);
        assertThat(
                        workoutPlanRepository.findReleasedByStudentIdAndAcademyId(
                                studentA.getId(), academyB.getId()))
                .isEmpty();

        assertThat(
                        workoutPlanRepository.findAllByStudentIdAndAcademyIdOrderByCreatedAtDescIdDesc(
                                studentA.getId(), academyA.getId()))
                .containsExactly(draftPlan2, draftPlan1, releasedPlan, archivedPlan2, archivedPlan1);
        assertThat(
                        workoutPlanRepository.findAllByStudentIdAndAcademyIdOrderByCreatedAtDescIdDesc(
                                studentA.getId(), academyB.getId()))
                .isEmpty();

        assertThat(
                        workoutPlanRepository.findAllByAcademyIdAndStatusOrderByUpdatedAtDescIdDesc(
                                academyA.getId(), WorkoutPlanStatus.RELEASED))
                .containsExactly(releasedPlan);
        assertThat(
                        workoutPlanRepository.findAllByAcademyIdAndStatusOrderByUpdatedAtDescIdDesc(
                                academyB.getId(), WorkoutPlanStatus.RELEASED))
                .containsExactly(releasedPlanB);

        WorkoutDay reloadedDayA =
                workoutDayRepository
                        .findByIdAndWorkoutPlanIdAndAcademyId(
                                dayA.getId(), releasedPlan.getId(), academyA.getId())
                        .orElseThrow();
        assertThat(reloadedDayA.getDivisionCode()).isEqualTo("A");
        assertThat(reloadedDayA.getTitle()).isEqualTo("Treino A - Empurrar");
        assertThat(reloadedDayA.getPosition()).isEqualTo(1);
        assertThat(reloadedDayA.getNotes()).isEqualTo("Aquecimento no manguito.");
        assertThat(reloadedDayA.getCreatedAt()).isEqualTo(FIXED_NOW);
        assertThat(reloadedDayA.getUpdatedAt()).isEqualTo(FIXED_NOW);

        assertThat(workoutDayRepository.findByIdAndAcademyId(dayA.getId(), academyB.getId()))
                .isEmpty();
        assertThat(
                        workoutDayRepository.findByIdAndWorkoutPlanIdAndAcademyId(
                                dayA.getId(), draftPlan1.getId(), academyA.getId()))
                .isEmpty();
        assertThat(
                        workoutDayRepository.findByIdAndWorkoutPlanIdAndAcademyId(
                                dayA.getId(), releasedPlan.getId(), academyB.getId()))
                .isEmpty();
        assertThat(
                        workoutDayRepository.findAllByWorkoutPlanIdAndAcademyId(
                                releasedPlan.getId(), academyA.getId()))
                .containsExactly(dayA, dayB);
        assertThat(
                        workoutDayRepository.findAllByWorkoutPlanIdAndAcademyId(
                                releasedPlan.getId(), academyB.getId()))
                .isEmpty();

        PrescribedExercise reloadedPrescribed =
                prescribedExerciseRepository
                        .findByIdAndWorkoutDayIdAndAcademyId(
                                prescribedStandard.getId(), dayA.getId(), academyA.getId())
                        .orElseThrow();
        assertThat(reloadedPrescribed.getExerciseId()).isEqualTo(SEEDED_SUPINO_RETO_ID);
        assertThat(reloadedPrescribed.getPosition()).isEqualTo(1);
        assertThat(reloadedPrescribed.getSets()).isEqualTo(4);
        assertThat(reloadedPrescribed.getReps()).isEqualTo("8-10");
        assertThat(reloadedPrescribed.getSuggestedLoadKg()).isEqualByComparingTo("62.50");
        assertThat(reloadedPrescribed.getRestSeconds()).isEqualTo(90);
        assertThat(reloadedPrescribed.getNotes()).isEqualTo("Barra livre.");
        assertThat(reloadedPrescribed.getCreatedAt()).isEqualTo(FIXED_NOW);
        assertThat(reloadedPrescribed.getUpdatedAt()).isEqualTo(FIXED_NOW);

        assertThat(
                        prescribedExerciseRepository.findByIdAndAcademyId(
                                prescribedStandard.getId(), academyB.getId()))
                .isEmpty();
        assertThat(
                        prescribedExerciseRepository.findByIdAndWorkoutDayIdAndAcademyId(
                                prescribedStandard.getId(), otherPlanDayA.getId(), academyA.getId()))
                .isEmpty();
        assertThat(
                        prescribedExerciseRepository.findByIdAndWorkoutDayIdAndAcademyId(
                                prescribedStandard.getId(), dayA.getId(), academyB.getId()))
                .isEmpty();
        assertThat(
                        prescribedExerciseRepository.findAllByWorkoutDayIdAndAcademyId(
                                dayA.getId(), academyA.getId()))
                .containsExactly(prescribedStandard, prescribedCustom);
        assertThat(
                        prescribedExerciseRepository.findAllByWorkoutDayIdAndAcademyId(
                                dayA.getId(), academyB.getId()))
                .isEmpty();

        List<PrescribedExercise> loadedBatch =
                prescribedExerciseRepository.findAllByWorkoutDayIdInAndAcademyId(
                        List.of(dayA.getId(), dayB.getId()), academyA.getId());
        assertThat(loadedBatch).containsExactly(prescribedStandard, prescribedCustom);
        assertThat(loadedBatch.get(1).getSuggestedLoadKg()).isEqualByComparingTo("40.00");
        assertThat(
                        prescribedExerciseRepository.findAllByWorkoutDayIdInAndAcademyId(
                                List.of(dayA.getId()), academyB.getId()))
                .isEmpty();
        assertThat(
                        prescribedExerciseRepository.findAllByWorkoutDayIdInAndAcademyId(
                                List.of(), academyA.getId()))
                .isEmpty();
        assertThat(
                        prescribedExerciseRepository.findAllByWorkoutDayIdInAndAcademyId(
                                null, academyA.getId()))
                .isEmpty();
        assertThat(
                        prescribedExerciseRepository.findAllByWorkoutDayIdInAndAcademyId(
                                List.of(dayA.getId()), null))
                .isEmpty();
    }

    @Test
    void enforcesCompositeForeignKeysPartialReleasedIndexDeferredReorderChecksAndNoCascadeDeletes() {
        Academy academyA = academyRepository.saveAndFlush(Academy.create("Academia Restrições A"));
        Academy academyB = academyRepository.saveAndFlush(Academy.create("Academia Restrições B"));
        User creator = createUser("prof.constraints@fitmanager.com");
        Student studentA = createStudent(academyA, "alunoA.constraints@fitmanager.com", "Aluno A");
        Student studentB = createStudent(academyB, "alunoB.constraints@fitmanager.com", "Aluno B");

        WorkoutPlan planA1 =
                WorkoutPlan.createDraft(
                        academyA.getId(),
                        studentA.getId(),
                        creator.getId(),
                        null,
                        "Ficha A1",
                        null,
                        null,
                        null,
                        null,
                        FIXED_NOW);
        planA1.release(FIXED_NOW);
        workoutPlanRepository.saveAndFlush(planA1);

        WorkoutPlan derivedPlanA =
                WorkoutPlan.createDraft(
                        academyA.getId(),
                        studentA.getId(),
                        creator.getId(),
                        planA1.getId(),
                        "Ficha A Derivada",
                        null,
                        null,
                        null,
                        null,
                        FIXED_NOW);
        workoutPlanRepository.saveAndFlush(derivedPlanA);

        WorkoutPlan planB =
                WorkoutPlan.createDraft(
                        academyB.getId(),
                        studentB.getId(),
                        creator.getId(),
                        null,
                        "Ficha B",
                        null,
                        null,
                        null,
                        null,
                        FIXED_NOW);
        workoutPlanRepository.saveAndFlush(planB);

        // Índice único parcial: impede duas fichas RELEASED simultâneas para o mesmo aluno
        WorkoutPlan secondReleasedSameStudent =
                WorkoutPlan.createDraft(
                        academyA.getId(),
                        studentA.getId(),
                        creator.getId(),
                        null,
                        "Ficha A2 Concorrente",
                        null,
                        null,
                        null,
                        null,
                        FIXED_NOW);
        secondReleasedSameStudent.release(FIXED_NOW);
        assertThatThrownBy(() -> workoutPlanRepository.saveAndFlush(secondReleasedSameStudent))
                .isInstanceOf(DataIntegrityViolationException.class);

        // Chaves estrangeiras compostas multi-academia (ADR-0001)
        WorkoutPlan wrongStudentAcademy =
                WorkoutPlan.createDraft(
                        academyA.getId(),
                        studentB.getId(),
                        creator.getId(),
                        null,
                        "Cross Academy Student",
                        null,
                        null,
                        null,
                        null,
                        FIXED_NOW);
        assertThatThrownBy(() -> workoutPlanRepository.saveAndFlush(wrongStudentAcademy))
                .isInstanceOf(DataIntegrityViolationException.class);

        WorkoutPlan wrongSourceAcademy =
                WorkoutPlan.createDraft(
                        academyA.getId(),
                        studentA.getId(),
                        creator.getId(),
                        planB.getId(),
                        "Cross Academy Source",
                        null,
                        null,
                        null,
                        null,
                        FIXED_NOW);
        assertThatThrownBy(() -> workoutPlanRepository.saveAndFlush(wrongSourceAcademy))
                .isInstanceOf(DataIntegrityViolationException.class);

        WorkoutDay wrongDayAcademy =
                WorkoutDay.create(
                        academyB.getId(), planA1.getId(), "A", "Dia Cross", 1, null, FIXED_NOW);
        assertThatThrownBy(() -> workoutDayRepository.saveAndFlush(wrongDayAcademy))
                .isInstanceOf(DataIntegrityViolationException.class);

        WorkoutDay day1 =
                workoutDayRepository.saveAndFlush(
                        WorkoutDay.create(
                                academyA.getId(),
                                planA1.getId(),
                                "A",
                                "Dia 1",
                                1,
                                null,
                                FIXED_NOW));
        WorkoutDay day2 =
                workoutDayRepository.saveAndFlush(
                        WorkoutDay.create(
                                academyA.getId(),
                                planA1.getId(),
                                "B",
                                "Dia 2",
                                2,
                                null,
                                FIXED_NOW));

        PrescribedExercise wrongPrescribedAcademy =
                PrescribedExercise.create(
                        academyB.getId(),
                        day1.getId(),
                        SEEDED_SUPINO_RETO_ID,
                        1,
                        3,
                        "10",
                        null,
                        null,
                        null,
                        FIXED_NOW);
        assertThatThrownBy(() -> prescribedExerciseRepository.saveAndFlush(wrongPrescribedAcademy))
                .isInstanceOf(DataIntegrityViolationException.class);

        Exercise customA =
                exerciseRepository.saveAndFlush(
                        Exercise.createCustom(
                                academyA.getId(),
                                "Custom Vinculado Histórico",
                                MuscleGroup.CHEST,
                                Equipment.DUMBBELL,
                                null,
                                null,
                                FIXED_NOW));
        PrescribedExercise item1 =
                prescribedExerciseRepository.saveAndFlush(
                        PrescribedExercise.create(
                                academyA.getId(),
                                day1.getId(),
                                SEEDED_SUPINO_RETO_ID,
                                1,
                                4,
                                "8",
                                new BigDecimal("50.00"),
                                90,
                                null,
                                FIXED_NOW));
        PrescribedExercise item2 =
                prescribedExerciseRepository.saveAndFlush(
                        PrescribedExercise.create(
                                academyA.getId(),
                                day1.getId(),
                                customA.getId(),
                                2,
                                3,
                                "12",
                                new BigDecimal("20.00"),
                                60,
                                null,
                                FIXED_NOW));

        // Reordenação atômica transacional garantida por DEFERRABLE INITIALLY DEFERRED
        transactionTemplate.executeWithoutResult(
                status -> {
                    WorkoutDay d1 = workoutDayRepository.findById(day1.getId()).orElseThrow();
                    WorkoutDay d2 = workoutDayRepository.findById(day2.getId()).orElseThrow();
                    d1.moveToPosition(2, FIXED_NOW.plusSeconds(30));
                    workoutDayRepository.saveAndFlush(d1);
                    d2.moveToPosition(1, FIXED_NOW.plusSeconds(30));
                    workoutDayRepository.saveAndFlush(d2);

                    PrescribedExercise p1 =
                            prescribedExerciseRepository.findById(item1.getId()).orElseThrow();
                    PrescribedExercise p2 =
                            prescribedExerciseRepository.findById(item2.getId()).orElseThrow();
                    p1.moveToPosition(2, FIXED_NOW.plusSeconds(30));
                    prescribedExerciseRepository.saveAndFlush(p1);
                    p2.moveToPosition(1, FIXED_NOW.plusSeconds(30));
                    prescribedExerciseRepository.saveAndFlush(p2);
                });

        assertThat(
                        workoutDayRepository.findAllByWorkoutPlanIdAndAcademyId(
                                planA1.getId(), academyA.getId()))
                .extracting(WorkoutDay::getId)
                .containsExactly(day2.getId(), day1.getId());
        assertThat(
                        prescribedExerciseRepository.findAllByWorkoutDayIdAndAcademyId(
                                day1.getId(), academyA.getId()))
                .extracting(PrescribedExercise::getId)
                .containsExactly(item2.getId(), item1.getId());

        // Posição duplicada final rejeitada no commit tanto em WorkoutDay quanto em PrescribedExercise
        assertThatThrownBy(
                        () ->
                                transactionTemplate.executeWithoutResult(
                                        status -> {
                                            WorkoutDay d1 =
                                                    workoutDayRepository
                                                            .findById(day1.getId())
                                                            .orElseThrow();
                                            d1.moveToPosition(1, FIXED_NOW.plusSeconds(60));
                                            workoutDayRepository.saveAndFlush(d1);
                                        }))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(
                        () ->
                                transactionTemplate.executeWithoutResult(
                                        status -> {
                                            PrescribedExercise p1 =
                                                    prescribedExerciseRepository
                                                            .findById(item1.getId())
                                                            .orElseThrow();
                                            p1.moveToPosition(1, FIXED_NOW.plusSeconds(60));
                                            prescribedExerciseRepository.saveAndFlush(p1);
                                        }))
                .isInstanceOf(DataIntegrityViolationException.class);

        // Proteção contra deleção física sem cascata (exercício, dia, ficha e aluno)
        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        "DELETE FROM exercises WHERE id = ?", customA.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(
                        () -> jdbcTemplate.update("DELETE FROM workout_days WHERE id = ?", day1.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        "DELETE FROM workout_plans WHERE id = ?", planA1.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(
                        () -> jdbcTemplate.update("DELETE FROM students WHERE id = ?", studentA.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);

        customA.deactivate(FIXED_NOW.plusSeconds(90));
        exerciseRepository.saveAndFlush(customA);
        assertThat(
                        prescribedExerciseRepository.findAllByWorkoutDayIdAndAcademyId(
                                day1.getId(), academyA.getId()))
                .extracting(PrescribedExercise::getExerciseId)
                .contains(customA.getId());

        // Restrições CHECK e limites numéricos diretos no PostgreSQL (V12)
        Timestamp ts = Timestamp.from(FIXED_NOW);
        UUID selfId = UUID.randomUUID();
        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        """
                                        INSERT INTO workout_plans (
                                          id, academy_id, student_id, created_by_user_id,
                                          source_plan_id, title, status, created_at, updated_at
                                        ) VALUES (?, ?, ?, ?, ?, 'SelfRef', 'DRAFT', ?, ?)
                                        """,
                                        selfId,
                                        academyA.getId(),
                                        studentA.getId(),
                                        creator.getId(),
                                        selfId,
                                        ts,
                                        ts))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        """
                                        INSERT INTO workout_plans (
                                          id, academy_id, student_id, created_by_user_id,
                                          title, status, created_at, updated_at
                                        ) VALUES (?, ?, ?, ?, '   ', 'DRAFT', ?, ?)
                                        """,
                                        UUID.randomUUID(),
                                        academyA.getId(),
                                        studentA.getId(),
                                        creator.getId(),
                                        ts,
                                        ts))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        """
                                        INSERT INTO workout_plans (
                                          id, academy_id, student_id, created_by_user_id,
                                          title, status, created_at, updated_at
                                        ) VALUES (?, ?, ?, ?, 'Status Invalido', 'ACTIVE', ?, ?)
                                        """,
                                        UUID.randomUUID(),
                                        academyA.getId(),
                                        studentA.getId(),
                                        creator.getId(),
                                        ts,
                                        ts))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        """
                                        INSERT INTO workout_plans (
                                          id, academy_id, student_id, created_by_user_id,
                                          title, status, released_at, created_at, updated_at
                                        ) VALUES (?, ?, ?, ?, 'Sem Timestamp', 'RELEASED', NULL, ?, ?)
                                        """,
                                        UUID.randomUUID(),
                                        academyA.getId(),
                                        studentA.getId(),
                                        creator.getId(),
                                        ts,
                                        ts))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        """
                                        INSERT INTO workout_plans (
                                          id, academy_id, student_id, created_by_user_id,
                                          title, status, starts_on, ends_on, created_at, updated_at
                                        ) VALUES (?, ?, ?, ?, 'Datas Invertidas', 'DRAFT', ?, ?, ?, ?)
                                        """,
                                        UUID.randomUUID(),
                                        academyA.getId(),
                                        studentA.getId(),
                                        creator.getId(),
                                        Date.valueOf("2026-12-20"),
                                        Date.valueOf("2026-12-19"),
                                        ts,
                                        ts))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        """
                                        INSERT INTO workout_days (
                                          id, academy_id, workout_plan_id, division_code,
                                          title, position, created_at, updated_at
                                        ) VALUES (?, ?, ?, '   ', 'Dia Valido', 99, ?, ?)
                                        """,
                                        UUID.randomUUID(),
                                        academyA.getId(),
                                        planA1.getId(),
                                        ts,
                                        ts))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        """
                                        INSERT INTO workout_days (
                                          id, academy_id, workout_plan_id,
                                          title, position, created_at, updated_at
                                        ) VALUES (?, ?, ?, '   ', 99, ?, ?)
                                        """,
                                        UUID.randomUUID(),
                                        academyA.getId(),
                                        planA1.getId(),
                                        ts,
                                        ts))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        """
                                        INSERT INTO workout_days (
                                          id, academy_id, workout_plan_id,
                                          title, position, created_at, updated_at
                                        ) VALUES (?, ?, ?, 'Dia Zero', 0, ?, ?)
                                        """,
                                        UUID.randomUUID(),
                                        academyA.getId(),
                                        planA1.getId(),
                                        ts,
                                        ts))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        """
                                        INSERT INTO prescribed_exercises (
                                          id, academy_id, workout_day_id, exercise_id,
                                          position, sets, reps, created_at, updated_at
                                        ) VALUES (?, ?, ?, ?, 0, 3, '10', ?, ?)
                                        """,
                                        UUID.randomUUID(),
                                        academyA.getId(),
                                        day1.getId(),
                                        SEEDED_SUPINO_RETO_ID,
                                        ts,
                                        ts))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        """
                                        INSERT INTO prescribed_exercises (
                                          id, academy_id, workout_day_id, exercise_id,
                                          position, sets, reps, suggested_load_kg, rest_seconds,
                                          created_at, updated_at
                                        ) VALUES (?, ?, ?, ?, 99, 51, '10', 10.00, 60, ?, ?)
                                        """,
                                        UUID.randomUUID(),
                                        academyA.getId(),
                                        day1.getId(),
                                        SEEDED_SUPINO_RETO_ID,
                                        ts,
                                        ts))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        """
                                        INSERT INTO prescribed_exercises (
                                          id, academy_id, workout_day_id, exercise_id,
                                          position, sets, reps, created_at, updated_at
                                        ) VALUES (?, ?, ?, ?, 99, 3, '   ', ?, ?)
                                        """,
                                        UUID.randomUUID(),
                                        academyA.getId(),
                                        day1.getId(),
                                        SEEDED_SUPINO_RETO_ID,
                                        ts,
                                        ts))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        """
                                        INSERT INTO prescribed_exercises (
                                          id, academy_id, workout_day_id, exercise_id,
                                          position, sets, reps, suggested_load_kg, rest_seconds,
                                          created_at, updated_at
                                        ) VALUES (?, ?, ?, ?, 99, 3, '10', -1.00, 60, ?, ?)
                                        """,
                                        UUID.randomUUID(),
                                        academyA.getId(),
                                        day1.getId(),
                                        SEEDED_SUPINO_RETO_ID,
                                        ts,
                                        ts))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        """
                                        INSERT INTO prescribed_exercises (
                                          id, academy_id, workout_day_id, exercise_id,
                                          position, sets, reps, suggested_load_kg, rest_seconds,
                                          created_at, updated_at
                                        ) VALUES (?, ?, ?, ?, 99, 3, '10', 10000.00, 60, ?, ?)
                                        """,
                                        UUID.randomUUID(),
                                        academyA.getId(),
                                        day1.getId(),
                                        SEEDED_SUPINO_RETO_ID,
                                        ts,
                                        ts))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        """
                                        INSERT INTO prescribed_exercises (
                                          id, academy_id, workout_day_id, exercise_id,
                                          position, sets, reps, suggested_load_kg, rest_seconds,
                                          created_at, updated_at
                                        ) VALUES (?, ?, ?, ?, 99, 3, '10', 10.00, 601, ?, ?)
                                        """,
                                        UUID.randomUUID(),
                                        academyA.getId(),
                                        day1.getId(),
                                        SEEDED_SUPINO_RETO_ID,
                                        ts,
                                        ts))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private User createUser(String email) {
        return userRepository.saveAndFlush(
                User.createActive("Usuário Treino", email, TestPasswordHashes.VALID_BCRYPT_HASH, false));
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
