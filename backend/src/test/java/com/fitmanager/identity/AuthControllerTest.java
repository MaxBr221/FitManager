package com.fitmanager.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitmanager.academy.Academy;
import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.GlobalExceptionHandler;
import com.fitmanager.common.exception.UnauthorizedException;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.security.AuthenticatedUser;
import com.fitmanager.security.IssuedAccessToken;
import com.fitmanager.security.JwtToAuthenticatedUserConverter;
import com.fitmanager.security.SecurityConfig;
import com.fitmanager.support.TestPasswordHashes;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag("unit")
@WebMvcTest(
        properties = {
            "FITMANAGER_DOTENV_IMPORT=",
            "JWT_SECRET=fitmanager-test-jwt-secret-key-min-32-bytes-long"
        },
        controllers = {
            AuthController.class,
            AuthControllerTest.PrivateProbeController.class
        })
@Import({
    GlobalExceptionHandler.class,
    SecurityConfig.class,
    AuthController.class,
    AuthControllerTest.PrivateProbeController.class
})
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AccessActivationService accessActivationService;

    @MockitoBean
    private AuthLoginService authLoginService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private JwtToAuthenticatedUserConverter jwtToAuthenticatedUserConverter;

    @RestController
    @RequestMapping("/api/v1/private-probe")
    static class PrivateProbeController {

        @GetMapping
        String protectedResource() {
            return "secret";
        }
    }

    @Test
    void activatesAccountWithoutAuthenticationAndReturnsSafeResponse() throws Exception {
        UUID userId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        Instant activatedAt = Instant.parse("2026-12-03T15:30:00Z");

        when(accessActivationService.activate("token-unico-valido", "SenhaForte!123"))
                .thenReturn(
                        new ActivationResult(
                                userId, "ana@fitmanager.com", UserStatus.ACTIVE, activatedAt));

        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/auth/activate")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"token\":\"token-unico-valido\",\"password\":\"SenhaForte!123\"}"))
                        .andExpect(status().isOk())
                        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                        .andExpect(jsonPath("$.userId").value(userId.toString()))
                        .andExpect(jsonPath("$.email").value("ana@fitmanager.com"))
                        .andExpect(jsonPath("$.status").value("ACTIVE"))
                        .andExpect(jsonPath("$.activatedAt").value(activatedAt.toString()))
                        .andReturn();

        assertThat(result.getResponse().getContentAsString())
                .doesNotContain("passwordHash")
                .doesNotContain("SenhaForte!123")
                .doesNotContain("token-unico-valido");

        verify(accessActivationService).activate("token-unico-valido", "SenhaForte!123");
    }

    @Test
    void rejectsInvalidActivationPayloadWithProblemDetail400WithoutLeakingPassword()
            throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/auth/activate")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"token\":\"\",\"password\":\"s123\"}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(
                                content()
                                        .contentTypeCompatibleWith(
                                                MediaType.APPLICATION_PROBLEM_JSON))
                        .andExpect(jsonPath("$.status").value(400))
                        .andExpect(jsonPath("$.title").value("Erro de validação"))
                        .andExpect(jsonPath("$.errors.length()").value(2))
                        .andExpect(jsonPath("$.errors[0].field").value("password"))
                        .andExpect(jsonPath("$.errors[1].field").value("token"))
                        .andExpect(jsonPath("$.timestamp").isNotEmpty())
                        .andReturn();

        assertThat(result.getResponse().getContentAsString())
                .doesNotContain("rejectedValue")
                .doesNotContain("s123");
        verifyNoInteractions(accessActivationService);
    }

    @Test
    void mapsInvalidActivationTokenExceptionToProblemDetail422() throws Exception {
        when(accessActivationService.activate("token-invalido", "SenhaForte!123"))
                .thenThrow(new BusinessRuleException("Token de ativação inválido ou expirado."));

        mockMvc.perform(
                        post("/api/v1/auth/activate")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"token\":\"token-invalido\",\"password\":\"SenhaForte!123\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.title").value("Regra de negócio violada"))
                .andExpect(jsonPath("$.detail").value("Token de ativação inválido ou expirado."))
                .andExpect(jsonPath("$.instance").value("/api/v1/auth/activate"))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @Test
    void logsInWithValidCredentialsReturningJwtAndOnlyActiveMemberships() throws Exception {
        Academy activeAcademy = Academy.create("FitManager Centro");
        Academy inactiveAcademy = Academy.create("FitManager Fechada");
        inactiveAcademy.deactivate();
        User user =
                User.createActive(
                        "Ana Paula",
                        "ana@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        UserAcademyMembership activeMembership =
                UserAcademyMembership.grant(user, activeAcademy, MembershipRole.PROFESSIONAL);
        UserAcademyMembership inactiveMembership =
                UserAcademyMembership.grant(user, inactiveAcademy, MembershipRole.STUDENT);
        AuthenticatedUser principal =
                AuthenticatedUser.from(user, List.of(activeMembership, inactiveMembership));

        when(authLoginService.login("ana@fitmanager.com", "SenhaForte!123"))
                .thenReturn(
                        new LoginResult(
                                new IssuedAccessToken("jwt-signed-token-value", "Bearer", 3600L),
                                principal));

        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"email\":\"ana@fitmanager.com\",\"password\":\"SenhaForte!123\"}"))
                        .andExpect(status().isOk())
                        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                        .andExpect(jsonPath("$.accessToken").value("jwt-signed-token-value"))
                        .andExpect(jsonPath("$.tokenType").value("Bearer"))
                        .andExpect(jsonPath("$.expiresIn").value(3600))
                        .andExpect(jsonPath("$.user.id").value(user.getId().toString()))
                        .andExpect(jsonPath("$.user.name").value("Ana Paula"))
                        .andExpect(jsonPath("$.user.email").value("ana@fitmanager.com"))
                        .andExpect(jsonPath("$.user.platformAdmin").value(false))
                        .andExpect(jsonPath("$.user.memberships.length()").value(1))
                        .andExpect(
                                jsonPath("$.user.memberships[0].academyId")
                                        .value(activeAcademy.getId().toString()))
                        .andExpect(
                                jsonPath("$.user.memberships[0].academyName")
                                        .value("FitManager Centro"))
                        .andExpect(jsonPath("$.user.memberships[0].role").value("PROFESSIONAL"))
                        .andReturn();

        assertThat(result.getResponse().getContentAsString())
                .doesNotContain("passwordHash")
                .doesNotContain("SenhaForte!123");
    }

    @Test
    void rejectsBlankLoginPayloadWithProblemDetail400WithoutLeakingPassword() throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"email\":\"\",\"password\":\"secret-123\"}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(
                                content()
                                        .contentTypeCompatibleWith(
                                                MediaType.APPLICATION_PROBLEM_JSON))
                        .andExpect(jsonPath("$.status").value(400))
                        .andExpect(jsonPath("$.errors.length()").value(1))
                        .andExpect(jsonPath("$.errors[0].field").value("email"))
                        .andReturn();

        assertThat(result.getResponse().getContentAsString())
                .doesNotContain("rejectedValue")
                .doesNotContain("secret-123");
        verifyNoInteractions(authLoginService);
    }

    @Test
    void mapsInvalidCredentialsOnLoginToUniformProblemDetail401() throws Exception {
        when(authLoginService.login("ana@fitmanager.com", "SenhaErrada!"))
                .thenThrow(
                        new UnauthorizedException(
                                "Credenciais inválidas", "E-mail ou senha inválidos."));

        mockMvc.perform(
                        post("/api/v1/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"email\":\"ana@fitmanager.com\",\"password\":\"SenhaErrada!\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.title").value("Credenciais inválidas"))
                .andExpect(jsonPath("$.detail").value("E-mail ou senha inválidos."))
                .andExpect(jsonPath("$.instance").value("/api/v1/auth/login"))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @Test
    void returnsAuthenticatedUserSummaryOnMeEndpointWhenAuthenticated() throws Exception {
        Academy academy = Academy.create("FitManager Centro");
        User user =
                User.createActive(
                        "Ana Paula",
                        "ana@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        true);
        UserAcademyMembership membership =
                UserAcademyMembership.grant(user, academy, MembershipRole.STUDENT);
        AuthenticatedUser principal = AuthenticatedUser.from(user, List.of(membership));
        var auth =
                UsernamePasswordAuthenticationToken.authenticated(
                        principal, null, principal.getAuthorities());

        mockMvc.perform(get("/api/v1/auth/me").with(authentication(auth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(user.getId().toString()))
                .andExpect(jsonPath("$.name").value("Ana Paula"))
                .andExpect(jsonPath("$.email").value("ana@fitmanager.com"))
                .andExpect(jsonPath("$.platformAdmin").value(true))
                .andExpect(jsonPath("$.memberships.length()").value(1))
                .andExpect(jsonPath("$.memberships[0].role").value("STUDENT"));

        var foreignPrincipalAuth =
                UsernamePasswordAuthenticationToken.authenticated(
                        "unexpected-string-principal", null, List.of());
        mockMvc.perform(get("/api/v1/auth/me").with(authentication(foreignPrincipalAuth)))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.title").value("Não autenticado"));
    }

    @Test
    void rejectsUnauthenticatedRequestsToPrivateApiV1RoutesWith401ProblemDetail()
            throws Exception {
        mockMvc.perform(get("/api/v1/private-probe"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", Matchers.startsWith("Bearer")))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.title").value("Não autenticado"))
                .andExpect(jsonPath("$.instance").value("/api/v1/private-probe"))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());

        mockMvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/auth/activate")).andExpect(status().isUnauthorized());
    }
}
