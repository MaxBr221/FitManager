package com.fitmanager.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import java.math.BigDecimal;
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
        controllers = ExecutedSetController.class)
@Import({
    GlobalExceptionHandler.class,
    SecurityConfig.class,
    SecurityWebConfig.class,
    SecurityAuthorizationService.class,
    ExecutedSetController.class
})
class ExecutedSetControllerTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-20T14:00:00Z");

    @Autowired private MockMvc mockMvc;
    @MockitoBean private ExecutedSetService executedSetService;
    @MockitoBean private JwtDecoder jwtDecoder;
    @MockitoBean private JwtToAuthenticatedUserConverter jwtToAuthenticatedUserConverter;

    @Test
    void enforcesAuthAndStudentRoleAndHandlesSetCrudValidationAndErrors() throws Exception {
        Academy academy = Academy.create("Academia Alpha");
        UUID sessionId = UUID.fromString("10000000-0000-4000-8000-000000000010");
        UUID executedExerciseId = UUID.fromString("20000000-0000-4000-8000-000000000020");
        UUID setId = UUID.fromString("30000000-0000-4000-8000-000000000030");
        String basePath =
                "/api/v1/workout-sessions/"
                        + sessionId
                        + "/exercises/"
                        + executedExerciseId
                        + "/sets";

        mockMvc.perform(
                        post(basePath)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"completed\":true}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        put(basePath + "/{setId}", setId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"completed\":true}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete(basePath + "/{setId}", setId))
                .andExpect(status().isUnauthorized());

        Authentication proAuth = academyAuth(academy, MembershipRole.PROFESSIONAL).auth();
        Authentication adminAuth = platformAdminAuth();
        for (Authentication disallowed : List.of(proAuth, adminAuth)) {
            mockMvc.perform(
                            post(basePath)
                                    .with(authentication(disallowed))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"completed\":true}"))
                    .andExpect(status().isForbidden())
                    .andExpect(
                            content()
                                    .contentTypeCompatibleWith(
                                            MediaType.APPLICATION_PROBLEM_JSON));
            mockMvc.perform(
                            put(basePath + "/{setId}", setId)
                                    .with(authentication(disallowed))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"completed\":true}"))
                    .andExpect(status().isForbidden())
                    .andExpect(
                            content()
                                    .contentTypeCompatibleWith(
                                            MediaType.APPLICATION_PROBLEM_JSON));
            mockMvc.perform(
                            delete(basePath + "/{setId}", setId)
                                    .with(authentication(disallowed)))
                    .andExpect(status().isForbidden())
                    .andExpect(
                            content()
                                    .contentTypeCompatibleWith(
                                            MediaType.APPLICATION_PROBLEM_JSON));
        }
        verifyNoInteractions(executedSetService);

        AuthFixture student = academyAuth(academy, MembershipRole.STUDENT);
        AcademyScope scope = new AcademyScope(academy.getId(), Set.of(MembershipRole.STUDENT));
        ExecutedSetResponse response =
                new ExecutedSetResponse(
                        setId,
                        1,
                        10,
                        new BigDecimal("62.50"),
                        true,
                        "Firme",
                        FIXED_NOW,
                        FIXED_NOW);

        when(executedSetService.add(
                        scope,
                        student.userId(),
                        sessionId,
                        executedExerciseId,
                        new SaveExecutedSetCommand(10, new BigDecimal("62.50"), true, "Firme")))
                .thenReturn(response);

        MvcResult created =
                mockMvc.perform(
                                post(basePath)
                                        .with(authentication(student.auth()))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {"performedReps":10,"performedLoadKg":62.50,"completed":true,"notes":"  Firme  "}
                                                """))
                        .andExpect(status().isCreated())
                        .andExpect(header().string("Location", Matchers.endsWith(basePath + "/" + setId)))
                        .andExpect(jsonPath("$.setNumber").value(1))
                        .andExpect(jsonPath("$.performedLoadKg").value(62.5))
                        .andReturn();
        assertThat(created.getResponse().getContentAsString()).doesNotContain("academyId");

        // Bean Validation 400: repetições negativas e carga com >2 casas
        mockMvc.perform(
                        post(basePath)
                                .with(authentication(student.auth()))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"performedReps\":-1,\"completed\":true}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        post(basePath)
                                .with(authentication(student.auth()))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"performedLoadKg\":12.345,\"completed\":true}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        post(basePath)
                                .with(authentication(student.auth()))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"performedLoadKg\":10000.00,\"completed\":true}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        post(basePath)
                                .with(authentication(student.auth()))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"completed\":true,\"notes\":\""
                                                + "a".repeat(ExecutedSet.MAX_NOTES_LENGTH + 1)
                                                + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        when(executedSetService.update(
                        scope,
                        student.userId(),
                        sessionId,
                        executedExerciseId,
                        setId,
                        new SaveExecutedSetCommand(8, new BigDecimal("65.00"), false, null)))
                .thenReturn(
                        new ExecutedSetResponse(
                                setId,
                                1,
                                8,
                                new BigDecimal("65.00"),
                                false,
                                null,
                                FIXED_NOW,
                                FIXED_NOW));
        mockMvc.perform(
                        put(basePath + "/{setId}", setId)
                                .with(authentication(student.auth()))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {"performedReps":8,"performedLoadKg":65.00,"completed":false}
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.performedReps").value(8))
                .andExpect(jsonPath("$.completed").value(false));

        mockMvc.perform(
                        delete(basePath + "/{setId}", setId).with(authentication(student.auth())))
                .andExpect(status().isNoContent());
        verify(executedSetService)
                .delete(scope, student.userId(), sessionId, executedExerciseId, setId);

        doThrow(new BusinessRuleException("Sessão concluída."))
                .when(executedSetService)
                .delete(scope, student.userId(), sessionId, executedExerciseId, setId);
        mockMvc.perform(
                        delete(basePath + "/{setId}", setId).with(authentication(student.auth())))
                .andExpect(status().isUnprocessableEntity());

        UUID unknownId = UUID.fromString("90000000-0000-4000-8000-000000000090");
        doThrow(new ResourceNotFoundException("Série executada não encontrada."))
                .when(executedSetService)
                .delete(scope, student.userId(), sessionId, executedExerciseId, unknownId);
        mockMvc.perform(
                        delete(basePath + "/{setId}", unknownId)
                                .with(authentication(student.auth())))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        // Multi-academia X-Academy-Id (ausente -> 422, inválido -> 400, papel errado -> 403)
        Academy academyBeta = Academy.create("Academia Beta");
        AuthFixture multi = multiAcademyAuth(academy, academyBeta);
        mockMvc.perform(
                        delete(basePath + "/{setId}", setId)
                                .with(authentication(multi.auth())))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        delete(basePath + "/{setId}", setId)
                                .with(authentication(multi.auth()))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        "bad-uuid"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(
                        delete(basePath + "/{setId}", setId)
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
