package com.fitmanager.security;

import com.fitmanager.common.exception.BadRequestException;
import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.exception.UnauthorizedException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Política centralizada de autorização por papel da plataforma e por papel dentro do {@link
 * AcademyScope} resolvido exclusivamente no servidor (ADR-0001).
 */
@Service("authz")
public class SecurityAuthorizationService {

    public static final String ACADEMY_ID_HEADER = "X-Academy-Id";
    private static final String RESOLVED_SCOPE_ATTRIBUTE =
            SecurityAuthorizationService.class.getName() + ".RESOLVED_ACADEMY_SCOPE";

    public boolean isPlatformAdmin(Authentication authentication) {
        AuthenticatedUser activePrincipal = requireActivePrincipalOrNullForAnonymous(authentication);
        return activePrincipal != null && activePrincipal.isPlatformAdmin();
    }

    public AuthenticatedUser requirePlatformAdmin(AuthenticatedUser authenticatedUser) {
        AuthenticatedUser activeUser = requireActivePrincipal(authenticatedUser);
        if (!activeUser.isPlatformAdmin()) {
            throw new ForbiddenException("Acesso restrito a administrador da plataforma.");
        }
        return activeUser;
    }

    public boolean isAcademyProfessional(Authentication authentication) {
        return hasAcademyRole(authentication, MembershipRole.PROFESSIONAL);
    }

    public boolean isAcademyStudent(Authentication authentication) {
        return hasAcademyRole(authentication, MembershipRole.STUDENT);
    }

    public boolean isAcademyMember(Authentication authentication) {
        return hasAcademyRole(authentication, MembershipRole.PROFESSIONAL, MembershipRole.STUDENT);
    }

    /**
     * Valida se o usuário autenticado possui ao menos um dos {@link MembershipRole} exigidos dentro
     * do {@link AcademyScope} da requisição atual (usando cabeçalho opcional {@value
     * #ACADEMY_ID_HEADER}) e armazena o escopo resolvido no request para reutilização em controllers.
     */
    public boolean hasAcademyRole(Authentication authentication, MembershipRole... allowedRoles) {
        AuthenticatedUser activePrincipal = requireActivePrincipalOrNullForAnonymous(authentication);
        if (activePrincipal == null) {
            return false;
        }
        resolveCurrentRequestAcademyScope(activePrincipal, allowedRoles);
        return true;
    }

    public AcademyScope resolveCurrentRequestAcademyScope(
            AuthenticatedUser authenticatedUser, MembershipRole... allowedRoles) {
        AuthenticatedUser activeUser = requireActivePrincipal(authenticatedUser);
        HttpServletRequest currentRequest = currentServletRequest();
        UUID requestedAcademyId =
                currentRequest != null
                        ? parseRequestedAcademyId(currentRequest.getHeader(ACADEMY_ID_HEADER))
                        : null;
        if (currentRequest != null
                && currentRequest.getAttribute(RESOLVED_SCOPE_ATTRIBUTE)
                        instanceof CachedAcademyScope cached
                && Objects.equals(cached.userId(), activeUser.getUserId())
                && Objects.equals(cached.requestedAcademyId(), requestedAcademyId)) {
            ensureHasRequiredRole(cached.scope(), allowedRoles);
            return cached.scope();
        }

        AcademyScope resolved = resolveAcademyScope(activeUser, requestedAcademyId, allowedRoles);
        if (currentRequest != null) {
            currentRequest.setAttribute(
                    RESOLVED_SCOPE_ATTRIBUTE,
                    new CachedAcademyScope(activeUser.getUserId(), requestedAcademyId, resolved));
        }
        return resolved;
    }

    private record CachedAcademyScope(
            UUID userId, UUID requestedAcademyId, AcademyScope scope) {}

    public AcademyScope resolveAcademyScope(
            AuthenticatedUser authenticatedUser,
            UUID requestedAcademyId,
            MembershipRole... allowedRoles) {
        AuthenticatedUser activeUser = requireActivePrincipal(authenticatedUser);
        validateAllowedRoles(allowedRoles);
        AcademyScope scope = activeUser.resolveAcademyScope(requestedAcademyId);
        ensureHasRequiredRole(scope, allowedRoles);
        return scope;
    }

    public static AuthenticatedUser requireAuthenticatedPrincipal(
            AuthenticatedUser authenticatedUser) {
        return requireActivePrincipal(authenticatedUser);
    }

    public static UUID parseRequestedAcademyId(String rawAcademyIdHeader) {
        if (rawAcademyIdHeader == null || rawAcademyIdHeader.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(rawAcademyIdHeader.trim());
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Cabeçalho 'X-Academy-Id' deve ser um UUID válido.");
        }
    }

    private static void ensureHasRequiredRole(AcademyScope scope, MembershipRole... allowedRoles) {
        validateAllowedRoles(allowedRoles);
        if (allowedRoles != null && allowedRoles.length > 0) {
            boolean hasRequiredRole = Arrays.stream(allowedRoles).anyMatch(scope::hasRole);
            if (!hasRequiredRole) {
                throw new ForbiddenException("Acesso negado para o papel informado nesta academia.");
            }
        }
    }

    private static void validateAllowedRoles(MembershipRole... allowedRoles) {
        if (allowedRoles == null) {
            return;
        }
        for (MembershipRole role : allowedRoles) {
            Objects.requireNonNull(role, "allowedRoles não pode conter elemento nulo.");
        }
    }

    private static HttpServletRequest currentServletRequest() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            return attrs.getRequest();
        }
        return null;
    }

    private static AuthenticatedUser requireActivePrincipalOrNullForAnonymous(
            Authentication authentication) {
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return null;
        }
        if (!(authentication.getPrincipal() instanceof AuthenticatedUser user) || !user.isEnabled()) {
            throw new UnauthorizedException("Token de autenticação ausente ou inválido.");
        }
        return user;
    }

    private static AuthenticatedUser requireActivePrincipal(AuthenticatedUser authenticatedUser) {
        if (authenticatedUser == null || !authenticatedUser.isEnabled()) {
            throw new UnauthorizedException("Token de autenticação ausente ou inválido.");
        }
        return authenticatedUser;
    }
}
