package com.fitmanager.common.validation;

import com.fitmanager.common.exception.BusinessRuleException;
import java.util.Locale;
import java.util.regex.Pattern;

/** Utilitários compartilhados de normalização e validação textual de invariantes de domínio. */
public final class DomainText {

    public static final int MAX_NAME_LENGTH = 120;
    public static final int MAX_EMAIL_LENGTH = 254;
    public static final int MAX_PHONE_LENGTH = 30;
    public static final String EMAIL_REGEX = "^[^\\s@]+@[^\\s@.]+(?:\\.[^\\s@.]+)+$";
    private static final Pattern SIMPLE_EMAIL_PATTERN = Pattern.compile(EMAIL_REGEX);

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

    /** Remove apenas espaços laterais (' '), preservando quebras de linha/controle para validação. */
    public static String normalizeOptionalPreservingControlChars(String value) {
        String trimmed = trimLateralSpacesPreservingEmpty(value);
        return trimmed == null || trimmed.isEmpty() ? null : trimmed;
    }

    /** Remove apenas espaços laterais (' '), preservando string vazia e controles para diferenciação. */
    public static String trimLateralSpacesPreservingEmpty(String value) {
        if (value == null) {
            return null;
        }
        int start = 0;
        int end = value.length();
        while (start < end && value.charAt(start) == ' ') {
            start++;
        }
        while (end > start && value.charAt(end - 1) == ' ') {
            end--;
        }
        return start == end ? "" : value.substring(start, end);
    }

    /** Remove espaços Unicode laterais via {@link String#strip()}, sem suprimir bytes nulos. */
    public static String stripOptional(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.strip();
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

    public static String rejectControlCharacters(
            String value, boolean allowMultilineWhitespace, String invalidControlMessage) {
        if (value == null) {
            return null;
        }
        boolean hasForbiddenControl =
                value.codePoints()
                        .anyMatch(
                                cp ->
                                        Character.isISOControl(cp)
                                                && (!allowMultilineWhitespace
                                                        || (cp != '\n'
                                                                && cp != '\r'
                                                                && cp != '\t')));
        if (hasForbiddenControl) {
            throw new BusinessRuleException(invalidControlMessage);
        }
        return value;
    }

    public static String normalizeOptionalEmail(
            String value, String maxLengthMessage, String invalidMessage) {
        String normalized = normalizeOptionalWithMaxLength(value, MAX_EMAIL_LENGTH, maxLengthMessage);
        if (normalized == null) {
            return null;
        }
        return normalizeValidEmail(normalized, invalidMessage);
    }

    public static String normalizeRequiredEmail(
            String value, String requiredMessage, String maxLengthMessage, String invalidMessage) {
        String normalized =
                requireNonBlankWithMaxLength(value, MAX_EMAIL_LENGTH, requiredMessage, maxLengthMessage);
        return normalizeValidEmail(normalized, invalidMessage);
    }

    private static String normalizeValidEmail(String trimmedEmail, String invalidMessage) {
        String lowerCased = trimmedEmail.toLowerCase(Locale.ROOT);
        if (!SIMPLE_EMAIL_PATTERN.matcher(lowerCased).matches()) {
            throw new BusinessRuleException(invalidMessage);
        }
        return lowerCased;
    }
}
