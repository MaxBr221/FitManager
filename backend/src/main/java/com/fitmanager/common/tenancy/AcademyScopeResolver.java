package com.fitmanager.common.tenancy;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ForbiddenException;
import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Resolve o escopo ativo de academia exclusivamente a partir de vínculos autenticados. */
public final class AcademyScopeResolver {

    private AcademyScopeResolver() {}

    public static AcademyScope resolve(
            Collection<AcademyMembership> memberships, UUID requestedAcademyId) {
        Objects.requireNonNull(memberships, "memberships não pode ser nulo.");

        Map<UUID, Set<MembershipRole>> activeByAcademy = groupActiveRolesByAcademy(memberships);
        if (activeByAcademy.isEmpty()) {
            throw new ForbiddenException("Usuário não possui vínculo ativo com nenhuma academia.");
        }

        if (requestedAcademyId != null) {
            Set<MembershipRole> selectedRoles = activeByAcademy.get(requestedAcademyId);
            if (selectedRoles == null) {
                throw new ForbiddenException("Acesso negado à academia selecionada.");
            }
            return new AcademyScope(requestedAcademyId, selectedRoles);
        }

        if (activeByAcademy.size() > 1) {
            throw new BusinessRuleException(
                    "Seleção explícita da academia ativa é obrigatória quando há múltiplos vínculos ativos.");
        }

        Map.Entry<UUID, Set<MembershipRole>> soleAcademy = activeByAcademy.entrySet().iterator().next();
        return new AcademyScope(soleAcademy.getKey(), soleAcademy.getValue());
    }

    private static Map<UUID, Set<MembershipRole>> groupActiveRolesByAcademy(
            Collection<AcademyMembership> memberships) {
        Map<UUID, Set<MembershipRole>> activeByAcademy = new LinkedHashMap<>();
        for (AcademyMembership membership : memberships) {
            Objects.requireNonNull(membership, "membership não pode ser nulo.");
            if (!membership.active()) {
                continue;
            }
            activeByAcademy
                    .computeIfAbsent(
                            membership.academyId(), ignored -> EnumSet.noneOf(MembershipRole.class))
                    .add(membership.role());
        }
        return activeByAcademy;
    }
}
