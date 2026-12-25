package com.fitmanager.workout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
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
import java.time.LocalDate;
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
        controllers = WorkoutPlanController.class)
@Import({
    GlobalExceptionHandler.class,
    SecurityConfig.class,
    SecurityWebConfig.class,
    SecurityAuthorizationService.class,
    WorkoutPlanController.class
})
class WorkoutPlanControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private WorkoutPlanService workoutPlanService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private JwtToAuthenticatedUserConverter jwtToAuthenticatedUserConverter;

    @Test
    void enforcesAuthenticationProfessionalRoleHeaderValidationAndMultiAcademyScopeOnAllEndpoints()
            throws Exception {
        Academy academyAlpha = Academy.create("Academia Alpha");
        Academy academyBeta = Academy.create("Academia Beta");
        UUID studentId = UUID.fromString("10000000-0000-4000-8000-000000000010");
        UUID workoutPlanId = UUID.fromString("20000000-0000-4000-8000-000000000020");
        String validBody = "{\"title\":\"Hipertrofia AB\"}";

        mockMvc.perform(
                        post("/api/v1/students/{studentId}/workout-plans", studentId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validBody))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/workout-plans/{workoutPlanId}", workoutPlanId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/students/{studentId}/workout-plans", studentId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        put("/api/v1/workout-plans/{workoutPlanId}", workoutPlanId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validBody))
                .andExpect(status().isUnauthorized());

        Authentication platformAdminAuth = platformAdminAuth();
        Authentication studentAuth = academyAuth(academyAlpha, MembershipRole.STUDENT).auth();
        for (Authentication disallowed : List.of(platformAdminAuth, studentAuth)) {
            mockMvc.perform(
                            post("/api/v1/students/{studentId}/workout-plans", studentId)
                                    .with(authentication(disallowed))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(validBody))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            get("/api/v1/workout-plans/{workoutPlanId}", workoutPlanId)
                                    .with(authentication(disallowed)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            get("/api/v1/students/{studentId}/workout-plans", studentId)
                                    .with(authentication(disallowed)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            put("/api/v1/workout-plans/{workoutPlanId}", workoutPlanId)
                                    .with(authentication(disallowed))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(validBody))
                    .andExpect(status().isForbidden());
        }

        Authentication multiAuth = multiAcademyAuth(academyAlpha, academyBeta).auth();
        mockMvc.perform(
                        post("/api/v1/students/{studentId}/workout-plans", studentId)
                                .with(authentication(multiAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validBody))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        get("/api/v1/workout-plans/{workoutPlanId}", workoutPlanId)
                                .with(authentication(multiAuth)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        get("/api/v1/students/{studentId}/workout-plans", studentId)
                                .with(authentication(multiAuth)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        put("/api/v1/workout-plans/{workoutPlanId}", workoutPlanId)
                                .with(authentication(multiAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validBody))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        // Multi-academia selecionando academia Beta onde usuário tem apenas papel STUDENT -> 403
        mockMvc.perform(
                        post("/api/v1/students/{studentId}/workout-plans", studentId)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .with(authentication(multiAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validBody))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/workout-plans/{workoutPlanId}", workoutPlanId)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .with(authentication(multiAuth)))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/students/{studentId}/workout-plans", studentId)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .with(authentication(multiAuth)))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        put("/api/v1/workout-plans/{workoutPlanId}", workoutPlanId)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .with(authentication(multiAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validBody))
                .andExpect(status().isForbidden());

        // Profissional apenas da Alpha enviando header da Beta -> 403 nos 4 endpoints
        Authentication alphaProfAuth = academyAuth(academyAlpha, MembershipRole.PROFESSIONAL).auth();
        mockMvc.perform(
                        post("/api/v1/students/{studentId}/workout-plans", studentId)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .with(authentication(alphaProfAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validBody))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/workout-plans/{workoutPlanId}", workoutPlanId)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .with(authentication(alphaProfAuth)))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/students/{studentId}/workout-plans", studentId)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .with(authentication(alphaProfAuth)))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        put("/api/v1/workout-plans/{workoutPlanId}", workoutPlanId)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .with(authentication(alphaProfAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validBody))
                .andExpect(status().isForbidden());

        // Header X-Academy-Id malformado e PathVariable UUID inválido -> 400
        mockMvc.perform(
                        get("/api/v1/students/{studentId}/workout-plans", studentId)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        "not-a-uuid")
                                .with(authentication(alphaProfAuth)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        get("/api/v1/workout-plans/{workoutPlanId}", "invalid-uuid")
                                .with(authentication(alphaProfAuth)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        put("/api/v1/workout-plans/{workoutPlanId}", workoutPlanId)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        "not-a-uuid")
                                .with(authentication(alphaProfAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validBody))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        put("/api/v1/workout-plans/{workoutPlanId}", "invalid-uuid")
                                .with(authentication(alphaProfAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validBody))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        verifyNoInteractions(workoutPlanService);
    }

    @Test
    void createsGetsListsWorkoutPlansValidatesInputsAndPropagatesServiceErrors() throws Exception {
        Academy academyAlpha = Academy.create("Academia Alpha");
        Academy academyBeta = Academy.create("Academia Beta");
        AuthFixture alphaProf = academyAuth(academyAlpha, MembershipRole.PROFESSIONAL);
        AuthFixture multiAuth = multiAcademyAuth(academyAlpha, academyBeta);
        AcademyScope alphaScope =
                new AcademyScope(academyAlpha.getId(), Set.of(MembershipRole.PROFESSIONAL));

        UUID studentId = UUID.fromString("10000000-0000-4000-8000-000000000010");
        UUID planId = UUID.fromString("ffffffff-ffff-4fff-8fff-ffffffffffff");
        LocalDate startsOn = LocalDate.of(2026, 12, 15);
        LocalDate endsOn = LocalDate.of(2027, 2, 15);
        Instant now = Instant.parse("2026-12-13T14:00:00Z");

        SaveWorkoutPlanCommand expectedCommand =
                new SaveWorkoutPlanCommand(
                        "Hipertrofia AB",
                        "Ganho de massa muscular",
                        "Linha 1\nLinha 2",
                        startsOn,
                        endsOn);
        WorkoutPlanResponse createdResponse =
                new WorkoutPlanResponse(
                        planId,
                        studentId,
                        alphaProf.userId(),
                        null,
                        "Hipertrofia AB",
                        "Ganho de massa muscular",
                        "Linha 1\nLinha 2",
                        WorkoutPlanStatus.DRAFT,
                        startsOn,
                        endsOn,
                        null,
                        null,
                        now,
                        now);

        when(workoutPlanService.create(alphaScope, alphaProf.userId(), studentId, expectedCommand))
                .thenReturn(createdResponse);
        when(workoutPlanService.getById(alphaScope, planId)).thenReturn(createdResponse);
        when(workoutPlanService.listByStudent(alphaScope, studentId, null))
                .thenReturn(List.of(createdResponse));

        String requestBody =
                """
                {
                  "title": "  Hipertrofia AB  ",
                  "goal": "  Ganho de massa muscular  ",
                  "notes": "  Linha 1\\nLinha 2  ",
                  "startsOn": "2026-12-15",
                  "endsOn": "2027-02-15"
                }
                """;

        MvcResult createResult =
                mockMvc.perform(
                                post("/api/v1/students/{studentId}/workout-plans", studentId)
                                        .with(authentication(alphaProf.auth()))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(requestBody))
                        .andExpect(status().isCreated())
                        .andExpect(
                                header().string(
                                                "Location",
                                                Matchers.endsWith(
                                                        "/api/v1/workout-plans/" + planId)))
                        .andExpect(
                                header().string(
                                                "Location",
                                                Matchers.not(Matchers.containsString("/students/"))))
                        .andExpect(jsonPath("$.id").value(planId.toString()))
                        .andExpect(jsonPath("$.studentId").value(studentId.toString()))
                        .andExpect(jsonPath("$.createdByUserId").value(alphaProf.userId().toString()))
                        .andExpect(jsonPath("$.sourcePlanId").value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.title").value("Hipertrofia AB"))
                        .andExpect(jsonPath("$.goal").value("Ganho de massa muscular"))
                        .andExpect(jsonPath("$.notes").value("Linha 1\nLinha 2"))
                        .andExpect(jsonPath("$.status").value("DRAFT"))
                        .andExpect(jsonPath("$.startsOn").value("2026-12-15"))
                        .andExpect(jsonPath("$.endsOn").value("2027-02-15"))
                        .andExpect(jsonPath("$.releasedAt").value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.archivedAt").value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.createdAt").value("2026-12-13T14:00:00Z"))
                        .andExpect(jsonPath("$.updatedAt").value("2026-12-13T14:00:00Z"))
                        .andReturn();
        assertThat(createResult.getResponse().getContentAsString()).doesNotContain("academyId");

        // Multi-academia com X-Academy-Id válido para GET por id e listagem do aluno
        MvcResult getResult =
                mockMvc.perform(
                                get("/api/v1/workout-plans/{workoutPlanId}", planId)
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                academyAlpha.getId().toString())
                                        .with(authentication(multiAuth.auth())))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.id").value(planId.toString()))
                        .andExpect(jsonPath("$.status").value("DRAFT"))
                        .andReturn();
        assertThat(getResult.getResponse().getContentAsString()).doesNotContain("academyId");

        MvcResult listResult =
                mockMvc.perform(
                                get("/api/v1/students/{studentId}/workout-plans", studentId)
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                academyAlpha.getId().toString())
                                        .with(authentication(multiAuth.auth())))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$", Matchers.hasSize(1)))
                        .andExpect(jsonPath("$[0].id").value(planId.toString()))
                        .andReturn();
        assertThat(listResult.getResponse().getContentAsString()).doesNotContain("academyId");
        verify(workoutPlanService).listByStudent(alphaScope, studentId, null);

        // Bean Validation 400 sem vazar rejectedValue + JSON/data inválidos -> 400
        String tooLongTitle = "a".repeat(WorkoutPlan.MAX_TITLE_LENGTH + 1);
        MvcResult validationResult =
                mockMvc.perform(
                                post("/api/v1/students/{studentId}/workout-plans", studentId)
                                        .with(authentication(alphaProf.auth()))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"title\":\"" + tooLongTitle + "\"}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(
                                content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                        .andExpect(jsonPath("$.status").value(400))
                        .andExpect(jsonPath("$.errors[0].field").value("title"))
                        .andReturn();
        assertThat(validationResult.getResponse().getContentAsString())
                .doesNotContain("rejectedValue")
                .doesNotContain(tooLongTitle);

        mockMvc.perform(
                        post("/api/v1/students/{studentId}/workout-plans", studentId)
                                .with(authentication(alphaProf.auth()))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Ficha A\",\"startsOn\":\"15/12/2026\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(
                        post("/api/v1/students/{studentId}/workout-plans", studentId)
                                .with(authentication(alphaProf.auth()))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        // Propagação de 404 e 422 do service
        UUID unknownId = UUID.fromString("30000000-0000-4000-8000-000000000030");
        doThrow(new ResourceNotFoundException("Ficha de treino não encontrada."))
                .when(workoutPlanService)
                .getById(alphaScope, unknownId);
        mockMvc.perform(
                        get("/api/v1/workout-plans/{workoutPlanId}", unknownId)
                                .with(authentication(alphaProf.auth())))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Ficha de treino não encontrada."));

        doThrow(new ResourceNotFoundException("Aluno não encontrado."))
                .when(workoutPlanService)
                .listByStudent(alphaScope, unknownId, null);
        mockMvc.perform(
                        get("/api/v1/students/{studentId}/workout-plans", unknownId)
                                .with(authentication(alphaProf.auth())))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Aluno não encontrado."));

        doThrow(new BusinessRuleException("Data final da ficha de treino não pode ser anterior à data inicial."))
                .when(workoutPlanService)
                .create(alphaScope, alphaProf.userId(), studentId, expectedCommand);
        mockMvc.perform(
                        post("/api/v1/students/{studentId}/workout-plans", studentId)
                                .with(authentication(alphaProf.auth()))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(requestBody))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(
                        jsonPath("$.detail")
                                .value("Data final da ficha de treino não pode ser anterior à data inicial."));
    }

    @Test
    void updatesWorkoutPlanDetailsValidatesInputsAndPropagatesServiceErrors() throws Exception {
        Academy academyAlpha = Academy.create("Academia Alpha");
        Academy academyBeta = Academy.create("Academia Beta");
        AuthFixture alphaProf = academyAuth(academyAlpha, MembershipRole.PROFESSIONAL);
        AuthFixture multiAuth = multiAcademyAuth(academyAlpha, academyBeta);
        AcademyScope alphaScope =
                new AcademyScope(academyAlpha.getId(), Set.of(MembershipRole.PROFESSIONAL));

        UUID studentId = UUID.fromString("10000000-0000-4000-8000-000000000010");
        UUID planId = UUID.fromString("ffffffff-ffff-4fff-8fff-ffffffffffff");
        LocalDate startsOn = LocalDate.of(2026, 12, 20);
        LocalDate endsOn = LocalDate.of(2027, 3, 1);
        Instant createdAt = Instant.parse("2026-12-13T14:00:00Z");
        Instant releasedAt = Instant.parse("2026-12-13T15:00:00Z");
        Instant updatedAt = Instant.parse("2026-12-14T10:00:00Z");

        SaveWorkoutPlanCommand updateCommand =
                new SaveWorkoutPlanCommand(
                        "Hipertrofia ABC",
                        "Força e resistência",
                        "Observação 1\nObservação 2",
                        startsOn,
                        endsOn);
        WorkoutPlanResponse updatedResponse =
                new WorkoutPlanResponse(
                        planId,
                        studentId,
                        alphaProf.userId(),
                        null,
                        "Hipertrofia ABC",
                        "Força e resistência",
                        "Observação 1\nObservação 2",
                        WorkoutPlanStatus.RELEASED,
                        startsOn,
                        endsOn,
                        releasedAt,
                        null,
                        createdAt,
                        updatedAt);
        SaveWorkoutPlanCommand clearCommand =
                new SaveWorkoutPlanCommand("Hipertrofia Limpa", null, null, null, null);
        WorkoutPlanResponse clearedResponse =
                new WorkoutPlanResponse(
                        planId,
                        studentId,
                        alphaProf.userId(),
                        null,
                        "Hipertrofia Limpa",
                        null,
                        null,
                        WorkoutPlanStatus.DRAFT,
                        null,
                        null,
                        null,
                        null,
                        createdAt,
                        updatedAt);

        when(workoutPlanService.update(eq(alphaScope), any(UUID.class), eq(planId), eq(updateCommand)))
                .thenReturn(updatedResponse);
        when(workoutPlanService.update(eq(alphaScope), any(UUID.class), eq(planId), eq(clearCommand)))
                .thenReturn(clearedResponse);

        String requestBody =
                """
                {
                  "title": "  Hipertrofia ABC  ",
                  "goal": "  Força e resistência  ",
                  "notes": "  Observação 1\\nObservação 2  ",
                  "startsOn": "2026-12-20",
                  "endsOn": "2027-03-01"
                }
                """;

        MvcResult updateResult =
                mockMvc.perform(
                                put("/api/v1/workout-plans/{workoutPlanId}", planId)
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                academyAlpha.getId().toString())
                                        .with(authentication(multiAuth.auth()))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(requestBody))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.id").value(planId.toString()))
                        .andExpect(jsonPath("$.studentId").value(studentId.toString()))
                        .andExpect(jsonPath("$.status").value("RELEASED"))
                        .andExpect(jsonPath("$.title").value("Hipertrofia ABC"))
                        .andExpect(jsonPath("$.goal").value("Força e resistência"))
                        .andExpect(jsonPath("$.notes").value("Observação 1\nObservação 2"))
                        .andExpect(jsonPath("$.startsOn").value("2026-12-20"))
                        .andExpect(jsonPath("$.endsOn").value("2027-03-01"))
                        .andExpect(jsonPath("$.releasedAt").value("2026-12-13T15:00:00Z"))
                        .andExpect(jsonPath("$.updatedAt").value("2026-12-14T10:00:00Z"))
                        .andReturn();
        assertThat(updateResult.getResponse().getContentAsString()).doesNotContain("academyId");

        // Limpa campos opcionais enviando goal em branco e demais nulos
        mockMvc.perform(
                        put("/api/v1/workout-plans/{workoutPlanId}", planId)
                                .with(authentication(alphaProf.auth()))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Hipertrofia Limpa\",\"goal\":\"   \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Hipertrofia Limpa"))
                .andExpect(jsonPath("$.goal").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.notes").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.startsOn").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.endsOn").value(Matchers.nullValue()));

        // Bean Validation 400 sem vazar rejectedValue e JSON/data inválidos
        String tooLongGoal = "g".repeat(WorkoutPlan.MAX_GOAL_LENGTH + 1);
        MvcResult validationResult =
                mockMvc.perform(
                                put("/api/v1/workout-plans/{workoutPlanId}", planId)
                                        .with(authentication(alphaProf.auth()))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"title\":\"   \",\"goal\":\"" + tooLongGoal + "\"}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                        .andExpect(jsonPath("$.status").value(400))
                        .andReturn();
        assertThat(validationResult.getResponse().getContentAsString())
                .doesNotContain("rejectedValue")
                .doesNotContain(tooLongGoal);

        mockMvc.perform(
                        put("/api/v1/workout-plans/{workoutPlanId}", planId)
                                .with(authentication(alphaProf.auth()))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Ficha A\",\"endsOn\":\"20/02/2027\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(
                        put("/api/v1/workout-plans/{workoutPlanId}", planId)
                                .with(authentication(alphaProf.auth()))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        // Propagação de 404 e 422 do service
        UUID unknownId = UUID.fromString("30000000-0000-4000-8000-000000000030");
        doThrow(new ResourceNotFoundException("Ficha de treino não encontrada."))
                .when(workoutPlanService)
                .update(eq(alphaScope), any(UUID.class), eq(unknownId), eq(updateCommand));
        mockMvc.perform(
                        put("/api/v1/workout-plans/{workoutPlanId}", unknownId)
                                .with(authentication(alphaProf.auth()))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(requestBody))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Ficha de treino não encontrada."));

        doThrow(new BusinessRuleException("Ficha de treino arquivada não pode ser alterada."))
                .when(workoutPlanService)
                .update(eq(alphaScope), any(UUID.class), eq(planId), eq(updateCommand));
        mockMvc.perform(
                        put("/api/v1/workout-plans/{workoutPlanId}", planId)
                                .with(authentication(alphaProf.auth()))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(requestBody))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Ficha de treino arquivada não pode ser alterada."));
    }

    @Test
    void releasesWorkoutPlanEnforcingSecurityHeaderValidationAndErrorPropagation()
            throws Exception {
        Academy academyAlpha = Academy.create("Academia Alpha");
        Academy academyBeta = Academy.create("Academia Beta");
        AuthFixture alphaProf = academyAuth(academyAlpha, MembershipRole.PROFESSIONAL);
        AuthFixture multiAuth = multiAcademyAuth(academyAlpha, academyBeta);
        AcademyScope alphaScope =
                new AcademyScope(academyAlpha.getId(), Set.of(MembershipRole.PROFESSIONAL));

        UUID planId = UUID.fromString("20000000-0000-4000-8000-000000000020");
        UUID studentId = UUID.fromString("10000000-0000-4000-8000-000000000010");
        String releasePath = "/api/v1/workout-plans/{workoutPlanId}/release";

        mockMvc.perform(patch(releasePath, planId)).andExpect(status().isUnauthorized());

        for (Authentication disallowed :
                List.of(platformAdminAuth(), academyAuth(academyAlpha, MembershipRole.STUDENT).auth())) {
            mockMvc.perform(patch(releasePath, planId).with(authentication(disallowed)))
                    .andExpect(status().isForbidden());
        }

        mockMvc.perform(patch(releasePath, planId).with(authentication(multiAuth.auth())))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        patch(releasePath, planId)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .with(authentication(alphaProf.auth())))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        patch(releasePath, "not-a-uuid")
                                .with(authentication(alphaProf.auth())))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        patch(releasePath, planId)
                                .header(SecurityAuthorizationService.ACADEMY_ID_HEADER, "invalid")
                                .with(authentication(alphaProf.auth())))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(workoutPlanService);

        Instant now = Instant.parse("2026-12-15T02:00:00Z");
        WorkoutPlanResponse released =
                new WorkoutPlanResponse(
                        planId,
                        studentId,
                        multiAuth.userId(),
                        null,
                        "Hipertrofia AB",
                        "Massa",
                        null,
                        WorkoutPlanStatus.RELEASED,
                        LocalDate.of(2026, 12, 15),
                        LocalDate.of(2027, 2, 15),
                        now,
                        null,
                        now.minusSeconds(300),
                        now);
        when(workoutPlanService.release(eq(alphaScope), any(UUID.class), eq(planId)))
                .thenReturn(released);

        MvcResult success =
                mockMvc.perform(
                                patch(releasePath, planId)
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                academyAlpha.getId().toString())
                                        .with(authentication(multiAuth.auth())))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.id").value(planId.toString()))
                        .andExpect(jsonPath("$.status").value("RELEASED"))
                        .andExpect(jsonPath("$.releasedAt").value(now.toString()))
                        .andExpect(jsonPath("$.archivedAt").value(Matchers.nullValue()))
                        .andReturn();
        assertThat(success.getResponse().getContentAsString()).doesNotContain("academyId");

        UUID unknownId = UUID.fromString("30000000-0000-4000-8000-000000000030");
        doThrow(new ResourceNotFoundException("Ficha de treino não encontrada."))
                .when(workoutPlanService)
                .release(eq(alphaScope), any(UUID.class), eq(unknownId));
        mockMvc.perform(patch(releasePath, unknownId).with(authentication(alphaProf.auth())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Ficha de treino não encontrada."));

        doThrow(
                        new BusinessRuleException(
                                "Ficha de treino deve possuir ao menos uma divisão de treino para"
                                        + " ser liberada."))
                .when(workoutPlanService)
                .release(eq(alphaScope), any(UUID.class), eq(planId));
        mockMvc.perform(patch(releasePath, planId).with(authentication(alphaProf.auth())))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(
                        jsonPath("$.detail")
                                .value(
                                        "Ficha de treino deve possuir ao menos uma divisão de"
                                                + " treino para ser liberada."));
    }

    @Test
    void archivesWorkoutPlanEnforcingSecurityHeaderValidationAndErrorPropagation()
            throws Exception {
        Academy academyAlpha = Academy.create("Academia Alpha");
        Academy academyBeta = Academy.create("Academia Beta");
        AuthFixture alphaProf = academyAuth(academyAlpha, MembershipRole.PROFESSIONAL);
        AuthFixture multiAuth = multiAcademyAuth(academyAlpha, academyBeta);
        AcademyScope alphaScope =
                new AcademyScope(academyAlpha.getId(), Set.of(MembershipRole.PROFESSIONAL));

        UUID planId = UUID.fromString("20000000-0000-4000-8000-000000000020");
        UUID studentId = UUID.fromString("10000000-0000-4000-8000-000000000010");
        String archivePath = "/api/v1/workout-plans/{workoutPlanId}/archive";

        mockMvc.perform(patch(archivePath, planId)).andExpect(status().isUnauthorized());

        for (Authentication disallowed :
                List.of(platformAdminAuth(), academyAuth(academyAlpha, MembershipRole.STUDENT).auth())) {
            mockMvc.perform(patch(archivePath, planId).with(authentication(disallowed)))
                    .andExpect(status().isForbidden());
        }

        mockMvc.perform(patch(archivePath, planId).with(authentication(multiAuth.auth())))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        patch(archivePath, planId)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .with(authentication(alphaProf.auth())))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        patch(archivePath, "not-a-uuid")
                                .with(authentication(alphaProf.auth())))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        patch(archivePath, planId)
                                .header(SecurityAuthorizationService.ACADEMY_ID_HEADER, "invalid")
                                .with(authentication(alphaProf.auth())))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(workoutPlanService);

        Instant now = Instant.parse("2026-12-15T04:00:00Z");
        WorkoutPlanResponse archived =
                new WorkoutPlanResponse(
                        planId,
                        studentId,
                        multiAuth.userId(),
                        null,
                        "Hipertrofia AB",
                        "Massa",
                        null,
                        WorkoutPlanStatus.ARCHIVED,
                        LocalDate.of(2026, 12, 15),
                        LocalDate.of(2027, 2, 15),
                        now.minusSeconds(600),
                        now,
                        now.minusSeconds(900),
                        now);
        when(workoutPlanService.archive(eq(alphaScope), any(UUID.class), eq(planId)))
                .thenReturn(archived);

        MvcResult success =
                mockMvc.perform(
                                patch(archivePath, planId)
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                academyAlpha.getId().toString())
                                        .with(authentication(multiAuth.auth())))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.id").value(planId.toString()))
                        .andExpect(jsonPath("$.status").value("ARCHIVED"))
                        .andExpect(jsonPath("$.releasedAt").value(now.minusSeconds(600).toString()))
                        .andExpect(jsonPath("$.archivedAt").value(now.toString()))
                        .andReturn();
        assertThat(success.getResponse().getContentAsString()).doesNotContain("academyId");

        UUID unknownId = UUID.fromString("30000000-0000-4000-8000-000000000030");
        doThrow(new ResourceNotFoundException("Ficha de treino não encontrada."))
                .when(workoutPlanService)
                .archive(eq(alphaScope), any(UUID.class), eq(unknownId));
        mockMvc.perform(patch(archivePath, unknownId).with(authentication(alphaProf.auth())))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Ficha de treino não encontrada."));

        doThrow(new BusinessRuleException("Academia desativada não permite arquivar fichas de treino."))
                .when(workoutPlanService)
                .archive(eq(alphaScope), any(UUID.class), eq(planId));
        mockMvc.perform(patch(archivePath, planId).with(authentication(alphaProf.auth())))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(
                        jsonPath("$.detail")
                                .value("Academia desativada não permite arquivar fichas de treino."));
    }

    @Test
    void listsStudentWorkoutPlansWithOptionalStatusFilterEnforcingSecurityAndBadRequest()
            throws Exception {
        Academy academyAlpha = Academy.create("Academia Alpha");
        Academy academyBeta = Academy.create("Academia Beta");
        AuthFixture alphaProf = academyAuth(academyAlpha, MembershipRole.PROFESSIONAL);
        AuthFixture multiAuth = multiAcademyAuth(academyAlpha, academyBeta);
        AcademyScope alphaScope =
                new AcademyScope(academyAlpha.getId(), Set.of(MembershipRole.PROFESSIONAL));

        UUID studentId = UUID.fromString("10000000-0000-4000-8000-000000000010");
        UUID planId = UUID.fromString("20000000-0000-4000-8000-000000000020");
        Instant now = Instant.parse("2026-12-15T04:00:00Z");
        String listPath = "/api/v1/students/{studentId}/workout-plans";

        mockMvc.perform(get(listPath, studentId).param("status", "ARCHIVED"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        get(listPath, studentId)
                                .param("status", "ARCHIVED")
                                .with(
                                        authentication(
                                                academyAuth(academyAlpha, MembershipRole.STUDENT)
                                                        .auth())))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get(listPath, studentId)
                                .param("status", "ARCHIVED")
                                .with(authentication(multiAuth.auth())))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        get(listPath, studentId)
                                .param("status", "INVALIDO")
                                .with(authentication(alphaProf.auth())))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        verifyNoInteractions(workoutPlanService);

        WorkoutPlanResponse archived =
                new WorkoutPlanResponse(
                        planId,
                        studentId,
                        alphaProf.userId(),
                        null,
                        "Histórico Anterior",
                        null,
                        null,
                        WorkoutPlanStatus.ARCHIVED,
                        null,
                        null,
                        now.minusSeconds(600),
                        now,
                        now.minusSeconds(900),
                        now);
        when(workoutPlanService.listByStudent(alphaScope, studentId, WorkoutPlanStatus.ARCHIVED))
                .thenReturn(List.of(archived));

        MvcResult filtered =
                mockMvc.perform(
                                get(listPath, studentId)
                                        .param("status", "ARCHIVED")
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                academyAlpha.getId().toString())
                                        .with(authentication(multiAuth.auth())))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$", Matchers.hasSize(1)))
                        .andExpect(jsonPath("$[0].id").value(planId.toString()))
                        .andExpect(jsonPath("$[0].status").value("ARCHIVED"))
                        .andExpect(jsonPath("$[0].archivedAt").value(now.toString()))
                        .andReturn();
        assertThat(filtered.getResponse().getContentAsString()).doesNotContain("academyId");
        verify(workoutPlanService).listByStudent(alphaScope, studentId, WorkoutPlanStatus.ARCHIVED);

        when(workoutPlanService.listByStudent(alphaScope, studentId, WorkoutPlanStatus.DRAFT))
                .thenReturn(List.of());
        mockMvc.perform(
                        get(listPath, studentId)
                                .param("status", "DRAFT")
                                .with(authentication(alphaProf.auth())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", Matchers.hasSize(0)));

        when(workoutPlanService.listByStudent(alphaScope, studentId, WorkoutPlanStatus.RELEASED))
                .thenReturn(List.of());
        mockMvc.perform(
                        get(listPath, studentId)
                                .param("status", "RELEASED")
                                .with(authentication(alphaProf.auth())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", Matchers.hasSize(0)));

        UUID unknownStudentId = UUID.fromString("30000000-0000-4000-8000-000000000030");
        doThrow(new ResourceNotFoundException("Aluno não encontrado."))
                .when(workoutPlanService)
                .listByStudent(alphaScope, unknownStudentId, WorkoutPlanStatus.RELEASED);
        mockMvc.perform(
                        get(listPath, unknownStudentId)
                                .param("status", "RELEASED")
                                .with(authentication(alphaProf.auth())))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Aluno não encontrado."));
    }

    @Test
    void duplicatesWorkoutPlanWithOptionalBodyValidatingInputsSecurityAndPropagatingErrors()
            throws Exception {
        Academy academyAlpha = Academy.create("Academia Alpha");
        Academy academyBeta = Academy.create("Academia Beta");
        AuthFixture alphaProf = academyAuth(academyAlpha, MembershipRole.PROFESSIONAL);
        AuthFixture multiAuth = multiAcademyAuth(academyAlpha, academyBeta);
        AcademyScope alphaScope =
                new AcademyScope(academyAlpha.getId(), Set.of(MembershipRole.PROFESSIONAL));

        UUID sourcePlanId = UUID.fromString("20000000-0000-4000-8000-000000000020");
        UUID copiedSameId = UUID.fromString("20000000-0000-4000-8000-000000000021");
        UUID copiedOtherId = UUID.fromString("20000000-0000-4000-8000-000000000022");
        UUID sourceStudentId = UUID.fromString("10000000-0000-4000-8000-000000000010");
        UUID targetStudentId = UUID.fromString("10000000-0000-4000-8000-000000000011");
        String duplicatePath = "/api/v1/workout-plans/{workoutPlanId}/duplicate";

        mockMvc.perform(post(duplicatePath, sourcePlanId)).andExpect(status().isUnauthorized());

        for (Authentication disallowed :
                List.of(platformAdminAuth(), academyAuth(academyAlpha, MembershipRole.STUDENT).auth())) {
            mockMvc.perform(post(duplicatePath, sourcePlanId).with(authentication(disallowed)))
                    .andExpect(status().isForbidden());
        }

        mockMvc.perform(post(duplicatePath, sourcePlanId).with(authentication(multiAuth.auth())))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        post(duplicatePath, sourcePlanId)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .with(authentication(alphaProf.auth())))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        post(duplicatePath, "not-a-uuid")
                                .with(authentication(alphaProf.auth())))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        post(duplicatePath, sourcePlanId)
                                .header(SecurityAuthorizationService.ACADEMY_ID_HEADER, "invalid")
                                .with(authentication(alphaProf.auth())))
                .andExpect(status().isBadRequest());

        String tooLongGoal = "g".repeat(WorkoutPlan.MAX_GOAL_LENGTH + 1);
        MvcResult blankTitleResult =
                mockMvc.perform(
                                post(duplicatePath, sourcePlanId)
                                        .with(authentication(alphaProf.auth()))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"title\":\"   \",\"goal\":\"" + tooLongGoal + "\"}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                        .andReturn();
        assertThat(blankTitleResult.getResponse().getContentAsString())
                .doesNotContain("rejectedValue")
                .doesNotContain(tooLongGoal);

        mockMvc.perform(
                        post(duplicatePath, sourcePlanId)
                                .with(authentication(alphaProf.auth()))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"startsOn\":\"15/01/2027\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(workoutPlanService);

        Instant now = Instant.parse("2026-12-15T12:00:00Z");
        WorkoutPlanResponse sameStudentCopy =
                new WorkoutPlanResponse(
                        copiedSameId,
                        sourceStudentId,
                        multiAuth.userId(),
                        sourcePlanId,
                        "Hipertrofia AB",
                        "Massa",
                        "Notas herdadas",
                        WorkoutPlanStatus.DRAFT,
                        null,
                        null,
                        null,
                        null,
                        now,
                        now);
        when(workoutPlanService.duplicate(
                        alphaScope,
                        multiAuth.userId(),
                        sourcePlanId,
                        DuplicateWorkoutPlanCommand.empty()))
                .thenReturn(sameStudentCopy);

        // Sem body nem Content-Type: herda defaults e inicia startsOn/endsOn como null
        MvcResult emptyBodyResult =
                mockMvc.perform(
                                post(duplicatePath, sourcePlanId)
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                academyAlpha.getId().toString())
                                        .with(authentication(multiAuth.auth())))
                        .andExpect(status().isCreated())
                        .andExpect(
                                header().string(
                                                "Location",
                                                Matchers.endsWith(
                                                        "/api/v1/workout-plans/" + copiedSameId)))
                        .andExpect(jsonPath("$.id").value(copiedSameId.toString()))
                        .andExpect(jsonPath("$.studentId").value(sourceStudentId.toString()))
                        .andExpect(jsonPath("$.sourcePlanId").value(sourcePlanId.toString()))
                        .andExpect(jsonPath("$.status").value("DRAFT"))
                        .andExpect(jsonPath("$.startsOn").value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.endsOn").value(Matchers.nullValue()))
                        .andReturn();
        assertThat(emptyBodyResult.getResponse().getContentAsString()).doesNotContain("academyId");

        DuplicateWorkoutPlanCommand overrideCommand =
                new DuplicateWorkoutPlanCommand(
                        targetStudentId,
                        "Ciclo Q1 Adaptado",
                        "Resistência",
                        "Linha 1\nLinha 2",
                        LocalDate.of(2027, 1, 10),
                        LocalDate.of(2027, 3, 10));
        WorkoutPlanResponse overrideCopy =
                new WorkoutPlanResponse(
                        copiedOtherId,
                        targetStudentId,
                        alphaProf.userId(),
                        sourcePlanId,
                        "Ciclo Q1 Adaptado",
                        "Resistência",
                        "Linha 1\nLinha 2",
                        WorkoutPlanStatus.DRAFT,
                        LocalDate.of(2027, 1, 10),
                        LocalDate.of(2027, 3, 10),
                        null,
                        null,
                        now,
                        now);
        when(workoutPlanService.duplicate(
                        alphaScope, alphaProf.userId(), sourcePlanId, overrideCommand))
                .thenReturn(overrideCopy);

        String overrideBody =
                """
                {
                  "targetStudentId": "%s",
                  "title": "  Ciclo Q1 Adaptado  ",
                  "goal": "  Resistência  ",
                  "notes": "  Linha 1\\nLinha 2  ",
                  "startsOn": "2027-01-10",
                  "endsOn": "2027-03-10"
                }
                """
                        .formatted(targetStudentId);

        MvcResult overrideResult =
                mockMvc.perform(
                                post(duplicatePath, sourcePlanId)
                                        .with(authentication(alphaProf.auth()))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(overrideBody))
                        .andExpect(status().isCreated())
                        .andExpect(
                                header().string(
                                                "Location",
                                                Matchers.endsWith(
                                                        "/api/v1/workout-plans/" + copiedOtherId)))
                        .andExpect(jsonPath("$.id").value(copiedOtherId.toString()))
                        .andExpect(jsonPath("$.studentId").value(targetStudentId.toString()))
                        .andExpect(jsonPath("$.sourcePlanId").value(sourcePlanId.toString()))
                        .andExpect(jsonPath("$.title").value("Ciclo Q1 Adaptado"))
                        .andExpect(jsonPath("$.startsOn").value("2027-01-10"))
                        .andExpect(jsonPath("$.endsOn").value("2027-03-10"))
                        .andReturn();
        assertThat(overrideResult.getResponse().getContentAsString()).doesNotContain("academyId");

        UUID unknownId = UUID.fromString("30000000-0000-4000-8000-000000000030");
        doThrow(new ResourceNotFoundException("Ficha de treino não encontrada."))
                .when(workoutPlanService)
                .duplicate(
                        alphaScope,
                        alphaProf.userId(),
                        unknownId,
                        DuplicateWorkoutPlanCommand.empty());
        mockMvc.perform(
                        post(duplicatePath, unknownId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}")
                                .with(authentication(alphaProf.auth())))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Ficha de treino não encontrada."));

        doThrow(new BusinessRuleException("Vínculo de aluno inativo não permite duplicar ficha de treino."))
                .when(workoutPlanService)
                .duplicate(
                        alphaScope,
                        alphaProf.userId(),
                        sourcePlanId,
                        DuplicateWorkoutPlanCommand.empty());
        mockMvc.perform(
                        post(duplicatePath, sourcePlanId)
                                .with(authentication(alphaProf.auth())))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(
                        jsonPath("$.detail")
                                .value("Vínculo de aluno inativo não permite duplicar ficha de treino."));
    }

    @Test
    void returnsCurrentWorkoutPlanForStudentAndProfessionalEnforcingSecurityEmpty204AndErrors()
            throws Exception {
        Academy academyAlpha = Academy.create("Academia Alpha");
        Academy academyBeta = Academy.create("Academia Beta");
        AuthFixture alphaProf = academyAuth(academyAlpha, MembershipRole.PROFESSIONAL);
        AuthFixture alphaStudent = academyAuth(academyAlpha, MembershipRole.STUDENT);
        AuthFixture multiAuth = multiAcademyAuth(academyAlpha, academyBeta);
        AcademyScope alphaProfScope =
                new AcademyScope(academyAlpha.getId(), Set.of(MembershipRole.PROFESSIONAL));
        AcademyScope alphaStudentScope =
                new AcademyScope(academyAlpha.getId(), Set.of(MembershipRole.STUDENT));
        AcademyScope betaStudentScope =
                new AcademyScope(academyBeta.getId(), Set.of(MembershipRole.STUDENT));

        UUID studentId = UUID.fromString("10000000-0000-4000-8000-000000000010");
        UUID planId = UUID.fromString("20000000-0000-4000-8000-000000000020");
        String meCurrentPath = "/api/v1/students/me/workout-plan";
        String profCurrentPath = "/api/v1/students/{studentId}/workout-plans/current";

        // 1) Segurança /me/workout-plan (@RequireAcademyStudent)
        mockMvc.perform(get(meCurrentPath)).andExpect(status().isUnauthorized());
        for (Authentication disallowed : List.of(platformAdminAuth(), alphaProf.auth())) {
            mockMvc.perform(get(meCurrentPath).with(authentication(disallowed)))
                    .andExpect(status().isForbidden());
        }
        mockMvc.perform(get(meCurrentPath).with(authentication(multiAuth.auth())))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        get(meCurrentPath)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyAlpha.getId().toString())
                                .with(authentication(multiAuth.auth())))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get(meCurrentPath)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .with(authentication(alphaStudent.auth())))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get(meCurrentPath)
                                .header(SecurityAuthorizationService.ACADEMY_ID_HEADER, "invalid")
                                .with(authentication(alphaStudent.auth())))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        // 2) Segurança /students/{studentId}/workout-plans/current (@RequireAcademyProfessional)
        mockMvc.perform(get(profCurrentPath, studentId)).andExpect(status().isUnauthorized());
        for (Authentication disallowed : List.of(platformAdminAuth(), alphaStudent.auth())) {
            mockMvc.perform(get(profCurrentPath, studentId).with(authentication(disallowed)))
                    .andExpect(status().isForbidden());
        }
        mockMvc.perform(get(profCurrentPath, studentId).with(authentication(multiAuth.auth())))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        get(profCurrentPath, studentId)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .with(authentication(alphaProf.auth())))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(profCurrentPath, "not-a-uuid").with(authentication(alphaProf.auth())))
                .andExpect(status().isBadRequest());
        mockMvc.perform(
                        get(profCurrentPath, studentId)
                                .header(SecurityAuthorizationService.ACADEMY_ID_HEADER, "invalid")
                                .with(authentication(alphaProf.auth())))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(workoutPlanService);

        Instant now = Instant.parse("2026-12-15T12:00:00Z");
        WorkoutPlanResponse released =
                new WorkoutPlanResponse(
                        planId,
                        studentId,
                        alphaProf.userId(),
                        null,
                        "Hipertrofia Vigente",
                        "Força",
                        null,
                        WorkoutPlanStatus.RELEASED,
                        LocalDate.of(2026, 12, 1),
                        LocalDate.of(2027, 1, 31),
                        now,
                        null,
                        now.minusSeconds(300),
                        now);

        when(workoutPlanService.getOwnCurrentWorkoutPlan(betaStudentScope, multiAuth.userId()))
                .thenReturn(Optional.of(released));
        MvcResult meOk =
                mockMvc.perform(
                                get(meCurrentPath)
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                academyBeta.getId().toString())
                                        .with(authentication(multiAuth.auth())))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.id").value(planId.toString()))
                        .andExpect(jsonPath("$.status").value("RELEASED"))
                        .andExpect(jsonPath("$.title").value("Hipertrofia Vigente"))
                        .andReturn();
        assertThat(meOk.getResponse().getContentAsString()).doesNotContain("academyId");

        when(workoutPlanService.getOwnCurrentWorkoutPlan(alphaStudentScope, alphaStudent.userId()))
                .thenReturn(Optional.empty());
        mockMvc.perform(get(meCurrentPath).with(authentication(alphaStudent.auth())))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        doThrow(new BusinessRuleException("Vínculo de aluno inativo não permite consultar ficha de treino."))
                .when(workoutPlanService)
                .getOwnCurrentWorkoutPlan(alphaStudentScope, alphaStudent.userId());
        mockMvc.perform(get(meCurrentPath).with(authentication(alphaStudent.auth())))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        doThrow(new ResourceNotFoundException("Aluno não encontrado."))
                .when(workoutPlanService)
                .getOwnCurrentWorkoutPlan(alphaStudentScope, alphaStudent.userId());
        mockMvc.perform(get(meCurrentPath).with(authentication(alphaStudent.auth())))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Aluno não encontrado."));

        when(workoutPlanService.getCurrentByStudent(alphaProfScope, studentId))
                .thenReturn(Optional.of(released));
        MvcResult profOk =
                mockMvc.perform(
                                get(profCurrentPath, studentId)
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                academyAlpha.getId().toString())
                                        .with(authentication(multiAuth.auth())))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.id").value(planId.toString()))
                        .andExpect(jsonPath("$.status").value("RELEASED"))
                        .andReturn();
        assertThat(profOk.getResponse().getContentAsString()).doesNotContain("academyId");

        when(workoutPlanService.getCurrentByStudent(alphaProfScope, studentId))
                .thenReturn(Optional.empty());
        mockMvc.perform(get(profCurrentPath, studentId).with(authentication(alphaProf.auth())))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        UUID unknownStudentId = UUID.fromString("30000000-0000-4000-8000-000000000030");
        doThrow(new ResourceNotFoundException("Aluno não encontrado."))
                .when(workoutPlanService)
                .getCurrentByStudent(alphaProfScope, unknownStudentId);
        mockMvc.perform(get(profCurrentPath, unknownStudentId).with(authentication(alphaProf.auth())))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Aluno não encontrado."));
    }

    @Test
    void exposesOwnCurrentWorkoutPlanDaysOnlyToStudentsWith200And204Responses() throws Exception {
        Academy academy = Academy.create("Academia Alpha");
        AuthFixture student = academyAuth(academy, MembershipRole.STUDENT);
        AuthFixture prof = academyAuth(academy, MembershipRole.PROFESSIONAL);
        AcademyScope studentScope = new AcademyScope(academy.getId(), Set.of(MembershipRole.STUDENT));
        UUID planId = UUID.fromString("30000000-0000-4000-8000-000000000030");
        UUID dayId = UUID.fromString("40000000-0000-4000-8000-000000000040");
        String path = "/api/v1/students/me/workout-plan/days";

        mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(path).with(authentication(prof.auth())))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(path).with(authentication(platformAdminAuth())))
                .andExpect(status().isForbidden());

        when(workoutPlanService.getOwnCurrentWorkoutPlanDays(studentScope, student.userId()))
                .thenReturn(
                        Optional.of(
                                List.of(
                                        new StudentWorkoutDayResponse(
                                                dayId,
                                                planId,
                                                "A",
                                                "Superiores",
                                                1,
                                                "Foco peito",
                                                4))));
        mockMvc.perform(get(path).with(authentication(student.auth())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", Matchers.hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(dayId.toString()))
                .andExpect(jsonPath("$[0].divisionCode").value("A"))
                .andExpect(jsonPath("$[0].title").value("Superiores"))
                .andExpect(jsonPath("$[0].exercisesCount").value(4))
                .andExpect(jsonPath("$[0].academyId").doesNotExist());

        when(workoutPlanService.getOwnCurrentWorkoutPlanDays(studentScope, student.userId()))
                .thenReturn(Optional.empty());
        mockMvc.perform(get(path).with(authentication(student.auth())))
                .andExpect(status().isNoContent());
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
