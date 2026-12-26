package com.fitmanager.billing;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/** Payload para criação de uma nova assinatura SaaS de academia (SAAS-06). */
public record CreateSubscriptionRequest(
        @NotNull(message = "Academia é obrigatória.") UUID academyId,
        @NotNull(message = "Plano é obrigatório.") UUID planId) {}
