package com.fitmanager.exercise;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ConflictException;
import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gerencia vídeos externos gratuitos (YouTube/Vimeo HTTPS) vinculados a exercícios padrão e
 * personalizados, mantendo {@code exercises.video_url} sincronizado com o vídeo principal (EXE-08).
 */
@Service
@Transactional
public class ExerciseVideoAssetService {

    public static final int MAX_ACTIVE_PER_EXERCISE = 10;

    private final ExerciseRepository exerciseRepository;
    private final ExerciseVideoAssetRepository videoAssetRepository;
    private final Clock clock;

    public ExerciseVideoAssetService(
            ExerciseRepository exerciseRepository,
            ExerciseVideoAssetRepository videoAssetRepository,
            Clock clock) {
        this.exerciseRepository =
                Objects.requireNonNull(exerciseRepository, "exerciseRepository não pode ser nulo.");
        this.videoAssetRepository =
                Objects.requireNonNull(
                        videoAssetRepository, "videoAssetRepository não pode ser nulo.");
        this.clock = Objects.requireNonNull(clock, "clock não pode ser nulo.");
    }

    @Transactional(readOnly = true)
    public List<ExerciseVideoAssetResponse> listForStandard(UUID exerciseId) {
        Objects.requireNonNull(exerciseId, "exerciseId não pode ser nulo.");
        exerciseRepository
                .findGlobalById(exerciseId)
                .orElseThrow(
                        () -> new ResourceNotFoundException("Exercício padrão não encontrado."));
        return listActiveResponses(exerciseId);
    }

    public ExerciseVideoAssetResponse createForStandard(
            UUID actorUserId, UUID exerciseId, CreateExerciseVideoAssetRequest request) {
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        Objects.requireNonNull(exerciseId, "exerciseId não pode ser nulo.");
        Objects.requireNonNull(request, "request não pode ser nulo.");
        Exercise exercise =
                exerciseRepository
                        .findGlobalByIdForUpdate(exerciseId)
                        .orElseThrow(
                                () ->
                                        new ResourceNotFoundException(
                                                "Exercício padrão não encontrado."));
        return createAsset(exercise, actorUserId, request);
    }

    public ExerciseVideoAssetResponse updateForStandard(
            UUID exerciseId, UUID assetId, UpdateExerciseVideoAssetRequest request) {
        Objects.requireNonNull(exerciseId, "exerciseId não pode ser nulo.");
        Objects.requireNonNull(assetId, "assetId não pode ser nulo.");
        Objects.requireNonNull(request, "request não pode ser nulo.");
        exerciseRepository
                .findGlobalByIdForUpdate(exerciseId)
                .orElseThrow(
                        () -> new ResourceNotFoundException("Exercício padrão não encontrado."));
        return updateAsset(exerciseId, assetId, request);
    }

    public ExerciseVideoAssetResponse setPrimaryForStandard(UUID exerciseId, UUID assetId) {
        Objects.requireNonNull(exerciseId, "exerciseId não pode ser nulo.");
        Objects.requireNonNull(assetId, "assetId não pode ser nulo.");
        Exercise exercise =
                exerciseRepository
                        .findGlobalByIdForUpdate(exerciseId)
                        .orElseThrow(
                                () ->
                                        new ResourceNotFoundException(
                                                "Exercício padrão não encontrado."));
        return setPrimaryAsset(exercise, assetId);
    }

    public void deactivateForStandard(UUID exerciseId, UUID assetId) {
        Objects.requireNonNull(exerciseId, "exerciseId não pode ser nulo.");
        Objects.requireNonNull(assetId, "assetId não pode ser nulo.");
        Exercise exercise =
                exerciseRepository
                        .findGlobalByIdForUpdate(exerciseId)
                        .orElseThrow(
                                () ->
                                        new ResourceNotFoundException(
                                                "Exercício padrão não encontrado."));
        deactivateAsset(exercise, assetId);
    }

    @Transactional(readOnly = true)
    public List<ExerciseVideoAssetResponse> listForAcademy(AcademyScope scope, UUID exerciseId) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        Objects.requireNonNull(exerciseId, "exerciseId não pode ser nulo.");
        exerciseRepository
                .findReadableById(exerciseId, scope.academyId())
                .orElseThrow(() -> new ResourceNotFoundException("Exercício não encontrado."));
        return listActiveResponses(exerciseId);
    }

    public ExerciseVideoAssetResponse createForAcademy(
            AcademyScope scope,
            UUID actorUserId,
            UUID exerciseId,
            CreateExerciseVideoAssetRequest request) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        Objects.requireNonNull(exerciseId, "exerciseId não pode ser nulo.");
        Objects.requireNonNull(request, "request não pode ser nulo.");
        requireProfessional(scope);
        Exercise exercise = lockAcademyCustomExercise(scope.academyId(), exerciseId);
        return createAsset(exercise, actorUserId, request);
    }

    public ExerciseVideoAssetResponse updateForAcademy(
            AcademyScope scope,
            UUID exerciseId,
            UUID assetId,
            UpdateExerciseVideoAssetRequest request) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        Objects.requireNonNull(exerciseId, "exerciseId não pode ser nulo.");
        Objects.requireNonNull(assetId, "assetId não pode ser nulo.");
        Objects.requireNonNull(request, "request não pode ser nulo.");
        requireProfessional(scope);
        lockAcademyCustomExercise(scope.academyId(), exerciseId);
        return updateAsset(exerciseId, assetId, request);
    }

    public ExerciseVideoAssetResponse setPrimaryForAcademy(
            AcademyScope scope, UUID exerciseId, UUID assetId) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        Objects.requireNonNull(exerciseId, "exerciseId não pode ser nulo.");
        Objects.requireNonNull(assetId, "assetId não pode ser nulo.");
        requireProfessional(scope);
        Exercise exercise = lockAcademyCustomExercise(scope.academyId(), exerciseId);
        return setPrimaryAsset(exercise, assetId);
    }

    public void deactivateForAcademy(AcademyScope scope, UUID exerciseId, UUID assetId) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        Objects.requireNonNull(exerciseId, "exerciseId não pode ser nulo.");
        Objects.requireNonNull(assetId, "assetId não pode ser nulo.");
        requireProfessional(scope);
        Exercise exercise = lockAcademyCustomExercise(scope.academyId(), exerciseId);
        deactivateAsset(exercise, assetId);
    }

    private ExerciseVideoAssetResponse createAsset(
            Exercise exercise, UUID actorUserId, CreateExerciseVideoAssetRequest request) {
        ExerciseVideoUrl.ParsedVideo parsed = ExerciseVideoUrl.parseRequired(request.videoUrl());
        long activeCount = videoAssetRepository.countByExerciseIdAndActiveTrue(exercise.getId());
        if (activeCount >= MAX_ACTIVE_PER_EXERCISE) {
            throw new BusinessRuleException(
                    "Limite de "
                            + MAX_ACTIVE_PER_EXERCISE
                            + " vídeos ativos por exercício atingido.");
        }
        if (videoAssetRepository.existsByExerciseIdAndProviderAndExternalVideoIdAndActiveTrue(
                exercise.getId(), parsed.provider(), parsed.externalVideoId())) {
            throw new ConflictException("Este vídeo já está vinculado a este exercício.");
        }

        Instant now = Instant.now(clock);
        boolean shouldBePrimary = activeCount == 0 || Boolean.TRUE.equals(request.setPrimary());
        if (shouldBePrimary) {
            demoteCurrentPrimary(exercise.getId(), now);
        }

        ExerciseVideoAsset asset =
                ExerciseVideoAsset.create(
                        exercise.getId(),
                        exercise.getAcademyId(),
                        parsed,
                        request.title(),
                        request.durationSeconds(),
                        shouldBePrimary,
                        actorUserId,
                        now);
        ExerciseVideoAsset saved = videoAssetRepository.saveAndFlush(asset);

        if (shouldBePrimary) {
            exercise.updateVideoUrl(saved.getEmbedUrl(), now);
            exerciseRepository.saveAndFlush(exercise);
        }
        return ExerciseVideoAssetResponse.from(saved);
    }

    private ExerciseVideoAssetResponse updateAsset(
            UUID exerciseId, UUID assetId, UpdateExerciseVideoAssetRequest request) {
        ExerciseVideoAsset asset = lockActiveAsset(exerciseId, assetId);
        asset.updateMetadata(request.title(), request.durationSeconds(), Instant.now(clock));
        return ExerciseVideoAssetResponse.from(videoAssetRepository.saveAndFlush(asset));
    }

    private ExerciseVideoAssetResponse setPrimaryAsset(Exercise exercise, UUID assetId) {
        ExerciseVideoAsset target = lockActiveAsset(exercise.getId(), assetId);
        Instant now = Instant.now(clock);
        if (!target.isPrimary()) {
            demoteCurrentPrimary(exercise.getId(), now);
            target.promoteToPrimary(now);
            videoAssetRepository.saveAndFlush(target);
        }
        if (!Objects.equals(exercise.getVideoUrl(), target.getEmbedUrl())) {
            exercise.updateVideoUrl(target.getEmbedUrl(), now);
            exerciseRepository.saveAndFlush(exercise);
        }
        return ExerciseVideoAssetResponse.from(target);
    }

    private void deactivateAsset(Exercise exercise, UUID assetId) {
        ExerciseVideoAsset target = lockActiveAsset(exercise.getId(), assetId);
        Instant now = Instant.now(clock);
        boolean wasPrimary = target.deactivate(now);
        videoAssetRepository.saveAndFlush(target);

        if (wasPrimary) {
            ExerciseVideoAsset fallback =
                    videoAssetRepository
                            .findFirstByExerciseIdAndActiveTrueOrderByCreatedAtDescIdDesc(
                                    exercise.getId())
                            .orElse(null);
            if (fallback != null) {
                fallback.promoteToPrimary(now);
                videoAssetRepository.saveAndFlush(fallback);
                exercise.updateVideoUrl(fallback.getEmbedUrl(), now);
            } else {
                exercise.updateVideoUrl(null, now);
            }
            exerciseRepository.saveAndFlush(exercise);
        }
    }

    private void demoteCurrentPrimary(UUID exerciseId, Instant now) {
        videoAssetRepository
                .findFirstByExerciseIdAndActiveTrueAndPrimaryTrue(exerciseId)
                .ifPresent(
                        current -> {
                            current.demote(now);
                            videoAssetRepository.saveAndFlush(current);
                        });
    }

    private ExerciseVideoAsset lockActiveAsset(UUID exerciseId, UUID assetId) {
        ExerciseVideoAsset asset =
                videoAssetRepository
                        .findByIdAndExerciseIdForUpdate(assetId, exerciseId)
                        .orElseThrow(() -> new ResourceNotFoundException("Vídeo não encontrado."));
        if (!asset.isActive()) {
            throw new ResourceNotFoundException("Vídeo não encontrado.");
        }
        return asset;
    }

    private Exercise lockAcademyCustomExercise(UUID academyId, UUID exerciseId) {
        return exerciseRepository
                .findByIdAndAcademyIdForUpdate(exerciseId, academyId)
                .orElseThrow(
                        () ->
                                new ResourceNotFoundException(
                                        "Exercício personalizado não encontrado."));
    }

    private List<ExerciseVideoAssetResponse> listActiveResponses(UUID exerciseId) {
        return videoAssetRepository
                .findAllByExerciseIdAndActiveTrueOrderByPrimaryDescCreatedAtDescIdDesc(exerciseId)
                .stream()
                .map(ExerciseVideoAssetResponse::from)
                .toList();
    }

    private static void requireProfessional(AcademyScope scope) {
        if (!scope.hasRole(MembershipRole.PROFESSIONAL)) {
            throw new ForbiddenException(
                    "Apenas profissionais da academia podem gerenciar vídeos de exercícios.");
        }
    }
}
