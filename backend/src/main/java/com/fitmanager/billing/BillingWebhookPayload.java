package com.fitmanager.billing;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;

/** Payload normalizado de webhook de cobrança autenticado via HMAC-SHA256 (SAAS-06). */
public record BillingWebhookPayload(
        @NotBlank(message = "eventId é obrigatório.")
                @Size(max = 120, message = "eventId deve ter no máximo 120 caracteres.")
                String eventId,
        @NotNull(message = "eventType é obrigatório.") BillingWebhookEventType eventType,
        @NotBlank(message = "provider é obrigatório.")
                @Size(max = 40, message = "provider deve ter no máximo 40 caracteres.")
                String provider,
        @NotBlank(message = "externalSubscriptionId é obrigatório.")
                @Size(max = 120, message = "externalSubscriptionId deve ter no máximo 120 caracteres.")
                String externalSubscriptionId,
        Instant periodStart,
        Instant periodEnd) {}
