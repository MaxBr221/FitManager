package com.fitmanager.identity;

/** Resumo quantitativo de vínculos em uma academia por estado operacional. */
public record RoleMembershipSummary(
        long total, long active, long inactive, long pendingActivation) {}
