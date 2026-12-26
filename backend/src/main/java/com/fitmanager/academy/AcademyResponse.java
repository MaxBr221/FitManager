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
        UUID planId,
        Instant createdAt,
        Instant updatedAt) {

    /** Construtor retrocompatível para chamadas legadas sem {@code planId}. */
    public AcademyResponse(
            UUID id,
            String name,
            String email,
            String phone,
            String address,
            boolean active,
            Instant createdAt,
            Instant updatedAt) {
        this(id, name, email, phone, address, active, null, createdAt, updatedAt);
    }

    public static AcademyResponse from(Academy academy) {
        return new AcademyResponse(
                academy.getId(),
                academy.getName(),
                academy.getEmail(),
                academy.getPhone(),
                academy.getAddress(),
                academy.isActive(),
                academy.getPlanId(),
                academy.getCreatedAt(),
                academy.getUpdatedAt());
    }

    @Override
    public String toString() {
        return "AcademyResponse[id="
                + id
                + ", active="
                + active
                + ", planId="
                + planId
                + ", createdAt="
                + createdAt
                + ", updatedAt="
                + updatedAt
                + "]";
    }
}
