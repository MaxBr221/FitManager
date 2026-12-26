package com.fitmanager.billing;

import java.nio.charset.StandardCharsets;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Propriedades fail-closed da integração de cobrança e webhooks (SAAS-06). Quando {@code enabled =
 * true}, {@code webhookSecret} deve possuir ao menos 32 bytes UTF-8.
 */
@ConfigurationProperties(prefix = "fitmanager.billing")
public record BillingProperties(
        boolean enabled, String provider, String webhookSecret, int billingCycleDays) {

    public static final int MIN_WEBHOOK_SECRET_BYTES = 32;
    public static final String DEFAULT_PROVIDER = "NOOP_SANDBOX";

    public BillingProperties {
        provider = (provider == null || provider.isBlank()) ? DEFAULT_PROVIDER : provider.trim();
        webhookSecret = webhookSecret == null ? "" : webhookSecret;
        if (billingCycleDays < 1 || billingCycleDays > 366) {
            throw new IllegalArgumentException(
                    "fitmanager.billing.billing-cycle-days deve estar entre 1 e 366.");
        }
        if (enabled
                && webhookSecret.getBytes(StandardCharsets.UTF_8).length
                        < MIN_WEBHOOK_SECRET_BYTES) {
            throw new IllegalArgumentException(
                    "fitmanager.billing.webhook-secret deve ter no mínimo "
                            + MIN_WEBHOOK_SECRET_BYTES
                            + " bytes UTF-8 quando BILLING_ENABLED=true.");
        }
    }

    @Override
    public String toString() {
        return "BillingProperties[enabled="
                + enabled
                + ", provider="
                + provider
                + ", billingCycleDays="
                + billingCycleDays
                + "]";
    }
}
