package com.fitmanager.billing;

/** Eventos normalizados recebidos do gateway de pagamento via webhook (SAAS-06). */
public enum BillingWebhookEventType {
    PAYMENT_CONFIRMED,
    PAYMENT_FAILED,
    SUBSCRIPTION_CANCELLED,
    SUBSCRIPTION_EXPIRED
}
