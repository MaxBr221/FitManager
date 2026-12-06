package com.fitmanager.academy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.common.exception.BusinessRuleException;
import java.time.Instant;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class AcademyTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-04T12:00:00Z");
    private static final Instant UPDATED_AT = Instant.parse("2026-12-04T13:00:00Z");

    @Test
    void createsAcademyWithNormalizedFieldsAndOptionalBlankValuesAsNull() {
        Academy full =
                Academy.create(
                        "  FitManager Centro  ",
                        "  CONTATO@FitManager.COM  ",
                        "  +55 11 99999-0000  ",
                        "  Av. Paulista, 1000  ",
                        CREATED_AT);

        assertThat(full.getId()).isNotNull();
        assertThat(full.getName()).isEqualTo("FitManager Centro");
        assertThat(full.getEmail()).isEqualTo("contato@fitmanager.com");
        assertThat(full.getPhone()).isEqualTo("+55 11 99999-0000");
        assertThat(full.getAddress()).isEqualTo("Av. Paulista, 1000");
        assertThat(full.isActive()).isTrue();
        assertThat(full.getCreatedAt()).isEqualTo(CREATED_AT);
        assertThat(full.getUpdatedAt()).isEqualTo(CREATED_AT);

        Academy minimal = Academy.create("FitManager Sul", "   ", "", null, CREATED_AT);
        assertThat(minimal.getEmail()).isNull();
        assertThat(minimal.getPhone()).isNull();
        assertThat(minimal.getAddress()).isNull();
    }

    @Test
    void rejectsInvalidNameEmailPhoneAndAddressLengths() {
        assertThatThrownBy(() -> Academy.create("   ", null, null, null, CREATED_AT))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Nome da academia é obrigatório.");
        assertThatThrownBy(() -> Academy.create("A".repeat(121), null, null, null, CREATED_AT))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Nome da academia deve ter no máximo 120 caracteres.");
        assertThatThrownBy(() -> Academy.create("Centro", "invalido", null, null, CREATED_AT))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("E-mail da academia deve ser válido.");
        assertThatThrownBy(
                        () ->
                                Academy.create(
                                        "Centro", "contato@localhost", null, null, CREATED_AT))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("E-mail da academia deve ser válido.");
        assertThatThrownBy(() -> Academy.create("Centro", "a@.com", null, null, CREATED_AT))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("E-mail da academia deve ser válido.");
        assertThatThrownBy(
                        () ->
                                Academy.create(
                                        "Centro",
                                        "a".repeat(247) + "@fit.com",
                                        null,
                                        null,
                                        CREATED_AT))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("E-mail da academia deve ter no máximo 254 caracteres.");
        assertThatThrownBy(() -> Academy.create("Centro", null, "1".repeat(31), null, CREATED_AT))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Telefone da academia deve ter no máximo 30 caracteres.");
        assertThatThrownBy(() -> Academy.create("Centro", null, null, "x".repeat(256), CREATED_AT))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Endereço da academia deve ter no máximo 255 caracteres.");
    }

    @Test
    void updatesDetailsAndTogglesActiveStateIdempotently() {
        Academy academy =
                Academy.create(
                        "Nome Antigo",
                        "antigo@fit.com",
                        "11911112222",
                        "Rua A, 10",
                        CREATED_AT);

        academy.updateDetails("  Nome Novo  ", "  ", null, "  Rua B, 20  ", UPDATED_AT);

        assertThat(academy.getName()).isEqualTo("Nome Novo");
        assertThat(academy.getEmail()).isNull();
        assertThat(academy.getPhone()).isNull();
        assertThat(academy.getAddress()).isEqualTo("Rua B, 20");
        assertThat(academy.getCreatedAt()).isEqualTo(CREATED_AT);
        assertThat(academy.getUpdatedAt()).isEqualTo(UPDATED_AT);

        Instant deactivatedAt = UPDATED_AT.plusSeconds(60);
        academy.deactivate(deactivatedAt);
        assertThat(academy.isActive()).isFalse();
        assertThat(academy.getUpdatedAt()).isEqualTo(deactivatedAt);

        academy.deactivate(deactivatedAt.plusSeconds(30));
        assertThat(academy.getUpdatedAt()).isEqualTo(deactivatedAt);

        Instant reactivatedAt = deactivatedAt.plusSeconds(120);
        academy.reactivate(reactivatedAt);
        assertThat(academy.isActive()).isTrue();
        assertThat(academy.getUpdatedAt()).isEqualTo(reactivatedAt);

        academy.reactivate(reactivatedAt.plusSeconds(30));
        assertThat(academy.getUpdatedAt()).isEqualTo(reactivatedAt);
    }
}
