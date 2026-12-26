package com.fitmanager.billing;

/** Estados do ciclo de vida de uma assinatura SaaS de academia (SAAS-06, SAAS-07). */
public enum SubscriptionStatus {
    PENDING_PAYMENT,
    ACTIVE,
    PAST_DUE,
    CANCELLED,
    EXPIRED;

    public boolean isOpen() {
        return this == PENDING_PAYMENT || this == ACTIVE || this == PAST_DUE;
    }
}
