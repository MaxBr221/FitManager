package com.fitmanager.billing;

/** Resultado da varredura administrativa de expiração de assinaturas inadimplentes (SAAS-07). */
public record ExpireOverdueSubscriptionsResponse(int expiredCount, int graceDays) {}
