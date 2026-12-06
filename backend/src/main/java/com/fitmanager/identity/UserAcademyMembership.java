package com.fitmanager.identity;

import com.fitmanager.academy.Academy;
import com.fitmanager.common.tenancy.AcademyMembership;
import com.fitmanager.common.tenancy.MembershipRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Vínculo persistido ligando um usuário a uma academia sob determinado papel operacional. */
@Entity
@Table(name = "academy_memberships")
public class UserAcademyMembership {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "academy_id", nullable = false, updatable = false)
    private Academy academy;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, updatable = false, length = 32)
    private MembershipRole role;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "deactivated_at")
    private Instant deactivatedAt;

    protected UserAcademyMembership() {}

    private UserAcademyMembership(
            UUID id, User user, Academy academy, MembershipRole role, Instant now) {
        this.id = id;
        this.user = user;
        this.academy = academy;
        this.role = role;
        this.active = true;
        this.createdAt = now;
        this.updatedAt = now;
        this.deactivatedAt = null;
    }

    public static UserAcademyMembership grant(User user, Academy academy, MembershipRole role) {
        return grant(user, academy, role, Instant.now());
    }

    public static UserAcademyMembership grant(
            User user, Academy academy, MembershipRole role, Instant now) {
        Objects.requireNonNull(user, "user não pode ser nulo.");
        Objects.requireNonNull(academy, "academy não pode ser nulo.");
        Objects.requireNonNull(role, "role não pode ser nulo.");
        Objects.requireNonNull(now, "now não pode ser nulo.");
        return new UserAcademyMembership(UUID.randomUUID(), user, academy, role, now);
    }

    public void deactivate() {
        deactivate(Instant.now());
    }

    public void deactivate(Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        if (this.active) {
            this.active = false;
            this.deactivatedAt = now;
            this.updatedAt = now;
        }
    }

    public void reactivate() {
        reactivate(Instant.now());
    }

    public void reactivate(Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        if (!this.active) {
            this.active = true;
            this.deactivatedAt = null;
            this.updatedAt = now;
        }
    }

    public void markUpdated(Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        this.updatedAt = now;
    }

    /** Informa se vínculo e academia estão simultaneamente ativos. */
    public boolean isEffectivelyActive() {
        return active && academy.isActive();
    }

    public String getAcademyName() {
        return academy.getName();
    }

    /** Converte para o contrato de tenancy considerando vínculo e academia ativos. */
    public AcademyMembership toTenancyMembership() {
        return new AcademyMembership(academy.getId(), role, isEffectivelyActive());
    }

    public UUID getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public Academy getAcademy() {
        return academy;
    }

    public MembershipRole getRole() {
        return role;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getDeactivatedAt() {
        return deactivatedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof UserAcademyMembership other)) {
            return false;
        }
        return id != null && Objects.equals(id, other.getId());
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
