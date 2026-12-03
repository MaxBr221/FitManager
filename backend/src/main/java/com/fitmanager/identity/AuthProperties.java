package com.fitmanager.identity;

import java.time.Duration;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Propriedades de expiração de credenciais de ativação de acesso. */
@ConfigurationProperties(prefix = "fitmanager.auth")
public record AuthProperties(Duration activationTokenTtl) {

    public AuthProperties {
        Objects.requireNonNull(
                activationTokenTtl, "fitmanager.auth.activation-token-ttl é obrigatório.");
        if (activationTokenTtl.isZero() || activationTokenTtl.isNegative()) {
            throw new IllegalArgumentException(
                    "fitmanager.auth.activation-token-ttl deve ser positivo.");
        }
    }
}
