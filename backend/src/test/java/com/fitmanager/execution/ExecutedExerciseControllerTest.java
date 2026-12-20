package com.fitmanager.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
        controllers = ExecutedExerciseController.class)
@Import({
    GlobalExceptionHandler.class,
    SecurityConfig.class,
    SecurityWebConfig.class,
    SecurityAuthorizationService.class,
    ExecutedExerciseController.class
})
class ExecutedExerciseControllerTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-20T14:00:00Z");

    @Autowired private MockMvc mockMvc;
    @MockitoBean private ExecutedExerciseService executedExerciseService;
    @MockitoBean private JwtDecoder jwtDecoder;
    @MockitoBean private JwtToAuthenticatedUserConverter jwtToAuthenticatedUserConverter;

    @Test
    void enforcesAuthAndStudentRoleAndHandlesAddUpdateDeleteContracts() throws Exception {
        Academy academy = Academy.create("Academia Alpha");
        UUID sessionId = UUID.fromString("10000000-0000-4000-8000-000000000010");
        UUID executedExerciseId = UUID.fromString("20000000-0000-4000-8000-000000000020");
        UUID catalogExerciseId = UUID.fromString("30000000-0000-4000-8000-000000000030");

        mockMvc.perform(
                        post("/api/v1/workout-sessions/{sessionId}/exercises", sessionId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"exerciseId\":\"" + catalogExerciseId + "\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        patch(
                                        "/api/v1/workout-sessions/{sessionId}/exercises/{id}",
                                        sessionId,
                                        executedExerciseId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        delete(
                                "/api/v1/workout-sessions/{sessionId}/exercises/{id}",
                                sessionId,
                                executedExerciseId))
                .andExpect(status().isUnauthorized());

        Authentication proAuth = academyAuth(academy, MembershipRole.PROFESSIONAL).auth();
        Authentication adminAuth = platformAdminAuth();
        for (Authentication disallowed : List.of(proAuth, adminAuth)) {
            mockMvc.perform(
                            post("/api/v1/workout-sessions/{sessionId}/exercises", sessionId)
                                    .with(authentication(disallowed))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"exerciseId\":\"" + catalogExerciseId + "\"}"))
                    .andExpect(status().isForbidden())
                    .andExpect(
                            content()
                                    .contentTypeCompatibleWith(
                                            MediaType.APPLICATION_PROBLEM_JSON));
            mockMvc.perform(
                            patch(
                                            "/api/v1/workout-sessions/{sessionId}/exercises/{id}",
                                            sessionId,
                                            executedExerciseId)
                                    .with(authentication(disallowed))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"status\":\"COMPLETED\"}"))
                    .andExpect(status().isForbidden())
                    .andExpect(
                            content()
                                    .contentTypeCompatibleWith(
                                            MediaType.APPLICATION_PROBLEM_JSON));
            mockMvc.perform(
                            delete(
                                            "/api/v1/workout-sessions/{sessionId}/exercises/{id}",
                                            sessionId,
                                            executedExerciseId)
                                    .with(authentication(disallowed)))
                    .andExpect(status().isForbidden())
                    .andExpect(
                            content()
                                    .contentTypeCompatibleWith(
                                            MediaType.APPLICATION_PROBLEM_JSON));
        }
        verifyNoInteractions(executedExerciseService);

        AuthFixture student = academyAuth(academy, MembershipRole.STUDENT);
        AcademyScope scope = new AcademyScope(academy.getId(), Set.of(MembershipRole.STUDENT));
        ExecutedExerciseResponse response =
                new ExecutedExerciseResponse(
                        executedExerciseId,
                        catalogExerciseId,
                        1,
                        ExecutedExerciseOrigin.EXTRA,
                        null,
                        new PerformedSummaryResponse(
                                ExecutedExerciseStatus.PENDING,
                                "Extra",
                                0,
                                0,
                                0,
                                null,
                                null),
                        FIXED_NOW,
                        FIXED_NOW,
                        List.of());

        when(executedExerciseService.add(
                        scope,
                        student.userId(),
                        sessionId,
                        new AddExecutedExerciseCommand(catalogExerciseId, "Extra")))
                .thenReturn(response);

        MvcResult created =
                mockMvc.perform(
                                post("/api/v1/workout-sessions/{sessionId}/exercises", sessionId)
                                        .with(authentication(student.auth()))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {"exerciseId":"%s","notes":"  Extra  "}
                                                """
                                                        .formatted(catalogExerciseId)))
                        .andExpect(status().isCreated())
                        .andExpect(
                                header().string(
                                                "Location",
                                                Matchers.endsWith(
                                                        "/api/v1/workout-sessions/"
                                                                + sessionId
                                                                + "/exercises/"
                                                                + executedExerciseId)))
                        .andExpect(jsonPath("$.id").value(executedExerciseId.toString()))
                        .andExpect(jsonPath("$.sets", Matchers.hasSize(0)))
                        .andReturn();
        assertThat(created.getResponse().getContentAsString()).doesNotContain("academyId");

        // Validação 400: exerciseId obrigatório
        mockMvc.perform(
                        post("/api/v1/workout-sessions/{sessionId}/exercises", sessionId)
                                .with(authentication(student.auth()))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        when(executedExerciseService.update(
                        scope,
                        student.userId(),
                        sessionId,
                        executedExerciseId,
                        new UpdateExecutedExerciseCommand(ExecutedExerciseStatus.COMPLETED, null)))
                .thenReturn(
                        new ExecutedExerciseResponse(
                                executedExerciseId,
                                catalogExerciseId,
                                1,
                                ExecutedExerciseOrigin.EXTRA,
                                null,
                                new PerformedSummaryResponse(
                                        ExecutedExerciseStatus.COMPLETED,
                                        "Extra",
                                        0,
                                        0,
                                        0,
                                        null,
                                        null),
                                FIXED_NOW,
                                FIXED_NOW,
                                List.of()));
        mockMvc.perform(
                        patch(
                                        "/api/v1/workout-sessions/{sessionId}/exercises/{id}",
                                        sessionId,
                                        executedExerciseId)
                                .with(authentication(student.auth()))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.origin").value("EXTRA"))
                .andExpect(jsonPath("$.prescribed").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.performed.status").value("COMPLETED"));

        mockMvc.perform(
                        delete(
                                        "/api/v1/workout-sessions/{sessionId}/exercises/{id}",
                                        sessionId,
                                        executedExerciseId)
                                .with(authentication(student.auth())))
                .andExpect(status().isNoContent());
        verify(executedExerciseService)
                .delete(scope, student.userId(), sessionId, executedExerciseId);

        doThrow(new BusinessRuleException("Prescrito não removível."))
                .when(executedExerciseService)
                .delete(scope, student.userId(), sessionId, executedExerciseId);
        mockMvc.perform(
                        delete(
                                        "/api/v1/workout-sessions/{sessionId}/exercises/{id}",
                                        sessionId,
                                        executedExerciseId)
                                .with(authentication(student.auth())))
                .andExpect(status().isUnprocessableEntity());

        UUID unknownId = UUID.fromString("90000000-0000-4000-8000-000000000090");
        doThrow(new ResourceNotFoundException("Exercício executado não encontrado."))
                .when(executedExerciseService)
                .delete(scope, student.userId(), sessionId, unknownId);
        mockMvc.perform(
                        delete(
                                        "/api/v1/workout-sessions/{sessionId}/exercises/{id}",
                                        sessionId,
                                        unknownId)
                                .with(authentication(student.auth())))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        // Multi-academia X-Academy-Id (ausente -> 422, inválido -> 400, papel errado -> 403)
        Academy academyBeta = Academy.create("Academia Beta");
        AuthFixture multi = multiAcademyAuth(academy, academyBeta);
        mockMvc.perform(
                        delete(
                                        "/api/v1/workout-sessions/{sessionId}/exercises/{id}",
                                        sessionId,
                                        executedExerciseId)
                                .with(authentication(multi.auth())))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        delete(
                                        "/api/v1/workout-sessions/{sessionId}/exercises/{id}",
                                        sessionId,
                                        executedExerciseId)
                                .with(authentication(multi.auth()))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        "bad-uuid"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(
                        delete(
                                        "/api/v1/workout-sessions/{sessionId}/exercises/{id}",
                                        sessionId,
                                        executedExerciseId)
                                .with(authentication(multi.auth()))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academy.getId().toString()))
                .andExpect(status().isForbidden());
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

    private static AuthFixture multiAcademyAuth(Academy proAcademy, Academy studentAcademy) {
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
                                        user, proAcademy, MembershipRole.PROFESSIONAL),
                                UserAcademyMembership.grant(
                                        user, studentAcademy, MembershipRole.STUDENT)));
        Authentication auth =
                UsernamePasswordAuthenticationToken.authenticated(
                        principal, null, principal.getAuthorities());
        return new AuthFixture(user.getId(), auth);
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
}
