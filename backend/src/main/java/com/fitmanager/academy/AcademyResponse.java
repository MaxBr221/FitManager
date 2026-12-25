package com.fitmanager.academy;

import java.time.Instant;
import java.util.UUID;

/** Representação de saída segura de uma academia cadastrada na plataforma. */
public record AcademyResponse(
        UUID id,
        String name,
        String email,
        String phone,
        String address,
        boolean active,
        Instant createdAt,
        Instant updatedAt) {

    public static AcademyResponse from(Academy academy) {
        return new AcademyResponse(
                academy.getId(),
                academy.getName(),
                academy.getEmail(),
                academy.getPhone(),
                academy.getAddress(),
                academy.isActive(),
                academy.getCreatedAt(),
                academy.getUpdatedAt());
    }

    @Override
    public String toString() {
        return "AcademyResponse[id="
                + id
                + ", active="
                + active
                + ", createdAt="
                + createdAt
                + ", updatedAt="
                + updatedAt
                + "]";
    }
}
