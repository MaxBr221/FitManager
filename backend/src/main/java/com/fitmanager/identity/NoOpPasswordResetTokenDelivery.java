package com.fitmanager.identity;

import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Adaptador padrão enquanto o envio por e-mail ({@code NOT-03}) não está integrado. Nunca registra
 * e-mail nem token bruto em logs.
 */
class NoOpPasswordResetTokenDelivery implements PasswordResetTokenDelivery {

    private static final Logger LOG =
            LoggerFactory.getLogger(NoOpPasswordResetTokenDelivery.class);

    @Override
    public void deliver(String email, String rawToken, Instant expiresAt) {
        LOG.info(
                "Token de recuperação de senha emitido (expiresAt={}). Entrega por e-mail"
                        + " pendente de NOT-03.",
                expiresAt);
    }
}
