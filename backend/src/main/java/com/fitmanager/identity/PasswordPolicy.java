package com.fitmanager.identity;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.validation.DomainText;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/**
 * Política de validação de senha em texto puro e formato de hash BCrypt exigido no domínio.
 *
 * <p>Mantém limite máximo de 72 bytes UTF-8 para evitar truncagem silenciosa pelo algoritmo BCrypt.
 */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 8;
    public static final int MAX_UTF8_BYTES = 72;

    private static final Pattern BCRYPT_HASH_PATTERN =
            Pattern.compile("^\\$2[aby]\\$(?:1[0-9]|2[0-9]|3[01])\\$[./0-9A-Za-z]{53}$");

    private PasswordPolicy() {}

    public static void validateRawPassword(String rawPassword) {
        if (rawPassword == null || rawPassword.isBlank()) {
            throw new BusinessRuleException("Senha é obrigatória.");
        }
        int utf8Bytes = rawPassword.getBytes(StandardCharsets.UTF_8).length;
        if (rawPassword.length() < MIN_LENGTH || utf8Bytes > MAX_UTF8_BYTES) {
            throw new BusinessRuleException(
                    "Senha deve ter entre 8 caracteres e 72 bytes em UTF-8.");
        }
    }

    public static String requireBcryptHash(String passwordHash, String blankMessage) {
        String validated = DomainText.requireNonBlank(passwordHash, blankMessage);
        if (!BCRYPT_HASH_PATTERN.matcher(validated).matches()) {
            throw new BusinessRuleException("Hash de senha deve estar codificado em BCrypt válido.");
        }
        return validated;
    }
}
