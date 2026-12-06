package com.fitmanager.identity;

import com.fitmanager.common.tenancy.MembershipRole;

/** Projeção agregada de vínculos por papel, estado ativo e situação da conta do usuário. */
public record MembershipAggregateRow(
        MembershipRole role, boolean active, UserStatus userStatus, long total) {}
