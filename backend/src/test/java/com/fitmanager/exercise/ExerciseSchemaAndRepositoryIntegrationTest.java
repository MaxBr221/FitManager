package com.fitmanager.exercise;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.academy.Academy;
import com.fitmanager.academy.AcademyRepository;
import com.fitmanager.support.IntegrationTest;
import com.fitmanager.support.TestDatabaseCleaner;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

@IntegrationTest
class ExerciseSchemaAndRepositoryIntegrationTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-12T10:00:00Z");
    private static final Instant DEACTIVATED_AT = Instant.parse("2026-12-12T12:00:00Z");

    @Autowired
    private Flyway flyway;

    @Autowired
    private ExerciseRepository exerciseRepository;

    @Autowired
    private AcademyRepository academyRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        TestDatabaseCleaner.cleanPreservingSeededStandardLibrary(jdbcTemplate);
    }

    @Test
    void flywayAppliesV10AndPersistsGlobalAndCustomExercisesWithScopedLookups() {
        assertThat(flyway.info().applied())
                .extracting(m -> m.getVersion().getVersion())
                .contains("10");

        Academy academyA = academyRepository.saveAndFlush(Academy.create("Academia Norte"));
        Academy academyB = academyRepository.saveAndFlush(Academy.create("Academia Sul"));

        Exercise global =
                exerciseRepository.saveAndFlush(
                        Exercise.createGlobal(
                                "Supino Reto Teste V10",
                                MuscleGroup.CHEST,
                                Equipment.BARBELL,
                                "Controle excêntrico de 2 segundos.",
                                "https://www.youtube.com/embed/rT7DgCr-3pg",
                                CREATED_AT));

        Exercise customA =
                Exercise.createCustom(
                        academyA.getId(),
                        "Supino Reto Guiado Teste V10",
                        MuscleGroup.CHEST,
                        Equipment.MACHINE,
                        null,
                        null,
                        CREATED_AT);
        customA.deactivate(DEACTIVATED_AT);
        exerciseRepository.saveAndFlush(customA);

        assertThat(exerciseRepository.findReadableById(global.getId(), academyA.getId()))
                .contains(global);
        assertThat(exerciseRepository.findReadableById(global.getId(), academyB.getId()))
                .contains(global);
        assertThat(exerciseRepository.findReadableById(customA.getId(), academyA.getId()))
                .contains(customA);
        assertThat(exerciseRepository.findReadableById(customA.getId(), academyB.getId()))
                .isEmpty();

        assertThat(exerciseRepository.findByIdAndAcademyId(customA.getId(), academyA.getId()))
                .contains(customA);
        assertThat(exerciseRepository.findByIdAndAcademyId(global.getId(), academyA.getId()))
                .isEmpty();
        assertThat(exerciseRepository.findByIdAndAcademyId(global.getId(), null)).isEmpty();
        assertThat(exerciseRepository.findByIdAndAcademyId(customA.getId(), academyB.getId()))
                .isEmpty();

        Exercise reloadedGlobal =
                exerciseRepository.findReadableById(global.getId(), academyA.getId()).orElseThrow();
        assertThat(reloadedGlobal.isGlobal()).isTrue();
        assertThat(reloadedGlobal.isCustom()).isFalse();
        assertThat(reloadedGlobal.getVideoUrl())
                .isEqualTo("https://www.youtube.com/embed/rT7DgCr-3pg");
        assertThat(reloadedGlobal.getCreatedAt()).isEqualTo(CREATED_AT);
        assertThat(reloadedGlobal.getUpdatedAt()).isEqualTo(CREATED_AT);

        Exercise reloadedCustom =
                exerciseRepository.findByIdAndAcademyId(customA.getId(), academyA.getId()).orElseThrow();
        assertThat(reloadedCustom.isGlobal()).isFalse();
        assertThat(reloadedCustom.isCustom()).isTrue();
        assertThat(reloadedCustom.isActive()).isFalse();
        assertThat(reloadedCustom.getCreatedAt()).isEqualTo(CREATED_AT);
        assertThat(reloadedCustom.getUpdatedAt()).isEqualTo(DEACTIVATED_AT);
        assertThat(reloadedCustom.getDeactivatedAt()).isEqualTo(DEACTIVATED_AT);
        assertThat(reloadedCustom.getMuscleGroup()).isEqualTo(MuscleGroup.CHEST);
        assertThat(reloadedCustom.getEquipment()).isEqualTo(Equipment.MACHINE);
    }

    @Test
    void enforcesScopedCaseInsensitiveNameUniquenessAndAllowsSameNameAcrossScopes() {
        Academy academyA = academyRepository.saveAndFlush(Academy.create("Academia Norte"));
        Academy academyB = academyRepository.saveAndFlush(Academy.create("Academia Sul"));

        Exercise global =
                exerciseRepository.saveAndFlush(
                        Exercise.createGlobal(
                                "Supino Teste Unicidade",
                                MuscleGroup.CHEST,
                                Equipment.BARBELL,
                                null,
                                null,
                                CREATED_AT));

        Exercise customA =
                exerciseRepository.saveAndFlush(
                        Exercise.createCustom(
                                academyA.getId(),
                                "Supino Teste Unicidade",
                                MuscleGroup.CHEST,
                                Equipment.DUMBBELL,
                                null,
                                null,
                                CREATED_AT));

        Exercise customB =
                exerciseRepository.saveAndFlush(
                        Exercise.createCustom(
                                academyB.getId(),
                                "supino teste unicidade",
                                MuscleGroup.CHEST,
                                Equipment.MACHINE,
                                null,
                                null,
                                CREATED_AT));

        assertThat(global.getId()).isNotEqualTo(customA.getId());
        assertThat(customA.getId()).isNotEqualTo(customB.getId());

        assertThatThrownBy(
                        () ->
                                exerciseRepository.saveAndFlush(
                                        Exercise.createGlobal(
                                                "SUPINO TESTE UNICIDADE",
                                                MuscleGroup.CHEST,
                                                Equipment.BARBELL,
                                                null,
                                                null,
                                                CREATED_AT)))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(
                        () ->
                                exerciseRepository.saveAndFlush(
                                        Exercise.createCustom(
                                                academyA.getId(),
                                                "supino teste unicidade",
                                                MuscleGroup.CHEST,
                                                Equipment.CABLE,
                                                null,
                                                null,
                                                CREATED_AT)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void enforcesPostgresCheckConstraintsForEnumsBlankNameVideoUrlAndDeactivationState() {
        Timestamp createdAt = Timestamp.from(CREATED_AT);

        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        """
                                        INSERT INTO exercises (id, academy_id, name, active, created_at, updated_at, deactivated_at)
                                        VALUES (?, NULL, '   ', TRUE, ?, ?, NULL)
                                        """,
                                        UUID.randomUUID(),
                                        createdAt,
                                        createdAt))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        """
                                        INSERT INTO exercises (id, academy_id, name, muscle_group, active, created_at, updated_at, deactivated_at)
                                        VALUES (?, NULL, 'Agachamento', 'INVALID_GROUP', TRUE, ?, ?, NULL)
                                        """,
                                        UUID.randomUUID(),
                                        createdAt,
                                        createdAt))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        """
                                        INSERT INTO exercises (id, academy_id, name, equipment, active, created_at, updated_at, deactivated_at)
                                        VALUES (?, NULL, 'Agachamento', 'INVALID_EQ', TRUE, ?, ?, NULL)
                                        """,
                                        UUID.randomUUID(),
                                        createdAt,
                                        createdAt))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        """
                                        INSERT INTO exercises (id, academy_id, name, video_url, active, created_at, updated_at, deactivated_at)
                                        VALUES (?, NULL, 'Agachamento', 'http://youtube.com/watch?v=1', TRUE, ?, ?, NULL)
                                        """,
                                        UUID.randomUUID(),
                                        createdAt,
                                        createdAt))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        """
                                        INSERT INTO exercises (id, academy_id, name, active, created_at, updated_at, deactivated_at)
                                        VALUES (?, NULL, 'Agachamento', TRUE, ?, ?, ?)
                                        """,
                                        UUID.randomUUID(),
                                        createdAt,
                                        createdAt,
                                        createdAt))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        """
                                        INSERT INTO exercises (id, academy_id, name, active, created_at, updated_at, deactivated_at)
                                        VALUES (?, NULL, 'Agachamento', FALSE, ?, ?, NULL)
                                        """,
                                        UUID.randomUUID(),
                                        createdAt,
                                        createdAt))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void listsVisibleExercisesOrderedByNameAndChecksScopedNameExistence() {
        Academy academyA = academyRepository.saveAndFlush(Academy.create("Academia Norte"));
        Academy academyB = academyRepository.saveAndFlush(Academy.create("Academia Sul"));

        Exercise globalZumba =
                exerciseRepository.saveAndFlush(
                        Exercise.createGlobal(
                                "Zumba Cardio Teste V10",
                                MuscleGroup.CARDIO,
                                Equipment.BODYWEIGHT,
                                null,
                                null,
                                CREATED_AT));
        Exercise globalAgachamento =
                exerciseRepository.saveAndFlush(
                        Exercise.createGlobal(
                                "aaa agachamento teste v10",
                                MuscleGroup.QUADRICEPS,
                                Equipment.BARBELL,
                                null,
                                null,
                                CREATED_AT));
        Exercise customA =
                exerciseRepository.saveAndFlush(
                        Exercise.createCustom(
                                academyA.getId(),
                                "Remada Unilateral Teste V10",
                                MuscleGroup.BACK,
                                Equipment.DUMBBELL,
                                null,
                                null,
                                CREATED_AT));
        Exercise customB =
                exerciseRepository.saveAndFlush(
                        Exercise.createCustom(
                                academyB.getId(),
                                "Bíceps Exclusivo B Teste V10",
                                MuscleGroup.BICEPS,
                                Equipment.CABLE,
                                null,
                                null,
                                CREATED_AT));

        var visibleA = exerciseRepository.findAllVisibleByAcademyId(academyA.getId());
        assertThat(visibleA)
                .containsSubsequence(globalAgachamento, customA, globalZumba)
                .doesNotContain(customB);

        var visibleB = exerciseRepository.findAllVisibleByAcademyId(academyB.getId());
        assertThat(visibleB)
                .containsSubsequence(globalAgachamento, customB, globalZumba)
                .doesNotContain(customA);

        assertThat(
                        exerciseRepository.existsGlobalByNormalizedName(
                                "\t AAA AGACHAMENTO TESTE V10 \n"))
                .isTrue();
        assertThat(exerciseRepository.existsGlobalByNormalizedName("Remada Unilateral Teste V10"))
                .isFalse();
        assertThat(exerciseRepository.existsGlobalByNormalizedName("   ")).isFalse();

        assertThat(
                        exerciseRepository.existsCustomByAcademyIdAndNormalizedName(
                                academyA.getId(), "\t remada unilateral teste v10 \n"))
                .isTrue();
        assertThat(
                        exerciseRepository.existsCustomByAcademyIdAndNormalizedName(
                                academyB.getId(), "remada unilateral teste v10"))
                .isFalse();
        assertThat(
                        exerciseRepository.existsCustomByAcademyIdAndNormalizedName(
                                academyA.getId(), "aaa agachamento teste v10"))
                .isFalse();
        assertThat(
                        exerciseRepository.existsCustomByAcademyIdAndNormalizedName(
                                null, "remada unilateral teste v10"))
                .isFalse();
    }
}
