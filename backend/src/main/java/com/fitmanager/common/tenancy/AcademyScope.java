package com.fitmanager.common.tenancy;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Escopo organizacional ativo resolvido no servidor a partir de vínculos autenticados. */
public record AcademyScope(UUID academyId, Set<MembershipRole> roles) {

    public AcademyScope {
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Objects.requireNonNull(roles, "roles não pode ser nulo.");
        roles = Set.copyOf(roles);
        if (roles.isEmpty()) {
            throw new IllegalArgumentException("AcademyScope exige ao menos um papel ativo.");
        }
    }

    public boolean hasRole(MembershipRole role) {
        return roles.contains(Objects.requireNonNull(role, "role não pode ser nulo."));
    }
}
