package com.fitmanager.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitmanager.academy.Academy;
import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.GlobalExceptionHandler;
import com.fitmanager.common.exception.ResourceNotFoundException;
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
import java.math.BigDecimal;
import java.time.Instant;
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
        controllers = WorkoutSessionHistoryController.class)
@Import({
    GlobalExceptionHandler.class,
    SecurityConfig.class,
    SecurityWebConfig.class,
    SecurityAuthorizationService.class,
    WorkoutSessionHistoryController.class
})
class WorkoutSessionHistoryControllerTest {

    private static final Instant FIXED_FROM = Instant.parse("2026-12-01T00:00:00Z");
    private static final Instant FIXED_TO = Instant.parse("2026-12-20T23:59:59Z");
    private static final Instant FIXED_NOW = Instant.parse("2026-12-20T12:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private WorkoutSessionHistoryService historyService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private JwtToAuthenticatedUserConverter jwtToAuthenticatedUserConverter;

    @Test
    void enforcesAuthenticationAndRolesOnHistoryEndpoints() throws Exception {
        Academy academy = Academy.create("Academia Alpha");
        UUID studentId = UUID.fromString("10000000-0000-4000-8000-000000000010");
        UUID sessionId = UUID.fromString("20000000-0000-4000-8000-000000000020");

        mockMvc.perform(get("/api/v1/workout-sessions")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/students/{studentId}/workout-sessions", studentId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        get(
                                "/api/v1/students/{studentId}/workout-sessions/{sessionId}",
                                studentId,
                                sessionId))
                .andExpect(status().isUnauthorized());

        Authentication adminAuth = platformAdminAuth();
        Authentication proAuth = academyAuth(academy, MembershipRole.PROFESSIONAL).auth();
        Authentication studentAuth = academyAuth(academy, MembershipRole.STUDENT).auth();

        for (Authentication disallowed : List.of(adminAuth, proAuth)) {
            mockMvc.perform(get("/api/v1/workout-sessions").with(authentication(disallowed)))
                    .andExpect(status().isForbidden());
        }
        for (Authentication disallowed : List.of(adminAuth, studentAuth)) {
            mockMvc.perform(
                            get("/api/v1/students/{studentId}/workout-sessions", studentId)
                                    .with(authentication(disallowed)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            get(
                                            "/api/v1/students/{studentId}/workout-sessions/{sessionId}",
                                            studentId,
                                            sessionId)
                                    .with(authentication(disallowed)))
                    .andExpect(status().isForbidden());
        }

        verifyNoInteractions(historyService);
    }

    @Test
    void bindsFiltersDefaultsMultiAcademyHeaderAndOmitsAcademyId() throws Exception {
        Academy alpha = Academy.create("Academia Alpha");
        Academy beta = Academy.create("Academia Beta");
        AuthFixture multi = multiAcademyAuth(alpha, beta);
        AcademyScope alphaProScope =
                new AcademyScope(alpha.getId(), Set.of(MembershipRole.PROFESSIONAL));
        AcademyScope betaStudentScope =
                new AcademyScope(beta.getId(), Set.of(MembershipRole.STUDENT));

        UUID studentId = UUID.fromString("10000000-0000-4000-8000-000000000010");
        UUID planId = UUID.fromString("20000000-0000-4000-8000-000000000020");
        UUID dayId = UUID.fromString("30000000-0000-4000-8000-000000000030");
        UUID sessionId = UUID.fromString("40000000-0000-4000-8000-000000000040");
        UUID exerciseId = UUID.fromString("50000000-0000-4000-8000-000000000050");

        WorkoutSessionSummaryResponse summary =
                new WorkoutSessionSummaryResponse(1, 1, 0, 0, 2, new BigDecimal("800.00"));
        WorkoutSessionHistoryItemResponse item =
                new WorkoutSessionHistoryItemResponse(
                        sessionId,
                        studentId,
                        planId,
                        dayId,
                        WorkoutSessionStatus.COMPLETED,
                        FIXED_NOW,
                        FIXED_NOW.plusSeconds(3600),
                        null,
                        "Bom treino",
                        summary);
        WorkoutSessionHistoryPageResponse pageResponse =
                new WorkoutSessionHistoryPageResponse(List.of(item), 0, 20, 1, 1);

        // Sem X-Academy-Id para usuário multi-vínculo -> 422
        mockMvc.perform(get("/api/v1/workout-sessions").with(authentication(multi.auth())))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        // X-Academy-Id inválido -> 400
        mockMvc.perform(
                        get("/api/v1/workout-sessions")
                                .with(authentication(multi.auth()))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        "invalid-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        // Papel errado para academia selecionada -> 403
        mockMvc.perform(
                        get("/api/v1/workout-sessions")
                                .with(authentication(multi.auth()))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        alpha.getId().toString()))
                .andExpect(status().isForbidden());

        // Histórico próprio com defaults (page=0, size=20)
        WorkoutSessionHistoryQuery defaultQuery =
                new WorkoutSessionHistoryQuery(null, null, null, null, 0, 20);
        when(historyService.listOwn(betaStudentScope, multi.userId(), defaultQuery))
                .thenReturn(pageResponse);

        MvcResult ownResult =
                mockMvc.perform(
                                get("/api/v1/workout-sessions")
                                        .with(authentication(multi.auth()))
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                beta.getId().toString()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.page").value(0))
                        .andExpect(jsonPath("$.size").value(20))
                        .andExpect(jsonPath("$.totalElements").value(1))
                        .andExpect(jsonPath("$.totalPages").value(1))
                        .andExpect(jsonPath("$.items[0].id").value(sessionId.toString()))
                        .andExpect(jsonPath("$.items[0].status").value("COMPLETED"))
                        .andExpect(jsonPath("$.items[0].summary.totalVolumeKg").value(800.00))
                        .andExpect(jsonPath("$.items[0].exercises").doesNotExist())
                        .andReturn();
        assertThat(ownResult.getResponse().getContentAsString()).doesNotContain("academyId");

        // Histórico do aluno pelo profissional com todos os filtros
        WorkoutSessionHistoryQuery filteredQuery =
                new WorkoutSessionHistoryQuery(
                        WorkoutSessionStatus.COMPLETED, planId, FIXED_FROM, FIXED_TO, 1, 10);
        when(historyService.listByStudent(alphaProScope, studentId, filteredQuery))
                .thenReturn(new WorkoutSessionHistoryPageResponse(List.of(item), 1, 10, 11, 2));

        MvcResult proListResult =
                mockMvc.perform(
                                get("/api/v1/students/{studentId}/workout-sessions", studentId)
                                        .with(authentication(multi.auth()))
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                alpha.getId().toString())
                                        .param("status", "COMPLETED")
                                        .param("workoutPlanId", planId.toString())
                                        .param("from", FIXED_FROM.toString())
                                        .param("to", FIXED_TO.toString())
                                        .param("page", "1")
                                        .param("size", "10"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.page").value(1))
                        .andExpect(jsonPath("$.size").value(10))
                        .andExpect(jsonPath("$.totalElements").value(11))
                        .andExpect(jsonPath("$.totalPages").value(2))
                        .andExpect(jsonPath("$.items[0].id").value(sessionId.toString()))
                        .andReturn();
        assertThat(proListResult.getResponse().getContentAsString()).doesNotContain("academyId");

        // Detalhe de sessão pelo profissional
        ExecutedExerciseResponse ex =
                new ExecutedExerciseResponse(
                        UUID.fromString("60000000-0000-4000-8000-000000000060"),
                        exerciseId,
                        1,
                        ExecutedExerciseOrigin.PRESCRIBED,
                        new PrescribedSnapshotResponse(
                                UUID.fromString("70000000-0000-4000-8000-000000000070"),
                                4,
                                "8-12",
                                new BigDecimal("50.00"),
                                90),
                        new PerformedSummaryResponse(
                                ExecutedExerciseStatus.COMPLETED, null, 0, 0, 0, null, null),
                        FIXED_NOW,
                        FIXED_NOW,
                        List.of());
        WorkoutSessionResponse detail =
                new WorkoutSessionResponse(
                        sessionId,
                        studentId,
                        planId,
                        dayId,
                        WorkoutSessionStatus.COMPLETED,
                        FIXED_NOW,
                        FIXED_NOW.plusSeconds(3600),
                        null,
                        "Bom treino",
                        FIXED_NOW,
                        FIXED_NOW.plusSeconds(3600),
                        WorkoutSessionSummaryResponse.from(List.of(ex)),
                        List.of(ex));
        when(historyService.getByStudentAndId(alphaProScope, studentId, sessionId))
                .thenReturn(detail);

        MvcResult detailResult =
                mockMvc.perform(
                                get(
                                                "/api/v1/students/{studentId}/workout-sessions/{sessionId}",
                                                studentId,
                                                sessionId)
                                        .with(authentication(multi.auth()))
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                alpha.getId().toString()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.id").value(sessionId.toString()))
                        .andExpect(jsonPath("$.summary.prescribedExercisesCount").value(1))
                        .andExpect(jsonPath("$.exercises[0].origin").value("PRESCRIBED"))
                        .andExpect(jsonPath("$.exercises[0].prescribed.sets").value(4))
                        .andReturn();
        assertThat(detailResult.getResponse().getContentAsString()).doesNotContain("academyId");

        verify(historyService).listOwn(betaStudentScope, multi.userId(), defaultQuery);
        verify(historyService).listByStudent(alphaProScope, studentId, filteredQuery);
        verify(historyService).getByStudentAndId(alphaProScope, studentId, sessionId);
    }

    @Test
    void returnsProblemDetailForInvalidParametersInvalidRangeAndNotFound() throws Exception {
        Academy academy = Academy.create("Academia Alpha");
        AuthFixture student = academyAuth(academy, MembershipRole.STUDENT);
        AuthFixture pro = academyAuth(academy, MembershipRole.PROFESSIONAL);
        AcademyScope proScope =
                new AcademyScope(academy.getId(), Set.of(MembershipRole.PROFESSIONAL));
        UUID studentId = UUID.fromString("10000000-0000-4000-8000-000000000010");
        UUID missingSessionId = UUID.fromString("90000000-0000-4000-8000-000000000090");

        // Bean validation 400 (page=-1, size=0, size=101) e conversão inválida de query params
        mockMvc.perform(
                        get("/api/v1/workout-sessions")
                                .with(authentication(student.auth()))
                                .param("page", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        get("/api/v1/workout-sessions")
                                .with(authentication(student.auth()))
                                .param("size", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        get("/api/v1/workout-sessions")
                                .with(authentication(student.auth()))
                                .param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        get("/api/v1/workout-sessions")
                                .with(authentication(student.auth()))
                                .param("status", "UNKNOWN"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        get("/api/v1/workout-sessions")
                                .with(authentication(student.auth()))
                                .param("workoutPlanId", "not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        get("/api/v1/workout-sessions")
                                .with(authentication(student.auth()))
                                .param("from", "not-a-date"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        // from > to -> 422 ProblemDetail (rejeitado na construção do WorkoutSessionHistoryQuery)
        mockMvc.perform(
                        get("/api/v1/workout-sessions")
                                .with(authentication(student.auth()))
                                .param("from", FIXED_TO.toString())
                                .param("to", FIXED_FROM.toString()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        // BusinessRuleException do serviço -> 422
        doThrow(new BusinessRuleException("Intervalo inválido."))
                .when(historyService)
                .listByStudent(
                        proScope,
                        studentId,
                        new WorkoutSessionHistoryQuery(null, null, FIXED_FROM, FIXED_TO, 0, 20));
        mockMvc.perform(
                        get("/api/v1/students/{studentId}/workout-sessions", studentId)
                                .with(authentication(pro.auth()))
                                .param("from", FIXED_FROM.toString())
                                .param("to", FIXED_TO.toString()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        // 404 anti-enumeração
        doThrow(new ResourceNotFoundException("Sessão de treino não encontrada."))
                .when(historyService)
                .getByStudentAndId(proScope, studentId, missingSessionId);
        mockMvc.perform(
                        get(
                                        "/api/v1/students/{studentId}/workout-sessions/{sessionId}",
                                        studentId,
                                        missingSessionId)
                                .with(authentication(pro.auth())))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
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

    private static AuthFixture multiAcademyAuth(Academy first, Academy second) {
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
        Authentication auth =
                UsernamePasswordAuthenticationToken.authenticated(
                        principal, null, principal.getAuthorities());
        return new AuthFixture(user.getId(), auth);
    }
}
