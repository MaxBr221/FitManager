package com.fitmanager.exercise;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitmanager.academy.Academy;
import com.fitmanager.academy.AcademyRepository;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserRepository;
import com.fitmanager.security.SecurityAuthorizationService;
import com.fitmanager.support.IntegrationTest;
import com.fitmanager.support.TestDatabaseCleaner;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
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
class ExerciseCatalogIntegrationTest {

    private static final UUID SEEDED_SUPINO_RETO_ID =
            UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final Instant FIXED_NOW = Instant.parse("2026-12-13T10:00:00Z");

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

    @BeforeEach
    @AfterEach
    void cleanDatabasePreservingSeededStandardLibrary() {
        TestDatabaseCleaner.cleanPreservingSeededStandardLibrary(jdbcTemplate);
    }

    @Test
    void listsPaginatedActiveCatalogCombiningV11AndOwnCustomExercisesOrderedDeterministically()
            throws Exception {
        String password = "CatalogPassword!2026";
        Academy academyAlpha = academyRepository.saveAndFlush(Academy.create("Academia Alpha"));
        Academy academyBeta = academyRepository.saveAndFlush(Academy.create("Academia Beta"));

        String studentToken =
                createMemberAndLogin(
                        "aluno.alpha@fitmanager.com",
                        password,
                        academyAlpha,
                        MembershipRole.STUDENT);
        String profToken =
                createMemberAndLogin(
                        "prof.alpha@fitmanager.com",
                        password,
                        academyAlpha,
                        MembershipRole.PROFESSIONAL);

        Exercise customAlphaFirst =
                exerciseRepository.saveAndFlush(
                        Exercise.createCustom(
                                academyAlpha.getId(),
                                "Abaixador Alpha Unilateral",
                                MuscleGroup.BACK,
                                Equipment.CABLE,
                                "Personalizado ativo no início.",
                                null,
                                FIXED_NOW));
        Exercise globalTie =
                exerciseRepository.saveAndFlush(
                        Exercise.createGlobal(
                                "Zoológico Core Tie",
                                MuscleGroup.CORE,
                                Equipment.BODYWEIGHT,
                                null,
                                null,
                                FIXED_NOW));
        Exercise customAlphaTie =
                exerciseRepository.saveAndFlush(
                        Exercise.createCustom(
                                academyAlpha.getId(),
                                "Zoológico Core Tie",
                                MuscleGroup.CORE,
                                Equipment.BODYWEIGHT,
                                null,
                                null,
                                FIXED_NOW));
        Exercise inactiveAlphaCustom =
                Exercise.createCustom(
                        academyAlpha.getId(),
                        "Inativo Alpha Oculto",
                        MuscleGroup.CHEST,
                        Equipment.MACHINE,
                        null,
                        null,
                        FIXED_NOW);
        inactiveAlphaCustom.deactivate(FIXED_NOW.plusSeconds(60));
        exerciseRepository.saveAndFlush(inactiveAlphaCustom);

        Exercise inactiveGlobal =
                Exercise.createGlobal(
                        "Global Desativado Oculto",
                        MuscleGroup.CHEST,
                        Equipment.BARBELL,
                        null,
                        null,
                        FIXED_NOW);
        inactiveGlobal.deactivate(FIXED_NOW.plusSeconds(60));
        exerciseRepository.saveAndFlush(inactiveGlobal);

        exerciseRepository.saveAndFlush(
                Exercise.createCustom(
                        academyBeta.getId(),
                        "Exclusivo Beta Oculto",
                        MuscleGroup.GLUTES,
                        Equipment.KETTLEBELL,
                        null,
                        null,
                        FIXED_NOW));

        MvcResult page0Result =
                mockMvc.perform(
                                get("/api/v1/exercises")
                                        .header("Authorization", "Bearer " + studentToken))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.page").value(0))
                        .andExpect(jsonPath("$.size").value(20))
                        .andExpect(jsonPath("$.totalElements").value(31))
                        .andExpect(jsonPath("$.totalPages").value(2))
                        .andExpect(jsonPath("$.items.length()").value(20))
                        .andExpect(
                                jsonPath("$.items[0].id")
                                        .value(customAlphaFirst.getId().toString()))
                        .andExpect(jsonPath("$.items[0].origin").value("CUSTOM"))
                        .andReturn();
        assertThat(page0Result.getResponse().getContentAsString()).doesNotContain("academyId");

        MvcResult page1Result =
                mockMvc.perform(
                                get("/api/v1/exercises")
                                        .param("page", "1")
                                        .param("size", "20")
                                        .header("Authorization", "Bearer " + profToken))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.page").value(1))
                        .andExpect(jsonPath("$.size").value(20))
                        .andExpect(jsonPath("$.totalElements").value(31))
                        .andExpect(jsonPath("$.totalPages").value(2))
                        .andExpect(jsonPath("$.items.length()").value(11))
                        .andReturn();

        List<String> allNames = new ArrayList<>();
        allNames.addAll(extractItemNames(page0Result));
        allNames.addAll(extractItemNames(page1Result));

        List<String> page1Ids = extractItemIds(page1Result);
        List<String> expectedTieIds =
                Stream.of(globalTie.getId(), customAlphaTie.getId())
                        .map(UUID::toString)
                        .sorted()
                        .toList();

        assertThat(allNames).hasSize(31);
        assertThat(allNames.getFirst()).isEqualTo(customAlphaFirst.getName());
        assertThat(page1Ids.subList(page1Ids.size() - 2, page1Ids.size()))
                .containsExactlyElementsOf(expectedTieIds);
        assertThat(allNames).isSortedAccordingTo(String.CASE_INSENSITIVE_ORDER);
        assertThat(allNames)
                .doesNotContain(
                        "Inativo Alpha Oculto",
                        "Global Desativado Oculto",
                        "Exclusivo Beta Oculto");

        mockMvc.perform(
                        get("/api/v1/exercises")
                                .param("page", "5")
                                .param("size", "20")
                                .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(5))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(31))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.items.length()").value(0));

        mockMvc.perform(
                        get("/api/v1/exercises")
                                .param("page", "200000000")
                                .param("size", "100")
                                .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(200000000))
                .andExpect(jsonPath("$.size").value(100))
                .andExpect(jsonPath("$.totalElements").value(31))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test
    void filtersCatalogIndividuallyAndCombinedEscapingWildcardsAndSearchingNameOnly()
            throws Exception {
        String password = "FilterPassword!2026";
        Academy academy = academyRepository.saveAndFlush(Academy.create("Academia Filtros"));
        String profToken =
                createMemberAndLogin(
                        "prof.filtros@fitmanager.com",
                        password,
                        academy,
                        MembershipRole.PROFESSIONAL);

        exerciseRepository.saveAndFlush(
                Exercise.createCustom(
                        academy.getId(),
                        "Supino Alpha Articulado",
                        MuscleGroup.CHEST,
                        Equipment.MACHINE,
                        null,
                        null,
                        FIXED_NOW));
        exerciseRepository.saveAndFlush(
                Exercise.createCustom(
                        academy.getId(),
                        "Core 100% _Special! Alpha",
                        MuscleGroup.CORE,
                        Equipment.BODYWEIGHT,
                        null,
                        null,
                        FIXED_NOW));
        exerciseRepository.saveAndFlush(
                Exercise.createCustom(
                        academy.getId(),
                        "Core 1000 XSpecial! Alpha",
                        MuscleGroup.CORE,
                        Equipment.BODYWEIGHT,
                        "Palavra exclusivadescricao apenas na descricao.",
                        null,
                        FIXED_NOW));

        // Escaping real de LIKE: distrator "Core 1000 XSpecial! Alpha" tem "100" + "special!" mas
        // sem '%' nem '_'.
        mockMvc.perform(
                        get("/api/v1/exercises")
                                .param("q", "  100% _special!  ")
                                .header("Authorization", "Bearer " + profToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].name").value("Core 100% _Special! Alpha"))
                .andExpect(jsonPath("$.items[0].origin").value("CUSTOM"));

        mockMvc.perform(
                        get("/api/v1/exercises")
                                .param("q", "%")
                                .header("Authorization", "Bearer " + profToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].name").value("Core 100% _Special! Alpha"));

        mockMvc.perform(
                        get("/api/v1/exercises")
                                .param("q", "_")
                                .header("Authorization", "Bearer " + profToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].name").value("Core 100% _Special! Alpha"));

        // q busca exclusivamente em name, nunca em description.
        mockMvc.perform(
                        get("/api/v1/exercises")
                                .param("q", "exclusivadescricao")
                                .header("Authorization", "Bearer " + profToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        // Filtros individuais: muscleGroup, equipment, origin=ALL/CUSTOM/GLOBAL e q em branco.
        mockMvc.perform(
                        get("/api/v1/exercises")
                                .param("muscleGroup", "CORE")
                                .param("size", "50")
                                .header("Authorization", "Bearer " + profToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").isNumber())
                .andExpect(
                        jsonPath("$.items[*].muscleGroup")
                                .value(Matchers.everyItem(Matchers.is("CORE"))));

        mockMvc.perform(
                        get("/api/v1/exercises")
                                .param("equipment", "KETTLEBELL")
                                .param("size", "50")
                                .header("Authorization", "Bearer " + profToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").isNumber())
                .andExpect(
                        jsonPath("$.items[*].equipment")
                                .value(Matchers.everyItem(Matchers.is("KETTLEBELL"))));

        mockMvc.perform(
                        get("/api/v1/exercises")
                                .param("q", "   ")
                                .param("origin", "ALL")
                                .header("Authorization", "Bearer " + profToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(31));

        mockMvc.perform(
                        get("/api/v1/exercises")
                                .param("origin", "CUSTOM")
                                .header("Authorization", "Bearer " + profToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(
                        jsonPath("$.items[*].origin")
                                .value(Matchers.everyItem(Matchers.is("CUSTOM"))));

        mockMvc.perform(
                        get("/api/v1/exercises")
                                .param("origin", "GLOBAL")
                                .header("Authorization", "Bearer " + profToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(28));

        mockMvc.perform(
                        get("/api/v1/exercises")
                                .param("q", "  SUPINO  ")
                                .param("muscleGroup", "CHEST")
                                .param("equipment", "BARBELL")
                                .param("origin", "GLOBAL")
                                .header("Authorization", "Bearer " + profToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(SEEDED_SUPINO_RETO_ID.toString()))
                .andExpect(jsonPath("$.items[0].origin").value("GLOBAL"));
    }

    @Test
    void readsSingleVisibleExerciseIncludingInactiveHistoryAndHidesForeignCustomWith404()
            throws Exception {
        String password = "ReadPassword!2026";
        Academy academyAlpha = academyRepository.saveAndFlush(Academy.create("Academia Alpha Read"));
        Academy academyBeta = academyRepository.saveAndFlush(Academy.create("Academia Beta Read"));
        String alphaStudentToken =
                createMemberAndLogin(
                        "aluno.read@fitmanager.com",
                        password,
                        academyAlpha,
                        MembershipRole.STUDENT);

        Exercise deactivatedAlpha =
                Exercise.createCustom(
                        academyAlpha.getId(),
                        "Remada Antiga Alpha",
                        MuscleGroup.BACK,
                        Equipment.MACHINE,
                        "Preservada para fichas antigas.",
                        null,
                        FIXED_NOW);
        deactivatedAlpha.deactivate(FIXED_NOW.plusSeconds(120));
        exerciseRepository.saveAndFlush(deactivatedAlpha);

        Exercise deactivatedGlobal =
                Exercise.createGlobal(
                        "Padrão Desativado Histórico",
                        MuscleGroup.MOBILITY,
                        Equipment.BODYWEIGHT,
                        "Preservado para histórico.",
                        null,
                        FIXED_NOW);
        deactivatedGlobal.deactivate(FIXED_NOW.plusSeconds(120));
        exerciseRepository.saveAndFlush(deactivatedGlobal);

        Exercise foreignBeta =
                exerciseRepository.saveAndFlush(
                        Exercise.createCustom(
                                academyBeta.getId(),
                                "Leg Press Beta Exclusivo",
                                MuscleGroup.QUADRICEPS,
                                Equipment.MACHINE,
                                null,
                                null,
                                FIXED_NOW));

        mockMvc.perform(
                        get("/api/v1/exercises/{id}", SEEDED_SUPINO_RETO_ID)
                                .header("Authorization", "Bearer " + alphaStudentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(SEEDED_SUPINO_RETO_ID.toString()))
                .andExpect(jsonPath("$.origin").value("GLOBAL"))
                .andExpect(jsonPath("$.active").value(true));

        mockMvc.perform(
                        get("/api/v1/exercises/{id}", deactivatedAlpha.getId())
                                .header("Authorization", "Bearer " + alphaStudentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(deactivatedAlpha.getId().toString()))
                .andExpect(jsonPath("$.origin").value("CUSTOM"))
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.deactivatedAt").isNotEmpty());

        mockMvc.perform(
                        get("/api/v1/exercises/{id}", deactivatedGlobal.getId())
                                .header("Authorization", "Bearer " + alphaStudentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(deactivatedGlobal.getId().toString()))
                .andExpect(jsonPath("$.origin").value("GLOBAL"))
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.deactivatedAt").isNotEmpty());

        mockMvc.perform(
                        get("/api/v1/exercises/{id}", foreignBeta.getId())
                                .header("Authorization", "Bearer " + alphaStudentToken))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));

        mockMvc.perform(
                        get(
                                        "/api/v1/exercises/{id}",
                                        UUID.fromString("99999999-9999-9999-9999-999999999999"))
                                .header("Authorization", "Bearer " + alphaStudentToken))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void enforcesAuthorizationMultiAcademyScopeInactiveAcademyAndBadRequestEndToEnd()
            throws Exception {
        String password = "AuthScopePassword!2026";
        userRepository.saveAndFlush(
                User.createActive(
                        "Platform Admin",
                        "admin.catalog@fitmanager.com",
                        passwordEncoder.encode(password),
                        true));
        String adminToken = loginAndExtractToken("admin.catalog@fitmanager.com", password);

        userRepository.saveAndFlush(
                User.createActive(
                        "Usuário Sem Vínculo",
                        "semvinculo.catalog@fitmanager.com",
                        passwordEncoder.encode(password),
                        false));
        String noMembershipToken =
                loginAndExtractToken("semvinculo.catalog@fitmanager.com", password);

        Academy academyAlpha = academyRepository.saveAndFlush(Academy.create("Academia Alpha Auth"));
        Academy academyBeta = academyRepository.saveAndFlush(Academy.create("Academia Beta Auth"));
        Academy deactivatedAcademy =
                academyRepository.saveAndFlush(Academy.create("Academia Desativada Auth"));
        String deactivatedMemberToken =
                createMemberAndLogin(
                        "desativada.catalog@fitmanager.com",
                        password,
                        deactivatedAcademy,
                        MembershipRole.PROFESSIONAL);
        deactivatedAcademy.deactivate(FIXED_NOW.plusSeconds(300));
        academyRepository.saveAndFlush(deactivatedAcademy);

        Exercise alphaCustom =
                exerciseRepository.saveAndFlush(
                        Exercise.createCustom(
                                academyAlpha.getId(),
                                "Custom Alpha Auth",
                                MuscleGroup.CHEST,
                                Equipment.DUMBBELL,
                                null,
                                null,
                                FIXED_NOW));
        Exercise betaCustom =
                exerciseRepository.saveAndFlush(
                        Exercise.createCustom(
                                academyBeta.getId(),
                                "Custom Beta Auth",
                                MuscleGroup.BACK,
                                Equipment.BARBELL,
                                null,
                                null,
                                FIXED_NOW));

        User multiUser =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Multi Membro",
                                "multi.catalog@fitmanager.com",
                                passwordEncoder.encode(password),
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(multiUser, academyAlpha, MembershipRole.PROFESSIONAL));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(multiUser, academyBeta, MembershipRole.STUDENT));
        String multiToken = loginAndExtractToken("multi.catalog@fitmanager.com", password);

        String singleAlphaToken =
                createMemberAndLogin(
                        "single.alpha@fitmanager.com",
                        password,
                        academyAlpha,
                        MembershipRole.PROFESSIONAL);

        // 401 anônimo em ambos endpoints
        mockMvc.perform(get("/api/v1/exercises")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/exercises/{id}", SEEDED_SUPINO_RETO_ID))
                .andExpect(status().isUnauthorized());

        // 403 PLATFORM_ADMIN, usuário comum sem vínculo e membro de academia desativada
        mockMvc.perform(
                        get("/api/v1/exercises")
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/exercises/{id}", SEEDED_SUPINO_RETO_ID)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(
                        get("/api/v1/exercises")
                                .header("Authorization", "Bearer " + noMembershipToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/exercises/{id}", SEEDED_SUPINO_RETO_ID)
                                .header("Authorization", "Bearer " + noMembershipToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(
                        get("/api/v1/exercises")
                                .header("Authorization", "Bearer " + deactivatedMemberToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/exercises/{id}", SEEDED_SUPINO_RETO_ID)
                                .header("Authorization", "Bearer " + deactivatedMemberToken))
                .andExpect(status().isForbidden());

        // 422 multi-academia sem X-Academy-Id em ambos endpoints
        mockMvc.perform(
                        get("/api/v1/exercises")
                                .header("Authorization", "Bearer " + multiToken))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(422));
        mockMvc.perform(
                        get("/api/v1/exercises/{id}", SEEDED_SUPINO_RETO_ID)
                                .header("Authorization", "Bearer " + multiToken))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(422));

        // 200 multi-academia com X-Academy-Id válido e 404 para personalizado da outra academia
        mockMvc.perform(
                        get("/api/v1/exercises")
                                .param("origin", "CUSTOM")
                                .header("Authorization", "Bearer " + multiToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(betaCustom.getId().toString()))
                .andExpect(jsonPath("$.items[0].origin").value("CUSTOM"));

        mockMvc.perform(
                        get("/api/v1/exercises/{id}", alphaCustom.getId())
                                .header("Authorization", "Bearer " + multiToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString()))
                .andExpect(status().isNotFound());

        // 403 tentando forçar X-Academy-Id sem vínculo em ambos endpoints
        mockMvc.perform(
                        get("/api/v1/exercises")
                                .header("Authorization", "Bearer " + singleAlphaToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString()))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/exercises/{id}", SEEDED_SUPINO_RETO_ID)
                                .header("Authorization", "Bearer " + singleAlphaToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString()))
                .andExpect(status().isForbidden());

        // 400 cabeçalho X-Academy-Id malformado e parâmetros inválidos
        mockMvc.perform(
                        get("/api/v1/exercises")
                                .header("Authorization", "Bearer " + singleAlphaToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        "invalid-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(
                        get("/api/v1/exercises")
                                .param("size", "101")
                                .header("Authorization", "Bearer " + singleAlphaToken))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400));
    }

    private List<String> extractItemNames(MvcResult result) throws Exception {
        return extractItemField(result, "name");
    }

    private List<String> extractItemIds(MvcResult result) throws Exception {
        return extractItemField(result, "id");
    }

    private List<String> extractItemField(MvcResult result, String fieldName) throws Exception {
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        List<String> values = new ArrayList<>();
        for (JsonNode item : root.get("items")) {
            values.add(item.get(fieldName).asText());
        }
        return values;
    }

    private String createMemberAndLogin(
            String email, String password, Academy academy, MembershipRole role) throws Exception {
        User user =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Membro Catálogo", email, passwordEncoder.encode(password), false));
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
