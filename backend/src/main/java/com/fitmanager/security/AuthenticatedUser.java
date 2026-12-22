package com.fitmanager.security;

import com.fitmanager.common.tenancy.AcademyMembership;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.AcademyScopeResolver;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * Adaptador de segurança que expõe credenciais, autoridades e vínculos do usuário sem acoplar
 * entidades JPA ao Spring Security.
 */
public final class AuthenticatedUser implements UserDetails {

    public record ActiveMembershipSummary(
            UUID academyId, String academyName, MembershipRole role) {}

    private final UUID userId;
    private final String name;
    private final String email;
    private final String passwordHash;
    private final boolean enabled;
    private final boolean platformAdmin;
    private final long tokenVersion;
    private final List<AcademyMembership> memberships;
    private final List<ActiveMembershipSummary> activeMemberships;
    private final Set<GrantedAuthority> authorities;

    private AuthenticatedUser(
            UUID userId,
            String name,
            String email,
            String passwordHash,
            boolean enabled,
            boolean platformAdmin,
            long tokenVersion,
            List<AcademyMembership> memberships,
            List<ActiveMembershipSummary> activeMemberships,
            Set<GrantedAuthority> authorities) {
        this.userId = userId;
        this.name = name;
        this.email = email;
        this.passwordHash = passwordHash;
        this.enabled = enabled;
        this.platformAdmin = platformAdmin;
        this.tokenVersion = tokenVersion;
        this.memberships = memberships;
        this.activeMemberships = activeMemberships;
        this.authorities = authorities;
    }

    public static boolean isAccountEnabled(User user) {
        Objects.requireNonNull(user, "user não pode ser nulo.");
        return user.isActive()
                && user.getPasswordHash() != null
                && !user.getPasswordHash().isBlank();
    }

    public static AuthenticatedUser from(
            User user, Collection<UserAcademyMembership> persistedMemberships) {
        Objects.requireNonNull(user, "user não pode ser nulo.");
        Objects.requireNonNull(persistedMemberships, "persistedMemberships não pode ser nulo.");

        List<AcademyMembership> tenancyMemberships = new ArrayList<>(persistedMemberships.size());
        List<ActiveMembershipSummary> activeSummaries = new ArrayList<>();
        Set<GrantedAuthority> resolvedAuthorities = new LinkedHashSet<>();
        if (user.isPlatformAdmin()) {
            resolvedAuthorities.add(new SimpleGrantedAuthority("ROLE_PLATFORM_ADMIN"));
        }

        for (UserAcademyMembership persisted : persistedMemberships) {
            AcademyMembership tenancy = persisted.toTenancyMembership();
            tenancyMemberships.add(tenancy);
            if (tenancy.active()) {
                resolvedAuthorities.add(
                        new SimpleGrantedAuthority("ROLE_" + tenancy.role().name()));
                activeSummaries.add(
                        new ActiveMembershipSummary(
                                tenancy.academyId(), persisted.getAcademyName(), tenancy.role()));
            }
        }

        return new AuthenticatedUser(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getPasswordHash(),
                isAccountEnabled(user),
                user.isPlatformAdmin(),
                user.getTokenVersion(),
                List.copyOf(tenancyMemberships),
                List.copyOf(activeSummaries),
                Set.copyOf(resolvedAuthorities));
    }

    public AcademyScope resolveAcademyScope(UUID requestedAcademyId) {
        return AcademyScopeResolver.resolve(memberships, requestedAcademyId);
    }

    public UUID getUserId() {
        return userId;
    }

    public String getName() {
        return name;
    }

    public boolean isPlatformAdmin() {
        return platformAdmin;
    }

    public long getTokenVersion() {
        return tokenVersion;
    }

    public List<ActiveMembershipSummary> getActiveMemberships() {
        return activeMemberships;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof AuthenticatedUser other)) {
            return false;
        }
        return Objects.equals(userId, other.userId);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(userId);
    }

    @Override
    public String toString() {
        return "AuthenticatedUser[userId="
                + userId
                + ", enabled="
                + enabled
                + ", platformAdmin="
                + platformAdmin
                + ", membershipsCount="
                + memberships.size()
                + "]";
    }
}
