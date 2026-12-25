package com.fitmanager.identity;

import com.fitmanager.common.tenancy.MembershipRole;
import java.util.Objects;

/** Dados normalizados para provisionamento de acesso e vínculo em uma academia. */
public record ProvisionAcademyAccessCommand(String name, String email, MembershipRole role) {

    public ProvisionAcademyAccessCommand {
        name = User.normalizeName(name);
        email = User.normalizeEmail(email);
        Objects.requireNonNull(role, "role não pode ser nulo.");
    }

    @Override
    public String toString() {
        return "ProvisionAcademyAccessCommand[role=" + role + "]";
    }
}
