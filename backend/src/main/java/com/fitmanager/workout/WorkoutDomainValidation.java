package com.fitmanager.workout;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.validation.DomainText;

/** Validações compartilhadas de invariantes textuais e posicionais do módulo de fichas. */
final class WorkoutDomainValidation {

    private WorkoutDomainValidation() {}

    static String requireSingleLineText(
            String rawValue,
            int maxLength,
            String requiredMessage,
            String maxLengthMessage,
            String invalidControlMessage) {
        DomainText.rejectControlCharacters(rawValue, false, invalidControlMessage);
        return DomainText.requireNonBlankWithMaxLength(
                rawValue, maxLength, requiredMessage, maxLengthMessage);
    }

    static String normalizeOptionalSingleLineText(
            String rawValue,
            int maxLength,
            String maxLengthMessage,
            String invalidControlMessage) {
        DomainText.rejectControlCharacters(rawValue, false, invalidControlMessage);
        return DomainText.normalizeOptionalWithMaxLength(rawValue, maxLength, maxLengthMessage);
    }

    static String normalizeOptionalMultilineText(
            String rawValue,
            int maxLength,
            String maxLengthMessage,
            String invalidControlMessage) {
        DomainText.rejectControlCharacters(rawValue, true, invalidControlMessage);
        return DomainText.normalizeOptionalWithMaxLength(rawValue, maxLength, maxLengthMessage);
    }

    static int requirePositivePosition(int position) {
        if (position < 1) {
            throw new BusinessRuleException("Posição deve ser maior ou igual a 1.");
        }
        return position;
    }
}
