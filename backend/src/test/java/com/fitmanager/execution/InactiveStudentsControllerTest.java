package com.fitmanager.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitmanager.academy.Academy;
import com.fitmanager.common.exception.GlobalExceptionHandler;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.security.AuthenticatedUser;
import com.fitmanager.security.JwtToAuthenticatedUserConverter;
import com.fitmanager.security.SecurityAuthorizationService;
import com.fitmanager.security.SecurityConfig;
import com.fitmanager.security.SecurityWebConfig;
import com.fitmanager.support.TestPasswordHashes;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@Tag("unit")
@WebMvcTest(
        properties = {
            "FITMANAGER_DOTENV_IMPORT=",
            "JWT_SECRET=fitmanager-test-jwt-secret-key-min-32-bytes-long"
        },
        controllers = InactiveStudentsController.class)
@Import({
    GlobalExceptionHandler.class,
    SecurityConfig.class,
    SecurityWebConfig.class,
    SecurityAuthorizationService.class,
    InactiveStudentsController.class
})
class InactiveStudentsControllerTest {

    private static final Instant CUTOFF = Instant.parse("2026-12-06T18:00:00Z");
    private static final Instant REGISTERED_AT = Instant.parse("2026-11-01T10:00:00Z");

    @Autowired private MockMvc mockMvc;

    @MockitoBean private InactiveStudentsService inactiveStudentsService;

    @MockitoBean private JwtDecoder jwtDecoder;

    @MockitoBean private JwtToAuthenticatedUserConverter jwtToAuthenticatedUserConverter;

    @Test
    void enforcesAuthenticationAndProfessionalRole() throws Exception {
        Academy academy = Academy.create("Academia Alpha");
        mockMvc.perform(get("/api/v1/workout-sessions/inactive-students"))
                .andExpect(status().isUnauthorized());

        Authentication adminAuth = platformAdminAuth();
        Authentication studentAuth = academyAuth(academy, MembershipRole.STUDENT).auth();
        for (Authentication disallowed : List.of(adminAuth, studentAuth)) {
            mockMvc.perform(
                            get("/api/v1/workout-sessions/inactive-students")
                                    .with(authentication(disallowed)))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(inactiveStudentsService);
    }

    @Test
    void bindsDefaultsCustomParamsMultiAcademyHeaderAndOmitsAcademyId() throws Exception {
        Academy alpha = Academy.create("Academia Alpha");
        Academy beta = Academy.create("Academia Beta");
        Authentication multi = multiAcademyAuth(alpha, beta);
        AcademyScope alphaProScope =
                new AcademyScope(alpha.getId(), Set.of(MembershipRole.PROFESSIONAL));

        UUID studentId = UUID.fromString("10000000-0000-4000-8000-000000000010");
        InactiveStudentItemResponse item =
                new InactiveStudentItemResponse(
                        studentId, "Ana", "ana@fit.com", REGISTERED_AT, null, null, true);
        InactiveStudentsPageResponse pageResponse =
                new InactiveStudentsPageResponse(14, CUTOFF, List.of(item), 0, 20, 1, 1);

        // Sem X-Academy-Id -> 422
        mockMvc.perform(
                        get("/api/v1/workout-sessions/inactive-students")
                                .with(authentication(multi)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        // X-Academy-Id inválido -> 400
        mockMvc.perform(
                        get("/api/v1/workout-sessions/inactive-students")
                                .with(authentication(multi))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        "invalid-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        // Papel errado para academia selecionada -> 403
        mockMvc.perform(
                        get("/api/v1/workout-sessions/inactive-students")
                                .with(authentication(multi))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        beta.getId().toString()))
                .andExpect(status().isForbidden());

        // Defaults (days=14, page=0, size=20)
        InactiveStudentsQuery defaultQuery = new InactiveStudentsQuery(14, 0, 20);
        when(inactiveStudentsService.list(alphaProScope, defaultQuery)).thenReturn(pageResponse);
        MvcResult result =
                mockMvc.perform(
                                get("/api/v1/workout-sessions/inactive-students")
                                        .with(authentication(multi))
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                alpha.getId().toString()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.daysThreshold").value(14))
                        .andExpect(jsonPath("$.cutoffAt").value(CUTOFF.toString()))
                        .andExpect(jsonPath("$.page").value(0))
                        .andExpect(jsonPath("$.size").value(20))
                        .andExpect(jsonPath("$.totalElements").value(1))
                        .andExpect(jsonPath("$.items[0].studentId").value(studentId.toString()))
                        .andExpect(jsonPath("$.items[0].name").value("Ana"))
                        .andExpect(jsonPath("$.items[0].email").value("ana@fit.com"))
                        .andExpect(jsonPath("$.items[0].registeredAt").value(REGISTERED_AT.toString()))
                        .andExpect(
                                jsonPath("$.items[0].lastSessionStartedAt")
                                        .value(Matchers.nullValue()))
                        .andExpect(
                                jsonPath("$.items[0].daysSinceLastSession")
                                        .value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.items[0].neverTrained").value(true))
                        .andReturn();
        assertThat(result.getResponse().getContentAsString()).doesNotContain("academyId");

        // Parâmetros customizados
        InactiveStudentsQuery customQuery = new InactiveStudentsQuery(30, 1, 10);
        when(inactiveStudentsService.list(alphaProScope, customQuery))
                .thenReturn(new InactiveStudentsPageResponse(30, CUTOFF, List.of(), 1, 10, 0, 0));
        mockMvc.perform(
                        get("/api/v1/workout-sessions/inactive-students")
                                .with(authentication(multi))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        alpha.getId().toString())
                                .param("days", "30")
                                .param("page", "1")
                                .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.daysThreshold").value(30))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(10));

        verify(inactiveStudentsService).list(alphaProScope, defaultQuery);
        verify(inactiveStudentsService).list(alphaProScope, customQuery);
    }

    @Test
    void returnsProblemDetailForInvalidParameters() throws Exception {
        Academy academy = Academy.create("Academia Alpha");
        Authentication proAuth = academyAuth(academy, MembershipRole.PROFESSIONAL).auth();

        for (String[] params :
                List.of(
                        new String[] {"days", "0"},
                        new String[] {"days", "366"},
                        new String[] {"days", "abc"},
                        new String[] {"page", "-1"},
                        new String[] {"size", "0"},
                        new String[] {"size", "101"})) {
            mockMvc.perform(
                            get("/api/v1/workout-sessions/inactive-students")
                                    .with(authentication(proAuth))
                                    .param(params[0], params[1]))
                    .andExpect(status().isBadRequest())
                    .andExpect(
                            content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        }
        verifyNoInteractions(inactiveStudentsService);
    }

    private record AuthFixture(UUID userId, Authentication auth) {}

    private static Authentication platformAdminAuth() {
        User admin =
                User.createActive(
                        "Admin",
                        "admin@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        true);
        AuthenticatedUser principal = AuthenticatedUser.from(admin, List.of());
        return UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities());
    }

    private static AuthFixture academyAuth(Academy academy, MembershipRole role) {
        User user =
                User.createActive(
                        "Membro",
                        "membro@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        AuthenticatedUser principal =
                AuthenticatedUser.from(
                        user, List.of(UserAcademyMembership.grant(user, academy, role)));
        Authentication auth =
                UsernamePasswordAuthenticationToken.authenticated(
                        principal, null, principal.getAuthorities());
        return new AuthFixture(user.getId(), auth);
    }

    private static Authentication multiAcademyAuth(Academy first, Academy second) {
        User user =
                User.createActive(
                        "Multi Membro",
                        "multimembro@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        AuthenticatedUser principal =
                AuthenticatedUser.from(
                        user,
                        List.of(
                                UserAcademyMembership.grant(
                                        user, first, MembershipRole.PROFESSIONAL),
                                UserAcademyMembership.grant(user, second, MembershipRole.STUDENT)));
        return UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities());
    }
}
