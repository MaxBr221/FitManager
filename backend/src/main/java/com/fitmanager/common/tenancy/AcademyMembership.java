package com.fitmanager.common.tenancy;

import java.util.Objects;
import java.util.UUID;

/** Vínculo autenticado de um usuário com uma academia sob determinado papel operacional. */
public record AcademyMembership(UUID academyId, MembershipRole role, boolean active) {

    public AcademyMembership {
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Objects.requireNonNull(role, "role não pode ser nulo.");
    }
}
