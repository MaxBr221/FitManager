package com.fitmanager.billing;

/** Resultado idempotente do processamento de webhook de cobrança (SAAS-06). */
public record BillingWebhookResult(String status, SubscriptionStatus subscriptionStatus) {}
