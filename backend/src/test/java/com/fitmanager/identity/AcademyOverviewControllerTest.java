package com.fitmanager.identity;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitmanager.academy.Academy;
import com.fitmanager.academy.AcademyResponse;
import com.fitmanager.common.exception.GlobalExceptionHandler;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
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

@Tag("unit")
@WebMvcTest(
        properties = {
            "FITMANAGER_DOTENV_IMPORT=",
            "JWT_SECRET=fitmanager-test-jwt-secret-key-min-32-bytes-long"
        },
        controllers = AcademyOverviewController.class)
@Import({
    GlobalExceptionHandler.class,
    SecurityConfig.class,
    SecurityWebConfig.class,
    SecurityAuthorizationService.class,
    AcademyOverviewController.class
})
class AcademyOverviewControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AcademyOverviewService academyOverviewService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private JwtToAuthenticatedUserConverter jwtToAuthenticatedUserConverter;

    @Test
    void enforcesAuthenticationRoleAndAcademyScopeIsolationOnOverviewRoutes()
            throws Exception {
        Academy academyA = Academy.create("Academia A");
        Academy academyB = Academy.create("Academia B");

        mockMvc.perform(get("/api/v1/academy/overview"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", Matchers.startsWith("Bearer")))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(get("/api/v1/admin/academies/{id}/overview", academyA.getId()))
                .andExpect(status().isUnauthorized());

        Authentication adminAuth = platformAdminAuth();
        Authentication professionalAuth = singleProfessionalAuth(academyA);
        Authentication studentAuth = singleStudentAuth(academyA);
        Authentication multiAcademyAuth = multiAcademyAuth(academyA, academyB);

        mockMvc.perform(get("/api/v1/academy/overview").with(authentication(studentAuth)))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(get("/api/v1/academy/overview").with(authentication(adminAuth)))
                .andExpect(status().isForbidden());

        mockMvc.perform(
                        get("/api/v1/admin/academies/{id}/overview", academyA.getId())
                                .with(authentication(professionalAuth)))
                .andExpect(status().isForbidden());

        mockMvc.perform(
                        get("/api/v1/admin/academies/{id}/overview", academyA.getId())
                                .with(authentication(studentAuth)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/academy/overview").with(authentication(multiAcademyAuth)))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(
                        get("/api/v1/academy/overview")
                                .with(authentication(multiAcademyAuth))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        "uuid-invalido"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(
                        get("/api/v1/academy/overview")
                                .with(authentication(multiAcademyAuth))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyA.getId().toString()))
                .andExpect(status().isForbidden());

        mockMvc.perform(
                        get("/api/v1/admin/academies/{id}/overview", "uuid-invalido")
                                .with(authentication(adminAuth)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(academyOverviewService);
    }

    @Test
    void returnsConsolidatedOverviewForProfessionalAndPlatformAdminAndPropagatesNotFound()
            throws Exception {
        Academy academyA = Academy.create("Academia A");
        Academy academyB = Academy.create("Academia B");
        Instant generatedAt = Instant.parse("2026-12-06T17:15:00Z");

        AcademyOverviewResponse overviewA =
                new AcademyOverviewResponse(
                        new AcademyResponse(
                                academyA.getId(),
                                "FitManager Centro",
                                "centro@fitmanager.com",
                                "+55 11 99999-0000",
                                "Av. Paulista, 1000",
                                true,
                                generatedAt.minusSeconds(3600),
                                generatedAt.minusSeconds(1800)),
                        new RoleMembershipSummary(4, 3, 1, 1),
                        new RoleMembershipSummary(12, 10, 2, 3),
                        generatedAt);

        AcademyScope scopeA = new AcademyScope(academyA.getId(), Set.of(MembershipRole.PROFESSIONAL));
        AcademyScope scopeB = new AcademyScope(academyB.getId(), Set.of(MembershipRole.PROFESSIONAL));

        when(academyOverviewService.getOverviewInAcademy(scopeA)).thenReturn(overviewA);
        mockMvc.perform(
                        get("/api/v1/academy/overview")
                                .with(authentication(singleProfessionalAuth(academyA))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.academy.id").value(academyA.getId().toString()))
                .andExpect(jsonPath("$.academy.name").value("FitManager Centro"))
                .andExpect(jsonPath("$.academy.email").value("centro@fitmanager.com"))
                .andExpect(jsonPath("$.academy.active").value(true))
                .andExpect(jsonPath("$.professionals.total").value(4))
                .andExpect(jsonPath("$.professionals.active").value(3))
                .andExpect(jsonPath("$.professionals.inactive").value(1))
                .andExpect(jsonPath("$.professionals.pendingActivation").value(1))
                .andExpect(jsonPath("$.students.total").value(12))
                .andExpect(jsonPath("$.students.active").value(10))
                .andExpect(jsonPath("$.students.inactive").value(2))
                .andExpect(jsonPath("$.students.pendingActivation").value(3))
                .andExpect(jsonPath("$.generatedAt").value(generatedAt.toString()));

        AcademyOverviewResponse overviewB =
                new AcademyOverviewResponse(
                        AcademyResponse.from(academyB),
                        new RoleMembershipSummary(1, 1, 0, 0),
                        new RoleMembershipSummary(0, 0, 0, 0),
                        generatedAt);
        when(academyOverviewService.getOverviewInAcademy(scopeB)).thenReturn(overviewB);
        mockMvc.perform(
                        get("/api/v1/academy/overview")
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyB.getId().toString())
                                .with(authentication(multiAcademyAuth(academyA, academyB))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.academy.id").value(academyB.getId().toString()))
                .andExpect(jsonPath("$.professionals.total").value(1))
                .andExpect(jsonPath("$.students.total").value(0));

        when(academyOverviewService.getOverviewByPlatformAdmin(true, academyA.getId()))
                .thenReturn(overviewA);
        mockMvc.perform(
                        get("/api/v1/admin/academies/{id}/overview", academyA.getId())
                                .with(authentication(platformAdminAuth())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.academy.name").value("FitManager Centro"))
                .andExpect(jsonPath("$.professionals.total").value(4));

        UUID missingId = UUID.randomUUID();
        when(academyOverviewService.getOverviewByPlatformAdmin(true, missingId))
                .thenThrow(new ResourceNotFoundException("Academia não encontrada."));
        mockMvc.perform(
                        get("/api/v1/admin/academies/{id}/overview", missingId)
                                .with(authentication(platformAdminAuth())))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        verify(academyOverviewService).getOverviewInAcademy(scopeB);
    }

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

    private static Authentication singleProfessionalAuth(Academy academy) {
        User user =
                User.createActive(
                        "Prof",
                        "prof@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        AuthenticatedUser principal =
                AuthenticatedUser.from(
                        user,
                        List.of(
                                UserAcademyMembership.grant(
                                        user, academy, MembershipRole.PROFESSIONAL)));
        return UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities());
    }

    private static Authentication singleStudentAuth(Academy academy) {
        User user =
                User.createActive(
                        "Aluno",
                        "aluno@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        AuthenticatedUser principal =
                AuthenticatedUser.from(
                        user,
                        List.of(UserAcademyMembership.grant(user, academy, MembershipRole.STUDENT)));
        return UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities());
    }

    private static Authentication multiAcademyAuth(Academy academyA, Academy academyB) {
        User user =
                User.createActive(
                        "Multi",
                        "multi@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        AuthenticatedUser principal =
                AuthenticatedUser.from(
                        user,
                        List.of(
                                UserAcademyMembership.grant(
                                        user, academyA, MembershipRole.STUDENT),
                                UserAcademyMembership.grant(
                                        user, academyB, MembershipRole.PROFESSIONAL)));
        return UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities());
    }
}
