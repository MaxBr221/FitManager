package com.fitmanager.common.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.common.exception.BusinessRuleException;
import java.math.BigDecimal;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class DomainValidationTest {

    @Test
    void normalizesDecimalLoadsIncludingZeroScientificNotationAndScale() {
        assertThat(
                        DomainValidation.normalizeOptionalLoadKg(
                                null, DomainValidation.DEFAULT_MAX_LOAD_KG, "Carga"))
                .isNull();
        assertThat(
                        DomainValidation.normalizeOptionalLoadKg(
                                new BigDecimal("0.000"),
                                DomainValidation.DEFAULT_MAX_LOAD_KG,
                                "Carga"))
                .isEqualByComparingTo("0.00")
                .satisfies(load -> assertThat(load.scale()).isEqualTo(2));
        assertThat(
                        DomainValidation.normalizeOptionalLoadKg(
                                new BigDecimal("1E+3"),
                                DomainValidation.DEFAULT_MAX_LOAD_KG,
                                "Carga"))
                .isEqualByComparingTo("1000.00")
                .satisfies(load -> assertThat(load.scale()).isEqualTo(2));
        assertThat(
                        DomainValidation.normalizeOptionalLoadKg(
                                new BigDecimal("42.500"),
                                DomainValidation.DEFAULT_MAX_LOAD_KG,
                                "Carga"))
                .isEqualByComparingTo("42.50")
                .satisfies(load -> assertThat(load.scale()).isEqualTo(2));

        assertThatThrownBy(
                        () ->
                                DomainValidation.normalizeOptionalLoadKg(
                                        new BigDecimal("10000.00"),
                                        DomainValidation.DEFAULT_MAX_LOAD_KG,
                                        "Carga sugerida"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Carga sugerida deve estar entre 0 e 9999,99 kg.");
        assertThatThrownBy(
                        () ->
                                DomainValidation.normalizeOptionalLoadKg(
                                        new BigDecimal("12.345"),
                                        DomainValidation.DEFAULT_MAX_LOAD_KG,
                                        "Carga"))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void validatesConfigurationArgumentsFailFastRegardlessOfValue() {
        assertThatThrownBy(
                        () ->
                                DomainValidation.normalizeOptionalLoadKg(
                                        null, null, "Carga"))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                DomainValidation.normalizeOptionalLoadKg(
                                        null, DomainValidation.DEFAULT_MAX_LOAD_KG, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                DomainValidation.normalizeOptionalLoadKg(
                                        null, DomainValidation.DEFAULT_MAX_LOAD_KG, "   "))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () ->
                                DomainValidation.normalizeOptionalLoadKg(
                                        null, new BigDecimal("-1.00"), "Carga"))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> DomainValidation.requirePositiveOrdinal(1, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () -> DomainValidation.requirePositiveOrdinal(0, "Ordem inválida."))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Ordem inválida.");
    }
}
