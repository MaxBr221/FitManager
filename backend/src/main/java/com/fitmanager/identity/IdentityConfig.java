package com.fitmanager.identity;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuração padrão de beans de identidade. Registra {@link NoOpPasswordResetTokenDelivery} via
 * {@code @Bean @ConditionalOnMissingBean} (ordem determinística no Spring Boot) enquanto {@code
 * NOT-03} não integra envio real por e-mail.
 */
@Configuration
public class IdentityConfig {

    @Bean
    @ConditionalOnMissingBean(PasswordResetTokenDelivery.class)
    public PasswordResetTokenDelivery passwordResetTokenDelivery() {
        return new NoOpPasswordResetTokenDelivery();
    }
}
