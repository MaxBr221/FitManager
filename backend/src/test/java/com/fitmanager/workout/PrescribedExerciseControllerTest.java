package com.fitmanager.workout;

import static org.assertj.core.api.Assertions.assertThat;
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
import com.fitmanager.exercise.Equipment;
import com.fitmanager.exercise.ExerciseOrigin;
import com.fitmanager.exercise.MuscleGroup;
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
        controllers = PrescribedExerciseController.class)
@Import({
    GlobalExceptionHandler.class,
    SecurityConfig.class,
    SecurityWebConfig.class,
    SecurityAuthorizationService.class,
    PrescribedExerciseController.class
})
class PrescribedExerciseControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private PrescribedExerciseService prescribedExerciseService;

    @MockitoBean private JwtDecoder jwtDecoder;

    @MockitoBean private JwtToAuthenticatedUserConverter jwtToAuthenticatedUserConverter;

    @Test
    void enforcesAuthenticationProfessionalRoleHeaderValidationAndMultiAcademyScopeOnAllEndpoints()
            throws Exception {
        Academy academyAlpha = Academy.create("Academia Alpha");
        Academy academyBeta = Academy.create("Academia Beta");
        UUID planId = UUID.fromString("20000000-0000-4000-8000-000000000020");
        UUID dayId = UUID.fromString("30000000-0000-4000-8000-000000000030");
        UUID exerciseId = UUID.fromString("10000000-0000-4000-8000-000000000001");
        String addBody =
                "{\"exerciseId\":\"" + exerciseId + "\",\"sets\":4,\"reps\":\"8-12\"}";

        mockMvc.perform(
                        get(
                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                planId,
                                dayId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        post(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                        planId,
                                        dayId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(addBody))
                .andExpect(status().isUnauthorized());

        Authentication platformAdminAuth = platformAdminAuth();
        Authentication studentAuth = academyAuth(academyAlpha, MembershipRole.STUDENT);
        for (Authentication disallowed : List.of(platformAdminAuth, studentAuth)) {
            mockMvc.perform(
                            get(
                                            "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                            planId,
                                            dayId)
                                    .with(authentication(disallowed)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            post(
                                            "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                            planId,
                                            dayId)
                                    .with(authentication(disallowed))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(addBody))
                    .andExpect(status().isForbidden());
        }

        Authentication multiAuth = multiAcademyAuth(academyAlpha, academyBeta);
        mockMvc.perform(
                        get(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                        planId,
                                        dayId)
                                .with(authentication(multiAuth)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        post(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                        planId,
                                        dayId)
                                .with(authentication(multiAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(addBody))
                .andExpect(status().isUnprocessableEntity());

        Authentication alphaProfAuth = academyAuth(academyAlpha, MembershipRole.PROFESSIONAL);
        for (Authentication wrongAcademyAuth : List.of(multiAuth, alphaProfAuth)) {
            mockMvc.perform(
                            get(
                                            "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                            planId,
                                            dayId)
                                    .header(
                                            SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                            academyBeta.getId().toString())
                                    .with(authentication(wrongAcademyAuth)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            post(
                                            "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                            planId,
                                            dayId)
                                    .header(
                                            SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                            academyBeta.getId().toString())
                                    .with(authentication(wrongAcademyAuth))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(addBody))
                    .andExpect(status().isForbidden());
        }

        mockMvc.perform(
                        post(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                        planId,
                                        dayId)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        "not-a-uuid")
                                .with(authentication(alphaProfAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(addBody))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        get(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                        "invalid-uuid",
                                        dayId)
                                .with(authentication(alphaProfAuth)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        post(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                        planId,
                                        "invalid-uuid")
                                .with(authentication(alphaProfAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(addBody))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        verifyNoInteractions(prescribedExerciseService);
    }

    @Test
    void listsAddsValidatesInputsAndPropagatesServiceErrors() throws Exception {
        Academy academyAlpha = Academy.create("Academia Alpha");
        Academy academyBeta = Academy.create("Academia Beta");
        Authentication alphaProfAuth = academyAuth(academyAlpha, MembershipRole.PROFESSIONAL);
        Authentication multiAuth = multiAcademyAuth(academyAlpha, academyBeta);
        AcademyScope alphaScope =
                new AcademyScope(academyAlpha.getId(), Set.of(MembershipRole.PROFESSIONAL));

        UUID planId = UUID.fromString("20000000-0000-4000-8000-000000000020");
        UUID dayId = UUID.fromString("30000000-0000-4000-8000-000000000030");
        UUID exerciseId = UUID.fromString("10000000-0000-4000-8000-000000000001");
        UUID prescribedId = UUID.fromString("40000000-0000-4000-8000-000000000040");
        Instant now = Instant.parse("2026-12-14T11:35:00Z");

        SavePrescribedExerciseCommand expectedCmd =
                new SavePrescribedExerciseCommand(
                        exerciseId,
                        4,
                        "8-12",
                        new BigDecimal("42.5"),
                        90,
                        "Linha 1\nLinha 2");
        PrescribedExerciseResponse response =
                new PrescribedExerciseResponse(
                        prescribedId,
                        dayId,
                        exerciseId,
                        new PrescribedExerciseResponse.ExerciseSummary(
                                exerciseId,
                                "Supino Reto",
                                MuscleGroup.CHEST,
                                Equipment.BARBELL,
                                "https://www.youtube.com/embed/rT7DgCr-3pg",
                                ExerciseOrigin.GLOBAL,
                                false),
                        1,
                        4,
                        "8-12",
                        new BigDecimal("42.50"),
                        90,
                        "Linha 1\nLinha 2",
                        now,
                        now);

        when(prescribedExerciseService.add(alphaScope, planId, dayId, expectedCmd))
                .thenReturn(response);
        when(prescribedExerciseService.list(alphaScope, planId, dayId))
                .thenReturn(List.of(response));

        String requestBody =
                """
                {
                  "exerciseId": "10000000-0000-4000-8000-000000000001",
                  "sets": 4,
                  "reps": "  8-12  ",
                  "suggestedLoadKg": 42.5,
                  "restSeconds": 90,
                  "notes": "  Linha 1\\nLinha 2  "
                }
                """;
        MvcResult createResult =
                mockMvc.perform(
                                post(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                                planId,
                                                dayId)
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                academyAlpha.getId().toString())
                                        .with(authentication(multiAuth))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(requestBody))
                        .andExpect(status().isCreated())
                        .andExpect(
                                header().string(
                                                "Location",
                                                Matchers.endsWith(
                                                        "/api/v1/workout-plans/"
                                                                + planId
                                                                + "/days/"
                                                                + dayId
                                                                + "/exercises/"
                                                                + prescribedId)))
                        .andExpect(jsonPath("$.id").value(prescribedId.toString()))
                        .andExpect(jsonPath("$.workoutDayId").value(dayId.toString()))
                        .andExpect(jsonPath("$.exerciseId").value(exerciseId.toString()))
                        .andExpect(jsonPath("$.exercise.name").value("Supino Reto"))
                        .andExpect(jsonPath("$.exercise.origin").value("GLOBAL"))
                        .andExpect(jsonPath("$.exercise.active").value(false))
                        .andExpect(jsonPath("$.position").value(1))
                        .andExpect(jsonPath("$.sets").value(4))
                        .andExpect(jsonPath("$.reps").value("8-12"))
                        .andExpect(jsonPath("$.suggestedLoadKg").value(42.50))
                        .andExpect(jsonPath("$.restSeconds").value(90))
                        .andExpect(jsonPath("$.notes").value("Linha 1\nLinha 2"))
                        .andReturn();
        assertThat(createResult.getResponse().getContentAsString()).doesNotContain("academyId");

        MvcResult listResult =
                mockMvc.perform(
                                get(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                                planId,
                                                dayId)
                                        .with(authentication(alphaProfAuth)))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$", Matchers.hasSize(1)))
                        .andExpect(jsonPath("$[0].id").value(prescribedId.toString()))
                        .andExpect(jsonPath("$[0].exercise.active").value(false))
                        .andReturn();
        assertThat(listResult.getResponse().getContentAsString()).doesNotContain("academyId");

        // Bean Validation 400 sem rejectedValue e JSON malformado
        String tooLongNotes = "n".repeat(PrescribedExercise.MAX_NOTES_LENGTH + 1);
        MvcResult validationResult =
                mockMvc.perform(
                                post(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                                planId,
                                                dayId)
                                        .with(authentication(alphaProfAuth))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"exerciseId\":\""
                                                        + exerciseId
                                                        + "\",\"sets\":0,\"reps\":\"   \",\"suggestedLoadKg\":-1,\"restSeconds\":601,\"notes\":\""
                                                        + tooLongNotes
                                                        + "\"}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(
                                content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                        .andExpect(jsonPath("$.status").value(400))
                        .andReturn();
        assertThat(validationResult.getResponse().getContentAsString())
                .doesNotContain("rejectedValue")
                .doesNotContain(tooLongNotes);

        mockMvc.perform(
                        post(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                        planId,
                                        dayId)
                                .with(authentication(alphaProfAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{"))
                .andExpect(status().isBadRequest());

        // Propagação 404 e 422
        UUID foreignExerciseId = UUID.fromString("90000000-0000-4000-8000-000000000099");
        SavePrescribedExerciseCommand missingCmd =
                new SavePrescribedExerciseCommand(foreignExerciseId, 3, "10", null, null, null);
        doThrow(new ResourceNotFoundException("Exercício não encontrado."))
                .when(prescribedExerciseService)
                .add(alphaScope, planId, dayId, missingCmd);
        mockMvc.perform(
                        post(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                        planId,
                                        dayId)
                                .with(authentication(alphaProfAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"exerciseId\":\""
                                                + foreignExerciseId
                                                + "\",\"sets\":3,\"reps\":\"10\"}"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Exercício não encontrado."));

        doThrow(
                        new BusinessRuleException(
                                "Exercício desativado não pode ser adicionado à divisão de"
                                        + " treino."))
                .when(prescribedExerciseService)
                .add(alphaScope, planId, dayId, expectedCmd);
        mockMvc.perform(
                        post(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                        planId,
                                        dayId)
                                .with(authentication(alphaProfAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(requestBody))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(
                        jsonPath("$.detail")
                                .value(
                                        "Exercício desativado não pode ser adicionado à divisão de"
                                                + " treino."));
    }

    @Test
    void getsByIdUpdatesAndEnforcesSecurityValidationAndErrorPropagation() throws Exception {
        Academy academyAlpha = Academy.create("Academia Alpha");
        Academy academyBeta = Academy.create("Academia Beta");
        Authentication alphaProfAuth = academyAuth(academyAlpha, MembershipRole.PROFESSIONAL);
        Authentication multiAuth = multiAcademyAuth(academyAlpha, academyBeta);
        AcademyScope alphaScope =
                new AcademyScope(academyAlpha.getId(), Set.of(MembershipRole.PROFESSIONAL));

        UUID planId = UUID.fromString("20000000-0000-4000-8000-000000000020");
        UUID dayId = UUID.fromString("30000000-0000-4000-8000-000000000030");
        UUID exerciseId = UUID.fromString("10000000-0000-4000-8000-000000000001");
        UUID prescribedId = UUID.fromString("40000000-0000-4000-8000-000000000040");
        Instant now = Instant.parse("2026-12-14T12:10:00Z");

        String itemPath =
                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}";
        String putBody =
                """
                {
                  "exerciseId": "10000000-0000-4000-8000-000000000001",
                  "position": 1,
                  "sets": 5,
                  "reps": "  6-8  ",
                  "suggestedLoadKg": 75.5,
                  "restSeconds": 120,
                  "notes": "  Descida em 3s  "
                }
                """;

        // Segurança 401/403/422 e UUID/header 400 nos novos endpoints
        mockMvc.perform(get(itemPath, planId, dayId, prescribedId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put(itemPath, planId, dayId, prescribedId).contentType(MediaType.APPLICATION_JSON).content(putBody))
                .andExpect(status().isUnauthorized());

        for (Authentication disallowed :
                List.of(platformAdminAuth(), academyAuth(academyAlpha, MembershipRole.STUDENT))) {
            mockMvc.perform(get(itemPath, planId, dayId, prescribedId).with(authentication(disallowed)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            put(itemPath, planId, dayId, prescribedId)
                                    .with(authentication(disallowed))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(putBody))
                    .andExpect(status().isForbidden());
        }

        mockMvc.perform(get(itemPath, planId, dayId, prescribedId).with(authentication(multiAuth)))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        put(itemPath, planId, dayId, prescribedId)
                                .with(authentication(multiAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(putBody))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        put(itemPath, planId, dayId, prescribedId)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .with(authentication(alphaProfAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(putBody))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(itemPath, planId, dayId, "invalid-uuid").with(authentication(alphaProfAuth)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        put(itemPath, planId, dayId, prescribedId)
                                .header(SecurityAuthorizationService.ACADEMY_ID_HEADER, "invalid")
                                .with(authentication(alphaProfAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(putBody))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(prescribedExerciseService);

        PrescribedExerciseResponse response =
                new PrescribedExerciseResponse(
                        prescribedId,
                        dayId,
                        exerciseId,
                        new PrescribedExerciseResponse.ExerciseSummary(
                                exerciseId,
                                "Supino Reto",
                                MuscleGroup.CHEST,
                                Equipment.BARBELL,
                                null,
                                ExerciseOrigin.GLOBAL,
                                true),
                        1,
                        5,
                        "6-8",
                        new BigDecimal("75.50"),
                        120,
                        "Descida em 3s",
                        now,
                        now);

        SavePrescribedExerciseCommand positionedCmd =
                new SavePrescribedExerciseCommand(
                        exerciseId, 1, 5, "6-8", new BigDecimal("75.5"), 120, "Descida em 3s");
        when(prescribedExerciseService.getById(alphaScope, planId, dayId, prescribedId))
                .thenReturn(response);
        when(prescribedExerciseService.add(alphaScope, planId, dayId, positionedCmd))
                .thenReturn(response);
        when(prescribedExerciseService.update(
                        alphaScope, planId, dayId, prescribedId, positionedCmd))
                .thenReturn(response);

        // GET /{prescribedExerciseId} -> 200 sem academyId
        MvcResult getSingleResult =
                mockMvc.perform(get(itemPath, planId, dayId, prescribedId).with(authentication(alphaProfAuth)))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.id").value(prescribedId.toString()))
                        .andExpect(jsonPath("$.position").value(1))
                        .andExpect(jsonPath("$.sets").value(5))
                        .andExpect(jsonPath("$.reps").value("6-8"))
                        .andExpect(jsonPath("$.suggestedLoadKg").value(75.50))
                        .andExpect(jsonPath("$.restSeconds").value(120))
                        .andExpect(jsonPath("$.notes").value("Descida em 3s"))
                        .andReturn();
        assertThat(getSingleResult.getResponse().getContentAsString()).doesNotContain("academyId");

        // POST com position explicita -> 201 + Location
        mockMvc.perform(
                        post(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                        planId,
                                        dayId)
                                .with(authentication(alphaProfAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(putBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.position").value(1));

        // PUT /{prescribedExerciseId} com X-Academy-Id -> 200 sem academyId
        MvcResult putResult =
                mockMvc.perform(
                                put(itemPath, planId, dayId, prescribedId)
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                academyAlpha.getId().toString())
                                        .with(authentication(multiAuth))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(putBody))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.id").value(prescribedId.toString()))
                        .andExpect(jsonPath("$.position").value(1))
                        .andExpect(jsonPath("$.sets").value(5))
                        .andReturn();
        assertThat(putResult.getResponse().getContentAsString()).doesNotContain("academyId");

        // Bean Validation position < 1 sem rejectedValue (POST e PUT) e JSON invalido
        MvcResult invalidPostPosition =
                mockMvc.perform(
                                post(
                                                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                                planId,
                                                dayId)
                                        .with(authentication(alphaProfAuth))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"exerciseId\":\""
                                                        + exerciseId
                                                        + "\",\"position\":0,\"sets\":3,\"reps\":\"10\"}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(
                                content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                        .andReturn();
        assertThat(invalidPostPosition.getResponse().getContentAsString())
                .doesNotContain("rejectedValue");

        MvcResult invalidPutBody =
                mockMvc.perform(
                                put(itemPath, planId, dayId, prescribedId)
                                        .with(authentication(alphaProfAuth))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"exerciseId\":\""
                                                        + exerciseId
                                                        + "\",\"position\":-1,\"sets\":3,\"reps\":\"10\"}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(
                                content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                        .andReturn();
        assertThat(invalidPutBody.getResponse().getContentAsString()).doesNotContain("rejectedValue");

        mockMvc.perform(
                        put(itemPath, planId, dayId, prescribedId)
                                .with(authentication(alphaProfAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{"))
                .andExpect(status().isBadRequest());

        // Propagacao 404 e 422
        UUID unknownPrescribedId = UUID.fromString("50000000-0000-4000-8000-000000000050");
        doThrow(new ResourceNotFoundException("Exercício prescrito não encontrado."))
                .when(prescribedExerciseService)
                .getById(alphaScope, planId, dayId, unknownPrescribedId);
        mockMvc.perform(
                        get(itemPath, planId, dayId, unknownPrescribedId)
                                .with(authentication(alphaProfAuth)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Exercício prescrito não encontrado."));

        SavePrescribedExerciseCommand outOfRangeCmd =
                new SavePrescribedExerciseCommand(exerciseId, 99, 3, "10", null, null, null);
        doThrow(
                        new BusinessRuleException(
                                "Posição do exercício prescrito deve estar entre 1 e 2."))
                .when(prescribedExerciseService)
                .update(alphaScope, planId, dayId, prescribedId, outOfRangeCmd);
        mockMvc.perform(
                        put(itemPath, planId, dayId, prescribedId)
                                .with(authentication(alphaProfAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"exerciseId\":\""
                                                + exerciseId
                                                + "\",\"position\":99,\"sets\":3,\"reps\":\"10\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(
                        jsonPath("$.detail")
                                .value("Posição do exercício prescrito deve estar entre 1 e 2."));
    }

    @Test
    void reordersMovesAndDeletesEnforcingSecurityValidationAndErrorPropagation() throws Exception {
        Academy academyAlpha = Academy.create("Academia Alpha");
        Academy academyBeta = Academy.create("Academia Beta");
        Authentication alphaProfAuth = academyAuth(academyAlpha, MembershipRole.PROFESSIONAL);
        Authentication multiAuth = multiAcademyAuth(academyAlpha, academyBeta);
        AcademyScope alphaScope =
                new AcademyScope(academyAlpha.getId(), Set.of(MembershipRole.PROFESSIONAL));

        UUID planId = UUID.fromString("20000000-0000-4000-8000-000000000020");
        UUID dayId = UUID.fromString("30000000-0000-4000-8000-000000000030");
        UUID targetDayId = UUID.fromString("30000000-0000-4000-8000-000000000031");
        UUID exerciseId = UUID.fromString("10000000-0000-4000-8000-000000000001");
        UUID prescribedId = UUID.fromString("40000000-0000-4000-8000-000000000040");
        UUID secondPrescribedId = UUID.fromString("40000000-0000-4000-8000-000000000041");
        Instant now = Instant.parse("2026-12-15T01:25:00Z");

        String reorderPath =
                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/reorder";
        String movePath =
                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}/move";
        String itemPath =
                "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises/{prescribedExerciseId}";

        String reorderBody =
                """
                {
                  "prescribedExerciseIds": [
                    "40000000-0000-4000-8000-000000000041",
                    "40000000-0000-4000-8000-000000000040"
                  ]
                }
                """;
        String moveBody =
                """
                {
                  "targetWorkoutDayId": "30000000-0000-4000-8000-000000000031",
                  "position": 1
                }
                """;

        // Segurança 401/403/422 e UUID/header 400
        mockMvc.perform(patch(reorderPath, planId, dayId).contentType(MediaType.APPLICATION_JSON).content(reorderBody))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(patch(movePath, planId, dayId, prescribedId).contentType(MediaType.APPLICATION_JSON).content(moveBody))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete(itemPath, planId, dayId, prescribedId))
                .andExpect(status().isUnauthorized());

        for (Authentication disallowed :
                List.of(platformAdminAuth(), academyAuth(academyAlpha, MembershipRole.STUDENT))) {
            mockMvc.perform(
                            patch(reorderPath, planId, dayId)
                                    .with(authentication(disallowed))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(reorderBody))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            patch(movePath, planId, dayId, prescribedId)
                                    .with(authentication(disallowed))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(moveBody))
                    .andExpect(status().isForbidden());
            mockMvc.perform(delete(itemPath, planId, dayId, prescribedId).with(authentication(disallowed)))
                    .andExpect(status().isForbidden());
        }

        mockMvc.perform(
                        patch(reorderPath, planId, dayId)
                                .with(authentication(multiAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(reorderBody))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        patch(movePath, planId, dayId, prescribedId)
                                .with(authentication(multiAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(moveBody))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(delete(itemPath, planId, dayId, prescribedId).with(authentication(multiAuth)))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(
                        delete(itemPath, planId, dayId, prescribedId)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .with(authentication(alphaProfAuth)))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        patch(movePath, planId, dayId, "invalid-uuid")
                                .with(authentication(alphaProfAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(moveBody))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        delete(itemPath, planId, dayId, prescribedId)
                                .header(SecurityAuthorizationService.ACADEMY_ID_HEADER, "invalid")
                                .with(authentication(alphaProfAuth)))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(prescribedExerciseService);

        PrescribedExerciseResponse.ExerciseSummary summary =
                new PrescribedExerciseResponse.ExerciseSummary(
                        exerciseId,
                        "Supino Reto",
                        MuscleGroup.CHEST,
                        Equipment.BARBELL,
                        null,
                        ExerciseOrigin.GLOBAL,
                        true);
        PrescribedExerciseResponse firstReordered =
                new PrescribedExerciseResponse(
                        secondPrescribedId, dayId, exerciseId, summary, 1, 3, "12", null, 60, null, now, now);
        PrescribedExerciseResponse secondReordered =
                new PrescribedExerciseResponse(
                        prescribedId, dayId, exerciseId, summary, 2, 4, "8-10", new BigDecimal("60.00"), 90, null, now, now);
        PrescribedExerciseResponse movedResponse =
                new PrescribedExerciseResponse(
                        prescribedId, targetDayId, exerciseId, summary, 1, 4, "8-10", new BigDecimal("60.00"), 90, null, now, now);

        ReorderPrescribedExercisesCommand reorderCmd =
                new ReorderPrescribedExercisesCommand(List.of(secondPrescribedId, prescribedId));
        MovePrescribedExerciseCommand moveCmd =
                new MovePrescribedExerciseCommand(targetDayId, 1);
        when(prescribedExerciseService.reorder(alphaScope, planId, dayId, reorderCmd))
                .thenReturn(List.of(firstReordered, secondReordered));
        when(prescribedExerciseService.move(alphaScope, planId, dayId, prescribedId, moveCmd))
                .thenReturn(movedResponse);

        // PATCH /reorder -> 200 sem academyId
        MvcResult reorderResult =
                mockMvc.perform(
                                patch(reorderPath, planId, dayId)
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                academyAlpha.getId().toString())
                                        .with(authentication(multiAuth))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(reorderBody))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$", Matchers.hasSize(2)))
                        .andExpect(jsonPath("$[0].id").value(secondPrescribedId.toString()))
                        .andExpect(jsonPath("$[0].position").value(1))
                        .andExpect(jsonPath("$[1].id").value(prescribedId.toString()))
                        .andExpect(jsonPath("$[1].position").value(2))
                        .andReturn();
        assertThat(reorderResult.getResponse().getContentAsString()).doesNotContain("academyId");

        // PATCH /{id}/move -> 200 sem academyId
        MvcResult moveResult =
                mockMvc.perform(
                                patch(movePath, planId, dayId, prescribedId)
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                academyAlpha.getId().toString())
                                        .with(authentication(multiAuth))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(moveBody))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.id").value(prescribedId.toString()))
                        .andExpect(jsonPath("$.workoutDayId").value(targetDayId.toString()))
                        .andExpect(jsonPath("$.position").value(1))
                        .andReturn();
        assertThat(moveResult.getResponse().getContentAsString()).doesNotContain("academyId");

        // DELETE /{id} -> 204
        mockMvc.perform(
                        delete(itemPath, planId, dayId, prescribedId)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyAlpha.getId().toString())
                                .with(authentication(multiAuth)))
                .andExpect(status().isNoContent());
        verify(prescribedExerciseService).delete(alphaScope, planId, dayId, prescribedId);

        // Bean Validation 400 sem rejectedValue e JSON malformado
        MvcResult invalidReorder =
                mockMvc.perform(
                                patch(reorderPath, planId, dayId)
                                        .with(authentication(alphaProfAuth))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"prescribedExerciseIds\":[]}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(
                                content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                        .andReturn();
        assertThat(invalidReorder.getResponse().getContentAsString())
                .doesNotContain("rejectedValue");

        MvcResult invalidMove =
                mockMvc.perform(
                                patch(movePath, planId, dayId, prescribedId)
                                        .with(authentication(alphaProfAuth))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"targetWorkoutDayId\":\"" + targetDayId + "\",\"position\":0}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(
                                content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                        .andReturn();
        assertThat(invalidMove.getResponse().getContentAsString()).doesNotContain("rejectedValue");

        mockMvc.perform(
                        patch(reorderPath, planId, dayId)
                                .with(authentication(alphaProfAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{"))
                .andExpect(status().isBadRequest());

        // Propagação 404 e 422
        UUID unknownTargetDayId = UUID.fromString("30000000-0000-4000-8000-000000000099");
        doThrow(new ResourceNotFoundException("Divisão de treino não encontrada."))
                .when(prescribedExerciseService)
                .move(
                        alphaScope,
                        planId,
                        dayId,
                        prescribedId,
                        new MovePrescribedExerciseCommand(unknownTargetDayId, null));
        mockMvc.perform(
                        patch(movePath, planId, dayId, prescribedId)
                                .with(authentication(alphaProfAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"targetWorkoutDayId\":\"" + unknownTargetDayId + "\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Divisão de treino não encontrada."));

        doThrow(new BusinessRuleException("Ficha de treino arquivada não pode ser alterada."))
                .when(prescribedExerciseService)
                .delete(alphaScope, planId, dayId, secondPrescribedId);
        mockMvc.perform(delete(itemPath, planId, dayId, secondPrescribedId).with(authentication(alphaProfAuth)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value("Ficha de treino arquivada não pode ser alterada."));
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
