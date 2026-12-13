package com.fitmanager.exercise;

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
import com.fitmanager.common.exception.ConflictException;
import com.fitmanager.common.exception.ForbiddenException;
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
        controllers = ExerciseController.class)
@Import({
    GlobalExceptionHandler.class,
    SecurityConfig.class,
    SecurityWebConfig.class,
    SecurityAuthorizationService.class,
    ExerciseController.class
})
class ExerciseControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ExerciseCatalogService exerciseCatalogService;

    @MockitoBean
    private CustomExerciseService customExerciseService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private JwtToAuthenticatedUserConverter jwtToAuthenticatedUserConverter;

    @Test
    void enforcesAuthenticationAcademyMembershipAndMultiAcademyHeaderOnBothEndpoints()
            throws Exception {
        Academy academyAlpha = Academy.create("Academia Alpha");
        Academy academyBeta = Academy.create("Academia Beta");
        UUID exerciseId = UUID.fromString("10000000-0000-4000-8000-000000000001");

        mockMvc.perform(get("/api/v1/exercises")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/exercises/{id}", exerciseId))
                .andExpect(status().isUnauthorized());

        Authentication platformAdminAuth = platformAdminAuth();
        mockMvc.perform(get("/api/v1/exercises").with(authentication(platformAdminAuth)))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/exercises/{id}", exerciseId)
                                .with(authentication(platformAdminAuth)))
                .andExpect(status().isForbidden());

        Authentication multiAcademyAuth = multiAcademyAuth(academyAlpha, academyBeta);
        mockMvc.perform(get("/api/v1/exercises").with(authentication(multiAcademyAuth)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(422));
        mockMvc.perform(
                        get("/api/v1/exercises/{id}", exerciseId)
                                .with(authentication(multiAcademyAuth)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(422));

        Authentication betaStudentAuth = academyAuth(academyBeta, MembershipRole.STUDENT);
        mockMvc.perform(
                        get("/api/v1/exercises")
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyAlpha.getId().toString())
                                .with(authentication(betaStudentAuth)))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/exercises/{id}", exerciseId)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyAlpha.getId().toString())
                                .with(authentication(betaStudentAuth)))
                .andExpect(status().isForbidden());

        verifyNoInteractions(exerciseCatalogService);
    }

    @Test
    void delegatesSearchWithDefaultsBlankQueryAndFiltersForProfessionalAndStudentMembers()
            throws Exception {
        Academy academy = Academy.create("Academia Alpha");
        Authentication studentAuth = academyAuth(academy, MembershipRole.STUDENT);
        Authentication professionalAuth = academyAuth(academy, MembershipRole.PROFESSIONAL);
        AcademyScope studentScope = new AcademyScope(academy.getId(), Set.of(MembershipRole.STUDENT));
        AcademyScope professionalScope =
                new AcademyScope(academy.getId(), Set.of(MembershipRole.PROFESSIONAL));

        ExerciseResponse sampleItem =
                new ExerciseResponse(
                        UUID.fromString("10000000-0000-4000-8000-000000000001"),
                        "Supino Reto com Barra",
                        MuscleGroup.CHEST,
                        Equipment.BARBELL,
                        "Execução em banco horizontal.",
                        null,
                        ExerciseOrigin.GLOBAL,
                        true,
                        Instant.parse("2026-12-13T10:00:00Z"),
                        Instant.parse("2026-12-13T10:00:00Z"),
                        null);

        ExerciseCatalogQuery defaultsQuery = ExerciseCatalogQuery.defaults();
        when(exerciseCatalogService.searchCatalog(studentScope, defaultsQuery))
                .thenReturn(new ExercisePageResponse(List.of(sampleItem), 0, 20, 1, 1));

        MvcResult defaultResult =
                mockMvc.perform(get("/api/v1/exercises").with(authentication(studentAuth)))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.page").value(0))
                        .andExpect(jsonPath("$.size").value(20))
                        .andExpect(jsonPath("$.totalElements").value(1))
                        .andExpect(jsonPath("$.totalPages").value(1))
                        .andExpect(jsonPath("$.items[0].origin").value("GLOBAL"))
                        .andExpect(jsonPath("$.items[0].name").value("Supino Reto com Barra"))
                        .andReturn();
        assertThat(defaultResult.getResponse().getContentAsString()).doesNotContain("academyId");
        verify(exerciseCatalogService).searchCatalog(studentScope, defaultsQuery);

        mockMvc.perform(
                        get("/api/v1/exercises")
                                .param("q", "   ")
                                .with(authentication(studentAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        ExerciseCatalogQuery filteredQuery =
                ExerciseCatalogQuery.of(
                        "supino",
                        MuscleGroup.CHEST,
                        Equipment.BARBELL,
                        ExerciseOriginFilter.CUSTOM,
                        1,
                        10);
        when(exerciseCatalogService.searchCatalog(professionalScope, filteredQuery))
                .thenReturn(new ExercisePageResponse(List.of(), 1, 10, 0, 0));

        mockMvc.perform(
                        get("/api/v1/exercises")
                                .param("q", "  supino  ")
                                .param("muscleGroup", "CHEST")
                                .param("equipment", "BARBELL")
                                .param("origin", "CUSTOM")
                                .param("page", "1")
                                .param("size", "10")
                                .with(authentication(professionalAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(10))
                .andExpect(jsonPath("$.items.length()").value(0));

        verify(exerciseCatalogService).searchCatalog(professionalScope, filteredQuery);
    }

    @Test
    void returns400ProblemDetailOnInvalidQueryPathOrHeaderParameters() throws Exception {
        Academy academy = Academy.create("Academia Alpha");
        Authentication memberAuth = academyAuth(academy, MembershipRole.PROFESSIONAL);
        String tooLongQuery = "a".repeat(121);

        MvcResult qTooLongResult =
                mockMvc.perform(
                                get("/api/v1/exercises")
                                        .param("q", tooLongQuery)
                                        .with(authentication(memberAuth)))
                        .andExpect(status().isBadRequest())
                        .andExpect(
                                content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                        .andExpect(jsonPath("$.status").value(400))
                        .andExpect(jsonPath("$.errors[0].field").value("q"))
                        .andReturn();
        assertThat(qTooLongResult.getResponse().getContentAsString())
                .doesNotContain("rejectedValue")
                .doesNotContain(tooLongQuery);

        mockMvc.perform(
                        get("/api/v1/exercises")
                                .param("page", "-1")
                                .with(authentication(memberAuth)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors[0].field").value("page"));

        mockMvc.perform(
                        get("/api/v1/exercises")
                                .param("size", "0")
                                .with(authentication(memberAuth)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors[0].field").value("size"));

        mockMvc.perform(
                        get("/api/v1/exercises")
                                .param("size", "101")
                                .with(authentication(memberAuth)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors[0].field").value("size"));

        mockMvc.perform(
                        get("/api/v1/exercises")
                                .param("origin", "INVALID")
                                .with(authentication(memberAuth)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(
                        get("/api/v1/exercises")
                                .param("muscleGroup", "INVALID")
                                .with(authentication(memberAuth)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(
                        get("/api/v1/exercises")
                                .param("equipment", "INVALID")
                                .with(authentication(memberAuth)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(
                        get("/api/v1/exercises")
                                .param("q", "supino\u0000reto")
                                .with(authentication(memberAuth)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(
                        get("/api/v1/exercises")
                                .header(SecurityAuthorizationService.ACADEMY_ID_HEADER, "not-a-uuid")
                                .with(authentication(memberAuth)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(get("/api/v1/exercises/not-a-uuid").with(authentication(memberAuth)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        verifyNoInteractions(exerciseCatalogService);
    }

    @Test
    void readsSingleExerciseByIdForMemberMultiAcademyHeaderAndPropagates404() throws Exception {
        Academy academyAlpha = Academy.create("Academia Alpha");
        Academy academyBeta = Academy.create("Academia Beta");
        Authentication studentAuth = academyAuth(academyAlpha, MembershipRole.STUDENT);
        Authentication professionalAuth = academyAuth(academyAlpha, MembershipRole.PROFESSIONAL);
        Authentication multiAcademyAuth = multiAcademyAuth(academyAlpha, academyBeta);

        AcademyScope studentScope =
                new AcademyScope(academyAlpha.getId(), Set.of(MembershipRole.STUDENT));
        AcademyScope professionalScope =
                new AcademyScope(academyAlpha.getId(), Set.of(MembershipRole.PROFESSIONAL));
        AcademyScope betaStudentScope =
                new AcademyScope(academyBeta.getId(), Set.of(MembershipRole.STUDENT));

        UUID customId = UUID.fromString("cccccccc-cccc-4ccc-8ccc-cccccccccccc");
        ExerciseResponse customResponse =
                new ExerciseResponse(
                        customId,
                        "Agachamento Academia",
                        MuscleGroup.QUADRICEPS,
                        Equipment.BARBELL,
                        null,
                        null,
                        ExerciseOrigin.CUSTOM,
                        false,
                        Instant.parse("2026-12-13T10:00:00Z"),
                        Instant.parse("2026-12-13T11:00:00Z"),
                        Instant.parse("2026-12-13T11:00:00Z"));

        when(exerciseCatalogService.getById(studentScope, customId)).thenReturn(customResponse);
        when(exerciseCatalogService.getById(professionalScope, customId))
                .thenReturn(customResponse);
        when(exerciseCatalogService.getById(betaStudentScope, customId)).thenReturn(customResponse);

        mockMvc.perform(get("/api/v1/exercises/{id}", customId).with(authentication(studentAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(customId.toString()))
                .andExpect(jsonPath("$.origin").value("CUSTOM"))
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(
                        get("/api/v1/exercises/{id}", customId)
                                .with(authentication(professionalAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(customId.toString()));

        mockMvc.perform(
                        get("/api/v1/exercises/{id}", customId)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .with(authentication(multiAcademyAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(customId.toString()));

        UUID foreignExerciseId = UUID.fromString("dddddddd-dddd-4ddd-8ddd-dddddddddddd");
        when(exerciseCatalogService.getById(studentScope, foreignExerciseId))
                .thenThrow(new ResourceNotFoundException("Exercício não encontrado."));

        mockMvc.perform(
                        get("/api/v1/exercises/{id}", foreignExerciseId)
                                .with(authentication(studentAuth)))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void enforcesProfessionalRoleAndMultiAcademyScopeOnCustomCreateAndUpdate() throws Exception {
        Academy academyAlpha = Academy.create("Academia Alpha");
        Academy academyBeta = Academy.create("Academia Beta");
        UUID exerciseId = UUID.fromString("eeeeeeee-eeee-4eee-8eee-eeeeeeeeeeee");
        String validBody =
                """
                {
                  "name": "Supino Alpha",
                  "muscleGroup": "CHEST",
                  "equipment": "MACHINE"
                }
                """;

        mockMvc.perform(
                        post("/api/v1/exercises")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validBody))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        put("/api/v1/exercises/{id}", exerciseId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validBody))
                .andExpect(status().isUnauthorized());

        Authentication studentAuth = academyAuth(academyAlpha, MembershipRole.STUDENT);
        Authentication adminAuth = platformAdminAuth();
        for (Authentication forbiddenAuth : List.of(studentAuth, adminAuth)) {
            mockMvc.perform(
                            post("/api/v1/exercises")
                                    .with(authentication(forbiddenAuth))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(validBody))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            put("/api/v1/exercises/{id}", exerciseId)
                                    .with(authentication(forbiddenAuth))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(validBody))
                    .andExpect(status().isForbidden());
        }

        Authentication multiAuth = multiAcademyAuth(academyAlpha, academyBeta);
        mockMvc.perform(
                        post("/api/v1/exercises")
                                .with(authentication(multiAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validBody))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(422));
        mockMvc.perform(
                        put("/api/v1/exercises/{id}", exerciseId)
                                .with(authentication(multiAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validBody))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(422));

        // No escopo Beta, o usuário multiAuth possui papel STUDENT, portanto POST/PUT -> 403.
        mockMvc.perform(
                        post("/api/v1/exercises")
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .with(authentication(multiAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validBody))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        put("/api/v1/exercises/{id}", exerciseId)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .with(authentication(multiAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validBody))
                .andExpect(status().isForbidden());

        Authentication alphaProfAuth = academyAuth(academyAlpha, MembershipRole.PROFESSIONAL);
        mockMvc.perform(
                        post("/api/v1/exercises")
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .with(authentication(alphaProfAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validBody))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        put("/api/v1/exercises/{id}", exerciseId)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .with(authentication(alphaProfAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validBody))
                .andExpect(status().isForbidden());

        verifyNoInteractions(customExerciseService);
    }

    @Test
    void createsUpdatesValidatesAndPropagatesDomainErrorsForCustomExercises() throws Exception {
        Academy academyAlpha = Academy.create("Academia Alpha");
        Academy academyBeta = Academy.create("Academia Beta");
        Authentication profAuth = academyAuth(academyAlpha, MembershipRole.PROFESSIONAL);
        Authentication multiAuth = multiAcademyAuth(academyAlpha, academyBeta);
        AcademyScope alphaScope =
                new AcademyScope(academyAlpha.getId(), Set.of(MembershipRole.PROFESSIONAL));

        UUID createdId = UUID.fromString("ffffffff-ffff-4fff-8fff-ffffffffffff");
        SaveCustomExerciseCommand expectedCommand =
                new SaveCustomExerciseCommand(
                        "Supino Personalizado Alpha",
                        MuscleGroup.CHEST,
                        Equipment.MACHINE,
                        "Execução guiada.",
                        "https://youtu.be/rT7DgCr-3pg");
        ExerciseResponse createdResponse =
                new ExerciseResponse(
                        createdId,
                        "Supino Personalizado Alpha",
                        MuscleGroup.CHEST,
                        Equipment.MACHINE,
                        "Execução guiada.",
                        "https://www.youtube.com/embed/rT7DgCr-3pg",
                        ExerciseOrigin.CUSTOM,
                        true,
                        Instant.parse("2026-12-13T11:30:00Z"),
                        Instant.parse("2026-12-13T11:30:00Z"),
                        null);

        when(customExerciseService.create(alphaScope, expectedCommand)).thenReturn(createdResponse);
        when(customExerciseService.update(alphaScope, createdId, expectedCommand))
                .thenReturn(createdResponse);

        String requestBody =
                """
                {
                  "name": "  Supino Personalizado Alpha  ",
                  "muscleGroup": "CHEST",
                  "equipment": "MACHINE",
                  "description": "  Execução guiada.  ",
                  "videoUrl": "  https://youtu.be/rT7DgCr-3pg  "
                }
                """;

        MvcResult createResult =
                mockMvc.perform(
                                post("/api/v1/exercises")
                                        .with(authentication(profAuth))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(requestBody))
                        .andExpect(status().isCreated())
                        .andExpect(
                                header().string(
                                                "Location",
                                                Matchers.endsWith("/api/v1/exercises/" + createdId)))
                        .andExpect(jsonPath("$.id").value(createdId.toString()))
                        .andExpect(jsonPath("$.origin").value("CUSTOM"))
                        .andReturn();
        assertThat(createResult.getResponse().getContentAsString()).doesNotContain("academyId");

        // Multi-academia explicitando X-Academy-Id onde possui papel PROFESSIONAL
        mockMvc.perform(
                        put("/api/v1/exercises/{id}", createdId)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyAlpha.getId().toString())
                                .with(authentication(multiAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(createdId.toString()))
                .andExpect(jsonPath("$.origin").value("CUSTOM"));

        // Bean Validation 400 sem vazar rejectedValue
        String tooLongName = "a".repeat(121);
        MvcResult validationResult =
                mockMvc.perform(
                                post("/api/v1/exercises")
                                        .with(authentication(profAuth))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"" + tooLongName + "\"}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(
                                content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                        .andExpect(jsonPath("$.status").value(400))
                        .andExpect(jsonPath("$.errors[0].field").value("name"))
                        .andReturn();
        assertThat(validationResult.getResponse().getContentAsString())
                .doesNotContain("rejectedValue")
                .doesNotContain(tooLongName);

        mockMvc.perform(
                        post("/api/v1/exercises")
                                .with(authentication(profAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("name"));

        String tooLongDescription = "b".repeat(1001);
        mockMvc.perform(
                        post("/api/v1/exercises")
                                .with(authentication(profAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"Supino\",\"description\":\""
                                                + tooLongDescription
                                                + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors[0].field").value("description"));

        String tooLongVideoUrl = "https://www.youtube.com/embed/" + "c".repeat(480);
        mockMvc.perform(
                        put("/api/v1/exercises/{id}", createdId)
                                .with(authentication(profAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"Supino\",\"videoUrl\":\""
                                                + tooLongVideoUrl
                                                + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors[0].field").value("videoUrl"));

        mockMvc.perform(
                        post("/api/v1/exercises")
                                .with(authentication(profAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Supino\",\"muscleGroup\":\"INVALID\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(
                        put("/api/v1/exercises/not-a-uuid")
                                .with(authentication(profAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        // 409 duplicado, 403 mutação de global, 404 estrangeiro/ausente, 422 regra de domínio
        doThrow(new ConflictException("Duplicado."))
                .when(customExerciseService)
                .create(alphaScope, expectedCommand);
        mockMvc.perform(
                        post("/api/v1/exercises")
                                .with(authentication(profAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(requestBody))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        doThrow(new ConflictException("Duplicado na edição."))
                .when(customExerciseService)
                .update(alphaScope, createdId, expectedCommand);
        mockMvc.perform(
                        put("/api/v1/exercises/{id}", createdId)
                                .with(authentication(profAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(requestBody))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        doThrow(new ForbiddenException("Recurso global."))
                .when(customExerciseService)
                .update(alphaScope, createdId, expectedCommand);
        mockMvc.perform(
                        put("/api/v1/exercises/{id}", createdId)
                                .with(authentication(profAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(requestBody))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        doThrow(new ResourceNotFoundException("Não encontrado."))
                .when(customExerciseService)
                .update(alphaScope, createdId, expectedCommand);
        mockMvc.perform(
                        put("/api/v1/exercises/{id}", createdId)
                                .with(authentication(profAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(requestBody))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        doThrow(new BusinessRuleException("URL inválida."))
                .when(customExerciseService)
                .update(alphaScope, createdId, expectedCommand);
        mockMvc.perform(
                        put("/api/v1/exercises/{id}", createdId)
                                .with(authentication(profAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(requestBody))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422));
    }

    @Test
    void deactivatesAndReactivatesCustomExercisesWithRoleScopeAndErrorMapping() throws Exception {
        Academy academyAlpha = Academy.create("Academia Alpha");
        Academy academyBeta = Academy.create("Academia Beta");
        UUID exerciseId = UUID.fromString("aaaaaaaa-1111-4111-8111-aaaaaaaaaaaa");
        Authentication studentAuth = academyAuth(academyAlpha, MembershipRole.STUDENT);
        Authentication adminAuth = platformAdminAuth();
        Authentication alphaProfAuth = academyAuth(academyAlpha, MembershipRole.PROFESSIONAL);
        Authentication multiAuth = multiAcademyAuth(academyAlpha, academyBeta);
        AcademyScope alphaScope =
                new AcademyScope(academyAlpha.getId(), Set.of(MembershipRole.PROFESSIONAL));

        for (String action : List.of("deactivate", "reactivate")) {
            mockMvc.perform(patch("/api/v1/exercises/{id}/" + action, exerciseId))
                    .andExpect(status().isUnauthorized());

            for (Authentication forbiddenAuth : List.of(studentAuth, adminAuth)) {
                mockMvc.perform(
                                patch("/api/v1/exercises/{id}/" + action, exerciseId)
                                        .with(authentication(forbiddenAuth)))
                        .andExpect(status().isForbidden());
            }

            mockMvc.perform(
                            patch("/api/v1/exercises/{id}/" + action, exerciseId)
                                    .with(authentication(multiAuth)))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(
                            content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.status").value(422));

            mockMvc.perform(
                            patch("/api/v1/exercises/{id}/" + action, exerciseId)
                                    .header(
                                            SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                            academyBeta.getId().toString())
                                    .with(authentication(multiAuth)))
                    .andExpect(status().isForbidden());

            mockMvc.perform(
                            patch("/api/v1/exercises/{id}/" + action, exerciseId)
                                    .header(
                                            SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                            academyBeta.getId().toString())
                                    .with(authentication(alphaProfAuth)))
                    .andExpect(status().isForbidden());

            mockMvc.perform(
                            patch("/api/v1/exercises/not-a-uuid/" + action)
                                    .with(authentication(alphaProfAuth)))
                    .andExpect(status().isBadRequest())
                    .andExpect(
                            content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

            mockMvc.perform(
                            patch("/api/v1/exercises/{id}/" + action, exerciseId)
                                    .header(
                                            SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                            "not-a-uuid")
                                    .with(authentication(alphaProfAuth)))
                    .andExpect(status().isBadRequest())
                    .andExpect(
                            content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        }

        verifyNoInteractions(customExerciseService);

        Instant now = Instant.parse("2026-12-13T12:30:00Z");
        when(customExerciseService.deactivate(alphaScope, exerciseId))
                .thenReturn(
                        new ExerciseResponse(
                                exerciseId,
                                "Supino Personalizado",
                                MuscleGroup.CHEST,
                                Equipment.MACHINE,
                                null,
                                null,
                                ExerciseOrigin.CUSTOM,
                                false,
                                now.minusSeconds(60),
                                now,
                                now));
        mockMvc.perform(
                        patch("/api/v1/exercises/{id}/deactivate", exerciseId)
                                .with(authentication(alphaProfAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(exerciseId.toString()))
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.deactivatedAt").isNotEmpty());

        when(customExerciseService.reactivate(alphaScope, exerciseId))
                .thenReturn(
                        new ExerciseResponse(
                                exerciseId,
                                "Supino Personalizado",
                                MuscleGroup.CHEST,
                                Equipment.MACHINE,
                                null,
                                null,
                                ExerciseOrigin.CUSTOM,
                                true,
                                now.minusSeconds(60),
                                now.plusSeconds(30),
                                null));
        mockMvc.perform(
                        patch("/api/v1/exercises/{id}/reactivate", exerciseId)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyAlpha.getId().toString())
                                .with(authentication(multiAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(exerciseId.toString()))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.deactivatedAt").value(Matchers.nullValue()));

        doThrow(new ForbiddenException("Recurso global."))
                .when(customExerciseService)
                .deactivate(alphaScope, exerciseId);
        doThrow(new ForbiddenException("Recurso global."))
                .when(customExerciseService)
                .reactivate(alphaScope, exerciseId);
        for (String action : List.of("deactivate", "reactivate")) {
            mockMvc.perform(
                            patch("/api/v1/exercises/{id}/" + action, exerciseId)
                                    .with(authentication(alphaProfAuth)))
                    .andExpect(status().isForbidden())
                    .andExpect(
                            content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.status").value(403));
        }

        doThrow(new ResourceNotFoundException("Exercício não encontrado."))
                .when(customExerciseService)
                .deactivate(alphaScope, exerciseId);
        doThrow(new ResourceNotFoundException("Exercício não encontrado."))
                .when(customExerciseService)
                .reactivate(alphaScope, exerciseId);
        for (String action : List.of("deactivate", "reactivate")) {
            mockMvc.perform(
                            patch("/api/v1/exercises/{id}/" + action, exerciseId)
                                    .with(authentication(alphaProfAuth)))
                    .andExpect(status().isNotFound())
                    .andExpect(
                            content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.status").value(404));
        }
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
                                UserAcademyMembership.grant(
                                        user, second, MembershipRole.STUDENT)));
        return UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities());
    }
}
