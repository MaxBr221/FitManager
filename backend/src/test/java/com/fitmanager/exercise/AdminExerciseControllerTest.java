package com.fitmanager.exercise;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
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
import com.fitmanager.common.exception.GlobalExceptionHandler;
import com.fitmanager.common.exception.ResourceNotFoundException;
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
        controllers = AdminExerciseController.class)
@Import({
    GlobalExceptionHandler.class,
    SecurityConfig.class,
    SecurityWebConfig.class,
    SecurityAuthorizationService.class,
    AdminExerciseController.class
})
class AdminExerciseControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private StandardExerciseService standardExerciseService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private JwtToAuthenticatedUserConverter jwtToAuthenticatedUserConverter;

    @Test
    void enforcesAuthenticationAndPlatformAdminAuthorizationOnAdminExerciseEndpoints()
            throws Exception {
        mockMvc.perform(
                        post("/api/v1/admin/exercises")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Supino Reto\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", Matchers.startsWith("Bearer")))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(get("/api/v1/admin/exercises"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", Matchers.startsWith("Bearer")))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(get("/api/v1/admin/exercises/{id}", UUID.randomUUID()))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", Matchers.startsWith("Bearer")))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(
                        put("/api/v1/admin/exercises/{id}", UUID.randomUUID())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Atualizado\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", Matchers.startsWith("Bearer")))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(
                        patch("/api/v1/admin/exercises/{id}/video", UUID.randomUUID())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"videoUrl\":\"https://youtu.be/rT7DgCr-3pg\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", Matchers.startsWith("Bearer")))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        Authentication professionalAuth = academyAuth(MembershipRole.PROFESSIONAL);
        Authentication studentAuth = academyAuth(MembershipRole.STUDENT);

        for (Authentication nonAdmin : List.of(professionalAuth, studentAuth)) {
            mockMvc.perform(
                            post("/api/v1/admin/exercises")
                                    .with(authentication(nonAdmin))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"name\":\"Supino Reto\"}"))
                    .andExpect(status().isForbidden())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.status").value(403))
                    .andExpect(jsonPath("$.title").value("Acesso negado"));

            mockMvc.perform(get("/api/v1/admin/exercises").with(authentication(nonAdmin)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            get("/api/v1/admin/exercises/{id}", UUID.randomUUID())
                                    .with(authentication(nonAdmin)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            put("/api/v1/admin/exercises/{id}", UUID.randomUUID())
                                    .with(authentication(nonAdmin))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"name\":\"Atualizado\"}"))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            patch("/api/v1/admin/exercises/{id}/video", UUID.randomUUID())
                                    .with(authentication(nonAdmin))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"videoUrl\":\"https://youtu.be/rT7DgCr-3pg\"}"))
                    .andExpect(status().isForbidden());
        }

        verifyNoInteractions(standardExerciseService);
    }

    @Test
    void handlesCrudRequestsValidationAndDomainErrorsAsPlatformAdmin() throws Exception {
        Authentication adminAuth = platformAdminAuth();
        UUID exerciseId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        Instant now = Instant.parse("2026-12-13T10:30:00Z");

        StandardExerciseResponse response =
                new StandardExerciseResponse(
                        exerciseId,
                        "Supino Inclinado",
                        MuscleGroup.CHEST,
                        Equipment.DUMBBELL,
                        "Banco a 30 graus.",
                        "https://www.youtube.com/embed/abc123",
                        true,
                        now,
                        now,
                        null);
        when(standardExerciseService.create(any(SaveStandardExerciseCommand.class)))
                .thenReturn(response);

        mockMvc.perform(
                        post("/api/v1/admin/exercises")
                                .with(authentication(adminAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "name": "  Supino Inclinado  ",
                                          "muscleGroup": "CHEST",
                                          "equipment": "DUMBBELL",
                                          "description": "Banco a 30 graus.",
                                          "videoUrl": "https://www.youtube.com/embed/abc123"
                                        }
                                        """))
                .andExpect(status().isCreated())
                .andExpect(
                        header().string(
                                        "Location",
                                        Matchers.endsWith("/api/v1/admin/exercises/" + exerciseId)))
                .andExpect(jsonPath("$.id").value(exerciseId.toString()))
                .andExpect(jsonPath("$.name").value("Supino Inclinado"))
                .andExpect(jsonPath("$.muscleGroup").value("CHEST"))
                .andExpect(jsonPath("$.equipment").value("DUMBBELL"))
                .andExpect(jsonPath("$.active").value(true));

        String longName = "N".repeat(121);
        String longDescription = "D".repeat(1001);
        String longVideoUrl = "https://youtube.com/" + "v".repeat(481);
        MvcResult maxLengthValidation =
                mockMvc.perform(
                                post("/api/v1/admin/exercises")
                                        .with(authentication(adminAuth))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"name\":\""
                                                        + longName
                                                        + "\",\"description\":\""
                                                        + longDescription
                                                        + "\",\"videoUrl\":\""
                                                        + longVideoUrl
                                                        + "\"}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(
                                content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                        .andExpect(jsonPath("$.status").value(400))
                        .andExpect(jsonPath("$.errors.length()").value(3))
                        .andExpect(jsonPath("$.errors[0].field").value("description"))
                        .andExpect(jsonPath("$.errors[1].field").value("name"))
                        .andExpect(jsonPath("$.errors[2].field").value("videoUrl"))
                        .andReturn();
        assertThat(maxLengthValidation.getResponse().getContentAsString())
                .doesNotContain("rejectedValue")
                .doesNotContain(longName)
                .doesNotContain(longDescription)
                .doesNotContain(longVideoUrl);

        mockMvc.perform(
                        post("/api/v1/admin/exercises")
                                .with(authentication(adminAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors[0].field").value("name"));

        mockMvc.perform(
                        post("/api/v1/admin/exercises")
                                .with(authentication(adminAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Supino\",\"muscleGroup\":\"INVALID\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        when(standardExerciseService.create(any(SaveStandardExerciseCommand.class)))
                .thenThrow(new ConflictException("Já existe um exercício padrão com este nome."));
        mockMvc.perform(
                        post("/api/v1/admin/exercises")
                                .with(authentication(adminAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Supino Reto\"}"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409));

        when(standardExerciseService.create(any(SaveStandardExerciseCommand.class)))
                .thenThrow(
                        new BusinessRuleException(
                                "URL do vídeo demonstrativo deve usar HTTPS válido."));
        mockMvc.perform(
                        post("/api/v1/admin/exercises")
                                .with(authentication(adminAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"Supino\",\"videoUrl\":\"http://youtube.com/1\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(422));

        when(standardExerciseService.list(true)).thenReturn(List.of(response));
        mockMvc.perform(
                        get("/api/v1/admin/exercises")
                                .param("active", "true")
                                .with(authentication(adminAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(exerciseId.toString()));

        when(standardExerciseService.getById(exerciseId)).thenReturn(response);
        mockMvc.perform(
                        get("/api/v1/admin/exercises/{id}", exerciseId)
                                .with(authentication(adminAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Supino Inclinado"));

        mockMvc.perform(
                        get("/api/v1/admin/exercises/not-a-uuid")
                                .with(authentication(adminAuth)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        UUID missingId = UUID.fromString("99999999-9999-9999-9999-999999999999");
        when(standardExerciseService.getById(missingId))
                .thenThrow(new ResourceNotFoundException("Exercício padrão não encontrado."));
        mockMvc.perform(
                        get("/api/v1/admin/exercises/{id}", missingId)
                                .with(authentication(adminAuth)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        StandardExerciseResponse updated =
                new StandardExerciseResponse(
                        exerciseId,
                        "Supino Declinado",
                        MuscleGroup.CHEST,
                        Equipment.BARBELL,
                        null,
                        null,
                        true,
                        now,
                        now,
                        null);
        when(standardExerciseService.update(eq(exerciseId), any(SaveStandardExerciseCommand.class)))
                .thenReturn(updated);
        mockMvc.perform(
                        put("/api/v1/admin/exercises/{id}", exerciseId)
                                .with(authentication(adminAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "name": "Supino Declinado",
                                          "muscleGroup": "CHEST",
                                          "equipment": "BARBELL"
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Supino Declinado"));

        verify(standardExerciseService).list(true);
        verify(standardExerciseService).getById(exerciseId);
        verify(standardExerciseService).update(eq(exerciseId), any(SaveStandardExerciseCommand.class));

        StandardExerciseResponse minimalCreated =
                new StandardExerciseResponse(
                        exerciseId, "Prancha Lateral", null, null, null, null, true, now, now, null);
        doReturn(minimalCreated)
                .when(standardExerciseService)
                .create(new SaveStandardExerciseCommand("Prancha Lateral", null, null, null, null));
        mockMvc.perform(
                        post("/api/v1/admin/exercises")
                                .with(authentication(adminAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Prancha Lateral\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Prancha Lateral"))
                .andExpect(jsonPath("$.muscleGroup").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.equipment").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.description").value(Matchers.nullValue()));

        StandardExerciseResponse clearedUpdated =
                new StandardExerciseResponse(
                        exerciseId, "Prancha Lateral", null, null, null, null, true, now, now, null);
        doReturn(clearedUpdated)
                .when(standardExerciseService)
                .update(
                        exerciseId,
                        new SaveStandardExerciseCommand("Prancha Lateral", null, null, null, null));
        mockMvc.perform(
                        put("/api/v1/admin/exercises/{id}", exerciseId)
                                .with(authentication(adminAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "name": "Prancha Lateral",
                                          "muscleGroup": null,
                                          "equipment": null,
                                          "description": "   "
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.muscleGroup").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.equipment").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.description").value(Matchers.nullValue()));

        for (String payloadWithControlChars :
                List.of(
                        "{\"name\":\"Supino\\nReto\"}",
                        "{\"name\":\"Crucifixo\",\"description\":\"Texto\\u0000\"}")) {
            doThrow(new BusinessRuleException("Conteúdo contém caracteres de controle inválidos."))
                    .when(standardExerciseService)
                    .create(any(SaveStandardExerciseCommand.class));
            mockMvc.perform(
                            post("/api/v1/admin/exercises")
                                    .with(authentication(adminAuth))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(payloadWithControlChars))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(
                            content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.status").value(422));
        }
    }

    @Test
    void updatesAndClearsVideoUrlAndMapsValidationAndDomainErrorsOnPatchVideo() throws Exception {
        Authentication adminAuth = platformAdminAuth();
        UUID exerciseId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        Instant now = Instant.parse("2026-12-13T11:00:00Z");

        StandardExerciseResponse withVideo =
                new StandardExerciseResponse(
                        exerciseId,
                        "Supino Reto",
                        MuscleGroup.CHEST,
                        Equipment.BARBELL,
                        "Descrição",
                        "https://www.youtube.com/embed/rT7DgCr-3pg",
                        true,
                        now,
                        now,
                        null);
        when(standardExerciseService.updateVideo(
                        exerciseId,
                        new UpdateExerciseVideoCommand("https://youtu.be/rT7DgCr-3pg")))
                .thenReturn(withVideo);

        mockMvc.perform(
                        patch("/api/v1/admin/exercises/{id}/video", exerciseId)
                                .with(authentication(adminAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"videoUrl\":\"  https://youtu.be/rT7DgCr-3pg  \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.videoUrl").value("https://www.youtube.com/embed/rT7DgCr-3pg"));

        StandardExerciseResponse clearedVideo =
                new StandardExerciseResponse(
                        exerciseId,
                        "Supino Reto",
                        MuscleGroup.CHEST,
                        Equipment.BARBELL,
                        "Descrição",
                        null,
                        true,
                        now,
                        now,
                        null);
        when(standardExerciseService.updateVideo(exerciseId, new UpdateExerciseVideoCommand(null)))
                .thenReturn(clearedVideo);
        for (String clearPayload : List.of("{\"videoUrl\":\"   \"}", "{\"videoUrl\":null}")) {
            mockMvc.perform(
                            patch("/api/v1/admin/exercises/{id}/video", exerciseId)
                                    .with(authentication(adminAuth))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(clearPayload))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.videoUrl").value(Matchers.nullValue()));
        }

        String longVideoUrl = "https://www.youtube.com/embed/" + "a".repeat(480);
        MvcResult maxLenResult =
                mockMvc.perform(
                                patch("/api/v1/admin/exercises/{id}/video", exerciseId)
                                        .with(authentication(adminAuth))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"videoUrl\":\"" + longVideoUrl + "\"}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(
                                content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                        .andExpect(jsonPath("$.status").value(400))
                        .andExpect(jsonPath("$.errors.length()").value(1))
                        .andExpect(jsonPath("$.errors[0].field").value("videoUrl"))
                        .andReturn();
        assertThat(maxLenResult.getResponse().getContentAsString())
                .doesNotContain("rejectedValue")
                .doesNotContain(longVideoUrl);

        mockMvc.perform(
                        patch("/api/v1/admin/exercises/not-a-uuid/video")
                                .with(authentication(adminAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"videoUrl\":null}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        doThrow(
                        new BusinessRuleException(
                                "URL do vídeo demonstrativo deve apontar para um vídeo válido do YouTube ou Vimeo."))
                .when(standardExerciseService)
                .updateVideo(
                        exerciseId,
                        new UpdateExerciseVideoCommand("https://evil.com/embed/rT7DgCr-3pg"));
        mockMvc.perform(
                        patch("/api/v1/admin/exercises/{id}/video", exerciseId)
                                .with(authentication(adminAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"videoUrl\":\"https://evil.com/embed/rT7DgCr-3pg\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(422));

        UUID missingId = UUID.fromString("99999999-9999-9999-9999-999999999999");
        doThrow(new ResourceNotFoundException("Exercício padrão não encontrado."))
                .when(standardExerciseService)
                .updateVideo(missingId, new UpdateExerciseVideoCommand(null));
        mockMvc.perform(
                        patch("/api/v1/admin/exercises/{id}/video", missingId)
                                .with(authentication(adminAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"videoUrl\":null}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void deactivatesAndReactivatesStandardExercisesEnforcingPlatformAdminRole() throws Exception {
        Authentication adminAuth = platformAdminAuth();
        Authentication profAuth = academyAuth(MembershipRole.PROFESSIONAL);
        Authentication studentAuth = academyAuth(MembershipRole.STUDENT);
        UUID exerciseId = UUID.fromString("10000000-0000-4000-8000-000000000001");

        for (String action : List.of("deactivate", "reactivate")) {
            mockMvc.perform(patch("/api/v1/admin/exercises/{id}/" + action, exerciseId))
                    .andExpect(status().isUnauthorized());

            for (Authentication forbiddenAuth : List.of(profAuth, studentAuth)) {
                mockMvc.perform(
                                patch("/api/v1/admin/exercises/{id}/" + action, exerciseId)
                                        .with(authentication(forbiddenAuth)))
                        .andExpect(status().isForbidden());
            }

            mockMvc.perform(
                            patch("/api/v1/admin/exercises/not-a-uuid/" + action)
                                    .with(authentication(adminAuth)))
                    .andExpect(status().isBadRequest())
                    .andExpect(
                            content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        }

        verifyNoInteractions(standardExerciseService);

        Instant now = Instant.parse("2026-12-13T12:30:00Z");
        doReturn(
                        new StandardExerciseResponse(
                                exerciseId,
                                "Supino Reto com Barra",
                                MuscleGroup.CHEST,
                                Equipment.BARBELL,
                                "Execução.",
                                null,
                                false,
                                now.minusSeconds(60),
                                now,
                                now))
                .when(standardExerciseService)
                .deactivate(exerciseId);
        mockMvc.perform(
                        patch("/api/v1/admin/exercises/{id}/deactivate", exerciseId)
                                .with(authentication(adminAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(exerciseId.toString()))
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.deactivatedAt").isNotEmpty());

        doReturn(
                        new StandardExerciseResponse(
                                exerciseId,
                                "Supino Reto com Barra",
                                MuscleGroup.CHEST,
                                Equipment.BARBELL,
                                "Execução.",
                                null,
                                true,
                                now.minusSeconds(60),
                                now.plusSeconds(30),
                                null))
                .when(standardExerciseService)
                .reactivate(exerciseId);
        mockMvc.perform(
                        patch("/api/v1/admin/exercises/{id}/reactivate", exerciseId)
                                .with(authentication(adminAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(exerciseId.toString()))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.deactivatedAt").value(Matchers.nullValue()));

        UUID missingId = UUID.fromString("99999999-9999-9999-9999-999999999999");
        doThrow(new ResourceNotFoundException("Exercício padrão não encontrado."))
                .when(standardExerciseService)
                .deactivate(missingId);
        doThrow(new ResourceNotFoundException("Exercício padrão não encontrado."))
                .when(standardExerciseService)
                .reactivate(missingId);
        for (String action : List.of("deactivate", "reactivate")) {
            mockMvc.perform(
                            patch("/api/v1/admin/exercises/{id}/" + action, missingId)
                                    .with(authentication(adminAuth)))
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

    private static Authentication academyAuth(MembershipRole role) {
        Academy academy = Academy.create("Academia Local");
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
}
