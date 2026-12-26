package com.fitmanager.exercise;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ExerciseVideoAssetRepository extends JpaRepository<ExerciseVideoAsset, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
            "SELECT v FROM ExerciseVideoAsset v"
                    + " WHERE v.id = :id AND v.exerciseId = :exerciseId")
    Optional<ExerciseVideoAsset> findByIdAndExerciseIdForUpdate(
            @Param("id") UUID id, @Param("exerciseId") UUID exerciseId);

    List<ExerciseVideoAsset> findAllByExerciseIdAndActiveTrueOrderByPrimaryDescCreatedAtDescIdDesc(
            UUID exerciseId);

    long countByExerciseIdAndActiveTrue(UUID exerciseId);

    boolean existsByExerciseIdAndProviderAndExternalVideoIdAndActiveTrue(
            UUID exerciseId, VideoProvider provider, String externalVideoId);

    Optional<ExerciseVideoAsset> findFirstByExerciseIdAndActiveTrueAndPrimaryTrue(UUID exerciseId);

    Optional<ExerciseVideoAsset> findFirstByExerciseIdAndActiveTrueOrderByCreatedAtDescIdDesc(
            UUID exerciseId);
}
