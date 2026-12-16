package com.fitmanager.exercise;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitmanager.academy.Academy;
import com.fitmanager.academy.AcademyRepository;
import com.fitmanager.common.exception.ConflictException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserRepository;
import com.fitmanager.security.SecurityAuthorizationService;
import com.fitmanager.support.IntegrationTest;
import com.fitmanager.support.TestDatabaseCleaner;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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
class ExerciseCustomIntegrationTest {

    private static final UUID SEEDED_SUPINO_RETO_ID =
            UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final Instant FIXED_NOW = Instant.parse("2026-12-13T11:30:00Z");

    private final ObjectMapper objectMapper = new ObjectMapper();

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
    private CustomExerciseService customExerciseService;

    @BeforeEach
    @AfterEach
    void cleanDatabasePreservingSeededStandardLibrary() {
        TestDatabaseCleaner.cleanPreservingSeededStandardLibrary(jdbcTemplate);
    }

    @Test
    void createsSearchesReadsAndUpdatesCustomExercisesIncludingInactiveHistory()
            throws Exception {
        String password = "CustomExercise!2026";
        Academy academyAlpha = academyRepository.saveAndFlush(Academy.create("Academia Alpha"));
        Academy academyBeta = academyRepository.saveAndFlush(Academy.create("Academia Beta"));

        String alphaProfToken =
                createMemberAndLogin(
                        "prof.alpha@fitmanager.com",
                        password,
                        academyAlpha,
                        MembershipRole.PROFESSIONAL);
        String alphaStudentToken =
                createMemberAndLogin(
                        "aluno.alpha@fitmanager.com",
                        password,
                        academyAlpha,
                        MembershipRole.STUDENT);
        String betaProfToken =
                createMemberAndLogin(
                        "prof.beta@fitmanager.com",
                        password,
                        academyBeta,
                        MembershipRole.PROFESSIONAL);

        MvcResult createdResult =
                mockMvc.perform(
                                post("/api/v1/exercises")
                                        .header("Authorization", "Bearer " + alphaProfToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {
                                                  "name": "  Supino Articulado Alpha  ",
                                                  "muscleGroup": "CHEST",
                                                  "equipment": "MACHINE",
                                                  "description": "  Ajustar altura do banco.\\nPausa curta.  ",
                                                  "videoUrl": "  https://youtu.be/rT7DgCr-3pg  "
                                                }
                                                """))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.name").value("Supino Articulado Alpha"))
                        .andExpect(jsonPath("$.muscleGroup").value("CHEST"))
                        .andExpect(jsonPath("$.equipment").value("MACHINE"))
                        .andExpect(
                                jsonPath("$.description")
                                        .value("Ajustar altura do banco.\nPausa curta."))
                        .andExpect(
                                jsonPath("$.videoUrl")
                                        .value("https://www.youtube.com/embed/rT7DgCr-3pg"))
                        .andExpect(jsonPath("$.origin").value("CUSTOM"))
                        .andExpect(jsonPath("$.active").value(true))
                        .andReturn();
        assertThat(createdResult.getResponse().getContentAsString()).doesNotContain("academyId");

        UUID createdId =
                UUID.fromString(
                        objectMapper
                                .readTree(createdResult.getResponse().getContentAsString())
                                .get("id")
                                .asText());
        assertThat(createdResult.getResponse().getHeader("Location"))
                .endsWith("/api/v1/exercises/" + createdId);

        // Visível imediatamente no catálogo (EXE-05) para Aluno e Profissional da Alpha
        mockMvc.perform(
                        get("/api/v1/exercises")
                                .param("origin", "CUSTOM")
                                .header("Authorization", "Bearer " + alphaStudentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(createdId.toString()))
                .andExpect(jsonPath("$.items[0].origin").value("CUSTOM"));

        mockMvc.perform(
                        get("/api/v1/exercises/{id}", createdId)
                                .header("Authorization", "Bearer " + alphaStudentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(createdId.toString()))
                .andExpect(jsonPath("$.origin").value("CUSTOM"));

        // Invisível na Academia Beta (0 no catálogo e 404 na consulta direta)
        mockMvc.perform(
                        get("/api/v1/exercises")
                                .param("origin", "CUSTOM")
                                .header("Authorization", "Bearer " + betaProfToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(
                        get("/api/v1/exercises/{id}", createdId)
                                .header("Authorization", "Bearer " + betaProfToken))
                .andExpect(status().isNotFound());

        // Atualização de detalhes, canonicalização de vídeo e limpeza de opcionais
        mockMvc.perform(
                        put("/api/v1/exercises/{id}", createdId)
                                .header("Authorization", "Bearer " + alphaProfToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "name": "Supino Máquina Convergente Alpha",
                                          "muscleGroup": null,
                                          "equipment": "MACHINE",
                                          "description": "   ",
                                          "videoUrl": "https://vimeo.com/123456789?share=copy"
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Supino Máquina Convergente Alpha"))
                .andExpect(jsonPath("$.muscleGroup").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.equipment").value("MACHINE"))
                .andExpect(jsonPath("$.description").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.videoUrl").value("https://player.vimeo.com/video/123456789"))
                .andExpect(jsonPath("$.origin").value("CUSTOM"));

        // Remoção posterior de videoUrl para null via PUT e verificação imediata no catálogo (GET)
        mockMvc.perform(
                        put("/api/v1/exercises/{id}", createdId)
                                .header("Authorization", "Bearer " + alphaProfToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "name": "Supino Máquina Convergente Alpha",
                                          "muscleGroup": null,
                                          "equipment": "MACHINE",
                                          "description": null,
                                          "videoUrl": "   "
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.videoUrl").value(Matchers.nullValue()));

        mockMvc.perform(
                        get("/api/v1/exercises")
                                .param("q", "Convergente")
                                .param("origin", "CUSTOM")
                                .header("Authorization", "Bearer " + alphaStudentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(createdId.toString()))
                .andExpect(jsonPath("$.items[0].videoUrl").value(Matchers.nullValue()));

        // Edição permitida mesmo quando active = false, permanecendo fora da listagem ativa
        Exercise inactiveOwned =
                Exercise.createCustom(
                        academyAlpha.getId(),
                        "Crucifixo Antigo Alpha",
                        MuscleGroup.CHEST,
                        Equipment.DUMBBELL,
                        null,
                        null,
                        FIXED_NOW);
        inactiveOwned.deactivate(FIXED_NOW.plusSeconds(30));
        exerciseRepository.saveAndFlush(inactiveOwned);

        mockMvc.perform(
                        put("/api/v1/exercises/{id}", inactiveOwned.getId())
                                .header("Authorization", "Bearer " + alphaProfToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "name": "Crucifixo Antigo Revisado Alpha",
                                          "muscleGroup": "CHEST",
                                          "equipment": "DUMBBELL"
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Crucifixo Antigo Revisado Alpha"))
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.deactivatedAt").isNotEmpty());

        mockMvc.perform(
                        get("/api/v1/exercises")
                                .param("q", "Crucifixo Antigo Revisado")
                                .header("Authorization", "Bearer " + alphaProfToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(
                        get("/api/v1/exercises/{id}", inactiveOwned.getId())
                                .header("Authorization", "Bearer " + alphaProfToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Crucifixo Antigo Revisado Alpha"))
                .andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void enforcesAcademyScopedUniquenessAllowsCoexistenceAndHandlesConcurrentViolations()
            throws Exception {
        String password = "UniqueCustom!2026";
        Academy academyAlpha = academyRepository.saveAndFlush(Academy.create("Academia Alpha Unique"));
        Academy academyBeta = academyRepository.saveAndFlush(Academy.create("Academia Beta Unique"));

        String alphaProfToken =
                createMemberAndLogin(
                        "prof.alpha.uniq@fitmanager.com",
                        password,
                        academyAlpha,
                        MembershipRole.PROFESSIONAL);
        String betaProfToken =
                createMemberAndLogin(
                        "prof.beta.uniq@fitmanager.com",
                        password,
                        academyBeta,
                        MembershipRole.PROFESSIONAL);

        // Permite coexistir com nome igual a Exercício Padrão global (V11) e com outra academia
        MvcResult firstAlpha =
                mockMvc.perform(
                                post("/api/v1/exercises")
                                        .header("Authorization", "Bearer " + alphaProfToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"Supino Reto com Barra\"}"))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.origin").value("CUSTOM"))
                        .andReturn();
        UUID firstAlphaId =
                UUID.fromString(
                        objectMapper
                                .readTree(firstAlpha.getResponse().getContentAsString())
                                .get("id")
                                .asText());

        mockMvc.perform(
                        post("/api/v1/exercises")
                                .header("Authorization", "Bearer " + betaProfToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Supino Reto com Barra\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.origin").value("CUSTOM"));

        // Colisão case-insensitive dentro da mesma academia -> 409 ProblemDetail
        mockMvc.perform(
                        post("/api/v1/exercises")
                                .header("Authorization", "Bearer " + alphaProfToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"  supino reto com barra  \"}"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409));

        // Editar mantendo o próprio nome normalizado (com troca de caixa) deve ser permitido -> 200
        mockMvc.perform(
                        put("/api/v1/exercises/{id}", firstAlphaId)
                                .header("Authorization", "Bearer " + alphaProfToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Supino reto com barra\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Supino reto com barra"));

        MvcResult secondAlpha =
                mockMvc.perform(
                                post("/api/v1/exercises")
                                        .header("Authorization", "Bearer " + alphaProfToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"Outro Exercício Alpha\"}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        UUID secondAlphaId =
                UUID.fromString(
                        objectMapper
                                .readTree(secondAlpha.getResponse().getContentAsString())
                                .get("id")
                                .asText());

        // Renomear colidindo com outro personalizado da mesma academia -> 409
        mockMvc.perform(
                        put("/api/v1/exercises/{id}", secondAlphaId)
                                .header("Authorization", "Bearer " + alphaProfToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"SUPINO RETO COM BARRA\"}"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409));

        // Concorrência real no índice parcial uq_exercises_academy_name em criação e renomeação
        AcademyScope alphaScope =
                new AcademyScope(academyAlpha.getId(), Set.of(MembershipRole.PROFESSIONAL));
        ExerciseResponse renameCandidateA =
                customExerciseService.create(
                        alphaScope,
                        new SaveCustomExerciseCommand(
                                "Alvo Rename Alpha A", MuscleGroup.CHEST, Equipment.BARBELL, null, null));
        ExerciseResponse renameCandidateB =
                customExerciseService.create(
                        alphaScope,
                        new SaveCustomExerciseCommand(
                                "Alvo Rename Alpha B", MuscleGroup.CHEST, Equipment.BARBELL, null, null));

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            CyclicBarrier createBarrier = new CyclicBarrier(2);
            Callable<Object> concurrentCreate =
                    () -> {
                        createBarrier.await(5, TimeUnit.SECONDS);
                        try {
                            return customExerciseService.create(
                                    alphaScope,
                                    new SaveCustomExerciseCommand(
                                            "Supino Concorrente Alpha",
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
            List<Object> createOutcomes =
                    List.of(
                            createResults.get(0).get(10, TimeUnit.SECONDS),
                            createResults.get(1).get(10, TimeUnit.SECONDS));
            assertThat(createOutcomes).filteredOn(ExerciseResponse.class::isInstance).hasSize(1);
            assertThat(createOutcomes).filteredOn(ConflictException.class::isInstance).hasSize(1);

            CyclicBarrier renameBarrier = new CyclicBarrier(2);
            SaveCustomExerciseCommand concurrentRenameCommand =
                    new SaveCustomExerciseCommand(
                            "Supino Rename Concorrente",
                            MuscleGroup.CHEST,
                            Equipment.BARBELL,
                            null,
                            null);
            Callable<Object> renameFirst =
                    () -> renameConcurrently(renameBarrier, alphaScope, renameCandidateA.id(), concurrentRenameCommand);
            Callable<Object> renameSecond =
                    () -> renameConcurrently(renameBarrier, alphaScope, renameCandidateB.id(), concurrentRenameCommand);
            List<Future<Object>> renameResults =
                    executor.invokeAll(List.of(renameFirst, renameSecond));
            List<Object> renameOutcomes =
                    List.of(
                            renameResults.get(0).get(10, TimeUnit.SECONDS),
                            renameResults.get(1).get(10, TimeUnit.SECONDS));
            assertThat(renameOutcomes).filteredOn(ExerciseResponse.class::isInstance).hasSize(1);
            assertThat(renameOutcomes).filteredOn(ConflictException.class::isInstance).hasSize(1);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void protectsGlobal403Foreign404OracleFreeRolesAndValidationOnPostAndPut() throws Exception {
        String password = "AuthCustom!2026";
        userRepository.saveAndFlush(
                User.createActive(
                        "Platform Admin",
                        "admin.custom@fitmanager.com",
                        passwordEncoder.encode(password),
                        true));
        String adminToken = loginAndExtractToken("admin.custom@fitmanager.com", password);

        userRepository.saveAndFlush(
                User.createActive(
                        "Sem Vínculo",
                        "semvinculo.custom@fitmanager.com",
                        passwordEncoder.encode(password),
                        false));
        String noMembershipToken = loginAndExtractToken("semvinculo.custom@fitmanager.com", password);

        Academy academyAlpha = academyRepository.saveAndFlush(Academy.create("Academia Alpha Auth"));
        Academy academyBeta = academyRepository.saveAndFlush(Academy.create("Academia Beta Auth"));
        Academy deactivatedAcademy =
                academyRepository.saveAndFlush(Academy.create("Academia Desativada Auth"));
        String deactivatedProfToken =
                createMemberAndLogin(
                        "prof.desativada@fitmanager.com",
                        password,
                        deactivatedAcademy,
                        MembershipRole.PROFESSIONAL);
        deactivatedAcademy.deactivate(FIXED_NOW.plusSeconds(300));
        academyRepository.saveAndFlush(deactivatedAcademy);

        String alphaProfToken =
                createMemberAndLogin(
                        "prof.alpha.auth@fitmanager.com",
                        password,
                        academyAlpha,
                        MembershipRole.PROFESSIONAL);
        String alphaStudentToken =
                createMemberAndLogin(
                        "aluno.alpha.auth@fitmanager.com",
                        password,
                        academyAlpha,
                        MembershipRole.STUDENT);

        User multiUser =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Multi Usuário",
                                "multi.custom@fitmanager.com",
                                passwordEncoder.encode(password),
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(multiUser, academyAlpha, MembershipRole.PROFESSIONAL));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(multiUser, academyBeta, MembershipRole.STUDENT));
        String multiToken = loginAndExtractToken("multi.custom@fitmanager.com", password);

        Exercise alphaOwned =
                exerciseRepository.saveAndFlush(
                        Exercise.createCustom(
                                academyAlpha.getId(),
                                "Custom Alpha Auth Original",
                                MuscleGroup.CHEST,
                                Equipment.DUMBBELL,
                                "Original Alpha.",
                                null,
                                FIXED_NOW));
        Exercise betaCustom =
                exerciseRepository.saveAndFlush(
                        Exercise.createCustom(
                                academyBeta.getId(),
                                "Exclusivo Beta Protegido",
                                MuscleGroup.GLUTES,
                                Equipment.KETTLEBELL,
                                "Original Beta.",
                                null,
                                FIXED_NOW));

        // 403 mutação de Exercício Padrão global (ADR-0001 §3) sem alterar item global
        mockMvc.perform(
                        put("/api/v1/exercises/{id}", SEEDED_SUPINO_RETO_ID)
                                .header("Authorization", "Bearer " + alphaProfToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Tentativa Alterar Global\"}"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403));
        assertThat(exerciseRepository.findGlobalById(SEEDED_SUPINO_RETO_ID))
                .get()
                .extracting(Exercise::getName)
                .isEqualTo("Supino Reto com Barra");

        // 404 anti-enumeração: detail idêntico para personalizado de outra academia e ID ausente
        MvcResult foreignPut404 =
                mockMvc.perform(
                                put("/api/v1/exercises/{id}", betaCustom.getId())
                                        .header("Authorization", "Bearer " + alphaProfToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"Tentativa Invadir Beta\"}"))
                        .andExpect(status().isNotFound())
                        .andExpect(
                                content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                        .andExpect(jsonPath("$.status").value(404))
                        .andReturn();
        assertThat(exerciseRepository.findById(betaCustom.getId()))
                .get()
                .extracting(Exercise::getName)
                .isEqualTo("Exclusivo Beta Protegido");

        MvcResult missingPut404 =
                mockMvc.perform(
                                put(
                                                "/api/v1/exercises/{id}",
                                                UUID.fromString("99999999-9999-9999-9999-999999999999"))
                                        .header("Authorization", "Bearer " + alphaProfToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"Inexistente\"}"))
                        .andExpect(status().isNotFound())
                        .andExpect(
                                content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                        .andExpect(jsonPath("$.status").value(404))
                        .andReturn();

        String foreignDetail =
                objectMapper
                        .readTree(foreignPut404.getResponse().getContentAsString())
                        .get("detail")
                        .asText();
        String missingDetail =
                objectMapper
                        .readTree(missingPut404.getResponse().getContentAsString())
                        .get("detail")
                        .asText();
        assertThat(foreignDetail).isEqualTo(missingDetail);

        // 401 anônimo em POST e PUT
        mockMvc.perform(
                        post("/api/v1/exercises")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Anônimo\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        put("/api/v1/exercises/{id}", alphaOwned.getId())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Anônimo\"}"))
                .andExpect(status().isUnauthorized());

        // 403 em POST e PUT para papéis não permitidos e academia desativada
        for (String forbiddenToken :
                List.of(
                        alphaStudentToken,
                        adminToken,
                        noMembershipToken,
                        deactivatedProfToken)) {
            mockMvc.perform(
                            post("/api/v1/exercises")
                                    .header("Authorization", "Bearer " + forbiddenToken)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"name\":\"Sem Permissão\"}"))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            put("/api/v1/exercises/{id}", alphaOwned.getId())
                                    .header("Authorization", "Bearer " + forbiddenToken)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"name\":\"Sem Permissão\"}"))
                    .andExpect(status().isForbidden());
        }

        // Forçar X-Academy-Id de outra academia sem vínculo -> 403 em POST e PUT
        mockMvc.perform(
                        post("/api/v1/exercises")
                                .header("Authorization", "Bearer " + alphaProfToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Forçar Beta\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        put("/api/v1/exercises/{id}", betaCustom.getId())
                                .header("Authorization", "Bearer " + alphaProfToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Forçar Beta\"}"))
                .andExpect(status().isForbidden());

        // 422 multi-academia sem X-Academy-Id em POST e PUT; 403 onde é STUDENT; 201/200 onde é PROFESSIONAL
        mockMvc.perform(
                        post("/api/v1/exercises")
                                .header("Authorization", "Bearer " + multiToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Multi Ambíguo\"}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        put("/api/v1/exercises/{id}", alphaOwned.getId())
                                .header("Authorization", "Bearer " + multiToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Multi Ambíguo\"}"))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(
                        post("/api/v1/exercises")
                                .header("Authorization", "Bearer " + multiToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Multi Student Beta\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        put("/api/v1/exercises/{id}", betaCustom.getId())
                                .header("Authorization", "Bearer " + multiToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Multi Student Beta\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(
                        post("/api/v1/exercises")
                                .header("Authorization", "Bearer " + multiToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyAlpha.getId().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Multi Prof Alpha\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.origin").value("CUSTOM"));
        mockMvc.perform(
                        put("/api/v1/exercises/{id}", alphaOwned.getId())
                                .header("Authorization", "Bearer " + multiToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyAlpha.getId().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Custom Alpha Atualizado Multi\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Custom Alpha Atualizado Multi"))
                .andExpect(jsonPath("$.origin").value("CUSTOM"));

        // 400 cabeçalho X-Academy-Id malformado em POST e PUT
        mockMvc.perform(
                        post("/api/v1/exercises")
                                .header("Authorization", "Bearer " + alphaProfToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        "invalid-uuid")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Header Inválido\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        put("/api/v1/exercises/{id}", alphaOwned.getId())
                                .header("Authorization", "Bearer " + alphaProfToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        "invalid-uuid")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Header Inválido\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        // 422 regras de domínio em POST e PUT preservando o registro original no banco
        for (String invalidDomainPayload :
                List.of(
                        "{\"name\":\"Supino\\nQuebrado\"}",
                        "{\"name\":\"Supino\\u0000\"}",
                        "{\"name\":\"Supino Vídeo\",\"videoUrl\":\"https://evil.com/embed/rT7DgCr-3pg\"}")) {
            mockMvc.perform(
                            post("/api/v1/exercises")
                                    .header("Authorization", "Bearer " + alphaProfToken)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(invalidDomainPayload))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(
                            content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
            mockMvc.perform(
                            put("/api/v1/exercises/{id}", alphaOwned.getId())
                                    .header("Authorization", "Bearer " + alphaProfToken)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(invalidDomainPayload))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(
                            content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        }

        assertThat(exerciseRepository.findById(alphaOwned.getId()))
                .get()
                .extracting(Exercise::getName)
                .isEqualTo("Custom Alpha Atualizado Multi");
    }

    @Test
    void deactivatesAndReactivatesCustomExerciseIdempotentlyPreservingHistoryAndIsolation()
            throws Exception {
        String password = "LifecycleCustom!2026";
        userRepository.saveAndFlush(
                User.createActive(
                        "Platform Admin",
                        "admin.lifecycle@fitmanager.com",
                        passwordEncoder.encode(password),
                        true));
        String adminToken = loginAndExtractToken("admin.lifecycle@fitmanager.com", password);

        userRepository.saveAndFlush(
                User.createActive(
                        "Sem Vínculo",
                        "semvinculo.lifecycle@fitmanager.com",
                        passwordEncoder.encode(password),
                        false));
        String noMembershipToken =
                loginAndExtractToken("semvinculo.lifecycle@fitmanager.com", password);

        Academy academyAlpha =
                academyRepository.saveAndFlush(Academy.create("Academia Alpha Lifecycle"));
        Academy academyBeta =
                academyRepository.saveAndFlush(Academy.create("Academia Beta Lifecycle"));
        Academy deactivatedAcademy =
                academyRepository.saveAndFlush(Academy.create("Academia Inativa Lifecycle"));
        String deactivatedProfToken =
                createMemberAndLogin(
                        "prof.inativa.life@fitmanager.com",
                        password,
                        deactivatedAcademy,
                        MembershipRole.PROFESSIONAL);
        deactivatedAcademy.deactivate(FIXED_NOW.plusSeconds(300));
        academyRepository.saveAndFlush(deactivatedAcademy);

        String alphaProfToken =
                createMemberAndLogin(
                        "prof.alpha.life@fitmanager.com",
                        password,
                        academyAlpha,
                        MembershipRole.PROFESSIONAL);
        String alphaStudentToken =
                createMemberAndLogin(
                        "aluno.alpha.life@fitmanager.com",
                        password,
                        academyAlpha,
                        MembershipRole.STUDENT);

        User multiUser =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Multi Lifecycle",
                                "multi.life@fitmanager.com",
                                passwordEncoder.encode(password),
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(multiUser, academyAlpha, MembershipRole.PROFESSIONAL));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(multiUser, academyBeta, MembershipRole.STUDENT));
        String multiToken = loginAndExtractToken("multi.life@fitmanager.com", password);

        MvcResult created =
                mockMvc.perform(
                                post("/api/v1/exercises")
                                        .header("Authorization", "Bearer " + alphaProfToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"Remada Ciclo Alpha\"}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        UUID customId =
                UUID.fromString(
                        objectMapper
                                .readTree(created.getResponse().getContentAsString())
                                .get("id")
                                .asText());

        Exercise betaCustom =
                exerciseRepository.saveAndFlush(
                        Exercise.createCustom(
                                academyBeta.getId(),
                                "Remada Ciclo Beta",
                                MuscleGroup.BACK,
                                Equipment.CABLE,
                                null,
                                null,
                                FIXED_NOW));

        // Desativação: some da busca do catálogo ativo, mantém GET /{id} e reserva de nome 409
        MvcResult deactivated =
                mockMvc.perform(
                                patch("/api/v1/exercises/{id}/deactivate", customId)
                                        .header("Authorization", "Bearer " + alphaProfToken))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.id").value(customId.toString()))
                        .andExpect(jsonPath("$.origin").value("CUSTOM"))
                        .andExpect(jsonPath("$.active").value(false))
                        .andExpect(jsonPath("$.deactivatedAt").isNotEmpty())
                        .andReturn();
        String firstDeactivatedAt =
                objectMapper
                        .readTree(deactivated.getResponse().getContentAsString())
                        .get("deactivatedAt")
                        .asText();

        mockMvc.perform(
                        get("/api/v1/exercises")
                                .param("q", "Remada Ciclo Alpha")
                                .header("Authorization", "Bearer " + alphaStudentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        MvcResult historicalRead =
                mockMvc.perform(
                                get("/api/v1/exercises/{id}", customId)
                                        .header("Authorization", "Bearer " + alphaStudentToken))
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

        mockMvc.perform(
                        post("/api/v1/exercises")
                                .header("Authorization", "Bearer " + alphaProfToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"remada ciclo alpha\"}"))
                .andExpect(status().isConflict());

        // Idempotência na segunda desativação preservando deactivatedAt e updatedAt originais no banco
        mockMvc.perform(
                        patch("/api/v1/exercises/{id}/deactivate", customId)
                                .header("Authorization", "Bearer " + alphaProfToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.deactivatedAt").value(persistedDeactivatedAt))
                .andExpect(jsonPath("$.updatedAt").value(persistedUpdatedAtOnDeactivate));

        // Reativação (também via multiToken + X-Academy-Id) e retorno imediato ao catálogo ativo
        mockMvc.perform(
                        patch("/api/v1/exercises/{id}/reactivate", customId)
                                .header("Authorization", "Bearer " + multiToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyAlpha.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.deactivatedAt").value(Matchers.nullValue()));

        MvcResult reactivatedRead =
                mockMvc.perform(
                                get("/api/v1/exercises/{id}", customId)
                                        .header("Authorization", "Bearer " + alphaStudentToken))
                        .andExpect(status().isOk())
                        .andReturn();
        String persistedReactivatedUpdatedAt =
                objectMapper
                        .readTree(reactivatedRead.getResponse().getContentAsString())
                        .get("updatedAt")
                        .asText();

        mockMvc.perform(
                        patch("/api/v1/exercises/{id}/reactivate", customId)
                                .header("Authorization", "Bearer " + alphaProfToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.deactivatedAt").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.updatedAt").value(persistedReactivatedUpdatedAt));

        mockMvc.perform(
                        get("/api/v1/exercises")
                                .param("q", "Remada Ciclo Alpha")
                                .header("Authorization", "Bearer " + alphaStudentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(customId.toString()));

        // Bloqueio 403 ao tentar desativar/reativar Exercício Padrão global pela rota da academia
        for (String action : List.of("deactivate", "reactivate")) {
            mockMvc.perform(
                            patch("/api/v1/exercises/{id}/" + action, SEEDED_SUPINO_RETO_ID)
                                    .header("Authorization", "Bearer " + alphaProfToken))
                    .andExpect(status().isForbidden())
                    .andExpect(
                            content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.status").value(403));
        }
        assertThat(exerciseRepository.findGlobalById(SEEDED_SUPINO_RETO_ID))
                .get()
                .extracting(Exercise::isActive)
                .isEqualTo(true);

        // 404 anti-enumeração com mesmo detail entre estrangeiro e ausente
        UUID missingId = UUID.fromString("99999999-9999-9999-9999-999999999999");
        for (String action : List.of("deactivate", "reactivate")) {
            MvcResult foreign404 =
                    mockMvc.perform(
                                    patch("/api/v1/exercises/{id}/" + action, betaCustom.getId())
                                            .header("Authorization", "Bearer " + alphaProfToken))
                            .andExpect(status().isNotFound())
                            .andExpect(jsonPath("$.status").value(404))
                            .andReturn();
            MvcResult missing404 =
                    mockMvc.perform(
                                    patch("/api/v1/exercises/{id}/" + action, missingId)
                                            .header("Authorization", "Bearer " + alphaProfToken))
                            .andExpect(status().isNotFound())
                            .andExpect(jsonPath("$.status").value(404))
                            .andReturn();
            assertThat(
                            objectMapper
                                    .readTree(foreign404.getResponse().getContentAsString())
                                    .get("detail")
                                    .asText())
                    .isEqualTo(
                            objectMapper
                                    .readTree(missing404.getResponse().getContentAsString())
                                    .get("detail")
                                    .asText());
        }
        assertThat(exerciseRepository.findById(betaCustom.getId()))
                .get()
                .extracting(Exercise::isActive)
                .isEqualTo(true);

        // Matriz de autorização: 401, 403, 422 e 400
        for (String action : List.of("deactivate", "reactivate")) {
            mockMvc.perform(patch("/api/v1/exercises/{id}/" + action, customId))
                    .andExpect(status().isUnauthorized());

            for (String forbiddenToken :
                    List.of(
                            alphaStudentToken,
                            adminToken,
                            noMembershipToken,
                            deactivatedProfToken)) {
                mockMvc.perform(
                                patch("/api/v1/exercises/{id}/" + action, customId)
                                        .header("Authorization", "Bearer " + forbiddenToken))
                        .andExpect(status().isForbidden());
            }

            mockMvc.perform(
                            patch("/api/v1/exercises/{id}/" + action, customId)
                                    .header("Authorization", "Bearer " + multiToken))
                    .andExpect(status().isUnprocessableEntity());

            mockMvc.perform(
                            patch("/api/v1/exercises/{id}/" + action, betaCustom.getId())
                                    .header("Authorization", "Bearer " + multiToken)
                                    .header(
                                            SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                            academyBeta.getId().toString()))
                    .andExpect(status().isForbidden());

            mockMvc.perform(
                            patch("/api/v1/exercises/{id}/" + action, customId)
                                    .header("Authorization", "Bearer " + alphaProfToken)
                                    .header(
                                            SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                            academyBeta.getId().toString()))
                    .andExpect(status().isForbidden());

            mockMvc.perform(
                            patch("/api/v1/exercises/{id}/" + action, customId)
                                    .header("Authorization", "Bearer " + alphaProfToken)
                                    .header(
                                            SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                            "invalid-uuid"))
                    .andExpect(status().isBadRequest());
        }
    }

    private Object renameConcurrently(
            CyclicBarrier barrier,
            AcademyScope scope,
            UUID exerciseId,
            SaveCustomExerciseCommand command)
            throws Exception {
        barrier.await(5, TimeUnit.SECONDS);
        try {
            return customExerciseService.update(scope, exerciseId, command);
        } catch (ConflictException ex) {
            return ex;
        }
    }

    private String createMemberAndLogin(
            String email, String password, Academy academy, MembershipRole role) throws Exception {
        User user =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Membro Custom", email, passwordEncoder.encode(password), false));
        membershipRepository.saveAndFlush(UserAcademyMembership.grant(user, academy, role));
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
