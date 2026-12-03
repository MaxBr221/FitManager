package com.fitmanager.identity;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Propriedades de ativação e assinatura JWT. {@code jwtSecret} exige mínimo de 32 bytes UTF-8 e é
 * omitido do {@code toString()}.
 */
@ConfigurationProperties(prefix = "fitmanager.auth")
public record AuthProperties(
        Duration activationTokenTtl, String jwtSecret, Duration jwtExpiration, String jwtIssuer) {

    private static final int MIN_HS256_SECRET_BYTES = 32;

    public AuthProperties {
        Objects.requireNonNull(
                activationTokenTtl, "fitmanager.auth.activation-token-ttl é obrigatório.");
        if (activationTokenTtl.isZero() || activationTokenTtl.isNegative()) {
            throw new IllegalArgumentException(
                    "fitmanager.auth.activation-token-ttl deve ser positivo.");
        }
        if (jwtSecret == null
                || jwtSecret.isBlank()
                || jwtSecret.getBytes(StandardCharsets.UTF_8).length < MIN_HS256_SECRET_BYTES) {
            throw new IllegalArgumentException(
                    "fitmanager.auth.jwt-secret deve possuir pelo menos 32 bytes em UTF-8.");
        }
        Objects.requireNonNull(jwtExpiration, "fitmanager.auth.jwt-expiration é obrigatório.");
        if (jwtExpiration.toSeconds() < 1) {
            throw new IllegalArgumentException(
                    "fitmanager.auth.jwt-expiration deve ser de pelo menos 1 segundo.");
        }
        if (jwtIssuer == null || jwtIssuer.isBlank()) {
            throw new IllegalArgumentException("fitmanager.auth.jwt-issuer é obrigatório.");
        }
        jwtIssuer = jwtIssuer.trim();
    }

    @Override
    public String toString() {
        return "AuthProperties[activationTokenTtl="
                + activationTokenTtl
                + ", jwtSecret=[REDACTED], jwtExpiration="
                + jwtExpiration
                + ", jwtIssuer="
                + jwtIssuer
                + "]";
    }
}
