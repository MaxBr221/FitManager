package com.fitmanager.identity;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Resposta administrativa segura de conta de usuário, sem expor {@code passwordHash} (AUT-09). */
public record AdminUserResponse(
        UUID id,
        String name,
        String email,
        UserStatus status,
        boolean platformAdmin,
        Instant createdAt,
        Instant updatedAt) {

    public static AdminUserResponse from(User user) {
        Objects.requireNonNull(user, "user não pode ser nulo.");
        return new AdminUserResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getStatus(),
                user.isPlatformAdmin(),
                user.getCreatedAt(),
                user.getUpdatedAt());
    }

    @Override
    public String toString() {
        return "AdminUserResponse[id="
                + id
                + ", status="
                + status
                + ", platformAdmin="
                + platformAdmin
                + "]";
    }
}
