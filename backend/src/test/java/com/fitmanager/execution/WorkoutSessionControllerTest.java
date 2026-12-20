package com.fitmanager.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitmanager.academy.Academy;
import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ConflictException;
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
import java.util.Optional;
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
        controllers = WorkoutSessionController.class)
@Import({
    GlobalExceptionHandler.class,
    SecurityConfig.class,
    SecurityWebConfig.class,
    SecurityAuthorizationService.class,
    WorkoutSessionController.class
})
class WorkoutSessionControllerTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-20T12:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private WorkoutSessionService workoutSessionService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private JwtToAuthenticatedUserConverter jwtToAuthenticatedUserConverter;

    @Test
    void enforcesAuthenticationAndStudentRoleOnAllSessionEndpoints() throws Exception {
        Academy academy = Academy.create("Academia Alpha");
        UUID sessionId = UUID.fromString("20000000-0000-4000-8000-000000000020");

        mockMvc.perform(
                        post("/api/v1/workout-sessions")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/workout-sessions/active"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/workout-sessions/{id}", sessionId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/v1/workout-sessions/{id}/complete", sessionId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/v1/workout-sessions/{id}/cancel", sessionId))
                .andExpect(status().isUnauthorized());

        Authentication platformAdminAuth = platformAdminAuth();
        Authentication professionalAuth =
                academyAuth(academy, MembershipRole.PROFESSIONAL).auth();
        for (Authentication disallowed : List.of(platformAdminAuth, professionalAuth)) {
            mockMvc.perform(
                            post("/api/v1/workout-sessions")
                                    .with(authentication(disallowed))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{}"))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            get("/api/v1/workout-sessions/active")
                                    .with(authentication(disallowed)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            get("/api/v1/workout-sessions/{id}", sessionId)
                                    .with(authentication(disallowed)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            patch("/api/v1/workout-sessions/{id}/complete", sessionId)
                                    .with(authentication(disallowed)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            patch("/api/v1/workout-sessions/{id}/cancel", sessionId)
                                    .with(authentication(disallowed)))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(workoutSessionService);
    }

    @Test
    void handlesStartActiveGetCompleteCancelResponsesHeaderScopeAndProblemDetails()
            throws Exception {
        Academy academyAlpha = Academy.create("Academia Alpha");
        Academy academyBeta = Academy.create("Academia Beta");
        AuthFixture student = multiAcademyAuth(academyAlpha, academyBeta);
        AcademyScope betaStudentScope =
                new AcademyScope(academyBeta.getId(), Set.of(MembershipRole.STUDENT));

        UUID studentId = UUID.fromString("10000000-0000-4000-8000-000000000010");
        UUID planId = UUID.fromString("20000000-0000-4000-8000-000000000020");
        UUID dayId = UUID.fromString("30000000-0000-4000-8000-000000000030");
        UUID sessionId = UUID.fromString("40000000-0000-4000-8000-000000000040");
        UUID exerciseId = UUID.fromString("50000000-0000-4000-8000-000000000050");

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
                                ExecutedExerciseStatus.PENDING,
                                null,
                                0,
                                0,
                                0,
                                null,
                                null),
                        FIXED_NOW,
                        FIXED_NOW,
                        List.of());
        WorkoutSessionResponse activeResponse =
                new WorkoutSessionResponse(
                        sessionId,
                        studentId,
                        planId,
                        dayId,
                        WorkoutSessionStatus.IN_PROGRESS,
                        FIXED_NOW,
                        null,
                        null,
                        "Foco total",
                        FIXED_NOW,
                        FIXED_NOW,
                        WorkoutSessionSummaryResponse.from(List.of(ex)),
                        List.of(ex));

        // Sem X-Academy-Id para usuário multi-vínculo -> 422
        mockMvc.perform(
                        get("/api/v1/workout-sessions/active")
                                .with(authentication(student.auth())))
                .andExpect(status().isUnprocessableEntity());

        // Start 201 + Location + sem academyId na resposta
        when(workoutSessionService.start(
                        betaStudentScope,
                        student.userId(),
                        new StartWorkoutSessionCommand(dayId, "Foco total")))
                .thenReturn(activeResponse);

        MvcResult created =
                mockMvc.perform(
                                post("/api/v1/workout-sessions")
                                        .with(authentication(student.auth()))
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                academyBeta.getId().toString())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {"workoutDayId":"%s","notes":"  Foco total  "}
                                                """
                                                        .formatted(dayId)))
                        .andExpect(status().isCreated())
                        .andExpect(
                                header().string(
                                                "Location",
                                                Matchers.endsWith(
                                                        "/api/v1/workout-sessions/" + sessionId)))
                        .andExpect(jsonPath("$.id").value(sessionId.toString()))
                        .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                        .andExpect(jsonPath("$.summary.prescribedExercisesCount").value(1))
                        .andExpect(jsonPath("$.exercises[0].position").value(1))
                        .andExpect(jsonPath("$.exercises[0].origin").value("PRESCRIBED"))
                        .andExpect(jsonPath("$.exercises[0].prescribed.sets").value(4))
                        .andExpect(jsonPath("$.exercises[0].performed.status").value("PENDING"))
                        .andReturn();
        assertThat(created.getResponse().getContentAsString()).doesNotContain("academyId");

        // GET /active -> 200 e 204
        when(workoutSessionService.getActive(betaStudentScope, student.userId()))
                .thenReturn(Optional.of(activeResponse));
        mockMvc.perform(
                        get("/api/v1/workout-sessions/active")
                                .with(authentication(student.auth()))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(sessionId.toString()));

        when(workoutSessionService.getActive(betaStudentScope, student.userId()))
                .thenReturn(Optional.empty());
        mockMvc.perform(
                        get("/api/v1/workout-sessions/active")
                                .with(authentication(student.auth()))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString()))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        // Complete sem body e cancel com body
        WorkoutSessionResponse completedResponse =
                new WorkoutSessionResponse(
                        sessionId,
                        studentId,
                        planId,
                        dayId,
                        WorkoutSessionStatus.COMPLETED,
                        FIXED_NOW,
                        FIXED_NOW.plusSeconds(3600),
                        null,
                        "Foco total",
                        FIXED_NOW,
                        FIXED_NOW.plusSeconds(3600),
                        WorkoutSessionSummaryResponse.from(List.of(ex)),
                        List.of(ex));
        when(workoutSessionService.complete(betaStudentScope, student.userId(), sessionId, null))
                .thenReturn(completedResponse);
        mockMvc.perform(
                        patch("/api/v1/workout-sessions/{id}/complete", sessionId)
                                .with(authentication(student.auth()))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        WorkoutSessionResponse cancelledResponse =
                new WorkoutSessionResponse(
                        sessionId,
                        studentId,
                        planId,
                        dayId,
                        WorkoutSessionStatus.CANCELLED,
                        FIXED_NOW,
                        null,
                        FIXED_NOW.plusSeconds(600),
                        "Dor",
                        FIXED_NOW,
                        FIXED_NOW.plusSeconds(600),
                        WorkoutSessionSummaryResponse.from(List.of(ex)),
                        List.of(ex));
        when(workoutSessionService.cancel(
                        betaStudentScope,
                        student.userId(),
                        sessionId,
                        new CloseWorkoutSessionCommand("Dor")))
                .thenReturn(cancelledResponse);
        mockMvc.perform(
                        patch("/api/v1/workout-sessions/{id}/cancel", sessionId)
                                .with(authentication(student.auth()))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"notes\":\"  Dor  \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.notes").value("Dor"));

        // Bean Validation 400
        mockMvc.perform(
                        post("/api/v1/workout-sessions")
                                .with(authentication(student.auth()))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"notes\":\""
                                                + "a".repeat(WorkoutSession.MAX_NOTES_LENGTH + 1)
                                                + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        // 409 Conflict, 404 Not Found e 422 BusinessRule
        doThrow(new ConflictException("O aluno já possui uma sessão de treino em andamento."))
                .when(workoutSessionService)
                .start(
                        betaStudentScope,
                        student.userId(),
                        new StartWorkoutSessionCommand(null, null));
        mockMvc.perform(
                        post("/api/v1/workout-sessions")
                                .with(authentication(student.auth()))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        UUID unknownId = UUID.fromString("80000000-0000-4000-8000-000000000080");
        doThrow(new ResourceNotFoundException("Sessão de treino não encontrada."))
                .when(workoutSessionService)
                .getById(betaStudentScope, student.userId(), unknownId);
        mockMvc.perform(
                        get("/api/v1/workout-sessions/{id}", unknownId)
                                .with(authentication(student.auth()))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString()))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        doThrow(
                        new BusinessRuleException(
                                "Sessão de treino já foi concluída e não pode ser alterada."))
                .when(workoutSessionService)
                .complete(betaStudentScope, student.userId(), sessionId, new CloseWorkoutSessionCommand(null));
        mockMvc.perform(
                        patch("/api/v1/workout-sessions/{id}/complete", sessionId)
                                .with(authentication(student.auth()))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        verify(workoutSessionService)
                .getById(betaStudentScope, student.userId(), unknownId);

        // GET /{id} 200, POST sem body, header inválido (400), papel errado no header (403) e close >500 (400)
        when(workoutSessionService.getById(betaStudentScope, student.userId(), sessionId))
                .thenReturn(completedResponse);
        mockMvc.perform(
                        get("/api/v1/workout-sessions/{id}", sessionId)
                                .with(authentication(student.auth()))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        doReturn(activeResponse)
                .when(workoutSessionService)
                .start(
                        betaStudentScope,
                        student.userId(),
                        new StartWorkoutSessionCommand(null, null));
        mockMvc.perform(
                        post("/api/v1/workout-sessions")
                                .with(authentication(student.auth()))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString()))
                .andExpect(status().isCreated());

        mockMvc.perform(
                        get("/api/v1/workout-sessions/active")
                                .with(authentication(student.auth()))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        "not-a-uuid"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(
                        get("/api/v1/workout-sessions/active")
                                .with(authentication(student.auth()))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyAlpha.getId().toString()))
                .andExpect(status().isForbidden());

        mockMvc.perform(
                        patch("/api/v1/workout-sessions/{id}/complete", sessionId)
                                .with(authentication(student.auth()))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"notes\":\""
                                                + "a".repeat(WorkoutSession.MAX_NOTES_LENGTH + 1)
                                                + "\"}"))
                .andExpect(status().isBadRequest())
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
