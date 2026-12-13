package com.fitmanager.exercise;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ConflictException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

@Tag("unit")
class StandardExerciseServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-13T10:00:00Z");

    private final ExerciseRepository exerciseRepository = mock(ExerciseRepository.class);
    private final Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private final StandardExerciseService service =
            new StandardExerciseService(exerciseRepository, clock);

    @Test
    void createsListsGetsAndUpdatesStandardExercises() {
        when(exerciseRepository.existsGlobalByNormalizedName("Supino Reto")).thenReturn(false);
        when(exerciseRepository.saveAndFlush(any(Exercise.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        StandardExerciseResponse created =
                service.create(
                        new SaveStandardExerciseCommand(
                                "  Supino Reto  ",
                                MuscleGroup.CHEST,
                                Equipment.BARBELL,
                                "  Execução em banco reto  ",
                                "  https://www.youtube.com/embed/rT7DgCr-3pg  "));

        assertThat(created.id()).isNotNull();
        assertThat(created.name()).isEqualTo("Supino Reto");
        assertThat(created.muscleGroup()).isEqualTo(MuscleGroup.CHEST);
        assertThat(created.equipment()).isEqualTo(Equipment.BARBELL);
        assertThat(created.description()).isEqualTo("Execução em banco reto");
        assertThat(created.videoUrl()).isEqualTo("https://www.youtube.com/embed/rT7DgCr-3pg");
        assertThat(created.active()).isTrue();
        assertThat(created.createdAt()).isEqualTo(FIXED_NOW);
        assertThat(created.updatedAt()).isEqualTo(FIXED_NOW);
        assertThat(created.deactivatedAt()).isNull();

        Exercise stored =
                Exercise.createGlobal(
                        "Supino Reto",
                        MuscleGroup.CHEST,
                        Equipment.BARBELL,
                        "Execução em banco reto",
                        "https://www.youtube.com/embed/rT7DgCr-3pg",
                        FIXED_NOW);
        when(exerciseRepository.findAllGlobal()).thenReturn(List.of(stored));
        when(exerciseRepository.findAllGlobalByActive(true)).thenReturn(List.of(stored));
        when(exerciseRepository.findAllGlobalByActive(false)).thenReturn(List.of());

        assertThat(service.list(null)).hasSize(1);
        assertThat(service.list(true)).hasSize(1);
        assertThat(service.list(false)).isEmpty();
        verify(exerciseRepository).findAllGlobal();
        verify(exerciseRepository).findAllGlobalByActive(true);
        verify(exerciseRepository).findAllGlobalByActive(false);

        when(exerciseRepository.findGlobalById(stored.getId())).thenReturn(Optional.of(stored));
        assertThat(service.getById(stored.getId()).name()).isEqualTo("Supino Reto");

        Instant updateNow = FIXED_NOW.plusSeconds(120);
        Clock mutableClock = Clock.fixed(updateNow, ZoneOffset.UTC);
        StandardExerciseService updatingService =
                new StandardExerciseService(exerciseRepository, mutableClock);

        when(exerciseRepository.existsGlobalByNormalizedNameAndIdNot("Supino Reto", stored.getId()))
                .thenReturn(false);
        StandardExerciseResponse updatedSameName =
                updatingService.update(
                        stored.getId(),
                        new SaveStandardExerciseCommand(
                                "Supino Reto",
                                MuscleGroup.CHEST,
                                Equipment.DUMBBELL,
                                "  ",
                                ""));
        assertThat(updatedSameName.equipment()).isEqualTo(Equipment.DUMBBELL);
        assertThat(updatedSameName.description()).isNull();
        assertThat(updatedSameName.videoUrl()).isNull();
        assertThat(updatedSameName.active()).isTrue();
        assertThat(updatedSameName.deactivatedAt()).isNull();
        assertThat(updatedSameName.updatedAt()).isEqualTo(updateNow);

        StandardExerciseResponse clearedOptionals =
                updatingService.update(
                        stored.getId(),
                        new SaveStandardExerciseCommand(
                                "Supino Reto", null, null, "   ", null));
        assertThat(clearedOptionals.muscleGroup()).isNull();
        assertThat(clearedOptionals.equipment()).isNull();
        assertThat(clearedOptionals.description()).isNull();

        Instant deactivatedAt = FIXED_NOW.plusSeconds(60);
        stored.deactivate(deactivatedAt);
        StandardExerciseResponse updatedInactive =
                updatingService.update(
                        stored.getId(),
                        new SaveStandardExerciseCommand(
                                "Supino Reto Inativo",
                                MuscleGroup.CHEST,
                                Equipment.MACHINE,
                                "Atualizado mesmo inativo",
                                null));
        assertThat(updatedInactive.name()).isEqualTo("Supino Reto Inativo");
        assertThat(updatedInactive.active()).isFalse();
        assertThat(updatedInactive.deactivatedAt()).isEqualTo(deactivatedAt);
        assertThat(updatedInactive.updatedAt()).isEqualTo(updateNow);
    }

    @Test
    void rejectsDuplicateGlobalNameOnCreateAndUpdate() {
        when(exerciseRepository.existsGlobalByNormalizedName("Supino Reto")).thenReturn(true);

        assertThatThrownBy(
                        () ->
                                service.create(
                                        new SaveStandardExerciseCommand(
                                                "  Supino Reto  ",
                                                MuscleGroup.CHEST,
                                                Equipment.BARBELL,
                                                null,
                                                null)))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Já existe um exercício padrão com este nome.");
        verify(exerciseRepository, never()).saveAndFlush(any());

        Exercise stored =
                Exercise.createGlobal(
                        "Agachamento Livre",
                        MuscleGroup.QUADRICEPS,
                        Equipment.BARBELL,
                        null,
                        null,
                        FIXED_NOW);
        when(exerciseRepository.findGlobalById(stored.getId())).thenReturn(Optional.of(stored));
        when(exerciseRepository.existsGlobalByNormalizedNameAndIdNot("Supino Reto", stored.getId()))
                .thenReturn(true);

        assertThatThrownBy(
                        () ->
                                service.update(
                                        stored.getId(),
                                        new SaveStandardExerciseCommand(
                                                "  Supino Reto ",
                                                MuscleGroup.CHEST,
                                                Equipment.BARBELL,
                                                null,
                                                null)))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Já existe um exercício padrão com este nome.");
        assertThat(stored.getName()).isEqualTo("Agachamento Livre");
        verify(exerciseRepository, never()).saveAndFlush(stored);
    }

    @Test
    void rejectsDomainInvariantsAndMissingOrCustomExercisesWithNotFound() {
        assertThatThrownBy(
                        () ->
                                service.create(
                                        new SaveStandardExerciseCommand(
                                                "Supino",
                                                MuscleGroup.CHEST,
                                                Equipment.BARBELL,
                                                null,
                                                "http://youtube.com/watch?v=123")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("URL do vídeo demonstrativo deve usar HTTPS válido.");
        verify(exerciseRepository, never()).saveAndFlush(any());

        UUID missingId = UUID.randomUUID();
        when(exerciseRepository.findGlobalById(missingId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getById(missingId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Exercício padrão não encontrado.");
        assertThatThrownBy(
                        () ->
                                service.update(
                                        missingId,
                                        new SaveStandardExerciseCommand(
                                                "Novo", null, null, null, null)))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Exercício padrão não encontrado.");
    }

    @Test
    void translatesConcurrentGlobalNameConstraintViolationToConflictWithoutMaskingOtherIntegrityErrors() {
        DataIntegrityViolationException uniqueViolation =
                new DataIntegrityViolationException(
                        "could not execute statement",
                        new SQLException(
                                "ERROR: duplicate key value violates unique constraint"
                                        + " \"uq_exercises_global_name\"",
                                "23505"));
        when(exerciseRepository.existsGlobalByNormalizedName("Supino Concorrente"))
                .thenReturn(false);
        when(exerciseRepository.saveAndFlush(any(Exercise.class))).thenThrow(uniqueViolation);

        assertThatThrownBy(
                        () ->
                                service.create(
                                        new SaveStandardExerciseCommand(
                                                "Supino Concorrente",
                                                MuscleGroup.CHEST,
                                                Equipment.BARBELL,
                                                null,
                                                null)))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Já existe um exercício padrão com este nome.");

        Exercise stored =
                Exercise.createGlobal(
                        "Agachamento Base",
                        MuscleGroup.QUADRICEPS,
                        Equipment.BARBELL,
                        null,
                        null,
                        FIXED_NOW);
        when(exerciseRepository.findGlobalById(stored.getId())).thenReturn(Optional.of(stored));
        when(exerciseRepository.existsGlobalByNormalizedNameAndIdNot(
                        "Supino Concorrente", stored.getId()))
                .thenReturn(false);

        assertThatThrownBy(
                        () ->
                                service.update(
                                        stored.getId(),
                                        new SaveStandardExerciseCommand(
                                                "Supino Concorrente",
                                                MuscleGroup.CHEST,
                                                Equipment.BARBELL,
                                                null,
                                                null)))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Já existe um exercício padrão com este nome.");

        DataIntegrityViolationException unrelatedViolation =
                new DataIntegrityViolationException(
                        "could not execute statement",
                        new SQLException("ERROR: foreign key violation", "23503"));
        when(exerciseRepository.saveAndFlush(any(Exercise.class))).thenThrow(unrelatedViolation);

        assertThatThrownBy(
                        () ->
                                service.create(
                                        new SaveStandardExerciseCommand(
                                                "Outro Exercício", null, null, null, null)))
                .isSameAs(unrelatedViolation);
    }

    @Test
    void updatesAndClearsStandardExerciseVideoPreservingOtherAttributes() {
        Exercise stored =
                Exercise.createGlobal(
                        "Supino Inclinado",
                        MuscleGroup.CHEST,
                        Equipment.DUMBBELL,
                        "Banco inclinado a 30 graus.",
                        null,
                        FIXED_NOW);
        Instant deactivatedAt = FIXED_NOW.plusSeconds(60);
        stored.deactivate(deactivatedAt);

        Instant videoUpdatedAt = FIXED_NOW.plusSeconds(300);
        StandardExerciseService videoService =
                new StandardExerciseService(
                        exerciseRepository, Clock.fixed(videoUpdatedAt, ZoneOffset.UTC));
        when(exerciseRepository.findGlobalById(stored.getId())).thenReturn(Optional.of(stored));
        when(exerciseRepository.saveAndFlush(any(Exercise.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        StandardExerciseResponse updated =
                videoService.updateVideo(
                        stored.getId(),
                        new UpdateExerciseVideoCommand(
                                "  https://youtu.be/rT7DgCr-3pg?si=tracking123  "));

        assertThat(updated.name()).isEqualTo("Supino Inclinado");
        assertThat(updated.muscleGroup()).isEqualTo(MuscleGroup.CHEST);
        assertThat(updated.equipment()).isEqualTo(Equipment.DUMBBELL);
        assertThat(updated.description()).isEqualTo("Banco inclinado a 30 graus.");
        assertThat(updated.active()).isFalse();
        assertThat(updated.deactivatedAt()).isEqualTo(deactivatedAt);
        assertThat(updated.videoUrl()).isEqualTo("https://www.youtube.com/embed/rT7DgCr-3pg");
        assertThat(updated.updatedAt()).isEqualTo(videoUpdatedAt);
        verify(exerciseRepository, times(1)).saveAndFlush(stored);

        assertThatThrownBy(
                        () ->
                                videoService.updateVideo(
                                        stored.getId(),
                                        new UpdateExerciseVideoCommand(
                                                "https://evil.com/embed/rT7DgCr-3pg")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage(
                        "URL do vídeo demonstrativo deve apontar para um vídeo válido do YouTube"
                                + " ou Vimeo.");
        assertThat(stored.getVideoUrl()).isEqualTo("https://www.youtube.com/embed/rT7DgCr-3pg");
        verify(exerciseRepository, times(1)).saveAndFlush(stored);

        StandardExerciseResponse clearedBlank =
                videoService.updateVideo(stored.getId(), new UpdateExerciseVideoCommand("   "));
        assertThat(clearedBlank.videoUrl()).isNull();

        videoService.updateVideo(
                stored.getId(), new UpdateExerciseVideoCommand("https://vimeo.com/123456789"));
        StandardExerciseResponse clearedNull =
                videoService.updateVideo(stored.getId(), new UpdateExerciseVideoCommand(null));
        assertThat(clearedNull.videoUrl()).isNull();
        assertThat(clearedNull.active()).isFalse();
        assertThat(clearedNull.deactivatedAt()).isEqualTo(deactivatedAt);

        UUID missingId = UUID.randomUUID();
        when(exerciseRepository.findGlobalById(missingId)).thenReturn(Optional.empty());
        assertThatThrownBy(
                        () ->
                                videoService.updateVideo(
                                        missingId,
                                        new UpdateExerciseVideoCommand(
                                                "https://vimeo.com/123456789")))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Exercício padrão não encontrado.");
    }

    @Test
    void deactivatesAndReactivatesStandardExerciseIdempotently() {
        Exercise global =
                Exercise.createGlobal(
                        "Remada Curvada",
                        MuscleGroup.BACK,
                        Equipment.BARBELL,
                        null,
                        null,
                        FIXED_NOW.minusSeconds(120));
        when(exerciseRepository.findGlobalById(global.getId())).thenReturn(Optional.of(global));
        when(exerciseRepository.saveAndFlush(any(Exercise.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        StandardExerciseResponse deactivated = service.deactivate(global.getId());
        assertThat(deactivated.active()).isFalse();
        assertThat(deactivated.deactivatedAt()).isEqualTo(FIXED_NOW);
        assertThat(deactivated.updatedAt()).isEqualTo(FIXED_NOW);

        Instant later = FIXED_NOW.plusSeconds(300);
        StandardExerciseService laterService =
                new StandardExerciseService(
                        exerciseRepository, Clock.fixed(later, ZoneOffset.UTC));
        StandardExerciseResponse idempotentDeactivate = laterService.deactivate(global.getId());
        assertThat(idempotentDeactivate.active()).isFalse();
        assertThat(idempotentDeactivate.deactivatedAt()).isEqualTo(FIXED_NOW);
        assertThat(idempotentDeactivate.updatedAt()).isEqualTo(FIXED_NOW);

        StandardExerciseResponse reactivated = laterService.reactivate(global.getId());
        assertThat(reactivated.active()).isTrue();
        assertThat(reactivated.deactivatedAt()).isNull();
        assertThat(reactivated.updatedAt()).isEqualTo(later);

        StandardExerciseResponse idempotentReactivate = service.reactivate(global.getId());
        assertThat(idempotentReactivate.active()).isTrue();
        assertThat(idempotentReactivate.deactivatedAt()).isNull();
        assertThat(idempotentReactivate.updatedAt()).isEqualTo(later);

        UUID missingId = UUID.randomUUID();
        when(exerciseRepository.findGlobalById(missingId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.deactivate(missingId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Exercício padrão não encontrado.");
        assertThatThrownBy(() -> service.reactivate(missingId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Exercício padrão não encontrado.");

        assertThatThrownBy(() -> service.deactivate(null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.reactivate(null))
                .isInstanceOf(NullPointerException.class);
    }
}
