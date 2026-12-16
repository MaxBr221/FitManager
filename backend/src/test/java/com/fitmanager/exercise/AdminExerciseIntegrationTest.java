package com.fitmanager.exercise;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitmanager.academy.Academy;
import com.fitmanager.academy.AcademyRepository;
import com.fitmanager.common.exception.ConflictException;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserRepository;
import com.fitmanager.support.IntegrationTest;
import com.fitmanager.support.TestDatabaseCleaner;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.flywaydb.core.Flyway;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@IntegrationTest
class AdminExerciseIntegrationTest {

    private static final UUID SEEDED_SUPINO_RETO_ID =
            UUID.fromString("10000000-0000-4000-8000-000000000001");

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    private Flyway flyway;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ExerciseRepository exerciseRepository;

    @Autowired
    private AcademyRepository academyRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserAcademyMembershipRepository membershipRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private StandardExerciseService standardExerciseService;

    @BeforeEach
    @AfterEach
    void cleanDatabasePreservingSeededStandardLibrary() {
        TestDatabaseCleaner.cleanPreservingSeededStandardLibrary(jdbcTemplate);
    }

    @Test
    void seedsStandardExerciseLibraryInFlywayV11VisibleAcrossAcademies() {
        assertThat(flyway.info().applied())
                .extracting(m -> m.getVersion().getVersion())
                .contains("10", "11");

        List<Exercise> seeded = exerciseRepository.findAllGlobal();
        assertThat(seeded).hasSize(28);
        assertThat(seeded)
                .allSatisfy(
                        exercise -> {
                            assertThat(exercise.isGlobal()).isTrue();
                            assertThat(exercise.isActive()).isTrue();
                            assertThat(exercise.getDescription()).isNotBlank();
                            assertThat(exercise.getVideoUrl()).isNull();
                        });

        Academy academyA = academyRepository.saveAndFlush(Academy.create("Academia Alpha"));
        Academy academyB = academyRepository.saveAndFlush(Academy.create("Academia Beta"));

        assertThat(exerciseRepository.findReadableById(SEEDED_SUPINO_RETO_ID, academyA.getId()))
                .isPresent();
        assertThat(exerciseRepository.findReadableById(SEEDED_SUPINO_RETO_ID, academyB.getId()))
                .isPresent();
        assertThat(exerciseRepository.findAllVisibleByAcademyId(academyA.getId())).hasSize(28);
        assertThat(exerciseRepository.findAllVisibleByAcademyId(academyB.getId())).hasSize(28);
    }

    @Test
    void managesStandardExercisesEndToEndAndProtectsIsolationAndRoles() throws Exception {
        String adminPassword = "AdminPassword!2026";
        String memberPassword = "MemberPassword!2026";

        userRepository.saveAndFlush(
                User.createActive(
                        "Admin Global",
                        "admin.exe@fitmanager.com",
                        passwordEncoder.encode(adminPassword),
                        true));
        Academy academy = academyRepository.saveAndFlush(Academy.create("Academia Delta"));
        User professional =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Carla Prof",
                                "carla.exe@fitmanager.com",
                                passwordEncoder.encode(memberPassword),
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(professional, academy, MembershipRole.PROFESSIONAL));

        User student =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Pedro Aluno",
                                "pedro.exe@fitmanager.com",
                                passwordEncoder.encode(memberPassword),
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(student, academy, MembershipRole.STUDENT));

        Exercise customAcademyExercise =
                exerciseRepository.saveAndFlush(
                        Exercise.createCustom(
                                academy.getId(),
                                "Supino Personalizado Delta",
                                MuscleGroup.CHEST,
                                Equipment.MACHINE,
                                "Exclusivo da Academia Delta.",
                                null,
                                Instant.parse("2026-12-13T09:00:00Z")));

        String adminToken = loginAndExtractToken("admin.exe@fitmanager.com", adminPassword);
        String profToken = loginAndExtractToken("carla.exe@fitmanager.com", memberPassword);
        String studentToken = loginAndExtractToken("pedro.exe@fitmanager.com", memberPassword);

        // Anônimo (401) e papéis de academia (403)
        mockMvc.perform(get("/api/v1/admin/exercises")).andExpect(status().isUnauthorized());
        mockMvc.perform(
                        post("/api/v1/admin/exercises")
                                .header("Authorization", "Bearer " + profToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Novo Exercício\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/admin/exercises")
                                .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());

        // Criação de novo exercício padrão
        MvcResult createdResult =
                mockMvc.perform(
                                post("/api/v1/admin/exercises")
                                        .header("Authorization", "Bearer " + adminToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {
                                                  "name": "  Supino Reto com Halteres  ",
                                                  "muscleGroup": "CHEST",
                                                  "equipment": "DUMBBELL",
                                                  "description": "Execução alternada ou simultânea."
                                                }
                                                """))
                        .andExpect(status().isCreated())
                        .andExpect(
                                header().string(
                                                "Location",
                                                Matchers.containsString("/api/v1/admin/exercises/")))
                        .andExpect(jsonPath("$.name").value("Supino Reto com Halteres"))
                        .andExpect(jsonPath("$.muscleGroup").value("CHEST"))
                        .andExpect(jsonPath("$.equipment").value("DUMBBELL"))
                        .andExpect(jsonPath("$.active").value(true))
                        .andReturn();

        UUID createdId =
                UUID.fromString(
                        objectMapper
                                .readTree(createdResult.getResponse().getContentAsString())
                                .get("id")
                                .asText());

        // Conflito 409 contra item já semeado na V11 (case-insensitive)
        mockMvc.perform(
                        post("/api/v1/admin/exercises")
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"  supino reto com barra  \"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        Exercise inactiveGlobalExercise =
                Exercise.createGlobal(
                        "Exercício Padrão Inativo Teste",
                        MuscleGroup.OTHER,
                        Equipment.OTHER,
                        "Inativo para filtro",
                        null,
                        Instant.parse("2026-12-13T09:00:00Z"));
        inactiveGlobalExercise.deactivate(Instant.parse("2026-12-13T09:30:00Z"));
        exerciseRepository.saveAndFlush(inactiveGlobalExercise);

        // Listagem retorna apenas globais (28 da V11 + 1 criado ativo + 1 inativo = 30; nunca o personalizado)
        mockMvc.perform(
                        get("/api/v1/admin/exercises")
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(30))
                .andExpect(
                        jsonPath(
                                "$[?(@.id == '" + customAcademyExercise.getId() + "')]")
                                .isEmpty());

        mockMvc.perform(
                        get("/api/v1/admin/exercises")
                                .param("active", "true")
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(29))
                .andExpect(
                        jsonPath(
                                "$[?(@.id == '" + inactiveGlobalExercise.getId() + "')]")
                                .isEmpty());

        mockMvc.perform(
                        get("/api/v1/admin/exercises")
                                .param("active", "false")
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(inactiveGlobalExercise.getId().toString()))
                .andExpect(jsonPath("$[0].active").value(false));

        // Consulta e atualização de exercício padrão
        mockMvc.perform(
                        get("/api/v1/admin/exercises/{id}", createdId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Supino Reto com Halteres"));

        mockMvc.perform(
                        put("/api/v1/admin/exercises/{id}", createdId)
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "name": "Supino Plano com Halteres",
                                          "muscleGroup": "CHEST",
                                          "equipment": "DUMBBELL",
                                          "description": "Descrição revisada"
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Supino Plano com Halteres"))
                .andExpect(jsonPath("$.description").value("Descrição revisada"));

        // Colisão 409 ao tentar renomear para outro item global
        mockMvc.perform(
                        put("/api/v1/admin/exercises/{id}", createdId)
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"SUPINO RETO COM BARRA\"}"))
                .andExpect(status().isConflict());

        // Isolamento ADR-0001 §4: Administrador da Plataforma recebe 404 para exercício privado de academia
        mockMvc.perform(
                        get("/api/v1/admin/exercises/{id}", customAcademyExercise.getId())
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        put("/api/v1/admin/exercises/{id}", customAcademyExercise.getId())
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Tentativa Inválida\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void createsMinimalStandardExerciseAndClearsOptionalFieldsOnUpdate() throws Exception {
        String adminToken = createAdminAndLogin("admin.fields@fitmanager.com");

        MvcResult minimalCreate =
                mockMvc.perform(
                                post("/api/v1/admin/exercises")
                                        .header("Authorization", "Bearer " + adminToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"  Barra Fixa Pronada  \"}"))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.name").value("Barra Fixa Pronada"))
                        .andExpect(jsonPath("$.muscleGroup").value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.equipment").value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.description").value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.videoUrl").value(Matchers.nullValue()))
                        .andReturn();

        UUID minimalId =
                UUID.fromString(
                        objectMapper
                                .readTree(minimalCreate.getResponse().getContentAsString())
                                .get("id")
                                .asText());

        mockMvc.perform(
                        put("/api/v1/admin/exercises/{id}", minimalId)
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "name": "Barra Fixa Pronada",
                                          "muscleGroup": "BACK",
                                          "equipment": "BODYWEIGHT",
                                          "description": "Pegada aberta.\\nSubida controlada."
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.muscleGroup").value("BACK"))
                .andExpect(jsonPath("$.equipment").value("BODYWEIGHT"))
                .andExpect(jsonPath("$.description").value("Pegada aberta.\nSubida controlada."));

        mockMvc.perform(
                        put("/api/v1/admin/exercises/{id}", minimalId)
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "name": "Barra Fixa Pronada",
                                          "muscleGroup": null,
                                          "equipment": null,
                                          "description": "   "
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.muscleGroup").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.equipment").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.description").value(Matchers.nullValue()));

        mockMvc.perform(
                        get("/api/v1/admin/exercises/{id}", minimalId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.muscleGroup").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.equipment").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.description").value(Matchers.nullValue()));
    }

    @Test
    void rejectsControlCharactersWithoutInternalErrorsAndPreservesMultilineDescription()
            throws Exception {
        String adminToken = createAdminAndLogin("admin.chars@fitmanager.com");

        mockMvc.perform(
                        post("/api/v1/admin/exercises")
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"\\u0000\"}"))
                .andExpect(status().isBadRequest());

        for (String invalidPayload :
                List.of(
                        "{\"name\":\"\\nSupino\"}",
                        "{\"name\":\"Supino\\nQuebrado\"}",
                        "{\"name\":\"Supino\\u0000\"}",
                        "{\"name\":\"Crucifixo Teste\",\"description\":\"\\u0000\"}",
                        "{\"name\":\"Crucifixo Teste\",\"description\":\"Texto\\u0000\"}")) {
            mockMvc.perform(
                            post("/api/v1/admin/exercises")
                                    .header("Authorization", "Bearer " + adminToken)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(invalidPayload))
                    .andExpect(status().isUnprocessableEntity());
        }

        mockMvc.perform(
                        post("/api/v1/admin/exercises")
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "name": "Crucifixo Reto",
                                          "description": "Abertura controlada.\\nPausa breve."
                                        }
                                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.description").value("Abertura controlada.\nPausa breve."));
    }

    @Test
    void translatesConcurrentCreateAndRenameUniqueViolationsToConflict() throws Exception {
        StandardExerciseResponse firstSeededTarget =
                standardExerciseService.create(
                        new SaveStandardExerciseCommand(
                                "Supino Alvo Rename A", MuscleGroup.CHEST, Equipment.BARBELL, null, null));
        StandardExerciseResponse secondSeededTarget =
                standardExerciseService.create(
                        new SaveStandardExerciseCommand(
                                "Supino Alvo Rename B", MuscleGroup.CHEST, Equipment.BARBELL, null, null));

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            CyclicBarrier createBarrier = new CyclicBarrier(2);
            Callable<Object> concurrentCreate =
                    () -> {
                        createBarrier.await(5, TimeUnit.SECONDS);
                        try {
                            return standardExerciseService.create(
                                    new SaveStandardExerciseCommand(
                                            "Supino Concorrente Postgres",
                                            MuscleGroup.CHEST,
                                            Equipment.BARBELL,
                                            null,
                                            null));
                        } catch (ConflictException ex) {
                            return ex;
                        }
                    };
            List<Future<Object>> createResults =
                    executor.invokeAll(List.of(concurrentCreate, concurrentCreate));
            List<Object> createOutcome =
                    List.of(
                            createResults.get(0).get(10, TimeUnit.SECONDS),
                            createResults.get(1).get(10, TimeUnit.SECONDS));
            assertThat(createOutcome)
                    .hasSize(2)
                    .hasAtLeastOneElementOfType(StandardExerciseResponse.class)
                    .hasAtLeastOneElementOfType(ConflictException.class);

            CyclicBarrier renameBarrier = new CyclicBarrier(2);
            Callable<Object> renameFirst = () -> executeConcurrentRename(renameBarrier, firstSeededTarget.id());
            Callable<Object> renameSecond = () -> executeConcurrentRename(renameBarrier, secondSeededTarget.id());
            List<Future<Object>> renameResults =
                    executor.invokeAll(List.of(renameFirst, renameSecond));
            List<Object> renameOutcome =
                    List.of(
                            renameResults.get(0).get(10, TimeUnit.SECONDS),
                            renameResults.get(1).get(10, TimeUnit.SECONDS));
            assertThat(renameOutcome)
                    .hasSize(2)
                    .hasAtLeastOneElementOfType(StandardExerciseResponse.class)
                    .hasAtLeastOneElementOfType(ConflictException.class);
        } finally {
            executor.shutdownNow();
        }
    }

    private Object executeConcurrentRename(CyclicBarrier barrier, UUID targetId) throws Exception {
        barrier.await(5, TimeUnit.SECONDS);
        try {
            return standardExerciseService.update(
                    targetId,
                    new SaveStandardExerciseCommand(
                            "Supino Rename Concorrente",
                            MuscleGroup.CHEST,
                            Equipment.BARBELL,
                            null,
                            null));
        } catch (ConflictException ex) {
            return ex;
        }
    }

    @Test
    void storesCanonicalTrustedVideoUrlsUpdatesViaPatchAndRejectsUntrustedUrlsInPostgres()
            throws Exception {
        String adminToken = createAdminAndLogin("admin.video@fitmanager.com");

        Academy academy = academyRepository.saveAndFlush(Academy.create("Academia Video"));
        User professional =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Prof Video",
                                "prof.video@fitmanager.com",
                                passwordEncoder.encode("MemberPassword!2026"),
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(professional, academy, MembershipRole.PROFESSIONAL));
        String profToken = loginAndExtractToken("prof.video@fitmanager.com", "MemberPassword!2026");

        Exercise customAcademyExercise =
                exerciseRepository.saveAndFlush(
                        Exercise.createCustom(
                                academy.getId(),
                                "Personalizado Video",
                                MuscleGroup.CHEST,
                                Equipment.BARBELL,
                                null,
                                null,
                                Instant.parse("2026-12-13T10:00:00Z")));

        MvcResult created =
                mockMvc.perform(
                                post("/api/v1/admin/exercises")
                                        .header("Authorization", "Bearer " + adminToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {
                                                  "name": "Supino Vídeo YouTube",
                                                  "muscleGroup": "CHEST",
                                                  "equipment": "BARBELL",
                                                  "description": "Execução controlada.",
                                                  "videoUrl": "  https://youtu.be/rT7DgCr-3pg?si=tracking123  "
                                                }
                                                """))
                        .andExpect(status().isCreated())
                        .andExpect(
                                jsonPath("$.videoUrl")
                                        .value("https://www.youtube.com/embed/rT7DgCr-3pg"))
                        .andReturn();

        UUID exerciseId =
                UUID.fromString(
                        objectMapper
                                .readTree(created.getResponse().getContentAsString())
                                .get("id")
                                .asText());

        mockMvc.perform(
                        patch("/api/v1/admin/exercises/{id}/video", exerciseId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"videoUrl\":\"https://vimeo.com/123456789\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(
                        patch("/api/v1/admin/exercises/{id}/video", exerciseId)
                                .header("Authorization", "Bearer " + profToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"videoUrl\":\"https://vimeo.com/123456789\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(
                        patch("/api/v1/admin/exercises/{id}/video", exerciseId)
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"videoUrl\":\"https://vimeo.com/123456789?share=copy\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Supino Vídeo YouTube"))
                .andExpect(jsonPath("$.muscleGroup").value("CHEST"))
                .andExpect(jsonPath("$.equipment").value("BARBELL"))
                .andExpect(jsonPath("$.description").value("Execução controlada."))
                .andExpect(jsonPath("$.videoUrl").value("https://player.vimeo.com/video/123456789"));

        for (String invalidPayload :
                List.of(
                        "{\"videoUrl\":\"http://youtube.com/watch?v=rT7DgCr-3pg\"}",
                        "{\"videoUrl\":\"https://evil.com/embed/rT7DgCr-3pg\"}",
                        "{\"videoUrl\":\"https://www.youtube.com/channel/UC123456\"}",
                        "{\"videoUrl\":\"https://youtu.be/rT7DgCr-3pg\\n\"}",
                        "{\"videoUrl\":\"\\n\"}",
                        "{\"videoUrl\":\"  \\t  \"}",
                        "{\"videoUrl\":\"\\u0000\"}")) {
            mockMvc.perform(
                            patch("/api/v1/admin/exercises/{id}/video", exerciseId)
                                    .header("Authorization", "Bearer " + adminToken)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(invalidPayload))
                    .andExpect(status().isUnprocessableEntity());
        }

        mockMvc.perform(
                        patch("/api/v1/admin/exercises/{id}/video", exerciseId)
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"videoUrl\":null}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.videoUrl").value(Matchers.nullValue()));

        mockMvc.perform(
                        get("/api/v1/admin/exercises/{id}", exerciseId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.videoUrl").value(Matchers.nullValue()));

        mockMvc.perform(
                        patch("/api/v1/admin/exercises/{id}/video", customAcademyExercise.getId())
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"videoUrl\":\"https://youtu.be/rT7DgCr-3pg\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void deactivatesAndReactivatesStandardExerciseIdempotentlyPreservingHistoryAndProtectingCustom()
            throws Exception {
        String adminToken = createAdminAndLogin("admin.lifecycle@fitmanager.com");
        String memberPassword = "MemberLifecycle!2026";
        Academy academy = academyRepository.saveAndFlush(Academy.create("Academia Admin Life"));
        User prof =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Prof Life",
                                "prof.life@fitmanager.com",
                                passwordEncoder.encode(memberPassword),
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(prof, academy, MembershipRole.PROFESSIONAL));
        String profToken = loginAndExtractToken("prof.life@fitmanager.com", memberPassword);

        Exercise customAcademyExercise =
                exerciseRepository.saveAndFlush(
                        Exercise.createCustom(
                                academy.getId(),
                                "Personalizado Isolado Admin",
                                MuscleGroup.CHEST,
                                Equipment.MACHINE,
                                null,
                                null,
                                Instant.parse("2026-12-13T12:00:00Z")));

        MvcResult created =
                mockMvc.perform(
                                post("/api/v1/admin/exercises")
                                        .header("Authorization", "Bearer " + adminToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"Desenvolvimento Padrão Ciclo\"}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        UUID standardId =
                UUID.fromString(
                        objectMapper
                                .readTree(created.getResponse().getContentAsString())
                                .get("id")
                                .asText());

        // Anônimo 401 e Profissional 403
        for (String action : List.of("deactivate", "reactivate")) {
            mockMvc.perform(patch("/api/v1/admin/exercises/{id}/" + action, standardId))
                    .andExpect(status().isUnauthorized());
            mockMvc.perform(
                            patch("/api/v1/admin/exercises/{id}/" + action, standardId)
                                    .header("Authorization", "Bearer " + profToken))
                    .andExpect(status().isForbidden());
        }

        // Desativação lógica -> 200, oculto de ?active=true e catálogo da academia, preservado em ?active=false e GET /{id}
        MvcResult deactivated =
                mockMvc.perform(
                                patch("/api/v1/admin/exercises/{id}/deactivate", standardId)
                                        .header("Authorization", "Bearer " + adminToken))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.id").value(standardId.toString()))
                        .andExpect(jsonPath("$.active").value(false))
                        .andExpect(jsonPath("$.deactivatedAt").isNotEmpty())
                        .andReturn();
        String firstDeactivatedAt =
                objectMapper
                        .readTree(deactivated.getResponse().getContentAsString())
                        .get("deactivatedAt")
                        .asText();

        mockMvc.perform(
                        get("/api/v1/admin/exercises")
                                .param("active", "true")
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + standardId + "')]").isEmpty());

        mockMvc.perform(
                        get("/api/v1/admin/exercises")
                                .param("active", "false")
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + standardId + "')]").isNotEmpty());

        mockMvc.perform(
                        get("/api/v1/exercises")
                                .param("q", "Desenvolvimento Padrão Ciclo")
                                .header("Authorization", "Bearer " + profToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        MvcResult historicalRead =
                mockMvc.perform(
                                get("/api/v1/exercises/{id}", standardId)
                                        .header("Authorization", "Bearer " + profToken))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.active").value(false))
                        .andExpect(jsonPath("$.deactivatedAt").isNotEmpty())
                        .andReturn();
        String persistedDeactivatedAt =
                objectMapper
                        .readTree(historicalRead.getResponse().getContentAsString())
                        .get("deactivatedAt")
                        .asText();
        String persistedUpdatedAtOnDeactivate =
                objectMapper
                        .readTree(historicalRead.getResponse().getContentAsString())
                        .get("updatedAt")
                        .asText();
        assertThat(Instant.parse(persistedDeactivatedAt))
                .isCloseTo(Instant.parse(firstDeactivatedAt), within(1, ChronoUnit.MICROS));

        // Reserva de unicidade global mesmo enquanto inativo (409)
        mockMvc.perform(
                        post("/api/v1/admin/exercises")
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"desenvolvimento padrão ciclo\"}"))
                .andExpect(status().isConflict());

        // Idempotência preservando deactivatedAt e updatedAt originais no banco
        mockMvc.perform(
                        patch("/api/v1/admin/exercises/{id}/deactivate", standardId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.deactivatedAt").value(persistedDeactivatedAt))
                .andExpect(jsonPath("$.updatedAt").value(persistedUpdatedAtOnDeactivate));

        // Reativação -> 200, reaparece em ?active=true e catálogo da academia; segunda chamada idempotente
        mockMvc.perform(
                        patch("/api/v1/admin/exercises/{id}/reactivate", standardId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.deactivatedAt").value(Matchers.nullValue()));

        MvcResult reactivatedRead =
                mockMvc.perform(
                                get("/api/v1/admin/exercises/{id}", standardId)
                                        .header("Authorization", "Bearer " + adminToken))
                        .andExpect(status().isOk())
                        .andReturn();
        String persistedReactivatedUpdatedAt =
                objectMapper
                        .readTree(reactivatedRead.getResponse().getContentAsString())
                        .get("updatedAt")
                        .asText();

        mockMvc.perform(
                        patch("/api/v1/admin/exercises/{id}/reactivate", standardId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.deactivatedAt").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.updatedAt").value(persistedReactivatedUpdatedAt));

        mockMvc.perform(
                        get("/api/v1/admin/exercises")
                                .param("active", "true")
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + standardId + "')]").isNotEmpty());

        mockMvc.perform(
                        get("/api/v1/admin/exercises")
                                .param("active", "false")
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + standardId + "')]").isEmpty());

        mockMvc.perform(
                        get("/api/v1/exercises")
                                .param("q", "Desenvolvimento Padrão Ciclo")
                                .header("Authorization", "Bearer " + profToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        // Isolamento ADR-0001 §4: Admin recebe 404 uniforme entre personalizado de academia e ID ausente
        UUID missingId = UUID.fromString("99999999-9999-9999-9999-999999999999");
        for (String action : List.of("deactivate", "reactivate")) {
            MvcResult custom404 =
                    mockMvc.perform(
                                    patch(
                                                    "/api/v1/admin/exercises/{id}/" + action,
                                                    customAcademyExercise.getId())
                                            .header("Authorization", "Bearer " + adminToken))
                            .andExpect(status().isNotFound())
                            .andExpect(
                                    content()
                                            .contentTypeCompatibleWith(
                                                    MediaType.APPLICATION_PROBLEM_JSON))
                            .andExpect(jsonPath("$.status").value(404))
                            .andReturn();
            MvcResult missing404 =
                    mockMvc.perform(
                                    patch("/api/v1/admin/exercises/{id}/" + action, missingId)
                                            .header("Authorization", "Bearer " + adminToken))
                            .andExpect(status().isNotFound())
                            .andExpect(
                                    content()
                                            .contentTypeCompatibleWith(
                                                    MediaType.APPLICATION_PROBLEM_JSON))
                            .andExpect(jsonPath("$.status").value(404))
                            .andReturn();
            assertThat(
                            objectMapper
                                    .readTree(custom404.getResponse().getContentAsString())
                                    .get("detail")
                                    .asText())
                    .isEqualTo(
                            objectMapper
                                    .readTree(missing404.getResponse().getContentAsString())
                                    .get("detail")
                                    .asText());
        }
        assertThat(exerciseRepository.findById(customAcademyExercise.getId()))
                .get()
                .extracting(Exercise::isActive)
                .isEqualTo(true);
    }

    private String createAdminAndLogin(String email) throws Exception {
        String password = "AdminPassword!2026";
        userRepository.saveAndFlush(
                User.createActive(
                        "Admin Global", email, passwordEncoder.encode(password), true));
        return loginAndExtractToken(email, password);
    }

    private String loginAndExtractToken(String email, String password) throws Exception {
        MvcResult loginResult =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"email\":\""
                                                        + email
                                                        + "\",\"password\":\""
                                                        + password
                                                        + "\"}"))
                        .andExpect(status().isOk())
                        .andReturn();
        JsonNode json = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        return json.get("accessToken").asText();
    }
}
