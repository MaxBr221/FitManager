package com.fitmanager.billing;

import jakarta.validation.constraints.Size;

/** Payload opcional para registrar motivo do cancelamento de assinatura (SAAS-07). */
public record CancelSubscriptionRequest(
        @Size(
                        max = Subscription.MAX_CANCELLATION_REASON_LENGTH,
                        message = "Motivo do cancelamento deve ter no máximo 500 caracteres.")
                String reason) {}
