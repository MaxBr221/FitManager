package com.fitmanager.identity;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.validation.DomainText;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Identidade única de autenticação no FitManager, separada dos vínculos por academia. */
@Entity
@Table(name = "users")
public class User {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "email", nullable = false, length = 254)
    private String email;

    @Column(name = "password_hash", length = 255)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private UserStatus status;

    @Column(name = "platform_admin", nullable = false)
    private boolean platformAdmin;

    @Column(name = "token_version", nullable = false)
    private long tokenVersion;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected User() {}

    private User(
            UUID id,
            String name,
            String email,
            String passwordHash,
            UserStatus status,
            boolean platformAdmin,
            Instant now) {
        this.id = id;
        this.name = name;
        this.email = email;
        this.passwordHash = passwordHash;
        this.status = status;
        this.platformAdmin = platformAdmin;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static User createPendingActivation(String name, String email, boolean platformAdmin) {
        return createPendingActivation(name, email, platformAdmin, Instant.now());
    }

    public static User createPendingActivation(
            String name, String email, boolean platformAdmin, Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        return new User(
                UUID.randomUUID(),
                normalizeName(name),
                normalizeEmail(email),
                null,
                UserStatus.PENDING_ACTIVATION,
                platformAdmin,
                now);
    }

    public static User createActive(
            String name, String email, String passwordHash, boolean platformAdmin) {
        String validatedHash =
                PasswordPolicy.requireBcryptHash(
                        passwordHash, "Hash de senha é obrigatório para conta ativa.");
        return new User(
                UUID.randomUUID(),
                normalizeName(name),
                normalizeEmail(email),
                validatedHash,
                UserStatus.ACTIVE,
                platformAdmin,
                Instant.now());
    }

    public static String normalizeEmail(String rawEmail) {
        return DomainText.normalizeRequiredEmail(
                rawEmail,
                "E-mail é obrigatório.",
                "E-mail deve ter no máximo 254 caracteres.",
                "E-mail deve ser válido.");
    }

    public void activateWithPasswordHash(String passwordHash) {
        this.passwordHash =
                PasswordPolicy.requireBcryptHash(
                        passwordHash, "Hash de senha é obrigatório para ativar a conta.");
        this.status = UserStatus.ACTIVE;
        this.updatedAt = Instant.now();
    }

    public void changePasswordHash(String newPasswordHash, Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        if (this.status != UserStatus.ACTIVE) {
            throw new BusinessRuleException("Apenas contas ativas podem alterar a senha.");
        }
        this.passwordHash =
                PasswordPolicy.requireBcryptHash(
                        newPasswordHash, "Hash de senha é obrigatório para alterar a senha.");
        this.tokenVersion = Math.incrementExact(this.tokenVersion);
        this.updatedAt = now;
    }

    public void revokeAllTokens(Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        this.tokenVersion = Math.incrementExact(this.tokenVersion);
        this.updatedAt = now;
    }

    public void rename(String newName, Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        this.name = normalizeName(newName);
        this.updatedAt = now;
    }

    public void deactivate() {
        deactivate(Instant.now());
    }

    public void deactivate(Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        if (this.status != UserStatus.INACTIVE) {
            this.status = UserStatus.INACTIVE;
            this.updatedAt = now;
        }
    }

    public void reactivate() {
        reactivate(Instant.now());
    }

    public void reactivate(Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        if (this.passwordHash == null || this.passwordHash.isBlank()) {
            throw new BusinessRuleException(
                    "Conta pendente de ativação precisa definir senha antes de ser ativada.");
        }
        if (this.status != UserStatus.ACTIVE) {
            this.status = UserStatus.ACTIVE;
            this.updatedAt = now;
        }
    }

    public boolean isActive() {
        return status == UserStatus.ACTIVE;
    }

    public static String normalizeName(String rawName) {
        return DomainText.requireNonBlankWithMaxLength(
                rawName,
                DomainText.MAX_NAME_LENGTH,
                "Nome do usuário é obrigatório.",
                "Nome do usuário deve ter no máximo 120 caracteres.");
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public UserStatus getStatus() {
        return status;
    }

    public boolean isPlatformAdmin() {
        return platformAdmin;
    }

    public long getTokenVersion() {
        return tokenVersion;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof User other)) {
            return false;
        }
        return id != null && Objects.equals(id, other.getId());
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
