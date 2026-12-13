package com.fitmanager.exercise;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

@Tag("unit")
class ExerciseCatalogServiceTest {

    private static final UUID ACADEMY_ID =
            UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID FOREIGN_ACADEMY_ID =
            UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
    private static final AcademyScope PROFESSIONAL_SCOPE =
            new AcademyScope(ACADEMY_ID, Set.of(MembershipRole.PROFESSIONAL));
    private static final AcademyScope STUDENT_SCOPE =
            new AcademyScope(ACADEMY_ID, Set.of(MembershipRole.STUDENT));
    private static final Instant FIXED_NOW = Instant.parse("2026-12-13T10:00:00Z");

    private final ExerciseRepository exerciseRepository = mock(ExerciseRepository.class);
    private final ExerciseCatalogService service = new ExerciseCatalogService(exerciseRepository);

    @Test
    void searchesCatalogWithDefaultAndExplicitQueriesMappingOriginsWithoutLeakingAcademyId() {
        Exercise globalExercise =
                Exercise.createGlobal(
                        "Supino Reto",
                        MuscleGroup.CHEST,
                        Equipment.BARBELL,
                        "Execução controlada.",
                        "https://www.youtube.com/embed/rT7DgCr-3pg",
                        FIXED_NOW);
        Exercise customExercise =
                Exercise.createCustom(
                        ACADEMY_ID,
                        "Supino Articulado Academia",
                        MuscleGroup.CHEST,
                        Equipment.MACHINE,
                        "Equipamento próprio.",
                        null,
                        FIXED_NOW);

        ExerciseCatalogQuery defaults = ExerciseCatalogQuery.defaults();
        when(exerciseRepository.searchActiveCatalog(ACADEMY_ID, defaults))
                .thenReturn(
                        new PageImpl<>(
                                List.of(globalExercise, customExercise),
                                PageRequest.of(0, 20),
                                2));

        ExercisePageResponse defaultResponse = service.searchCatalog(PROFESSIONAL_SCOPE, null);

        verify(exerciseRepository).searchActiveCatalog(ACADEMY_ID, defaults);
        assertThat(defaultResponse.page()).isZero();
        assertThat(defaultResponse.size()).isEqualTo(20);
        assertThat(defaultResponse.totalElements()).isEqualTo(2);
        assertThat(defaultResponse.totalPages()).isEqualTo(1);
        assertThat(defaultResponse.items()).hasSize(2);

        ExerciseResponse first = defaultResponse.items().get(0);
        assertThat(first.id()).isEqualTo(globalExercise.getId());
        assertThat(first.name()).isEqualTo("Supino Reto");
        assertThat(first.muscleGroup()).isEqualTo(MuscleGroup.CHEST);
        assertThat(first.equipment()).isEqualTo(Equipment.BARBELL);
        assertThat(first.description()).isEqualTo("Execução controlada.");
        assertThat(first.videoUrl()).isEqualTo("https://www.youtube.com/embed/rT7DgCr-3pg");
        assertThat(first.origin()).isEqualTo(ExerciseOrigin.GLOBAL);
        assertThat(first.active()).isTrue();
        assertThat(first.createdAt()).isEqualTo(FIXED_NOW);
        assertThat(first.updatedAt()).isEqualTo(FIXED_NOW);
        assertThat(first.deactivatedAt()).isNull();

        ExerciseResponse second = defaultResponse.items().get(1);
        assertThat(second.id()).isEqualTo(customExercise.getId());
        assertThat(second.origin()).isEqualTo(ExerciseOrigin.CUSTOM);
        assertThat(second.createdAt()).isEqualTo(FIXED_NOW);
        assertThat(second.updatedAt()).isEqualTo(FIXED_NOW);

        ExerciseCatalogQuery filteredQuery =
                ExerciseCatalogQuery.of(
                        "supino",
                        MuscleGroup.CHEST,
                        Equipment.MACHINE,
                        ExerciseOriginFilter.CUSTOM,
                        1,
                        10);
        when(exerciseRepository.searchActiveCatalog(ACADEMY_ID, filteredQuery))
                .thenReturn(new PageImpl<>(List.of(customExercise), PageRequest.of(1, 10), 11));

        ExercisePageResponse filteredResponse =
                service.searchCatalog(STUDENT_SCOPE, filteredQuery);

        verify(exerciseRepository).searchActiveCatalog(ACADEMY_ID, filteredQuery);
        assertThat(filteredResponse.page()).isEqualTo(1);
        assertThat(filteredResponse.size()).isEqualTo(10);
        assertThat(filteredResponse.totalElements()).isEqualTo(11);
        assertThat(filteredResponse.items()).containsExactly(second);
    }

    @Test
    void returnsReadableExerciseByIdAndEnforcesDefenseInDepthIsolation() {
        Exercise deactivatedCustom =
                Exercise.createCustom(
                        ACADEMY_ID,
                        "Crucifixo Antigo",
                        MuscleGroup.CHEST,
                        Equipment.DUMBBELL,
                        null,
                        null,
                        FIXED_NOW);
        Instant deactivatedAt = FIXED_NOW.plusSeconds(60);
        deactivatedCustom.deactivate(deactivatedAt);

        when(exerciseRepository.findReadableById(deactivatedCustom.getId(), ACADEMY_ID))
                .thenReturn(Optional.of(deactivatedCustom));

        ExerciseResponse found = service.getById(STUDENT_SCOPE, deactivatedCustom.getId());

        assertThat(found.id()).isEqualTo(deactivatedCustom.getId());
        assertThat(found.origin()).isEqualTo(ExerciseOrigin.CUSTOM);
        assertThat(found.active()).isFalse();
        assertThat(found.createdAt()).isEqualTo(FIXED_NOW);
        assertThat(found.updatedAt()).isEqualTo(deactivatedAt);
        assertThat(found.deactivatedAt()).isEqualTo(deactivatedAt);

        UUID missingId = UUID.fromString("cccccccc-cccc-4ccc-8ccc-cccccccccccc");
        when(exerciseRepository.findReadableById(missingId, ACADEMY_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getById(STUDENT_SCOPE, missingId))
                .isInstanceOf(ResourceNotFoundException.class);

        Exercise leakedForeignExercise =
                Exercise.createCustom(
                        FOREIGN_ACADEMY_ID,
                        "Privado Estrangeiro",
                        MuscleGroup.BACK,
                        Equipment.CABLE,
                        null,
                        null,
                        FIXED_NOW);
        when(exerciseRepository.findReadableById(leakedForeignExercise.getId(), ACADEMY_ID))
                .thenReturn(Optional.of(leakedForeignExercise));

        assertThatThrownBy(() -> service.getById(STUDENT_SCOPE, leakedForeignExercise.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void rejectsNullScopeOrExerciseIdGuards() {
        UUID exerciseId = UUID.randomUUID();
        assertThatThrownBy(() -> service.searchCatalog(null, ExerciseCatalogQuery.defaults()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.getById(null, exerciseId))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.getById(PROFESSIONAL_SCOPE, null))
                .isInstanceOf(NullPointerException.class);
        verifyNoInteractions(exerciseRepository);
    }
}
