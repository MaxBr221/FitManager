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
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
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
        controllers = WorkoutPlanReviewController.class)
@Import({
    GlobalExceptionHandler.class,
    SecurityConfig.class,
    SecurityWebConfig.class,
    SecurityAuthorizationService.class,
    WorkoutPlanReviewController.class
})
class WorkoutPlanReviewControllerTest {

    private static final Instant EVALUATED_AT = Instant.parse("2026-12-20T12:00:00Z");
    private static final Instant RELEASED_AT = Instant.parse("2026-11-01T10:00:00Z");

    @Autowired private MockMvc mockMvc;

    @MockitoBean private WorkoutPlanReviewService reviewService;

    @MockitoBean private JwtDecoder jwtDecoder;

    @MockitoBean private JwtToAuthenticatedUserConverter jwtToAuthenticatedUserConverter;

    @Test
    void enforcesAuthenticationAndProfessionalRole() throws Exception {
        Academy academy = Academy.create("Academia Alpha");
        mockMvc.perform(get("/api/v1/workout-plans/review-alerts"))
                .andExpect(status().isUnauthorized());

        Authentication adminAuth = platformAdminAuth();
        Authentication studentAuth = academyAuth(academy, MembershipRole.STUDENT);
        for (Authentication disallowed : List.of(adminAuth, studentAuth)) {
            mockMvc.perform(
                            get("/api/v1/workout-plans/review-alerts")
                                    .with(authentication(disallowed)))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(reviewService);
    }

    @Test
    void bindsDefaultsCustomParamsMultiAcademyHeaderAndOmitsAcademyId() throws Exception {
        Academy alpha = Academy.create("Academia Alpha");
        Academy beta = Academy.create("Academia Beta");
        Authentication multi = multiAcademyAuth(alpha, beta);
        AcademyScope alphaProScope =
                new AcademyScope(alpha.getId(), Set.of(MembershipRole.PROFESSIONAL));

        UUID planId = UUID.fromString("10000000-0000-4000-8000-000000000010");
        UUID studentId = UUID.fromString("20000000-0000-4000-8000-000000000020");
        WorkoutPlanReviewAlertResponse alert =
                new WorkoutPlanReviewAlertResponse(
                        planId,
                        "Hipertrofia A",
                        studentId,
                        "Ana",
                        "ana@fit.com",
                        LocalDate.of(2026, 11, 1),
                        LocalDate.of(2026, 12, 15),
                        RELEASED_AT,
                        49,
                        22,
                        Instant.parse("2026-12-18T10:00:00Z"),
                        2,
                        WorkoutPlanReviewReason.EXPIRED,
                        List.of(
                                WorkoutPlanReviewReason.EXPIRED,
                                WorkoutPlanReviewReason.STALE_AGE,
                                WorkoutPlanReviewReason.HIGH_USAGE));
        WorkoutPlanReviewPageResponse pageResponse =
                new WorkoutPlanReviewPageResponse(EVALUATED_AT, List.of(alert), 0, 20, 1, 1);

        // Sem X-Academy-Id -> 422
        mockMvc.perform(
                        get("/api/v1/workout-plans/review-alerts").with(authentication(multi)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        // X-Academy-Id inválido -> 400
        mockMvc.perform(
                        get("/api/v1/workout-plans/review-alerts")
                                .with(authentication(multi))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        "invalid-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        // Papel errado para academia selecionada -> 403
        mockMvc.perform(
                        get("/api/v1/workout-plans/review-alerts")
                                .with(authentication(multi))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        beta.getId().toString()))
                .andExpect(status().isForbidden());

        // Defaults
        WorkoutPlanReviewQuery defaults = WorkoutPlanReviewQuery.defaults();
        when(reviewService.listAlerts(alphaProScope, defaults)).thenReturn(pageResponse);
        MvcResult result =
                mockMvc.perform(
                                get("/api/v1/workout-plans/review-alerts")
                                        .with(authentication(multi))
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                alpha.getId().toString()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.evaluatedAt").value(EVALUATED_AT.toString()))
                        .andExpect(jsonPath("$.page").value(0))
                        .andExpect(jsonPath("$.size").value(20))
                        .andExpect(jsonPath("$.totalElements").value(1))
                        .andExpect(jsonPath("$.totalPages").value(1))
                        .andExpect(jsonPath("$.items[0].workoutPlanId").value(planId.toString()))
                        .andExpect(jsonPath("$.items[0].title").value("Hipertrofia A"))
                        .andExpect(jsonPath("$.items[0].studentId").value(studentId.toString()))
                        .andExpect(jsonPath("$.items[0].studentName").value("Ana"))
                        .andExpect(jsonPath("$.items[0].studentEmail").value("ana@fit.com"))
                        .andExpect(jsonPath("$.items[0].daysSinceRelease").value(49))
                        .andExpect(jsonPath("$.items[0].completedSessionsCount").value(22))
                        .andExpect(jsonPath("$.items[0].daysSinceLastSession").value(2))
                        .andExpect(jsonPath("$.items[0].primaryReason").value("EXPIRED"))
                        .andExpect(jsonPath("$.items[0].reasons.length()").value(3))
                        .andReturn();
        assertThat(result.getResponse().getContentAsString()).doesNotContain("academyId");

        // Parâmetros customizados
        WorkoutPlanReviewQuery custom =
                new WorkoutPlanReviewQuery(WorkoutPlanReviewReason.STALE_AGE, 10, 30, 15, 7, 1, 5);
        when(reviewService.listAlerts(alphaProScope, custom))
                .thenReturn(
                        new WorkoutPlanReviewPageResponse(EVALUATED_AT, List.of(), 1, 5, 0, 0));
        mockMvc.perform(
                        get("/api/v1/workout-plans/review-alerts")
                                .with(authentication(multi))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        alpha.getId().toString())
                                .param("reason", "STALE_AGE")
                                .param("expiringSoonDays", "10")
                                .param("planAgeDays", "30")
                                .param("completedSessionsThreshold", "15")
                                .param("inactivityDays", "7")
                                .param("page", "1")
                                .param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(5));

        verify(reviewService).listAlerts(alphaProScope, defaults);
        verify(reviewService).listAlerts(alphaProScope, custom);
    }

    @Test
    void returnsProblemDetailForInvalidParameters() throws Exception {
        Academy academy = Academy.create("Academia Alpha");
        Authentication proAuth = academyAuth(academy, MembershipRole.PROFESSIONAL);

        for (String[] params :
                List.of(
                        new String[] {"reason", "UNKNOWN"},
                        new String[] {"expiringSoonDays", "0"},
                        new String[] {"expiringSoonDays", "91"},
                        new String[] {"planAgeDays", "6"},
                        new String[] {"planAgeDays", "366"},
                        new String[] {"completedSessionsThreshold", "0"},
                        new String[] {"completedSessionsThreshold", "201"},
                        new String[] {"inactivityDays", "0"},
                        new String[] {"inactivityDays", "366"},
                        new String[] {"page", "-1"},
                        new String[] {"size", "0"},
                        new String[] {"size", "101"})) {
            mockMvc.perform(
                            get("/api/v1/workout-plans/review-alerts")
                                    .with(authentication(proAuth))
                                    .param(params[0], params[1]))
                    .andExpect(status().isBadRequest())
                    .andExpect(
                            content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        }
        verifyNoInteractions(reviewService);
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

    private static Authentication academyAuth(Academy academy, MembershipRole role) {
        User user =
                User.createActive(
                        "Membro",
                        "membro@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        AuthenticatedUser principal =
                AuthenticatedUser.from(
                        user, List.of(UserAcademyMembership.grant(user, academy, role)));
        return UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities());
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
