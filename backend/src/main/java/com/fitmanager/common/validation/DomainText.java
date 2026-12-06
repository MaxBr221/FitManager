package com.fitmanager.common.validation;

import com.fitmanager.common.exception.BusinessRuleException;

/** Utilitários compartilhados de normalização e validação textual de invariantes de domínio. */
public final class DomainText {

    private DomainText() {}

    public static String requireNonBlank(String value, String requiredMessage) {
        if (value == null || value.isBlank()) {
            throw new BusinessRuleException(requiredMessage);
        }
        return value.trim();
    }

    public static String requireNonBlankWithMaxLength(
            String value, int maxLength, String requiredMessage, String maxLengthMessage) {
        String trimmed = requireNonBlank(value, requiredMessage);
        if (trimmed.length() > maxLength) {
            throw new BusinessRuleException(maxLengthMessage);
        }
        return trimmed;
    }

    public static String normalizeOptional(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    public static String normalizeOptionalWithMaxLength(
            String value, int maxLength, String maxLengthMessage) {
        String trimmed = normalizeOptional(value);
        if (trimmed == null) {
            return null;
        }
        if (trimmed.length() > maxLength) {
            throw new BusinessRuleException(maxLengthMessage);
        }
        return trimmed;
    }
}
