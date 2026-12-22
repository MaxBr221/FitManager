package com.fitmanager.identity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Registro de JWT individual revogado via logout até sua expiração natural (AUT-11). */
@Entity
@Table(name = "revoked_access_tokens")
public class RevokedAccessToken {

    @Id
    @Column(name = "jti", nullable = false, updatable = false, length = 64)
    private String jti;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "revoked_at", nullable = false, updatable = false)
    private Instant revokedAt;

    protected RevokedAccessToken() {}

    public RevokedAccessToken(String jti, UUID userId, Instant expiresAt, Instant revokedAt) {
        if (jti == null || jti.isBlank() || jti.length() > 64) {
            throw new IllegalArgumentException("jti inválido para revogação.");
        }
        this.jti = jti;
        this.userId = Objects.requireNonNull(userId, "userId não pode ser nulo.");
        this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt não pode ser nulo.");
        this.revokedAt = Objects.requireNonNull(revokedAt, "revokedAt não pode ser nulo.");
    }

    public String getJti() {
        return jti;
    }

    public UUID getUserId() {
        return userId;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }
}
