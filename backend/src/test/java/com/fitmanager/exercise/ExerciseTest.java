package com.fitmanager.exercise;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyIsolationPolicy;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class ExerciseTest {

    private static final UUID ACADEMY_A = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID ACADEMY_B = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final Instant CREATED_AT = Instant.parse("2026-12-12T10:00:00Z");
    private static final Instant UPDATED_AT = Instant.parse("2026-12-12T11:00:00Z");

    @Test
    void createsGlobalAndCustomExercisesWithNormalizedFieldsAndOptionalBlankValuesAsNull() {
        Exercise global =
                Exercise.createGlobal(
                        "  Supino Reto  ",
                        MuscleGroup.CHEST,
                        Equipment.BARBELL,
                        "  Execução controlada no banco reto  ",
                        "  https://www.youtube.com/embed/rT7DgCr-3pg  ",
                        CREATED_AT);

        assertThat(global.getId()).isNotNull();
        assertThat(global.getAcademyId()).isNull();
        assertThat(global.isGlobal()).isTrue();
        assertThat(global.isCustom()).isFalse();
        assertThat(global.getName()).isEqualTo("Supino Reto");
        assertThat(global.getMuscleGroup()).isEqualTo(MuscleGroup.CHEST);
        assertThat(global.getEquipment()).isEqualTo(Equipment.BARBELL);
        assertThat(global.getDescription()).isEqualTo("Execução controlada no banco reto");
        assertThat(global.getVideoUrl()).isEqualTo("https://www.youtube.com/embed/rT7DgCr-3pg");
        assertThat(global.isActive()).isTrue();
        assertThat(global.getCreatedAt()).isEqualTo(CREATED_AT);
        assertThat(global.getUpdatedAt()).isEqualTo(CREATED_AT);
        assertThat(global.getDeactivatedAt()).isNull();

        Exercise globalMinimal =
                Exercise.createGlobal("  Prancha Simples  ", null, null, null, null, CREATED_AT);
        assertThat(globalMinimal.isGlobal()).isTrue();
        assertThat(globalMinimal.getName()).isEqualTo("Prancha Simples");
        assertThat(globalMinimal.getMuscleGroup()).isNull();
        assertThat(globalMinimal.getEquipment()).isNull();
        assertThat(globalMinimal.getDescription()).isNull();
        assertThat(globalMinimal.getVideoUrl()).isNull();

        Exercise customMinimal =
                Exercise.createCustom(
                        ACADEMY_A, "  Agachamento Búlgaro  ", null, null, "   ", "", CREATED_AT);

        assertThat(customMinimal.getId()).isNotNull();
        assertThat(customMinimal.getAcademyId()).isEqualTo(ACADEMY_A);
        assertThat(customMinimal.isGlobal()).isFalse();
        assertThat(customMinimal.isCustom()).isTrue();
        assertThat(customMinimal.getName()).isEqualTo("Agachamento Búlgaro");
        assertThat(customMinimal.getMuscleGroup()).isNull();
        assertThat(customMinimal.getEquipment()).isNull();
        assertThat(customMinimal.getDescription()).isNull();
        assertThat(customMinimal.getVideoUrl()).isNull();
        assertThat(customMinimal.isActive()).isTrue();
        assertThat(customMinimal.getDeactivatedAt()).isNull();
    }

    @Test
    void rejectsInvalidNameDescriptionVideoUrlAndRequiredScopeArguments() {
        assertThatThrownBy(
                        () ->
                                Exercise.createGlobal(
                                        "   ", null, null, null, null, CREATED_AT))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Nome do exercício é obrigatório.");
        assertThatThrownBy(
                        () ->
                                Exercise.createGlobal(
                                        "A".repeat(121), null, null, null, null, CREATED_AT))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Nome do exercício deve ter no máximo 120 caracteres.");
        assertThatThrownBy(
                        () ->
                                Exercise.createGlobal(
                                        "Supino",
                                        null,
                                        null,
                                        "x".repeat(1001),
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Descrição do exercício deve ter no máximo 1000 caracteres.");
        assertThatThrownBy(
                        () ->
                                Exercise.createGlobal(
                                        "Supino",
                                        null,
                                        null,
                                        null,
                                        "http://youtube.com/watch?v=123",
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("URL do vídeo demonstrativo deve usar HTTPS válido.");
        assertThatThrownBy(
                        () ->
                                Exercise.createGlobal(
                                        "Supino",
                                        null,
                                        null,
                                        null,
                                        "javascript:alert(1)",
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("URL do vídeo demonstrativo deve usar HTTPS válido.");
        assertThatThrownBy(
                        () ->
                                Exercise.createGlobal(
                                        "Supino", null, null, null, "https://", CREATED_AT))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("URL do vídeo demonstrativo deve usar HTTPS válido.");
        assertThatThrownBy(
                        () ->
                                Exercise.createGlobal(
                                        "Supino",
                                        null,
                                        null,
                                        null,
                                        "https://user:pass@youtube.com/watch?v=123",
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("URL do vídeo demonstrativo deve usar HTTPS válido.");
        assertThatThrownBy(
                        () ->
                                Exercise.createGlobal(
                                        "Supino",
                                        null,
                                        null,
                                        null,
                                        "https://youtube.com/" + "a".repeat(481),
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("URL do vídeo demonstrativo deve ter no máximo 500 caracteres.");
        assertThatThrownBy(
                        () ->
                                Exercise.createCustom(
                                        null, "Supino", null, null, null, null, CREATED_AT))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("academyId não pode ser nulo.");
    }

    @Test
    void rejectsControlCharactersInNameAndInvalidControlCharactersInDescription() {
        for (String invalidName :
                java.util.List.of(
                        "\nSupino",
                        "Supino\n",
                        "Supino\nReto",
                        "Supino\rReto",
                        "Supino\tReto",
                        "Supino\u0000",
                        "\u0000")) {
            assertThatThrownBy(
                            () ->
                                    Exercise.createGlobal(
                                            invalidName, null, null, null, null, CREATED_AT))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessage(
                            "Nome do exercício não deve conter quebras de linha ou caracteres de"
                                    + " controle.");
        }

        Exercise multiline =
                Exercise.createGlobal(
                        "Supino Reto",
                        MuscleGroup.CHEST,
                        Equipment.BARBELL,
                        "Fase excêntrica controlada.\nPausa curta.\tRetorno explosivo.",
                        null,
                        CREATED_AT);
        assertThat(multiline.getDescription())
                .isEqualTo("Fase excêntrica controlada.\nPausa curta.\tRetorno explosivo.");

        for (String invalidDescription :
                java.util.List.of("\u0000", "Desc\u0000", "Texto\u0000inválido", "Texto\u0007inválido")) {
            assertThatThrownBy(
                            () ->
                                    Exercise.createGlobal(
                                            "Supino Reto",
                                            null,
                                            null,
                                            invalidDescription,
                                            null,
                                            CREATED_AT))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessage("Descrição do exercício contém caracteres de controle inválidos.");
        }
    }

    @Test
    void updatesDetailsAtomicallyAndTogglesActiveStateIdempotently() {
        Exercise custom =
                Exercise.createCustom(
                        ACADEMY_A,
                        "Remada Curvada",
                        MuscleGroup.BACK,
                        Equipment.BARBELL,
                        "Pegada pronada",
                        "https://www.youtube.com/watch?v=old",
                        CREATED_AT);

        assertThatThrownBy(
                        () ->
                                custom.updateDetails(
                                        "  Remada Nova  ",
                                        MuscleGroup.OTHER,
                                        Equipment.DUMBBELL,
                                        "Nova descrição",
                                        "http://insegura.com/video",
                                        UPDATED_AT))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("URL do vídeo demonstrativo deve usar HTTPS válido.");

        assertThat(custom.getName()).isEqualTo("Remada Curvada");
        assertThat(custom.getMuscleGroup()).isEqualTo(MuscleGroup.BACK);
        assertThat(custom.getEquipment()).isEqualTo(Equipment.BARBELL);
        assertThat(custom.getDescription()).isEqualTo("Pegada pronada");
        assertThat(custom.getVideoUrl()).isEqualTo("https://www.youtube.com/embed/old");
        assertThat(custom.getUpdatedAt()).isEqualTo(CREATED_AT);

        custom.updateDetails(
                "  Remada Serrote  ",
                null,
                null,
                "   ",
                "",
                UPDATED_AT);

        assertThat(custom.getName()).isEqualTo("Remada Serrote");
        assertThat(custom.getMuscleGroup()).isNull();
        assertThat(custom.getEquipment()).isNull();
        assertThat(custom.getDescription()).isNull();
        assertThat(custom.getVideoUrl()).isNull();
        assertThat(custom.getCreatedAt()).isEqualTo(CREATED_AT);
        assertThat(custom.getUpdatedAt()).isEqualTo(UPDATED_AT);

        Instant deactivatedAt = UPDATED_AT.plusSeconds(60);
        custom.deactivate(deactivatedAt);
        assertThat(custom.isActive()).isFalse();
        assertThat(custom.getDeactivatedAt()).isEqualTo(deactivatedAt);
        assertThat(custom.getUpdatedAt()).isEqualTo(deactivatedAt);

        custom.deactivate(deactivatedAt.plusSeconds(30));
        assertThat(custom.getDeactivatedAt()).isEqualTo(deactivatedAt);
        assertThat(custom.getUpdatedAt()).isEqualTo(deactivatedAt);

        Instant reactivatedAt = deactivatedAt.plusSeconds(120);
        custom.reactivate(reactivatedAt);
        assertThat(custom.isActive()).isTrue();
        assertThat(custom.getDeactivatedAt()).isNull();
        assertThat(custom.getUpdatedAt()).isEqualTo(reactivatedAt);

        custom.reactivate(reactivatedAt.plusSeconds(30));
        assertThat(custom.getUpdatedAt()).isEqualTo(reactivatedAt);
    }

    @Test
    void enforcesAcademyIsolationPolicyForGlobalAndCustomExercises() {
        Exercise global =
                Exercise.createGlobal(
                        "Prancha Abdominal", MuscleGroup.CORE, Equipment.BODYWEIGHT, null, null, CREATED_AT);
        Exercise customAcademyA =
                Exercise.createCustom(
                        ACADEMY_A, "Puxada Específica", MuscleGroup.BACK, Equipment.CABLE, null, null, CREATED_AT);

        AcademyScope scopeA = new AcademyScope(ACADEMY_A, Set.of(MembershipRole.PROFESSIONAL));
        AcademyScope scopeB = new AcademyScope(ACADEMY_B, Set.of(MembershipRole.PROFESSIONAL));

        assertThatCode(
                        () ->
                                AcademyIsolationPolicy.requireReadableSharedOrOwned(
                                        scopeA, global.getAcademyId()))
                .doesNotThrowAnyException();
        assertThatCode(
                        () ->
                                AcademyIsolationPolicy.requireReadableSharedOrOwned(
                                        scopeA, customAcademyA.getAcademyId()))
                .doesNotThrowAnyException();
        assertThatCode(
                        () ->
                                AcademyIsolationPolicy.requireMutableOwned(
                                        scopeA, customAcademyA.getAcademyId()))
                .doesNotThrowAnyException();

        assertThatThrownBy(
                        () ->
                                AcademyIsolationPolicy.requireMutableOwned(
                                        scopeA, global.getAcademyId()))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("Recurso global compartilhado não pode ser alterado pela academia.");

        assertThatThrownBy(
                        () ->
                                AcademyIsolationPolicy.requireReadableSharedOrOwned(
                                        scopeB, customAcademyA.getAcademyId()))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Recurso não encontrado.");

        assertThatThrownBy(
                        () ->
                                AcademyIsolationPolicy.requireMutableOwned(
                                        scopeB, customAcademyA.getAcademyId()))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Recurso não encontrado.");
    }

    @Test
    void canonicalizesTrustedYouTubeAndVimeoVideoUrlsAndRejectsUntrustedOrMalformedLinks() {
        for (String youtubeVariant :
                java.util.List.of(
                        "https://www.youtube.com/embed/rT7DgCr-3pg",
                        "https://youtube.com/watch?v=rT7DgCr-3pg",
                        "https://www.youtube.com/watch?t=12s&v=rT7DgCr-3pg&feature=share",
                        "https://m.youtube.com/watch?v=rT7DgCr-3pg",
                        "https://youtu.be/rT7DgCr-3pg?si=tracking123",
                        "https://www.youtube.com/shorts/rT7DgCr-3pg?si=xyz",
                        "https://www.youtube.com/live/rT7DgCr-3pg?feature=share",
                        "https://www.youtube-nocookie.com/embed/rT7DgCr-3pg?rel=0")) {
            Exercise exercise =
                    Exercise.createGlobal(
                            "Supino Reto", null, null, null, youtubeVariant, CREATED_AT);
            assertThat(exercise.getVideoUrl())
                    .isEqualTo("https://www.youtube.com/embed/rT7DgCr-3pg");
        }

        for (String vimeoVariant :
                java.util.List.of(
                        "https://vimeo.com/123456789",
                        "https://vimeo.com/123456789?share=copy",
                        "https://player.vimeo.com/video/123456789?h=abcdef")) {
            Exercise exercise =
                    Exercise.createGlobal(
                            "Supino Reto", null, null, null, vimeoVariant, CREATED_AT);
            assertThat(exercise.getVideoUrl())
                    .isEqualTo("https://player.vimeo.com/video/123456789");
        }

        for (String invalidControlVideoUrl :
                java.util.List.of(
                        "\n",
                        "\t",
                        "\nhttps://youtu.be/rT7DgCr-3pg",
                        "https://youtu.be/rT7DgCr-3pg\n",
                        "https://youtu.be/rT7DgCr-3pg\u0000",
                        "\u0000")) {
            assertThatThrownBy(
                            () ->
                                    Exercise.createGlobal(
                                            "Supino",
                                            null,
                                            null,
                                            null,
                                            invalidControlVideoUrl,
                                            CREATED_AT))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessage("URL do vídeo demonstrativo contém caracteres de controle inválidos.");
        }

        assertThatThrownBy(
                        () ->
                                Exercise.createGlobal(
                                        "Supino",
                                        null,
                                        null,
                                        null,
                                        "https://www.youtube.com:8443/embed/rT7DgCr-3pg",
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("URL do vídeo demonstrativo deve usar HTTPS válido.");

        for (String untrustedOrBrokenVideoUrl :
                java.util.List.of(
                        "https://evil.com/embed/rT7DgCr-3pg",
                        "https://youtube.com.evil.com/watch?v=rT7DgCr-3pg",
                        "https://localhost/embed/rT7DgCr-3pg",
                        "https://www.youtube.com/watch?list=PL12345",
                        "https://www.youtube.com/channel/UC123456",
                        "https://www.youtube.com/embed/ab",
                        "https://www.youtube.com/embed/rT7DgCr-3pg/extra",
                        "https://youtu.be/",
                        "https://youtu.be/rT7DgCr-3pg/extra",
                        "https://www.youtube-nocookie.com/watch?v=rT7DgCr-3pg",
                        "https://vimeo.com/notnumeric",
                        "https://vimeo.com/123",
                        "https://player.vimeo.com/123456789")) {
            assertThatThrownBy(
                            () ->
                                    Exercise.createGlobal(
                                            "Supino",
                                            null,
                                            null,
                                            null,
                                            untrustedOrBrokenVideoUrl,
                                            CREATED_AT))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessage(
                            "URL do vídeo demonstrativo deve apontar para um vídeo válido do"
                                    + " YouTube ou Vimeo.");
        }
    }

    @Test
    void updatesAndClearsOnlyVideoUrlPreservingOtherExerciseAttributes() {
        Exercise exercise =
                Exercise.createGlobal(
                        "Agachamento Livre",
                        MuscleGroup.QUADRICEPS,
                        Equipment.BARBELL,
                        "Descrição preservada",
                        null,
                        CREATED_AT);
        Instant deactivatedAt = CREATED_AT.plusSeconds(30);
        exercise.deactivate(deactivatedAt);

        exercise.updateVideoUrl("  https://youtu.be/rT7DgCr-3pg?t=30  ", UPDATED_AT);

        assertThat(exercise.getName()).isEqualTo("Agachamento Livre");
        assertThat(exercise.getMuscleGroup()).isEqualTo(MuscleGroup.QUADRICEPS);
        assertThat(exercise.getEquipment()).isEqualTo(Equipment.BARBELL);
        assertThat(exercise.getDescription()).isEqualTo("Descrição preservada");
        assertThat(exercise.isActive()).isFalse();
        assertThat(exercise.getDeactivatedAt()).isEqualTo(deactivatedAt);
        assertThat(exercise.getVideoUrl()).isEqualTo("https://www.youtube.com/embed/rT7DgCr-3pg");
        assertThat(exercise.getUpdatedAt()).isEqualTo(UPDATED_AT);

        Instant clearedBlankAt = UPDATED_AT.plusSeconds(60);
        exercise.updateVideoUrl("   ", clearedBlankAt);
        assertThat(exercise.getVideoUrl()).isNull();
        assertThat(exercise.getUpdatedAt()).isEqualTo(clearedBlankAt);

        exercise.updateVideoUrl("https://vimeo.com/123456789", clearedBlankAt.plusSeconds(10));
        Instant clearedNullAt = clearedBlankAt.plusSeconds(20);
        exercise.updateVideoUrl(null, clearedNullAt);

        assertThat(exercise.getVideoUrl()).isNull();
        assertThat(exercise.getUpdatedAt()).isEqualTo(clearedNullAt);
        assertThat(exercise.isActive()).isFalse();
        assertThat(exercise.getDeactivatedAt()).isEqualTo(deactivatedAt);
        assertThat(exercise.getName()).isEqualTo("Agachamento Livre");
        assertThat(exercise.getDescription()).isEqualTo("Descrição preservada");
    }
}
