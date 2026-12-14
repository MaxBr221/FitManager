package com.fitmanager.workout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
        controllers = WorkoutDayController.class)
@Import({
    GlobalExceptionHandler.class,
    SecurityConfig.class,
    SecurityWebConfig.class,
    SecurityAuthorizationService.class,
    WorkoutDayController.class
})
class WorkoutDayControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private WorkoutDayService workoutDayService;

    @MockitoBean private JwtDecoder jwtDecoder;

    @MockitoBean private JwtToAuthenticatedUserConverter jwtToAuthenticatedUserConverter;

    @Test
    void enforcesAuthenticationProfessionalRoleHeaderValidationAndMultiAcademyScopeOnAllEndpoints()
            throws Exception {
        Academy academyAlpha = Academy.create("Academia Alpha");
        Academy academyBeta = Academy.create("Academia Beta");
        UUID planId = UUID.fromString("20000000-0000-4000-8000-000000000020");
        UUID dayId = UUID.fromString("30000000-0000-4000-8000-000000000030");
        String saveBody = "{\"divisionCode\":\"A\",\"title\":\"Peito e Tríceps\"}";
        String reorderBody = "{\"dayIds\":[\"" + dayId + "\"]}";

        // 401 sem autenticação nos 5 endpoints
        mockMvc.perform(get("/api/v1/workout-plans/{workoutPlanId}/days", planId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        post("/api/v1/workout-plans/{workoutPlanId}/days", planId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(saveBody))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        put(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                        planId,
                                        dayId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(saveBody))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        patch("/api/v1/workout-plans/{workoutPlanId}/days/reorder", planId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(reorderBody))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        delete(
                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                planId,
                                dayId))
                .andExpect(status().isUnauthorized());

        Authentication platformAdminAuth = platformAdminAuth();
        Authentication studentAuth = academyAuth(academyAlpha, MembershipRole.STUDENT);
        for (Authentication disallowed : List.of(platformAdminAuth, studentAuth)) {
            mockMvc.perform(
                            get("/api/v1/workout-plans/{workoutPlanId}/days", planId)
                                    .with(authentication(disallowed)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            post("/api/v1/workout-plans/{workoutPlanId}/days", planId)
                                    .with(authentication(disallowed))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(saveBody))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            put(
                                            "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                            planId,
                                            dayId)
                                    .with(authentication(disallowed))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(saveBody))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            patch("/api/v1/workout-plans/{workoutPlanId}/days/reorder", planId)
                                    .with(authentication(disallowed))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(reorderBody))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            delete(
                                            "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                            planId,
                                            dayId)
                                    .with(authentication(disallowed)))
                    .andExpect(status().isForbidden());
        }

        Authentication multiAuth = multiAcademyAuth(academyAlpha, academyBeta);
        mockMvc.perform(
                        get("/api/v1/workout-plans/{workoutPlanId}/days", planId)
                                .with(authentication(multiAuth)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        post("/api/v1/workout-plans/{workoutPlanId}/days", planId)
                                .with(authentication(multiAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(saveBody))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        put(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                        planId,
                                        dayId)
                                .with(authentication(multiAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(saveBody))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        patch("/api/v1/workout-plans/{workoutPlanId}/days/reorder", planId)
                                .with(authentication(multiAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(reorderBody))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        delete(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                        planId,
                                        dayId)
                                .with(authentication(multiAuth)))
                .andExpect(status().isUnprocessableEntity());

        // Multi-academia enviando X-Academy-Id da Beta onde é apenas STUDENT -> 403 nos 5 endpoints
        for (Authentication authWithBetaHeader :
                List.of(multiAuth, academyAuth(academyAlpha, MembershipRole.PROFESSIONAL))) {
            mockMvc.perform(
                            get("/api/v1/workout-plans/{workoutPlanId}/days", planId)
                                    .header(
                                            SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                            academyBeta.getId().toString())
                                    .with(authentication(authWithBetaHeader)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            post("/api/v1/workout-plans/{workoutPlanId}/days", planId)
                                    .header(
                                            SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                            academyBeta.getId().toString())
                                    .with(authentication(authWithBetaHeader))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(saveBody))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            put(
                                            "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                            planId,
                                            dayId)
                                    .header(
                                            SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                            academyBeta.getId().toString())
                                    .with(authentication(authWithBetaHeader))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(saveBody))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            patch("/api/v1/workout-plans/{workoutPlanId}/days/reorder", planId)
                                    .header(
                                            SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                            academyBeta.getId().toString())
                                    .with(authentication(authWithBetaHeader))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(reorderBody))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            delete(
                                            "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                            planId,
                                            dayId)
                                    .header(
                                            SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                            academyBeta.getId().toString())
                                    .with(authentication(authWithBetaHeader)))
                    .andExpect(status().isForbidden());
        }

        Authentication alphaProfAuth = academyAuth(academyAlpha, MembershipRole.PROFESSIONAL);
        mockMvc.perform(
                        post("/api/v1/workout-plans/{workoutPlanId}/days", planId)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        "not-a-uuid")
                                .with(authentication(alphaProfAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(saveBody))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        get("/api/v1/workout-plans/{workoutPlanId}/days", "invalid-uuid")
                                .with(authentication(alphaProfAuth)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        put(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                        planId,
                                        "invalid-uuid")
                                .with(authentication(alphaProfAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(saveBody))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        delete(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                        planId,
                                        "invalid-uuid")
                                .with(authentication(alphaProfAuth)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        verifyNoInteractions(workoutDayService);
    }

    @Test
    void listsCreatesUpdatesReordersDeletesDaysAndPropagatesValidationAndDomainErrors()
            throws Exception {
        Academy academyAlpha = Academy.create("Academia Alpha");
        Academy academyBeta = Academy.create("Academia Beta");
        Authentication alphaProfAuth = academyAuth(academyAlpha, MembershipRole.PROFESSIONAL);
        Authentication multiAuth = multiAcademyAuth(academyAlpha, academyBeta);
        AcademyScope alphaScope =
                new AcademyScope(academyAlpha.getId(), Set.of(MembershipRole.PROFESSIONAL));

        UUID planId = UUID.fromString("20000000-0000-4000-8000-000000000020");
        UUID dayAId = UUID.fromString("30000000-0000-4000-8000-000000000031");
        UUID dayBId = UUID.fromString("30000000-0000-4000-8000-000000000032");
        Instant createdAt = Instant.parse("2026-12-14T10:30:00Z");

        SaveWorkoutDayCommand createCmd =
                new SaveWorkoutDayCommand("A", "Peito e Tríceps", "Aquecer 2 séries\nCarga firme");
        WorkoutDayResponse dayAResponse =
                new WorkoutDayResponse(
                        dayAId,
                        planId,
                        "A",
                        "Peito e Tríceps",
                        1,
                        "Aquecer 2 séries\nCarga firme",
                        createdAt,
                        createdAt);
        WorkoutDayResponse dayBResponse =
                new WorkoutDayResponse(
                        dayBId, planId, "B", "Costas e Bíceps", 2, null, createdAt, createdAt);
        SaveWorkoutDayCommand updateCmd =
                new SaveWorkoutDayCommand(null, "Superiores Revisado", null);
        WorkoutDayResponse updatedDayAResponse =
                new WorkoutDayResponse(
                        dayAId,
                        planId,
                        null,
                        "Superiores Revisado",
                        1,
                        null,
                        createdAt,
                        createdAt.plusSeconds(60));
        ReorderWorkoutDaysCommand reorderCmd =
                new ReorderWorkoutDaysCommand(List.of(dayBId, dayAId));
        WorkoutDayResponse reorderedB =
                new WorkoutDayResponse(
                        dayBId,
                        planId,
                        "B",
                        "Costas e Bíceps",
                        1,
                        null,
                        createdAt,
                        createdAt.plusSeconds(120));
        WorkoutDayResponse reorderedA =
                new WorkoutDayResponse(
                        dayAId,
                        planId,
                        null,
                        "Superiores Revisado",
                        2,
                        null,
                        createdAt,
                        createdAt.plusSeconds(120));

        when(workoutDayService.create(alphaScope, planId, createCmd)).thenReturn(dayAResponse);
        when(workoutDayService.list(alphaScope, planId))
                .thenReturn(List.of(dayAResponse, dayBResponse));
        when(workoutDayService.update(alphaScope, planId, dayAId, updateCmd))
                .thenReturn(updatedDayAResponse);
        when(workoutDayService.reorder(alphaScope, planId, reorderCmd))
                .thenReturn(List.of(reorderedB, reorderedA));
        doNothing().when(workoutDayService).delete(alphaScope, planId, dayAId);

        String createJson =
                """
                {
                  "divisionCode": "  A  ",
                  "title": "  Peito e Tríceps  ",
                  "notes": "  Aquecer 2 séries\\nCarga firme  "
                }
                """;
        MvcResult createResult =
                mockMvc.perform(
                                post("/api/v1/workout-plans/{workoutPlanId}/days", planId)
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                academyAlpha.getId().toString())
                                        .with(authentication(multiAuth))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(createJson))
                        .andExpect(status().isCreated())
                        .andExpect(
                                header().string(
                                                "Location",
                                                Matchers.endsWith(
                                                        "/api/v1/workout-plans/"
                                                                + planId
                                                                + "/days/"
                                                                + dayAId)))
                        .andExpect(jsonPath("$.id").value(dayAId.toString()))
                        .andExpect(jsonPath("$.workoutPlanId").value(planId.toString()))
                        .andExpect(jsonPath("$.divisionCode").value("A"))
                        .andExpect(jsonPath("$.title").value("Peito e Tríceps"))
                        .andExpect(jsonPath("$.position").value(1))
                        .andExpect(jsonPath("$.notes").value("Aquecer 2 séries\nCarga firme"))
                        .andReturn();
        assertThat(createResult.getResponse().getContentAsString()).doesNotContain("academyId");

        MvcResult listResult =
                mockMvc.perform(
                                get("/api/v1/workout-plans/{workoutPlanId}/days", planId)
                                        .with(authentication(alphaProfAuth)))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$", Matchers.hasSize(2)))
                        .andExpect(jsonPath("$[0].id").value(dayAId.toString()))
                        .andExpect(jsonPath("$[0].position").value(1))
                        .andExpect(jsonPath("$[1].id").value(dayBId.toString()))
                        .andExpect(jsonPath("$[1].position").value(2))
                        .andReturn();
        assertThat(listResult.getResponse().getContentAsString()).doesNotContain("academyId");

        MvcResult updateResult =
                mockMvc.perform(
                                put(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                                planId,
                                                dayAId)
                                        .with(authentication(alphaProfAuth))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"divisionCode\":\"   \",\"title\":\"  Superiores Revisado  \"}"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.id").value(dayAId.toString()))
                        .andExpect(jsonPath("$.divisionCode").value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.title").value("Superiores Revisado"))
                        .andExpect(jsonPath("$.position").value(1))
                        .andExpect(jsonPath("$.notes").value(Matchers.nullValue()))
                        .andReturn();
        assertThat(updateResult.getResponse().getContentAsString()).doesNotContain("academyId");

        MvcResult reorderResult =
                mockMvc.perform(
                                patch("/api/v1/workout-plans/{workoutPlanId}/days/reorder", planId)
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                academyAlpha.getId().toString())
                                        .with(authentication(multiAuth))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"dayIds\":[\""
                                                        + dayBId
                                                        + "\",\""
                                                        + dayAId
                                                        + "\"]}"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$", Matchers.hasSize(2)))
                        .andExpect(jsonPath("$[0].id").value(dayBId.toString()))
                        .andExpect(jsonPath("$[0].position").value(1))
                        .andExpect(jsonPath("$[1].id").value(dayAId.toString()))
                        .andExpect(jsonPath("$[1].position").value(2))
                        .andReturn();
        assertThat(reorderResult.getResponse().getContentAsString()).doesNotContain("academyId");

        mockMvc.perform(
                        delete(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                        planId,
                                        dayAId)
                                .with(authentication(alphaProfAuth)))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
        verify(workoutDayService).delete(alphaScope, planId, dayAId);

        // Bean Validation 400 sem vazar rejectedValue e JSON/UUID inválidos
        String tooLongTitle = "t".repeat(WorkoutDay.MAX_TITLE_LENGTH + 1);
        MvcResult validationResult =
                mockMvc.perform(
                                post("/api/v1/workout-plans/{workoutPlanId}/days", planId)
                                        .with(authentication(alphaProfAuth))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"divisionCode\":\"CODIGO_MUITO_LONGO\",\"title\":\""
                                                        + tooLongTitle
                                                        + "\"}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(
                                content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                        .andExpect(jsonPath("$.status").value(400))
                        .andReturn();
        assertThat(validationResult.getResponse().getContentAsString())
                .doesNotContain("rejectedValue")
                .doesNotContain(tooLongTitle);

        mockMvc.perform(
                        patch("/api/v1/workout-plans/{workoutPlanId}/days/reorder", planId)
                                .with(authentication(alphaProfAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"dayIds\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        patch("/api/v1/workout-plans/{workoutPlanId}/days/reorder", planId)
                                .with(authentication(alphaProfAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"dayIds\":[\"" + dayAId + "\", null]}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        post("/api/v1/workout-plans/{workoutPlanId}/days", planId)
                                .with(authentication(alphaProfAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        // Propagação de 404 e 422 do service
        UUID unknownId = UUID.fromString("90000000-0000-4000-8000-000000000099");
        doThrow(new ResourceNotFoundException("Divisão de treino não encontrada."))
                .when(workoutDayService)
                .delete(alphaScope, planId, unknownId);
        mockMvc.perform(
                        delete(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                        planId,
                                        unknownId)
                                .with(authentication(alphaProfAuth)))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Divisão de treino não encontrada."));

        doThrow(
                        new BusinessRuleException(
                                "Divisão de treino possui exercícios prescritos vinculados e não"
                                        + " pode ser removida."))
                .when(workoutDayService)
                .delete(alphaScope, planId, dayAId);
        mockMvc.perform(
                        delete(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}",
                                        planId,
                                        dayAId)
                                .with(authentication(alphaProfAuth)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(
                        jsonPath("$.detail")
                                .value(
                                        "Divisão de treino possui exercícios prescritos vinculados"
                                                + " e não pode ser removida."));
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
