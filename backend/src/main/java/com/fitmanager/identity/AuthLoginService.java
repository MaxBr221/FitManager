package com.fitmanager.identity;

import com.fitmanager.common.exception.UnauthorizedException;
import com.fitmanager.security.AuthenticatedUser;
import com.fitmanager.security.IssuedAccessToken;
import com.fitmanager.security.JwtTokenService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Service;

/** Autentica usuário por e-mail/senha via {@link AuthenticationManager} e emite JWT Bearer. */
@Service
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class AuthLoginService {

    private final AuthenticationManager authenticationManager;
    private final JwtTokenService jwtTokenService;

    public AuthLoginService(
            AuthenticationManager authenticationManager, JwtTokenService jwtTokenService) {
        this.authenticationManager = authenticationManager;
        this.jwtTokenService = jwtTokenService;
    }

    public LoginResult login(String rawEmail, String rawPassword) {
        if (rawEmail == null
                || rawEmail.isBlank()
                || rawPassword == null
                || rawPassword.isBlank()) {
            throw invalidCredentialsException();
        }

        try {
            Authentication authenticated =
                    authenticationManager.authenticate(
                            UsernamePasswordAuthenticationToken.unauthenticated(
                                    rawEmail, rawPassword));
            AuthenticatedUser principal = (AuthenticatedUser) authenticated.getPrincipal();
            IssuedAccessToken token =
                    jwtTokenService.issueAccessToken(
                            principal.getUserId(),
                            principal.getUsername(),
                            principal.getTokenVersion());
            return new LoginResult(token, principal);
        } catch (AuthenticationException ex) {
            throw invalidCredentialsException();
        }
    }

    private static UnauthorizedException invalidCredentialsException() {
        return new UnauthorizedException("Credenciais inválidas", "E-mail ou senha inválidos.");
    }
}
