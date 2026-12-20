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
        controllers = WorkoutProgressController.class)
@Import({
    GlobalExceptionHandler.class,
    SecurityConfig.class,
    SecurityWebConfig.class,
    SecurityAuthorizationService.class,
    WorkoutProgressController.class
})
class WorkoutProgressControllerTest {

    private static final Instant FIXED_FROM = Instant.parse("2026-12-01T00:00:00Z");
    private static final Instant FIXED_TO = Instant.parse("2026-12-20T23:59:59Z");

    @Autowired private MockMvc mockMvc;

    @MockitoBean private WorkoutProgressService progressService;

    @MockitoBean private JwtDecoder jwtDecoder;

    @MockitoBean private JwtToAuthenticatedUserConverter jwtToAuthenticatedUserConverter;

    @Test
    void enforcesAuthenticationAndRolesOnAllProgressEndpoints() throws Exception {
        Academy academy = Academy.create("Academia Alpha");
        UUID studentId = UUID.fromString("10000000-0000-4000-8000-000000000010");
        UUID exerciseId = UUID.fromString("20000000-0000-4000-8000-000000000020");

        mockMvc.perform(get("/api/v1/workout-sessions/frequency"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/workout-sessions/exercises/{exerciseId}/progression", exerciseId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/students/{studentId}/workout-sessions/frequency", studentId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        get(
                                "/api/v1/students/{studentId}/workout-sessions/exercises/{exerciseId}/progression",
                                studentId,
                                exerciseId))
                .andExpect(status().isUnauthorized());

        Authentication adminAuth = platformAdminAuth();
        Authentication proAuth = academyAuth(academy, MembershipRole.PROFESSIONAL).auth();
        Authentication studentAuth = academyAuth(academy, MembershipRole.STUDENT).auth();

        for (Authentication disallowed : List.of(adminAuth, proAuth)) {
            mockMvc.perform(get("/api/v1/workout-sessions/frequency").with(authentication(disallowed)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            get(
                                            "/api/v1/workout-sessions/exercises/{exerciseId}/progression",
                                            exerciseId)
                                    .with(authentication(disallowed)))
                    .andExpect(status().isForbidden());
        }
        for (Authentication disallowed : List.of(adminAuth, studentAuth)) {
            mockMvc.perform(
                            get("/api/v1/students/{studentId}/workout-sessions/frequency", studentId)
                                    .with(authentication(disallowed)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            get(
                                            "/api/v1/students/{studentId}/workout-sessions/exercises/{exerciseId}/progression",
                                            studentId,
                                            exerciseId)
                                    .with(authentication(disallowed)))
                    .andExpect(status().isForbidden());
        }

        verifyNoInteractions(progressService);
    }

    @Test
    void bindsParamsMultiAcademyHeaderAndOmitsAcademyId() throws Exception {
        Academy alpha = Academy.create("Academia Alpha");
        Academy beta = Academy.create("Academia Beta");
        AuthFixture multi = multiAcademyAuth(alpha, beta);
        AcademyScope alphaProScope =
                new AcademyScope(alpha.getId(), Set.of(MembershipRole.PROFESSIONAL));
        AcademyScope betaStudentScope =
                new AcademyScope(beta.getId(), Set.of(MembershipRole.STUDENT));

        UUID studentId = UUID.fromString("10000000-0000-4000-8000-000000000010");
        UUID exerciseId = UUID.fromString("20000000-0000-4000-8000-000000000020");
        UUID sessionId = UUID.fromString("30000000-0000-4000-8000-000000000030");

        WorkoutFrequencyResponse freq =
                new WorkoutFrequencyResponse(
                        FIXED_FROM,
                        FIXED_TO,
                        20,
                        6,
                        5,
                        new BigDecimal("2.10"),
                        2,
                        List.of(
                                new WeeklyFrequencyItemResponse(
                                        "2026-W49", LocalDate.of(2026, 11, 30), 2, 2)));
        ExerciseProgressionResponse prog =
                new ExerciseProgressionResponse(
                        exerciseId,
                        FIXED_FROM,
                        FIXED_TO,
                        1,
                        new BigDecimal("80.00"),
                        new BigDecimal("80.00"),
                        new BigDecimal("80.00"),
                        new BigDecimal("0.00"),
                        List.of(
                                new ExerciseProgressionPointResponse(
                                        sessionId,
                                        FIXED_FROM,
                                        3,
                                        24,
                                        new BigDecimal("80.00"),
                                        new BigDecimal("1920.00"),
                                        new BigDecimal("80.00"),
                                        8)));

        // Sem X-Academy-Id -> 422
        mockMvc.perform(get("/api/v1/workout-sessions/frequency").with(authentication(multi.auth())))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        // X-Academy-Id inválido -> 400
        mockMvc.perform(
                        get("/api/v1/workout-sessions/frequency")
                                .with(authentication(multi.auth()))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        "not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        // Papel errado para academia selecionada -> 403
        mockMvc.perform(
                        get("/api/v1/workout-sessions/frequency")
                                .with(authentication(multi.auth()))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        alpha.getId().toString()))
                .andExpect(status().isForbidden());

        // Student frequency com defaults (from/to nulos)
        when(progressService.getOwnFrequency(betaStudentScope, multi.userId(), null, null))
                .thenReturn(freq);
        MvcResult ownFreq =
                mockMvc.perform(
                                get("/api/v1/workout-sessions/frequency")
                                        .with(authentication(multi.auth()))
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                beta.getId().toString()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.totalCompletedSessions").value(6))
                        .andExpect(jsonPath("$.distinctTrainingDays").value(5))
                        .andExpect(jsonPath("$.averageSessionsPerWeek").value(2.1))
                        .andExpect(jsonPath("$.currentStreakDays").value(2))
                        .andExpect(jsonPath("$.weeklyBreakdown[0].week").value("2026-W49"))
                        .andReturn();
        assertThat(ownFreq.getResponse().getContentAsString()).doesNotContain("academyId");

        // Student progression com filtros from/to
        when(progressService.getOwnExerciseProgression(
                        betaStudentScope, multi.userId(), exerciseId, FIXED_FROM, FIXED_TO))
                .thenReturn(prog);
        MvcResult ownProg =
                mockMvc.perform(
                                get(
                                                "/api/v1/workout-sessions/exercises/{exerciseId}/progression",
                                                exerciseId)
                                        .with(authentication(multi.auth()))
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                beta.getId().toString())
                                        .param("from", FIXED_FROM.toString())
                                        .param("to", FIXED_TO.toString()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.overallMaxLoadKg").value(80.0))
                        .andExpect(jsonPath("$.loadDeltaKg").value(0.0))
                        .andExpect(jsonPath("$.points[0].totalVolumeKg").value(1920.0))
                        .andReturn();
        assertThat(ownProg.getResponse().getContentAsString()).doesNotContain("academyId");

        // Professional frequency e progression
        when(progressService.getStudentFrequency(alphaProScope, studentId, FIXED_FROM, FIXED_TO))
                .thenReturn(freq);
        mockMvc.perform(
                        get("/api/v1/students/{studentId}/workout-sessions/frequency", studentId)
                                .with(authentication(multi.auth()))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        alpha.getId().toString())
                                .param("from", FIXED_FROM.toString())
                                .param("to", FIXED_TO.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCompletedSessions").value(6));

        when(progressService.getStudentExerciseProgression(
                        alphaProScope, studentId, exerciseId, null, null))
                .thenReturn(prog);
        mockMvc.perform(
                        get(
                                        "/api/v1/students/{studentId}/workout-sessions/exercises/{exerciseId}/progression",
                                        studentId,
                                        exerciseId)
                                .with(authentication(multi.auth()))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        alpha.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSessions").value(1));

        verify(progressService).getOwnFrequency(betaStudentScope, multi.userId(), null, null);
        verify(progressService)
                .getOwnExerciseProgression(
                        betaStudentScope, multi.userId(), exerciseId, FIXED_FROM, FIXED_TO);
        verify(progressService)
                .getStudentFrequency(alphaProScope, studentId, FIXED_FROM, FIXED_TO);
        verify(progressService)
                .getStudentExerciseProgression(alphaProScope, studentId, exerciseId, null, null);
    }

    @Test
    void returnsProblemDetailForMalformedParamsInvalidRangeAndNotFound() throws Exception {
        Academy academy = Academy.create("Academia Alpha");
        AuthFixture student = academyAuth(academy, MembershipRole.STUDENT);
        AuthFixture pro = academyAuth(academy, MembershipRole.PROFESSIONAL);
        AcademyScope studentScope = new AcademyScope(academy.getId(), Set.of(MembershipRole.STUDENT));
        AcademyScope proScope = new AcademyScope(academy.getId(), Set.of(MembershipRole.PROFESSIONAL));
        UUID studentId = UUID.fromString("10000000-0000-4000-8000-000000000010");

        mockMvc.perform(
                        get("/api/v1/workout-sessions/frequency")
                                .with(authentication(student.auth()))
                                .param("from", "invalid-date"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        get("/api/v1/workout-sessions/exercises/not-a-uuid/progression")
                                .with(authentication(student.auth())))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        doThrow(new BusinessRuleException("Intervalo inválido."))
                .when(progressService)
                .getOwnFrequency(studentScope, student.userId(), FIXED_TO, FIXED_FROM);
        mockMvc.perform(
                        get("/api/v1/workout-sessions/frequency")
                                .with(authentication(student.auth()))
                                .param("from", FIXED_TO.toString())
                                .param("to", FIXED_FROM.toString()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        doThrow(new ResourceNotFoundException("Aluno não encontrado."))
                .when(progressService)
                .getStudentFrequency(proScope, studentId, null, null);
        mockMvc.perform(
                        get("/api/v1/students/{studentId}/workout-sessions/frequency", studentId)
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
