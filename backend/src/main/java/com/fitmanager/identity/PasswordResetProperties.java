package com.fitmanager.identity;

import java.time.Duration;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Propriedades do token temporário de recuperação de senha (AUT-10). */
@ConfigurationProperties(prefix = "fitmanager.auth.password-reset")
public record PasswordResetProperties(Duration tokenTtl) {

    public static final Duration DEFAULT_TOKEN_TTL = Duration.ofHours(1);

    public PasswordResetProperties {
        Objects.requireNonNull(
                tokenTtl, "fitmanager.auth.password-reset.token-ttl é obrigatório.");
        if (tokenTtl.isZero() || tokenTtl.isNegative()) {
            throw new IllegalArgumentException(
                    "fitmanager.auth.password-reset.token-ttl deve ser positivo.");
        }
    }
}
