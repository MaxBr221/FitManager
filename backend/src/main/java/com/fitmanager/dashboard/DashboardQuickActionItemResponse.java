package com.fitmanager.dashboard;

import java.util.Objects;

/**
 * Item de atalho operacional para tarefas frequentes do profissional, sem expor identificadores de
 * tenancy (DSH-05, ADR-0001).
 */
public record DashboardQuickActionItemResponse(
        DashboardQuickActionId id,
        String label,
        String description,
        String apiMethod,
        String apiPath,
        boolean enabled,
        Long badgeCount) {

    public DashboardQuickActionItemResponse {
        Objects.requireNonNull(id, "id não pode ser nulo.");
        Objects.requireNonNull(label, "label não pode ser nulo.");
        Objects.requireNonNull(description, "description não pode ser nulo.");
        Objects.requireNonNull(apiMethod, "apiMethod não pode ser nulo.");
        Objects.requireNonNull(apiPath, "apiPath não pode ser nulo.");
        if (badgeCount != null && badgeCount < 0) {
            throw new IllegalArgumentException("badgeCount não pode ser negativo.");
        }
    }
}
