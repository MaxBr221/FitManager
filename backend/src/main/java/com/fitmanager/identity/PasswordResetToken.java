package com.fitmanager.identity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Token temporário de recuperação de senha armazenado exclusivamente por hash SHA-256 (AUT-10). */
@Entity
@Table(name = "password_reset_tokens")
public class PasswordResetToken {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @Column(name = "token_hash", nullable = false, updatable = false, length = 64)
    private String tokenHash;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "used_at")
    private Instant usedAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected PasswordResetToken() {}

    private PasswordResetToken(
            UUID id, User user, String tokenHash, Instant expiresAt, Instant createdAt) {
        this.id = id;
        this.user = user;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
        this.createdAt = createdAt;
    }

    public static PasswordResetToken issue(
            User user, String tokenHash, Instant expiresAt, Instant now) {
        Objects.requireNonNull(user, "user não pode ser nulo.");
        Objects.requireNonNull(tokenHash, "tokenHash não pode ser nulo.");
        Objects.requireNonNull(expiresAt, "expiresAt não pode ser nulo.");
        Objects.requireNonNull(now, "now não pode ser nulo.");
        if (tokenHash.length() != 64) {
            throw new IllegalArgumentException("tokenHash SHA-256 deve possuir 64 caracteres.");
        }
        if (!expiresAt.isAfter(now)) {
            throw new IllegalArgumentException("expiresAt deve ser posterior ao instante atual.");
        }
        return new PasswordResetToken(UUID.randomUUID(), user, tokenHash, expiresAt, now);
    }

    public boolean isUsableAt(Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        return usedAt == null && revokedAt == null && expiresAt.isAfter(now);
    }

    public void markUsed(Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        if (revokedAt != null) {
            throw new IllegalStateException("Token revogado não pode ser marcado como utilizado.");
        }
        if (usedAt == null) {
            this.usedAt = now;
        }
    }

    public UUID getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getUsedAt() {
        return usedAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof PasswordResetToken other)) {
            return false;
        }
        return id != null && Objects.equals(id, other.getId());
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
