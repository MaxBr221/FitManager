package com.fitmanager.identity;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitmanager.common.exception.GlobalExceptionHandler;
import com.fitmanager.security.AuthenticatedUser;
import com.fitmanager.security.JwtAuthenticatedUserToken;
import com.fitmanager.security.JwtToAuthenticatedUserConverter;
import com.fitmanager.security.SecurityAuthorizationService;
import com.fitmanager.security.SecurityConfig;
import com.fitmanager.support.TestPasswordHashes;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@Tag("unit")
@WebMvcTest(
        properties = {
            "FITMANAGER_DOTENV_IMPORT=",
            "JWT_SECRET=fitmanager-test-jwt-secret-key-min-32-bytes-long"
        },
        controllers = TokenRevocationController.class)
@Import({
    GlobalExceptionHandler.class,
    SecurityConfig.class,
    SecurityAuthorizationService.class
})
class TokenRevocationControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private TokenRevocationService tokenRevocationService;
    @MockitoBean private JwtDecoder jwtDecoder;
    @MockitoBean private JwtToAuthenticatedUserConverter jwtToAuthenticatedUserConverter;

    @Test
    void requiresAuthenticationForLogoutEndpoints() throws Exception {
        mockMvc.perform(post("/api/v1/auth/logout")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/logout-all")).andExpect(status().isUnauthorized());
        verifyNoInteractions(tokenRevocationService);
    }

    @Test
    void revokesCurrentJwtAndAllUserSessionsWhenAuthenticated() throws Exception {
        User user =
                User.createActive(
                        "Ana", "ana@fit.com", TestPasswordHashes.VALID_BCRYPT_HASH, false);
        AuthenticatedUser principal = AuthenticatedUser.from(user, List.of());
        Instant exp = Instant.parse("2026-12-22T03:00:00Z");
        Jwt jwt =
                Jwt.withTokenValue("tok")
                        .header("alg", "HS256")
                        .subject(user.getId().toString())
                        .jti("jti-abc")
                        .expiresAt(exp)
                        .build();
        Authentication auth = new JwtAuthenticatedUserToken(principal, jwt);

        mockMvc.perform(post("/api/v1/auth/logout").with(authentication(auth)))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/v1/auth/logout-all").with(authentication(auth)))
                .andExpect(status().isNoContent());

        verify(tokenRevocationService).revokeToken(user.getId(), "jti-abc", exp);
        verify(tokenRevocationService).revokeAllForUser(user.getId());
    }

    @Test
    void rejectsLogoutWhenAuthenticationDoesNotCarryJwtToken() throws Exception {
        User user =
                User.createActive(
                        "Ana", "ana@fit.com", TestPasswordHashes.VALID_BCRYPT_HASH, false);
        AuthenticatedUser principal = AuthenticatedUser.from(user, List.of());
        Authentication auth =
                UsernamePasswordAuthenticationToken.authenticated(
                        principal, null, principal.getAuthorities());

        mockMvc.perform(post("/api/v1/auth/logout").with(authentication(auth)))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(tokenRevocationService);
    }
}
