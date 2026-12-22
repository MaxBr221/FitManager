package com.fitmanager.identity;

import java.util.List;
import java.util.Objects;
import org.springframework.data.domain.Page;

/** Página ordenada de contas de usuários para administração global da plataforma (AUT-09). */
public record AdminUserPageResponse(
        List<AdminUserResponse> items,
        int page,
        int size,
        long totalElements,
        int totalPages) {

    public AdminUserPageResponse {
        items = List.copyOf(Objects.requireNonNull(items, "items não pode ser nulo."));
    }

    public static AdminUserPageResponse from(Page<User> pageResult) {
        Objects.requireNonNull(pageResult, "pageResult não pode ser nulo.");
        List<AdminUserResponse> items =
                pageResult.getContent().stream().map(AdminUserResponse::from).toList();
        return new AdminUserPageResponse(
                items,
                pageResult.getNumber(),
                pageResult.getSize(),
                pageResult.getTotalElements(),
                pageResult.getTotalPages());
    }
}
