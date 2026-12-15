package com.fitmanager.workout;

import static org.assertj.core.api.Assertions.assertThat;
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
        when(workoutPlanService.listByStudent(alphaScope, studentId))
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
        verify(workoutPlanService).listByStudent(alphaScope, studentId);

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
                .listByStudent(alphaScope, unknownId);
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

        when(workoutPlanService.update(alphaScope, planId, updateCommand))
                .thenReturn(updatedResponse);
        when(workoutPlanService.update(alphaScope, planId, clearCommand))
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
                .update(alphaScope, unknownId, updateCommand);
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
                .update(alphaScope, planId, updateCommand);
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
        when(workoutPlanService.release(alphaScope, planId)).thenReturn(released);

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
                .release(alphaScope, unknownId);
        mockMvc.perform(patch(releasePath, unknownId).with(authentication(alphaProf.auth())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Ficha de treino não encontrada."));

        doThrow(
                        new BusinessRuleException(
                                "Ficha de treino deve possuir ao menos uma divisão de treino para"
                                        + " ser liberada."))
                .when(workoutPlanService)
                .release(alphaScope, planId);
        mockMvc.perform(patch(releasePath, planId).with(authentication(alphaProf.auth())))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(
                        jsonPath("$.detail")
                                .value(
                                        "Ficha de treino deve possuir ao menos uma divisão de"
                                                + " treino para ser liberada."));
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
