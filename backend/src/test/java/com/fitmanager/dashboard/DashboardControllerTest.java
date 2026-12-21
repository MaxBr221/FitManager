package com.fitmanager.dashboard;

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
import com.fitmanager.execution.WorkoutPlanReviewAlertResponse;
import com.fitmanager.execution.WorkoutPlanReviewPageResponse;
import com.fitmanager.execution.WorkoutPlanReviewQuery;
import com.fitmanager.execution.WorkoutPlanReviewReason;
import com.fitmanager.execution.WorkoutPlanReviewService;
import com.fitmanager.execution.WorkoutSessionStatus;
import com.fitmanager.execution.WorkoutSessionSummaryResponse;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserStatus;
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
        controllers = DashboardController.class)
@Import({
    GlobalExceptionHandler.class,
    SecurityConfig.class,
    SecurityWebConfig.class,
    SecurityAuthorizationService.class,
    DashboardController.class
})
class DashboardControllerTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-20T23:30:00Z");

    @Autowired private MockMvc mockMvc;

    @MockitoBean private DashboardSummaryService dashboardSummaryService;

    @MockitoBean private DashboardStudentsService dashboardStudentsService;

    @MockitoBean private WorkoutPlanReviewService workoutPlanReviewService;

    @MockitoBean private DashboardRecentActivityService dashboardRecentActivityService;

    @MockitoBean private DashboardQuickActionsService dashboardQuickActionsService;

    @MockitoBean private JwtDecoder jwtDecoder;

    @MockitoBean private JwtToAuthenticatedUserConverter jwtToAuthenticatedUserConverter;

    @Test
    void enforcesAuthenticationAndProfessionalRole() throws Exception {
        Academy academy = Academy.create("Academia Alpha");
        mockMvc.perform(get("/api/v1/dashboard/summary")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/dashboard/students-overview"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/dashboard/pending-reviews"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/dashboard/recent-activity"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/dashboard/quick-actions"))
                .andExpect(status().isUnauthorized());

        Authentication adminAuth = platformAdminAuth();
        Authentication studentAuth = academyAuth(academy, MembershipRole.STUDENT);
        for (Authentication disallowed : List.of(adminAuth, studentAuth)) {
            mockMvc.perform(get("/api/v1/dashboard/summary").with(authentication(disallowed)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            get("/api/v1/dashboard/students-overview")
                                    .with(authentication(disallowed)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            get("/api/v1/dashboard/pending-reviews")
                                    .with(authentication(disallowed)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            get("/api/v1/dashboard/recent-activity")
                                    .with(authentication(disallowed)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            get("/api/v1/dashboard/quick-actions").with(authentication(disallowed)))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(
                dashboardSummaryService,
                dashboardStudentsService,
                workoutPlanReviewService,
                dashboardRecentActivityService,
                dashboardQuickActionsService);
    }

    @Test
    void handlesMultiAcademyHeaderAndReturnsSummaryWithoutAcademyId() throws Exception {
        Academy alpha = Academy.create("Academia Alpha");
        Academy beta = Academy.create("Academia Beta");
        Authentication multi = multiAcademyAuth(alpha, beta);
        AcademyScope alphaProScope =
                new AcademyScope(alpha.getId(), Set.of(MembershipRole.PROFESSIONAL));

        mockMvc.perform(get("/api/v1/dashboard/summary").with(authentication(multi)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(
                        get("/api/v1/dashboard/summary")
                                .with(authentication(multi))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        "invalid-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(
                        get("/api/v1/dashboard/summary")
                                .with(authentication(multi))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        beta.getId().toString()))
                .andExpect(status().isForbidden());

        DashboardSummaryResponse response =
                new DashboardSummaryResponse(5, 8, 2, 4, 3, FIXED_NOW);
        when(dashboardSummaryService.getSummary(alphaProScope)).thenReturn(response);

        MvcResult result =
                mockMvc.perform(
                                get("/api/v1/dashboard/summary")
                                        .with(authentication(multi))
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                alpha.getId().toString()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.activeStudentsCount").value(5))
                        .andExpect(jsonPath("$.totalActiveMemberships").value(8))
                        .andExpect(jsonPath("$.pendingActivationCount").value(2))
                        .andExpect(jsonPath("$.inactiveStudentsCount").value(4))
                        .andExpect(jsonPath("$.plansNeedingReviewCount").value(3))
                        .andExpect(jsonPath("$.generatedAt").value(FIXED_NOW.toString()))
                        .andReturn();
        assertThat(result.getResponse().getContentAsString()).doesNotContain("academyId");
        verify(dashboardSummaryService).getSummary(alphaProScope);

        // X-Academy-Id em /students-overview (422 ausente, 400 inválido, 403 papel errado)
        mockMvc.perform(
                        get("/api/v1/dashboard/students-overview").with(authentication(multi)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        get("/api/v1/dashboard/students-overview")
                                .with(authentication(multi))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        "invalid-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        get("/api/v1/dashboard/students-overview")
                                .with(authentication(multi))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        beta.getId().toString()))
                .andExpect(status().isForbidden());

        // Students overview defaults e filtros
        UUID studentId = UUID.fromString("10000000-0000-4000-8000-000000000010");
        UUID planId = UUID.fromString("20000000-0000-4000-8000-000000000020");
        DashboardStudentOverviewItemResponse item =
                new DashboardStudentOverviewItemResponse(
                        studentId,
                        "Ana",
                        "ana@fit.com",
                        true,
                        UserStatus.ACTIVE,
                        new CurrentPlanSummaryResponse(
                                planId,
                                "Hipertrofia",
                                LocalDate.of(2026, 12, 1),
                                LocalDate.of(2026, 12, 31),
                                FIXED_NOW,
                                true),
                        1,
                        2);
        DashboardStudentsQuery defaultQuery =
                new DashboardStudentsQuery(null, null, null, 0, 20);
        when(dashboardStudentsService.list(alphaProScope, defaultQuery))
                .thenReturn(new DashboardStudentsPageResponse(List.of(item), 0, 20, 1, 1));

        MvcResult overviewResult =
                mockMvc.perform(
                                get("/api/v1/dashboard/students-overview")
                                        .with(authentication(multi))
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                alpha.getId().toString()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.totalElements").value(1))
                        .andExpect(jsonPath("$.items[0].studentId").value(studentId.toString()))
                        .andExpect(jsonPath("$.items[0].currentPlan.id").value(planId.toString()))
                        .andExpect(jsonPath("$.items[0].currentPlan.inValidityWindow").value(true))
                        .andExpect(jsonPath("$.items[0].draftPlansCount").value(1))
                        .andExpect(jsonPath("$.items[0].archivedPlansCount").value(2))
                        .andReturn();
        assertThat(overviewResult.getResponse().getContentAsString()).doesNotContain("academyId");

        DashboardStudentsQuery filteredQuery =
                new DashboardStudentsQuery("Ana", true, DashboardPlanStateFilter.WITH_RELEASED, 1, 10);
        when(dashboardStudentsService.list(alphaProScope, filteredQuery))
                .thenReturn(new DashboardStudentsPageResponse(List.of(), 1, 10, 0, 0));
        mockMvc.perform(
                        get("/api/v1/dashboard/students-overview")
                                .with(authentication(multi))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        alpha.getId().toString())
                                .param("q", "Ana")
                                .param("active", "true")
                                .param("planState", "WITH_RELEASED")
                                .param("page", "1")
                                .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(10));

        // Bean validation 400
        for (String[] params :
                List.of(
                        new String[] {"q", "a".repeat(DashboardStudentsQuery.MAX_QUERY_LENGTH + 1)},
                        new String[] {"planState", "UNKNOWN"},
                        new String[] {"page", "-1"},
                        new String[] {"size", "0"},
                        new String[] {"size", "101"})) {
            mockMvc.perform(
                            get("/api/v1/dashboard/students-overview")
                                    .with(authentication(multi))
                                    .header(
                                            SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                            alpha.getId().toString())
                                    .param(params[0], params[1]))
                    .andExpect(status().isBadRequest())
                    .andExpect(
                            content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        }
        verify(dashboardStudentsService).list(alphaProScope, defaultQuery);
        verify(dashboardStudentsService).list(alphaProScope, filteredQuery);

        // Pending reviews (defaults limit=5, filtros, X-Academy-Id e Bean Validation)
        mockMvc.perform(get("/api/v1/dashboard/pending-reviews").with(authentication(multi)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        get("/api/v1/dashboard/pending-reviews")
                                .with(authentication(multi))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        "invalid-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        get("/api/v1/dashboard/pending-reviews")
                                .with(authentication(multi))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        beta.getId().toString()))
                .andExpect(status().isForbidden());

        WorkoutPlanReviewQuery defaultReviewsQuery =
                WorkoutPlanReviewQuery.defaultPreview(null, 5);
        WorkoutPlanReviewAlertResponse alert =
                new WorkoutPlanReviewAlertResponse(
                        planId,
                        "Hipertrofia",
                        studentId,
                        "Ana",
                        "ana@fit.com",
                        LocalDate.of(2026, 11, 1),
                        LocalDate.of(2026, 12, 10),
                        FIXED_NOW,
                        10,
                        4,
                        null,
                        null,
                        WorkoutPlanReviewReason.EXPIRED,
                        List.of(WorkoutPlanReviewReason.EXPIRED));
        when(workoutPlanReviewService.listAlerts(alphaProScope, defaultReviewsQuery))
                .thenReturn(
                        new WorkoutPlanReviewPageResponse(FIXED_NOW, List.of(alert), 0, 5, 1, 1));
        MvcResult reviewsResult =
                mockMvc.perform(
                                get("/api/v1/dashboard/pending-reviews")
                                        .with(authentication(multi))
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                alpha.getId().toString()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.totalElements").value(1))
                        .andExpect(jsonPath("$.items[0].workoutPlanId").value(planId.toString()))
                        .andExpect(jsonPath("$.items[0].primaryReason").value("EXPIRED"))
                        .andReturn();
        assertThat(reviewsResult.getResponse().getContentAsString()).doesNotContain("academyId");

        WorkoutPlanReviewQuery filteredReviewsQuery =
                WorkoutPlanReviewQuery.defaultPreview(WorkoutPlanReviewReason.EXPIRING_SOON, 10);
        when(workoutPlanReviewService.listAlerts(alphaProScope, filteredReviewsQuery))
                .thenReturn(
                        new WorkoutPlanReviewPageResponse(FIXED_NOW, List.of(), 0, 10, 0, 0));
        mockMvc.perform(
                        get("/api/v1/dashboard/pending-reviews")
                                .with(authentication(multi))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        alpha.getId().toString())
                                .param("reason", "EXPIRING_SOON")
                                .param("limit", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(10));

        for (String[] params :
                List.of(
                        new String[] {"limit", "0"},
                        new String[] {"limit", "51"},
                        new String[] {"reason", "UNKNOWN"})) {
            mockMvc.perform(
                            get("/api/v1/dashboard/pending-reviews")
                                    .with(authentication(multi))
                                    .header(
                                            SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                            alpha.getId().toString())
                                    .param(params[0], params[1]))
                    .andExpect(status().isBadRequest())
                    .andExpect(
                            content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        }
        verify(workoutPlanReviewService).listAlerts(alphaProScope, defaultReviewsQuery);
        verify(workoutPlanReviewService).listAlerts(alphaProScope, filteredReviewsQuery);
    }

    @Test
    void handlesRecentActivityDefaultsFiltersHeadersAndValidation() throws Exception {
        Academy alpha = Academy.create("Academia Alpha");
        Academy beta = Academy.create("Academia Beta");
        Authentication multi = multiAcademyAuth(alpha, beta);
        AcademyScope alphaProScope =
                new AcademyScope(alpha.getId(), Set.of(MembershipRole.PROFESSIONAL));

        mockMvc.perform(get("/api/v1/dashboard/recent-activity").with(authentication(multi)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        get("/api/v1/dashboard/recent-activity")
                                .with(authentication(multi))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        "invalid-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        get("/api/v1/dashboard/recent-activity")
                                .with(authentication(multi))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        beta.getId().toString()))
                .andExpect(status().isForbidden());

        UUID sessionId = UUID.fromString("10000000-0000-4000-8000-000000000010");
        UUID studentId = UUID.fromString("20000000-0000-4000-8000-000000000020");
        DashboardRecentActivityItemResponse item =
                new DashboardRecentActivityItemResponse(
                        sessionId,
                        studentId,
                        "Ana",
                        null,
                        null,
                        WorkoutSessionStatus.COMPLETED,
                        FIXED_NOW.minusSeconds(3600),
                        FIXED_NOW.minusSeconds(1800),
                        null,
                        new WorkoutSessionSummaryResponse(0, 0, 0, 1, 2, null));
        DashboardRecentActivityQuery defaults = DashboardRecentActivityQuery.defaults();
        when(dashboardRecentActivityService.list(alphaProScope, defaults))
                .thenReturn(
                        new DashboardRecentActivityResponse(
                                7, FIXED_NOW.minusSeconds(604800), 10, List.of(item)));

        MvcResult result =
                mockMvc.perform(
                                get("/api/v1/dashboard/recent-activity")
                                        .with(authentication(multi))
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                alpha.getId().toString()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.daysWindow").value(7))
                        .andExpect(
                                jsonPath("$.cutoffAt")
                                        .value(FIXED_NOW.minusSeconds(604800).toString()))
                        .andExpect(jsonPath("$.limit").value(10))
                        .andExpect(jsonPath("$.items[0].sessionId").value(sessionId.toString()))
                        .andExpect(jsonPath("$.items[0].studentName").value("Ana"))
                        .andExpect(jsonPath("$.items[0].workoutPlanId").value(Matchers.nullValue()))
                        .andExpect(
                                jsonPath("$.items[0].workoutPlanTitle").value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.items[0].status").value("COMPLETED"))
                        .andExpect(
                                jsonPath("$.items[0].startedAt")
                                        .value(FIXED_NOW.minusSeconds(3600).toString()))
                        .andExpect(
                                jsonPath("$.items[0].completedAt")
                                        .value(FIXED_NOW.minusSeconds(1800).toString()))
                        .andExpect(jsonPath("$.items[0].cancelledAt").value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.items[0].summary.completedSetsCount").value(2))
                        .andExpect(
                                jsonPath("$.items[0].summary.totalVolumeKg")
                                        .value(Matchers.nullValue()))
                        .andReturn();
        assertThat(result.getResponse().getContentAsString()).doesNotContain("academyId");

        DashboardRecentActivityQuery filtered =
                new DashboardRecentActivityQuery(WorkoutSessionStatus.IN_PROGRESS, 30, 5);
        when(dashboardRecentActivityService.list(alphaProScope, filtered))
                .thenReturn(
                        new DashboardRecentActivityResponse(
                                30, FIXED_NOW.minusSeconds(2592000), 5, List.of()));
        mockMvc.perform(
                        get("/api/v1/dashboard/recent-activity")
                                .with(authentication(multi))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        alpha.getId().toString())
                                .param("status", "IN_PROGRESS")
                                .param("days", "30")
                                .param("limit", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.daysWindow").value(30))
                .andExpect(jsonPath("$.limit").value(5));

        for (String[] params :
                List.of(
                        new String[] {"status", "UNKNOWN"},
                        new String[] {"days", "0"},
                        new String[] {"days", "91"},
                        new String[] {"days", "abc"},
                        new String[] {"limit", "0"},
                        new String[] {"limit", "51"},
                        new String[] {"limit", "abc"})) {
            mockMvc.perform(
                            get("/api/v1/dashboard/recent-activity")
                                    .with(authentication(multi))
                                    .header(
                                            SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                            alpha.getId().toString())
                                    .param(params[0], params[1]))
                    .andExpect(status().isBadRequest())
                    .andExpect(
                            content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        }

        verify(dashboardRecentActivityService).list(alphaProScope, defaults);
        verify(dashboardRecentActivityService).list(alphaProScope, filtered);
    }

    @Test
    void handlesQuickActionsHeadersAndContract() throws Exception {
        Academy alpha = Academy.create("Academia Alpha");
        Academy beta = Academy.create("Academia Beta");
        Authentication multi = multiAcademyAuth(alpha, beta);
        AcademyScope alphaProScope =
                new AcademyScope(alpha.getId(), Set.of(MembershipRole.PROFESSIONAL));

        mockMvc.perform(get("/api/v1/dashboard/quick-actions").with(authentication(multi)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        get("/api/v1/dashboard/quick-actions")
                                .with(authentication(multi))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        "invalid-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        get("/api/v1/dashboard/quick-actions")
                                .with(authentication(multi))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        beta.getId().toString()))
                .andExpect(status().isForbidden());

        when(dashboardQuickActionsService.list(alphaProScope))
                .thenReturn(
                        new DashboardQuickActionsResponse(
                                FIXED_NOW,
                                List.of(
                                        new DashboardQuickActionItemResponse(
                                                DashboardQuickActionId.CREATE_STUDENT,
                                                "Cadastrar aluno",
                                                "Pré-cadastra um novo aluno na academia.",
                                                "POST",
                                                "/api/v1/students",
                                                true,
                                                null),
                                        new DashboardQuickActionItemResponse(
                                                DashboardQuickActionId.REVIEW_PENDING_PLANS,
                                                "Revisar fichas pendentes",
                                                "Exibe fichas com alerta de revisão.",
                                                "GET",
                                                "/api/v1/dashboard/pending-reviews",
                                                true,
                                                3L))));

        MvcResult result =
                mockMvc.perform(
                                get("/api/v1/dashboard/quick-actions")
                                        .with(authentication(multi))
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                alpha.getId().toString()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.generatedAt").value(FIXED_NOW.toString()))
                        .andExpect(jsonPath("$.items.length()").value(2))
                        .andExpect(jsonPath("$.items[0].id").value("CREATE_STUDENT"))
                        .andExpect(jsonPath("$.items[0].label").value("Cadastrar aluno"))
                        .andExpect(
                                jsonPath("$.items[0].description")
                                        .value("Pré-cadastra um novo aluno na academia."))
                        .andExpect(jsonPath("$.items[0].apiMethod").value("POST"))
                        .andExpect(jsonPath("$.items[0].apiPath").value("/api/v1/students"))
                        .andExpect(jsonPath("$.items[0].enabled").value(true))
                        .andExpect(jsonPath("$.items[0].badgeCount").value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.items[1].id").value("REVIEW_PENDING_PLANS"))
                        .andExpect(jsonPath("$.items[1].label").value("Revisar fichas pendentes"))
                        .andExpect(
                                jsonPath("$.items[1].description")
                                        .value("Exibe fichas com alerta de revisão."))
                        .andExpect(jsonPath("$.items[1].apiMethod").value("GET"))
                        .andExpect(
                                jsonPath("$.items[1].apiPath")
                                        .value("/api/v1/dashboard/pending-reviews"))
                        .andExpect(jsonPath("$.items[1].enabled").value(true))
                        .andExpect(jsonPath("$.items[1].badgeCount").value(3))
                        .andReturn();
        assertThat(result.getResponse().getContentAsString()).doesNotContain("academyId");
        verify(dashboardQuickActionsService).list(alphaProScope);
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
