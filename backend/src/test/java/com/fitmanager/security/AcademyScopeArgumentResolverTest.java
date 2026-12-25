package com.fitmanager.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fitmanager.academy.Academy;
import com.fitmanager.common.exception.UnauthorizedException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.support.TestPasswordHashes;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.NativeWebRequest;

@Tag("unit")
class AcademyScopeArgumentResolverTest {

    private final SecurityAuthorizationService authorizationService =
            mock(SecurityAuthorizationService.class);
    private final AcademyScopeArgumentResolver resolver =
            new AcademyScopeArgumentResolver(authorizationService);

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @SuppressWarnings("unused")
    private void sampleHandler(AcademyScope scope, String other) {}

    private AuthenticatedUser samplePrincipal() {
        User user =
                User.createActive(
                        "Ana", "ana@academia.com", TestPasswordHashes.VALID_BCRYPT_HASH, false);
        Academy academy = Academy.create("Academia Alpha");
        UserAcademyMembership membership =
                UserAcademyMembership.grant(user, academy, MembershipRole.PROFESSIONAL);
        return AuthenticatedUser.from(user, List.of(membership));
    }

    @Test
    void supportsOnlyAcademyScopeParameterType() throws NoSuchMethodException {
        var method =
                getClass().getDeclaredMethod("sampleHandler", AcademyScope.class, String.class);
        MethodParameter scopeParam = new MethodParameter(method, 0);
        MethodParameter otherParam = new MethodParameter(method, 1);

        assertThat(resolver.supportsParameter(scopeParam)).isTrue();
        assertThat(resolver.supportsParameter(otherParam)).isFalse();
    }

    @Test
    void resolvesAcademyScopeForAuthenticatedUserPrincipal() {
        AuthenticatedUser principal = samplePrincipal();
        AcademyScope expected =
                new AcademyScope(
                        principal.getActiveMemberships().getFirst().academyId(),
                        Set.of(MembershipRole.PROFESSIONAL));

        SecurityContextHolder.getContext()
                .setAuthentication(
                        UsernamePasswordAuthenticationToken.authenticated(
                                principal, null, principal.getAuthorities()));
        when(authorizationService.resolveCurrentRequestAcademyScope(principal))
                .thenReturn(expected);

        Object resolved =
                resolver.resolveArgument(
                        mock(MethodParameter.class), null, mock(NativeWebRequest.class), null);

        assertThat(resolved).isSameAs(expected);
        verify(authorizationService).resolveCurrentRequestAcademyScope(principal);
    }

    @Test
    void throwsUnauthorizedWhenAuthenticationIsMissingUnauthenticatedOrInvalidPrincipal() {
        assertThatThrownBy(
                        () ->
                                resolver.resolveArgument(
                                        mock(MethodParameter.class),
                                        null,
                                        mock(NativeWebRequest.class),
                                        null))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Token de autenticação ausente ou inválido.");

        AuthenticatedUser principal = samplePrincipal();
        TestingAuthenticationToken unauthenticated =
                new TestingAuthenticationToken(principal, null);
        unauthenticated.setAuthenticated(false);
        SecurityContextHolder.getContext().setAuthentication(unauthenticated);

        assertThatThrownBy(
                        () ->
                                resolver.resolveArgument(
                                        mock(MethodParameter.class),
                                        null,
                                        mock(NativeWebRequest.class),
                                        null))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Token de autenticação ausente ou inválido.");

        SecurityContextHolder.getContext()
                .setAuthentication(
                        UsernamePasswordAuthenticationToken.authenticated(
                                "string-principal", null, List.of()));

        assertThatThrownBy(
                        () ->
                                resolver.resolveArgument(
                                        mock(MethodParameter.class),
                                        null,
                                        mock(NativeWebRequest.class),
                                        null))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Token de autenticação ausente ou inválido.");

        verifyNoInteractions(authorizationService);
    }
}
