package com.fitmanager.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fitmanager.common.exception.UnauthorizedException;
import com.fitmanager.security.AuthenticatedUser;
import com.fitmanager.security.IssuedAccessToken;
import com.fitmanager.security.JwtTokenService;
import com.fitmanager.support.TestPasswordHashes;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

@Tag("unit")
class AuthLoginServiceTest {

    private final AuthenticationManager authenticationManager = mock(AuthenticationManager.class);
    private final JwtTokenService jwtTokenService = mock(JwtTokenService.class);
    private final AuthLoginService authLoginService =
            new AuthLoginService(authenticationManager, jwtTokenService);

    @Test
    void authenticatesCredentialsViaManagerAndIssuesJwtForCanonicalEmail() {
        User user =
                User.createActive(
                        "Ana",
                        "ana@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        AuthenticatedUser principal = AuthenticatedUser.from(user, List.of());
        IssuedAccessToken issued = new IssuedAccessToken("jwt-token", "Bearer", 3600L);

        when(authenticationManager.authenticate(
                        UsernamePasswordAuthenticationToken.unauthenticated(
                                "  ANA@fitmanager.com ", "SenhaForte!2026")))
                .thenReturn(
                        UsernamePasswordAuthenticationToken.authenticated(
                                principal, null, principal.getAuthorities()));
        when(jwtTokenService.issueAccessToken(user.getId(), "ana@fitmanager.com", 0L))
                .thenReturn(issued);

        LoginResult result = authLoginService.login("  ANA@fitmanager.com ", "SenhaForte!2026");

        assertThat(result.accessToken()).isEqualTo(issued);
        assertThat(result.user()).isEqualTo(principal);
        verify(jwtTokenService).issueAccessToken(user.getId(), "ana@fitmanager.com", 0L);
    }

    @Test
    void rejectsBlankOrNullInputsWithoutCallingAuthenticationManager() {
        assertThatThrownBy(() -> authLoginService.login("   ", "SenhaForte!2026"))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("E-mail ou senha inválidos.");
        assertThatThrownBy(() -> authLoginService.login(null, "SenhaForte!2026"))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("E-mail ou senha inválidos.");
        assertThatThrownBy(() -> authLoginService.login("ana@fitmanager.com", "  "))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("E-mail ou senha inválidos.");
        assertThatThrownBy(() -> authLoginService.login("ana@fitmanager.com", null))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("E-mail ou senha inválidos.");

        verifyNoInteractions(authenticationManager, jwtTokenService);
    }

    @Test
    void mapsAuthenticationFailuresToUniformUnauthorizedException() {
        when(authenticationManager.authenticate(any()))
                .thenThrow(new BadCredentialsException("Bad credentials"))
                .thenThrow(new DisabledException("User is disabled"));

        assertThatThrownBy(() -> authLoginService.login("ana@fitmanager.com", "errada"))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("E-mail ou senha inválidos.");
        assertThatThrownBy(() -> authLoginService.login("inativa@fitmanager.com", "SenhaForte!"))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("E-mail ou senha inválidos.");

        verifyNoInteractions(jwtTokenService);
    }
}
