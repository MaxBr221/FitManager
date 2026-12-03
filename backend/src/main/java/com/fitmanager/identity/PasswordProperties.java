package com.fitmanager.identity;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Propriedades de criptografia de senha com BCrypt, validadas em modo fail-closed. */
@ConfigurationProperties(prefix = "fitmanager.auth.password")
public record PasswordProperties(int bcryptStrength) {

    public static final int DEFAULT_BCRYPT_STRENGTH = 10;
    public static final int MIN_BCRYPT_STRENGTH = 10;
    public static final int MAX_BCRYPT_STRENGTH = 31;

    public PasswordProperties {
        if (bcryptStrength < MIN_BCRYPT_STRENGTH || bcryptStrength > MAX_BCRYPT_STRENGTH) {
            throw new IllegalArgumentException(
                    "fitmanager.auth.password.bcrypt-strength deve estar entre 10 e 31.");
        }
    }
}
