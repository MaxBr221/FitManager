package com.fitmanager.identity;

import java.time.Instant;

/**
 * Porta de entrega de tokens de recuperação de senha (AUT-10). A implementação real de envio por
 * e-mail pertence a {@code NOT-03}.
 */
public interface PasswordResetTokenDelivery {

    void deliver(String email, String rawToken, Instant expiresAt);
}
