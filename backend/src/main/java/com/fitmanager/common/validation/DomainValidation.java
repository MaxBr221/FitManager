package com.fitmanager.common.validation;

import com.fitmanager.common.exception.BusinessRuleException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Regras compartilhadas de validação para textos, posições ordinais, prescrições e cargas numéricas.
 */
public final class DomainValidation {

    public static final int MAX_PRESCRIBED_SETS = 50;
    public static final int MAX_PRESCRIBED_REPS_LENGTH = 40;
    public static final int MAX_PRESCRIBED_REST_SECONDS = 600;
    public static final BigDecimal DEFAULT_MAX_LOAD_KG = new BigDecimal("9999.99");

    private DomainValidation() {}

    public static String requireSingleLineText(
            String rawValue,
            int maxLength,
            String requiredMessage,
            String maxLengthMessage,
            String invalidControlMessage) {
        DomainText.rejectControlCharacters(rawValue, false, invalidControlMessage);
        return DomainText.requireNonBlankWithMaxLength(
                rawValue, maxLength, requiredMessage, maxLengthMessage);
    }

    public static String normalizeOptionalSingleLineText(
            String rawValue,
            int maxLength,
            String maxLengthMessage,
            String invalidControlMessage) {
        return normalizeOptionalText(
                rawValue, maxLength, false, maxLengthMessage, invalidControlMessage);
    }

    public static String normalizeOptionalMultilineText(
            String rawValue,
            int maxLength,
            String maxLengthMessage,
            String invalidControlMessage) {
        return normalizeOptionalText(
                rawValue, maxLength, true, maxLengthMessage, invalidControlMessage);
    }

    public static int requirePositiveOrdinal(int value, String errorMessage) {
        Objects.requireNonNull(errorMessage, "errorMessage não pode ser nulo.");
        if (value < 1) {
            throw new BusinessRuleException(errorMessage);
        }
        return value;
    }

    public static int requirePositivePosition(int position) {
        return requirePositiveOrdinal(position, "Posição deve ser maior ou igual a 1.");
    }

    public static int requirePrescribedSets(int sets) {
        if (sets < 1 || sets > MAX_PRESCRIBED_SETS) {
            throw new BusinessRuleException(
                    "Quantidade de séries deve estar entre 1 e " + MAX_PRESCRIBED_SETS + ".");
        }
        return sets;
    }

    public static String normalizePrescribedReps(String rawReps) {
        return requireSingleLineText(
                rawReps,
                MAX_PRESCRIBED_REPS_LENGTH,
                "Repetições prescritas são obrigatórias.",
                "Repetições prescritas devem ter no máximo "
                        + MAX_PRESCRIBED_REPS_LENGTH
                        + " caracteres.",
                "Repetições prescritas não devem conter quebras de linha ou caracteres de"
                        + " controle.");
    }

    public static Integer normalizePrescribedRestSeconds(Integer restSeconds) {
        if (restSeconds != null
                && (restSeconds < 0 || restSeconds > MAX_PRESCRIBED_REST_SECONDS)) {
            throw new BusinessRuleException(
                    "Tempo de descanso deve estar entre 0 e "
                            + MAX_PRESCRIBED_REST_SECONDS
                            + " segundos.");
        }
        return restSeconds;
    }

    public static BigDecimal normalizeOptionalLoadKg(
            BigDecimal rawLoadKg, BigDecimal maxLoadKg, String fieldLabel) {
        return normalizeOptionalDecimal(
                rawLoadKg, BigDecimal.ZERO, true, maxLoadKg, fieldLabel, "kg");
    }

    public static BigDecimal normalizeOptionalDecimal(
            BigDecimal rawValue,
            BigDecimal minValue,
            boolean minInclusive,
            BigDecimal maxValue,
            String fieldLabel,
            String unit) {
        Objects.requireNonNull(minValue, "minValue não pode ser nulo.");
        Objects.requireNonNull(maxValue, "maxValue não pode ser nulo.");
        Objects.requireNonNull(fieldLabel, "fieldLabel não pode ser nulo.");
        Objects.requireNonNull(unit, "unit não pode ser nulo.");
        if (fieldLabel.isBlank()) {
            throw new IllegalArgumentException("fieldLabel não pode ser em branco.");
        }
        if (maxValue.compareTo(minValue) < 0) {
            throw new IllegalArgumentException("maxValue deve ser maior ou igual a minValue.");
        }
        if (rawValue == null) {
            return null;
        }
        int minCmp = rawValue.compareTo(minValue);
        boolean belowMin = minInclusive ? minCmp < 0 : minCmp <= 0;
        if (belowMin || rawValue.compareTo(maxValue) > 0) {
            String formattedUnit = unit.startsWith("%") || unit.isEmpty() ? unit : " " + unit;
            String formattedMin = minValue.toPlainString().replace('.', ',');
            String formattedMax = maxValue.toPlainString().replace('.', ',');
            String rangeText =
                    minInclusive
                            ? "deve estar entre " + formattedMin + " e " + formattedMax
                            : "deve ser maior que " + formattedMin + " e até " + formattedMax;
            throw new BusinessRuleException(fieldLabel + " " + rangeText + formattedUnit + ".");
        }
        if (rawValue.compareTo(BigDecimal.ZERO) == 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
        }
        BigDecimal stripped = rawValue.stripTrailingZeros();
        if (stripped.scale() > 2) {
            throw new BusinessRuleException(
                    fieldLabel + " deve ter no máximo 2 casas decimais.");
        }
        return stripped.setScale(2, RoundingMode.UNNECESSARY);
    }

    private static String normalizeOptionalText(
            String rawValue,
            int maxLength,
            boolean allowNewlines,
            String maxLengthMessage,
            String invalidControlMessage) {
        DomainText.rejectControlCharacters(rawValue, allowNewlines, invalidControlMessage);
        return DomainText.normalizeOptionalWithMaxLength(rawValue, maxLength, maxLengthMessage);
    }
}
