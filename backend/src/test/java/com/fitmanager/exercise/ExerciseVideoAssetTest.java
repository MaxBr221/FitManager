package com.fitmanager.exercise;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.common.exception.BusinessRuleException;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class ExerciseVideoAssetTest {

    private static final Instant NOW = Instant.parse("2026-12-26T12:00:00Z");

    @Test
    void parsesYouTubeAndVimeoAndMasksPrivacyFieldsInToString() {
        ExerciseVideoUrl.ParsedVideo yt =
                ExerciseVideoUrl.parseRequired("https://www.youtube.com/watch?v=dQw4w9WgXcQ");
        assertThat(yt.provider()).isEqualTo(VideoProvider.YOUTUBE);
        assertThat(yt.externalVideoId()).isEqualTo("dQw4w9WgXcQ");
        assertThat(yt.embedUrl()).isEqualTo("https://www.youtube.com/embed/dQw4w9WgXcQ");

        ExerciseVideoAsset asset =
                ExerciseVideoAsset.create(
                        UUID.randomUUID(),
                        null,
                        yt,
                        "  Execução frontal  ",
                        95,
                        true,
                        UUID.randomUUID(),
                        NOW);

        assertThat(asset.getTitle()).isEqualTo("Execução frontal");
        assertThat(asset.getDurationSeconds()).isEqualTo(95);
        assertThat(asset.isPrimary()).isTrue();
        assertThat(asset.externalUrl()).isEqualTo("https://www.youtube.com/watch?v=dQw4w9WgXcQ");
        assertThat(asset.toString())
                .doesNotContain("Execução")
                .doesNotContain("dQw4w9WgXcQ");

        ExerciseVideoUrl.ParsedVideo vimeo =
                ExerciseVideoUrl.parseRequired("https://vimeo.com/123456789");
        assertThat(vimeo.provider()).isEqualTo(VideoProvider.VIMEO);
        assertThat(vimeo.embedUrl()).isEqualTo("https://player.vimeo.com/video/123456789");
    }

    @Test
    void rejectsInvalidProviderDurationOrTitleControlChars() {
        assertThatThrownBy(() -> ExerciseVideoUrl.parseRequired("https://evil.example/video.mp4"))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> ExerciseVideoUrl.parseRequired("   "))
                .isInstanceOf(BusinessRuleException.class);

        ExerciseVideoUrl.ParsedVideo yt =
                ExerciseVideoUrl.parseRequired("https://youtu.be/abc123XYZ");
        assertThatThrownBy(
                        () ->
                                ExerciseVideoAsset.create(
                                        UUID.randomUUID(),
                                        null,
                                        yt,
                                        "Linha\nInvalida",
                                        60,
                                        true,
                                        UUID.randomUUID(),
                                        NOW))
                .isInstanceOf(BusinessRuleException.class);

        assertThatThrownBy(
                        () ->
                                ExerciseVideoAsset.create(
                                        UUID.randomUUID(),
                                        null,
                                        yt,
                                        "OK",
                                        3601,
                                        true,
                                        UUID.randomUUID(),
                                        NOW))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void deactivatesAndBlocksEditingRemovedAsset() {
        ExerciseVideoUrl.ParsedVideo yt =
                ExerciseVideoUrl.parseRequired("https://youtu.be/abc123XYZ");
        ExerciseVideoAsset asset =
                ExerciseVideoAsset.create(
                        UUID.randomUUID(), null, yt, "Ângulo lateral", 45, true, UUID.randomUUID(), NOW);

        boolean wasPrimary = asset.deactivate(NOW.plusSeconds(10));
        assertThat(wasPrimary).isTrue();
        assertThat(asset.isActive()).isFalse();
        assertThat(asset.isPrimary()).isFalse();

        assertThatThrownBy(() -> asset.updateMetadata("Novo", 30, NOW.plusSeconds(20)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> asset.promoteToPrimary(NOW.plusSeconds(20)))
                .isInstanceOf(BusinessRuleException.class);
    }
}
