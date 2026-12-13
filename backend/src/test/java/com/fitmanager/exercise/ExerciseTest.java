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
        assertThat(custom.getVideoUrl()).isEqualTo("https://www.youtube.com/watch?v=old");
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
}
