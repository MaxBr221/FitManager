package com.fitmanager.workout;

import static org.assertj.core.api.Assertions.assertThat;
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
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserRepository;
import com.fitmanager.security.SecurityAuthorizationService;
import com.fitmanager.student.Student;
import com.fitmanager.student.StudentRepository;
import com.fitmanager.support.IntegrationTest;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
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
class WorkoutPlanIntegrationTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-13T14:00:00Z");

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired private Flyway flyway;
    @Autowired private MockMvc mockMvc;
    @Autowired private AcademyRepository academyRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserAcademyMembershipRepository membershipRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private WorkoutPlanRepository workoutPlanRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private Clock clock;

    @BeforeEach
    @AfterEach
    void cleanDatabasePreservingSeededStandardLibrary() {
        WorkoutTestDatabaseCleaner.cleanPreservingSeededStandardLibrary(jdbcTemplate);
    }

    @Test
    void createsUpdatesReadsAndListsStudentWorkoutPlansIncludingPendingActivationAndDeactivatedHistory()
            throws Exception {
        assertThat(flyway.info().applied())
                .extracting(m -> m.getVersion().getVersion())
                .contains("12");

        String password = "WorkoutPlan!2026";
        Academy academyAlpha = academyRepository.saveAndFlush(Academy.create("Academia Alpha"));
        Academy academyBeta = academyRepository.saveAndFlush(Academy.create("Academia Beta"));

        User profAlpha =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Prof Alpha",
                                "prof.alpha@fitmanager.com",
                                passwordEncoder.encode(password),
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(profAlpha, academyAlpha, MembershipRole.PROFESSIONAL));
        String profAlphaToken = loginAndExtractToken("prof.alpha@fitmanager.com", password);

        User profBeta =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Prof Beta",
                                "prof.beta@fitmanager.com",
                                passwordEncoder.encode(password),
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(profBeta, academyBeta, MembershipRole.PROFESSIONAL));
        String profBetaToken = loginAndExtractToken("prof.beta@fitmanager.com", password);

        User multiUser =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Prof Multi",
                                "multi.prof@fitmanager.com",
                                passwordEncoder.encode(password),
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(multiUser, academyAlpha, MembershipRole.PROFESSIONAL));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(multiUser, academyBeta, MembershipRole.STUDENT));
        String multiToken = loginAndExtractToken("multi.prof@fitmanager.com", password);

        StudentFixture activeAlphaStudent =
                createActiveStudent(academyAlpha, "Aluno Ativo Alpha", "ativo.alpha@fitmanager.com", password);
        StudentFixture pendingAlphaStudent =
                createPendingStudent(academyAlpha, "Aluno Pendente Alpha", "pendente.alpha@fitmanager.com");
        StudentFixture betaStudent =
                createActiveStudent(academyBeta, "Aluno Beta", "aluno.beta@fitmanager.com", password);

        // Listagem inicial vazia para aluno existente sem fichas -> 200 []
        mockMvc.perform(
                        get(
                                        "/api/v1/students/{studentId}/workout-plans",
                                        activeAlphaStudent.student().getId())
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", Matchers.hasSize(0)));

        // 1) Criação mínima em DRAFT pelo profissional único da academia Alpha
        MvcResult firstCreateResult =
                mockMvc.perform(
                                post("/api/v1/students/{studentId}/workout-plans", activeAlphaStudent.student().getId())
                                        .header("Authorization", "Bearer " + profAlphaToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"title\":\"  Adaptação Inicial  \"}"))
                        .andExpect(status().isCreated())
                        .andExpect(
                                header().string(
                                                "Location",
                                                Matchers.containsString("/api/v1/workout-plans/")))
                        .andExpect(
                                header().string(
                                                "Location",
                                                Matchers.not(Matchers.containsString("/students/"))))
                        .andExpect(jsonPath("$.studentId").value(activeAlphaStudent.student().getId().toString()))
                        .andExpect(jsonPath("$.createdByUserId").value(profAlpha.getId().toString()))
                        .andExpect(jsonPath("$.sourcePlanId").value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.title").value("Adaptação Inicial"))
                        .andExpect(jsonPath("$.goal").value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.notes").value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.status").value("DRAFT"))
                        .andExpect(jsonPath("$.startsOn").value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.endsOn").value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.releasedAt").value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.archivedAt").value(Matchers.nullValue()))
                        .andReturn();
        assertThat(firstCreateResult.getResponse().getContentAsString()).doesNotContain("academyId");
        JsonNode firstJson = objectMapper.readTree(firstCreateResult.getResponse().getContentAsString());
        UUID firstPlanId = UUID.fromString(firstJson.get("id").asText());
        assertThat(firstCreateResult.getResponse().getHeader("Location"))
                .endsWith("/api/v1/workout-plans/" + firstPlanId);

        mockMvc.perform(
                        get("/api/v1/workout-plans/{workoutPlanId}", firstPlanId)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(firstPlanId.toString()));

        // 2) Criação completa em DRAFT pelo profissional multi-academia via X-Academy-Id
        String secondBody =
                """
                {
                  "title": "  Hipertrofia AB  ",
                  "goal": "  Ganho de massa muscular  ",
                  "notes": "  Aquecer 10min\\nProgredir carga na última série  ",
                  "startsOn": "2026-12-15",
                  "endsOn": "2027-02-15"
                }
                """;
        MvcResult secondCreateResult =
                mockMvc.perform(
                                post("/api/v1/students/{studentId}/workout-plans", activeAlphaStudent.student().getId())
                                        .header("Authorization", "Bearer " + multiToken)
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                academyAlpha.getId().toString())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(secondBody))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.studentId").value(activeAlphaStudent.student().getId().toString()))
                        .andExpect(jsonPath("$.createdByUserId").value(multiUser.getId().toString()))
                        .andExpect(jsonPath("$.title").value("Hipertrofia AB"))
                        .andExpect(jsonPath("$.goal").value("Ganho de massa muscular"))
                        .andExpect(
                                jsonPath("$.notes")
                                        .value("Aquecer 10min\nProgredir carga na última série"))
                        .andExpect(jsonPath("$.status").value("DRAFT"))
                        .andExpect(jsonPath("$.startsOn").value("2026-12-15"))
                        .andExpect(jsonPath("$.endsOn").value("2027-02-15"))
                        .andReturn();
        assertThat(secondCreateResult.getResponse().getContentAsString()).doesNotContain("academyId");
        UUID secondPlanId =
                UUID.fromString(
                        objectMapper
                                .readTree(secondCreateResult.getResponse().getContentAsString())
                                .get("id")
                                .asText());

        // 3) Aluno PENDING_ACTIVATION com vínculo ativo também permite criar ficha em rascunho
        MvcResult pendingCreateResult =
                mockMvc.perform(
                                post("/api/v1/students/{studentId}/workout-plans", pendingAlphaStudent.student().getId())
                                        .header("Authorization", "Bearer " + profAlphaToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"title\":\"Treino Inicial Pendente\",\"startsOn\":\"2026-12-20\",\"endsOn\":\"2026-12-20\"}"))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.studentId").value(pendingAlphaStudent.student().getId().toString()))
                        .andExpect(jsonPath("$.startsOn").value("2026-12-20"))
                        .andExpect(jsonPath("$.endsOn").value("2026-12-20"))
                        .andReturn();
        UUID pendingPlanId =
                UUID.fromString(
                        objectMapper
                                .readTree(pendingCreateResult.getResponse().getContentAsString())
                                .get("id")
                                .asText());

        // Ficha na Academia Beta não deve aparecer na Alpha
        mockMvc.perform(
                        post("/api/v1/students/{studentId}/workout-plans", betaStudent.student().getId())
                                .header("Authorization", "Bearer " + profBetaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Ficha Exclusiva Beta\"}"))
                .andExpect(status().isCreated());

        // 4) Consulta individual e listagem ordenada mais recente primeiro (multi-academia com header)
        MvcResult getPlanResult =
                mockMvc.perform(
                                get("/api/v1/workout-plans/{workoutPlanId}", secondPlanId)
                                        .header("Authorization", "Bearer " + multiToken)
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                academyAlpha.getId().toString()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.id").value(secondPlanId.toString()))
                        .andExpect(jsonPath("$.title").value("Hipertrofia AB"))
                        .andReturn();
        assertThat(getPlanResult.getResponse().getContentAsString()).doesNotContain("academyId");

        MvcResult listResult =
                mockMvc.perform(
                                get(
                                                "/api/v1/students/{studentId}/workout-plans",
                                                activeAlphaStudent.student().getId())
                                        .header("Authorization", "Bearer " + profAlphaToken))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$", Matchers.hasSize(2)))
                        .andExpect(jsonPath("$[0].id").value(secondPlanId.toString()))
                        .andExpect(jsonPath("$[1].id").value(firstPlanId.toString()))
                        .andReturn();
        assertThat(listResult.getResponse().getContentAsString()).doesNotContain("academyId");

        mockMvc.perform(
                        get(
                                        "/api/v1/students/{studentId}/workout-plans",
                                        activeAlphaStudent.student().getId())
                                .header("Authorization", "Bearer " + multiToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyAlpha.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", Matchers.hasSize(2)))
                .andExpect(jsonPath("$[0].id").value(secondPlanId.toString()))
                .andExpect(jsonPath("$[1].id").value(firstPlanId.toString()));

        // 4b) Edição de metadados em DRAFT, limpeza de opcionais, edição em RELEASED e bloqueio em ARCHIVED
        String editDraftBody =
                """
                {
                  "title": "  Adaptação Revisada  ",
                  "goal": "  Resistência muscular localizada  ",
                  "notes": "  Linha A\\nLinha B  ",
                  "startsOn": "2026-12-16",
                  "endsOn": "2027-01-31"
                }
                """;
        MvcResult editDraftResult =
                mockMvc.perform(
                                put("/api/v1/workout-plans/{workoutPlanId}", firstPlanId)
                                        .header("Authorization", "Bearer " + multiToken)
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                academyAlpha.getId().toString())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(editDraftBody))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.id").value(firstPlanId.toString()))
                        .andExpect(jsonPath("$.studentId").value(activeAlphaStudent.student().getId().toString()))
                        .andExpect(jsonPath("$.createdByUserId").value(profAlpha.getId().toString()))
                        .andExpect(jsonPath("$.sourcePlanId").value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.status").value("DRAFT"))
                        .andExpect(jsonPath("$.title").value("Adaptação Revisada"))
                        .andExpect(jsonPath("$.goal").value("Resistência muscular localizada"))
                        .andExpect(jsonPath("$.notes").value("Linha A\nLinha B"))
                        .andExpect(jsonPath("$.startsOn").value("2026-12-16"))
                        .andExpect(jsonPath("$.endsOn").value("2027-01-31"))
                        .andReturn();
        assertThat(editDraftResult.getResponse().getContentAsString()).doesNotContain("academyId");
        JsonNode editDraftJson = objectMapper.readTree(editDraftResult.getResponse().getContentAsString());
        assertThat(Instant.parse(editDraftJson.get("updatedAt").asText()))
                .isAfterOrEqualTo(Instant.parse(editDraftJson.get("createdAt").asText()));

        // Limpeza de objetivo, vigência e observações na ficha DRAFT
        mockMvc.perform(
                        put("/api/v1/workout-plans/{workoutPlanId}", firstPlanId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Adaptação Sem Opcionais\",\"goal\":\"   \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Adaptação Sem Opcionais"))
                .andExpect(jsonPath("$.goal").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.notes").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.startsOn").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.endsOn").value(Matchers.nullValue()));

        // Liberar secondPlanId e validar edição preservando status=RELEASED e releasedAt
        WorkoutPlan releasedPlan = workoutPlanRepository.findById(secondPlanId).orElseThrow();
        releasedPlan.release(FIXED_NOW.plusSeconds(30));
        workoutPlanRepository.saveAndFlush(releasedPlan);

        mockMvc.perform(
                        put("/api/v1/workout-plans/{workoutPlanId}", secondPlanId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "title": "Hipertrofia AB Liberada",
                                          "goal": "Força máxima",
                                          "notes": "Manter cadência controlada",
                                          "startsOn": "2026-12-20",
                                          "endsOn": "2027-03-20"
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RELEASED"))
                .andExpect(jsonPath("$.releasedAt").isNotEmpty())
                .andExpect(jsonPath("$.title").value("Hipertrofia AB Liberada"))
                .andExpect(jsonPath("$.goal").value("Força máxima"))
                .andExpect(jsonPath("$.notes").value("Manter cadência controlada"))
                .andExpect(jsonPath("$.startsOn").value("2026-12-20"))
                .andExpect(jsonPath("$.endsOn").value("2027-03-20"));

        mockMvc.perform(
                        get("/api/v1/workout-plans/{workoutPlanId}", secondPlanId)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RELEASED"))
                .andExpect(jsonPath("$.title").value("Hipertrofia AB Liberada"));

        // Arquivar firstPlanId e confirmar bloqueio 422 preservando dados no banco
        WorkoutPlan archivedPlan = workoutPlanRepository.findById(firstPlanId).orElseThrow();
        archivedPlan.archive(FIXED_NOW.plusSeconds(45));
        workoutPlanRepository.saveAndFlush(archivedPlan);

        mockMvc.perform(
                        put("/api/v1/workout-plans/{workoutPlanId}", firstPlanId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Tentativa em Arquivada\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(
                        jsonPath("$.detail")
                                .value("Ficha de treino arquivada não pode ser alterada."));

        mockMvc.perform(
                        get("/api/v1/workout-plans/{workoutPlanId}", firstPlanId)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ARCHIVED"))
                .andExpect(jsonPath("$.title").value("Adaptação Sem Opcionais"));

        // Aluno PENDING_ACTIVATION com vínculo ativo permite PUT
        mockMvc.perform(
                        put("/api/v1/workout-plans/{workoutPlanId}", pendingPlanId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Treino Pendente Atualizado\",\"goal\":\"Adaptação\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Treino Pendente Atualizado"))
                .andExpect(jsonPath("$.goal").value("Adaptação"));

        // 5) Desativar vínculo de aluno bloqueia POST e PUT (422), mas preserva GET histórico e individual (200)
        UserAcademyMembership deactivatedMembership = activeAlphaStudent.membership();
        deactivatedMembership.deactivate(FIXED_NOW.plusSeconds(60));
        membershipRepository.saveAndFlush(deactivatedMembership);

        mockMvc.perform(
                        post("/api/v1/students/{studentId}/workout-plans", activeAlphaStudent.student().getId())
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Bloqueada Vínculo Inativo\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(
                        jsonPath("$.detail")
                                .value("Vínculo de aluno inativo não permite criar ficha de treino."));

        mockMvc.perform(
                        put("/api/v1/workout-plans/{workoutPlanId}", secondPlanId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Bloqueada Edição Vínculo Inativo\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(
                        jsonPath("$.detail")
                                .value("Vínculo de aluno inativo não permite alterar ficha de treino."));

        mockMvc.perform(
                        get(
                                        "/api/v1/students/{studentId}/workout-plans",
                                        activeAlphaStudent.student().getId())
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", Matchers.hasSize(2)))
                .andExpect(jsonPath("$[0].id").value(secondPlanId.toString()))
                .andExpect(jsonPath("$[0].title").value("Hipertrofia AB Liberada"))
                .andExpect(jsonPath("$[1].id").value(firstPlanId.toString()));

        mockMvc.perform(
                        get("/api/v1/workout-plans/{workoutPlanId}", firstPlanId)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(firstPlanId.toString()));

        // 6) Desativar usuário global do aluno (mantendo vínculo ativo) bloqueia POST e PUT (422) e preserva GET (200)
        User deactivatedUser = pendingAlphaStudent.user();
        deactivatedUser.deactivate();
        userRepository.saveAndFlush(deactivatedUser);

        mockMvc.perform(
                        post("/api/v1/students/{studentId}/workout-plans", pendingAlphaStudent.student().getId())
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Bloqueada Usuário Inativo\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(
                        jsonPath("$.detail")
                                .value("Conta de usuário desativada não permite criar ficha de treino."));

        mockMvc.perform(
                        put("/api/v1/workout-plans/{workoutPlanId}", pendingPlanId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Bloqueada Edição Usuário Inativo\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(
                        jsonPath("$.detail")
                                .value("Conta de usuário desativada não permite alterar ficha de treino."));

        mockMvc.perform(
                        get(
                                        "/api/v1/students/{studentId}/workout-plans",
                                        pendingAlphaStudent.student().getId())
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", Matchers.hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(pendingPlanId.toString()))
                .andExpect(jsonPath("$[0].title").value("Treino Pendente Atualizado"));
    }

    @Test
    void enforcesSecurityAntiEnumerationDeactivatedAcademyAndValidationRules() throws Exception {
        String password = "SecurityWorkout!2026";
        Academy academyAlpha = academyRepository.saveAndFlush(Academy.create("Academia Alpha"));
        Academy academyBeta = academyRepository.saveAndFlush(Academy.create("Academia Beta"));
        Academy academyGamma = academyRepository.saveAndFlush(Academy.create("Academia Gamma"));

        User platformAdmin =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Admin SaaS",
                                "admin.workout@fitmanager.com",
                                passwordEncoder.encode(password),
                                true));
        String platformAdminToken = loginAndExtractToken(platformAdmin.getEmail(), password);

        User noMembershipUser =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Sem Vinculo",
                                "semvinculo.workout@fitmanager.com",
                                passwordEncoder.encode(password),
                                false));
        String noMembershipToken = loginAndExtractToken(noMembershipUser.getEmail(), password);

        User profAlpha =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Prof Alpha",
                                "prof.sec.alpha@fitmanager.com",
                                passwordEncoder.encode(password),
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(profAlpha, academyAlpha, MembershipRole.PROFESSIONAL));
        String profAlphaToken = loginAndExtractToken(profAlpha.getEmail(), password);

        User profBeta =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Prof Beta",
                                "prof.sec.beta@fitmanager.com",
                                passwordEncoder.encode(password),
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(profBeta, academyBeta, MembershipRole.PROFESSIONAL));
        String profBetaToken = loginAndExtractToken(profBeta.getEmail(), password);

        User profGamma =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Prof Gamma",
                                "prof.sec.gamma@fitmanager.com",
                                passwordEncoder.encode(password),
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(profGamma, academyGamma, MembershipRole.PROFESSIONAL));
        String profGammaToken = loginAndExtractToken(profGamma.getEmail(), password);

        User multiUser =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Multi Sec",
                                "multi.sec@fitmanager.com",
                                passwordEncoder.encode(password),
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(multiUser, academyAlpha, MembershipRole.PROFESSIONAL));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(multiUser, academyBeta, MembershipRole.STUDENT));
        String multiToken = loginAndExtractToken(multiUser.getEmail(), password);

        StudentFixture studentAlpha =
                createActiveStudent(academyAlpha, "Aluno Alpha Sec", "aluno.sec.alpha@fitmanager.com", password);
        String studentAlphaToken = loginAndExtractToken("aluno.sec.alpha@fitmanager.com", password);
        StudentFixture studentBeta =
                createActiveStudent(academyBeta, "Aluno Beta Sec", "aluno.sec.beta@fitmanager.com", password);
        StudentFixture studentGamma =
                createActiveStudent(academyGamma, "Aluno Gamma Sec", "aluno.sec.gamma@fitmanager.com", password);

        MvcResult betaPlanResult =
                mockMvc.perform(
                                post("/api/v1/students/{studentId}/workout-plans", studentBeta.student().getId())
                                        .header("Authorization", "Bearer " + profBetaToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"title\":\"Ficha Beta\"}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        UUID betaPlanId =
                UUID.fromString(
                        objectMapper
                                .readTree(betaPlanResult.getResponse().getContentAsString())
                                .get("id")
                                .asText());

        MvcResult gammaPlanResult =
                mockMvc.perform(
                                post("/api/v1/students/{studentId}/workout-plans", studentGamma.student().getId())
                                        .header("Authorization", "Bearer " + profGammaToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"title\":\"Ficha Gamma\"}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        UUID gammaPlanId =
                UUID.fromString(
                        objectMapper
                                .readTree(gammaPlanResult.getResponse().getContentAsString())
                                .get("id")
                                .asText());

        MvcResult alphaPlanResult =
                mockMvc.perform(
                                post("/api/v1/students/{studentId}/workout-plans", studentAlpha.student().getId())
                                        .header("Authorization", "Bearer " + profAlphaToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"title\":\"Ficha Alpha\"}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        UUID alphaPlanId =
                UUID.fromString(
                        objectMapper
                                .readTree(alphaPlanResult.getResponse().getContentAsString())
                                .get("id")
                                .asText());

        // 401 sem token
        mockMvc.perform(
                        post("/api/v1/students/{studentId}/workout-plans", studentAlpha.student().getId())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Sem Auth\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/workout-plans/{workoutPlanId}", betaPlanId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        get(
                                "/api/v1/students/{studentId}/workout-plans",
                                studentAlpha.student().getId()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        put("/api/v1/workout-plans/{workoutPlanId}", alphaPlanId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Sem Auth Put\"}"))
                .andExpect(status().isUnauthorized());

        // 403 para STUDENT, PLATFORM_ADMIN e usuário comum sem vínculo PROFESSIONAL
        for (String forbiddenToken :
                List.of(studentAlphaToken, platformAdminToken, noMembershipToken)) {
            mockMvc.perform(
                            post("/api/v1/students/{studentId}/workout-plans", studentAlpha.student().getId())
                                    .header("Authorization", "Bearer " + forbiddenToken)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"title\":\"Não Autorizado\"}"))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            get("/api/v1/workout-plans/{workoutPlanId}", gammaPlanId)
                                    .header("Authorization", "Bearer " + forbiddenToken))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            get(
                                            "/api/v1/students/{studentId}/workout-plans",
                                            studentAlpha.student().getId())
                                    .header("Authorization", "Bearer " + forbiddenToken))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            put("/api/v1/workout-plans/{workoutPlanId}", alphaPlanId)
                                    .header("Authorization", "Bearer " + forbiddenToken)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"title\":\"Não Autorizado Put\"}"))
                    .andExpect(status().isForbidden());
        }

        // 403 para profissional único da Alpha enviando header estrangeiro da Beta
        mockMvc.perform(
                        post("/api/v1/students/{studentId}/workout-plans", studentBeta.student().getId())
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Header Estrangeiro\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/workout-plans/{workoutPlanId}", betaPlanId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString()))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/students/{studentId}/workout-plans", studentBeta.student().getId())
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString()))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        put("/api/v1/workout-plans/{workoutPlanId}", betaPlanId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Header Estrangeiro Put\"}"))
                .andExpect(status().isForbidden());

        // 422 para multi-academia sem X-Academy-Id e 403 quando X-Academy-Id aponta para academia onde só é STUDENT
        mockMvc.perform(
                        post("/api/v1/students/{studentId}/workout-plans", studentAlpha.student().getId())
                                .header("Authorization", "Bearer " + multiToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Sem Header\"}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        get("/api/v1/workout-plans/{workoutPlanId}", gammaPlanId)
                                .header("Authorization", "Bearer " + multiToken))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        get("/api/v1/students/{studentId}/workout-plans", studentAlpha.student().getId())
                                .header("Authorization", "Bearer " + multiToken))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        put("/api/v1/workout-plans/{workoutPlanId}", alphaPlanId)
                                .header("Authorization", "Bearer " + multiToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Sem Header Put\"}"))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(
                        post("/api/v1/students/{studentId}/workout-plans", studentBeta.student().getId())
                                .header("Authorization", "Bearer " + multiToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Role Errada na Beta\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/workout-plans/{workoutPlanId}", betaPlanId)
                                .header("Authorization", "Bearer " + multiToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString()))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/students/{studentId}/workout-plans", studentBeta.student().getId())
                                .header("Authorization", "Bearer " + multiToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString()))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        put("/api/v1/workout-plans/{workoutPlanId}", betaPlanId)
                                .header("Authorization", "Bearer " + multiToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBeta.getId().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Role Errada na Beta Put\"}"))
                .andExpect(status().isForbidden());

        // Anti-enumeração cross-academy: 404 uniforme entre UUID inexistente e recurso de outra academia
        UUID randomId = UUID.randomUUID();
        MvcResult crossStudentPost =
                mockMvc.perform(
                                post("/api/v1/students/{studentId}/workout-plans", studentBeta.student().getId())
                                        .header("Authorization", "Bearer " + profAlphaToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"title\":\"Cross Student\"}"))
                        .andExpect(status().isNotFound())
                        .andReturn();
        MvcResult missingStudentPost =
                mockMvc.perform(
                                post("/api/v1/students/{studentId}/workout-plans", randomId)
                                        .header("Authorization", "Bearer " + profAlphaToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"title\":\"Missing Student\"}"))
                        .andExpect(status().isNotFound())
                        .andReturn();
        assertThat(readDetail(crossStudentPost)).isEqualTo(readDetail(missingStudentPost));

        MvcResult crossStudentList =
                mockMvc.perform(
                                get("/api/v1/students/{studentId}/workout-plans", studentBeta.student().getId())
                                        .header("Authorization", "Bearer " + profAlphaToken))
                        .andExpect(status().isNotFound())
                        .andReturn();
        MvcResult missingStudentList =
                mockMvc.perform(
                                get("/api/v1/students/{studentId}/workout-plans", randomId)
                                        .header("Authorization", "Bearer " + profAlphaToken))
                        .andExpect(status().isNotFound())
                        .andReturn();
        assertThat(readDetail(crossStudentList)).isEqualTo(readDetail(missingStudentList));

        MvcResult crossPlanGet =
                mockMvc.perform(
                                get("/api/v1/workout-plans/{workoutPlanId}", betaPlanId)
                                        .header("Authorization", "Bearer " + profAlphaToken))
                        .andExpect(status().isNotFound())
                        .andReturn();
        MvcResult missingPlanGet =
                mockMvc.perform(
                                get("/api/v1/workout-plans/{workoutPlanId}", randomId)
                                        .header("Authorization", "Bearer " + profAlphaToken))
                        .andExpect(status().isNotFound())
                        .andReturn();
        assertThat(readDetail(crossPlanGet)).isEqualTo(readDetail(missingPlanGet));

        MvcResult crossPlanPut =
                mockMvc.perform(
                                put("/api/v1/workout-plans/{workoutPlanId}", betaPlanId)
                                        .header("Authorization", "Bearer " + profAlphaToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"title\":\"Cross Put\"}"))
                        .andExpect(status().isNotFound())
                        .andReturn();
        MvcResult missingPlanPut =
                mockMvc.perform(
                                put("/api/v1/workout-plans/{workoutPlanId}", randomId)
                                        .header("Authorization", "Bearer " + profAlphaToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"title\":\"Missing Put\"}"))
                        .andExpect(status().isNotFound())
                        .andReturn();
        assertThat(readDetail(crossPlanPut)).isEqualTo(readDetail(missingPlanPut));

        // Bean Validation 400 (sem rejectedValue) + datas inválidas/caracteres de controle -> 422
        String tooLongGoal = "g".repeat(WorkoutPlan.MAX_GOAL_LENGTH + 1);
        MvcResult invalidBeanResult =
                mockMvc.perform(
                                post("/api/v1/students/{studentId}/workout-plans", studentAlpha.student().getId())
                                        .header("Authorization", "Bearer " + profAlphaToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"title\":\"   \",\"goal\":\""
                                                        + tooLongGoal
                                                        + "\"}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                        .andReturn();
        assertThat(invalidBeanResult.getResponse().getContentAsString())
                .doesNotContain("rejectedValue")
                .doesNotContain(tooLongGoal);

        mockMvc.perform(
                        post("/api/v1/students/{studentId}/workout-plans", studentAlpha.student().getId())
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Ficha\",\"startsOn\":\"15/12/2026\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(
                        get("/api/v1/students/{studentId}/workout-plans", studentAlpha.student().getId())
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        "not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(
                        get("/api/v1/workout-plans/{workoutPlanId}", "invalid-uuid")
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(
                        post("/api/v1/students/{studentId}/workout-plans", "invalid-uuid")
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Ficha\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(
                        post("/api/v1/students/{studentId}/workout-plans", studentAlpha.student().getId())
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Treino\\nProibido\"}"))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(
                        post("/api/v1/students/{studentId}/workout-plans", studentAlpha.student().getId())
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"title\":\"Treino\",\"goal\":\"Objetivo\\u0000Proibido\"}"))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(
                        post("/api/v1/students/{studentId}/workout-plans", studentAlpha.student().getId())
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Treino\",\"notes\":\"Nota\\u0000Proibida\"}"))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(
                        post("/api/v1/students/{studentId}/workout-plans", studentAlpha.student().getId())
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"title\":\"Vigência Invertida\",\"startsOn\":\"2026-12-20\",\"endsOn\":\"2026-12-19\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        // Validações 400 e regras de domínio 422 no PUT
        MvcResult invalidPutBeanResult =
                mockMvc.perform(
                                put("/api/v1/workout-plans/{workoutPlanId}", alphaPlanId)
                                        .header("Authorization", "Bearer " + profAlphaToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"title\":\"   \",\"goal\":\""
                                                        + tooLongGoal
                                                        + "\"}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                        .andReturn();
        assertThat(invalidPutBeanResult.getResponse().getContentAsString())
                .doesNotContain("rejectedValue")
                .doesNotContain(tooLongGoal);

        mockMvc.perform(
                        put("/api/v1/workout-plans/{workoutPlanId}", alphaPlanId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Ficha\",\"endsOn\":\"20/02/2027\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(
                        put("/api/v1/workout-plans/{workoutPlanId}", alphaPlanId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        "not-a-uuid")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Ficha\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(
                        put("/api/v1/workout-plans/{workoutPlanId}", "invalid-uuid")
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Ficha\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(
                        put("/api/v1/workout-plans/{workoutPlanId}", alphaPlanId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Treino\\nProibido\"}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        put("/api/v1/workout-plans/{workoutPlanId}", alphaPlanId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Treino\",\"goal\":\"Meta\\u0000Proibida\"}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        put("/api/v1/workout-plans/{workoutPlanId}", alphaPlanId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Treino\",\"notes\":\"Nota\\u0000Proibida\"}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        put("/api/v1/workout-plans/{workoutPlanId}", alphaPlanId)
                                .header("Authorization", "Bearer " + profAlphaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"title\":\"Vigência Invertida\",\"startsOn\":\"2026-12-20\",\"endsOn\":\"2026-12-19\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        // Academia desativada após login bloqueia todos os endpoints com 403
        academyGamma.deactivate(FIXED_NOW.plusSeconds(120));
        academyRepository.saveAndFlush(academyGamma);

        mockMvc.perform(
                        post("/api/v1/students/{studentId}/workout-plans", studentGamma.student().getId())
                                .header("Authorization", "Bearer " + profGammaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Academia Inativa\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/workout-plans/{workoutPlanId}", gammaPlanId)
                                .header("Authorization", "Bearer " + profGammaToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/students/{studentId}/workout-plans", studentGamma.student().getId())
                                .header("Authorization", "Bearer " + profGammaToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        put("/api/v1/workout-plans/{workoutPlanId}", gammaPlanId)
                                .header("Authorization", "Bearer " + profGammaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Academia Inativa Put\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void releasesDraftPlansReplacesPreviousAtomicallyPreservesHistoryAndHandlesConcurrencyInPostgres()
            throws Exception {
        UUID seededSupinoRetoId = UUID.fromString("10000000-0000-4000-8000-000000000001");
        LocalDate todayUtc = LocalDate.ofInstant(Instant.now(clock), ZoneOffset.UTC);
        String password = "Release!2026";

        Academy academyAlpha = academyRepository.saveAndFlush(Academy.create("Academia Alpha T8"));
        Academy academyBeta = academyRepository.saveAndFlush(Academy.create("Academia Beta T8"));

        String profAlphaToken =
                createProfessionalAndLogin(academyAlpha, "prof.t8.alpha@fitmanager.com", password);
        String profBetaToken =
                createProfessionalAndLogin(academyBeta, "prof.t8.beta@fitmanager.com", password);

        User multiUser =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Multi T8",
                                "multi.t8@fitmanager.com",
                                passwordEncoder.encode(password),
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(multiUser, academyAlpha, MembershipRole.PROFESSIONAL));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(multiUser, academyBeta, MembershipRole.STUDENT));
        String multiToken = loginAndExtractToken(multiUser.getEmail(), password);

        StudentFixture activeStudent =
                createActiveStudent(
                        academyAlpha, "Aluno T8", "aluno.t8.alpha@fitmanager.com", password);
        String studentAlphaToken =
                loginAndExtractToken(activeStudent.user().getEmail(), password);
        StudentFixture pendingStudent =
                createPendingStudent(
                        academyAlpha, "Aluno Pendente T8", "pendente.t8.alpha@fitmanager.com");
        StudentFixture betaStudent =
                createActiveStudent(
                        academyBeta, "Aluno Beta T8", "aluno.t8.beta@fitmanager.com", password);

        UUID customAlphaExerciseId =
                readId(
                        mockMvc.perform(
                                        post("/api/v1/exercises")
                                                .header(
                                                        "Authorization",
                                                        "Bearer " + profAlphaToken)
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content(
                                                        "{\"name\":\"Crucifixo T8\",\"muscleGroup\":\"CHEST\"}"))
                                .andExpect(status().isCreated())
                                .andReturn());

        // 1) Pré-condições de estrutura e preservação de exercício desativado antes da liberação
        UUID plan1Id =
                createWorkoutPlanWithDates(
                        profAlphaToken,
                        activeStudent.student().getId(),
                        "Ciclo 1",
                        todayUtc.plusDays(1),
                        todayUtc.plusDays(30));
        mockMvc.perform(
                        patch("/api/v1/workout-plans/{workoutPlanId}/release", plan1Id)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isUnprocessableEntity());

        UUID plan1DayA = createDay(profAlphaToken, plan1Id, "A", "Peito");
        UUID plan1DayB = createDay(profAlphaToken, plan1Id, "B", "Costas");
        addExerciseToDay(profAlphaToken, plan1Id, plan1DayA, seededSupinoRetoId);

        // Divisão B ainda vazia -> 422
        mockMvc.perform(
                        patch("/api/v1/workout-plans/{workoutPlanId}/release", plan1Id)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isUnprocessableEntity());

        addExerciseToDay(profAlphaToken, plan1Id, plan1DayB, customAlphaExerciseId);
        // Desativa exercício já vinculado: liberação ainda é permitida (REGRAS_DE_NEGOCIO §4.5)
        mockMvc.perform(
                        patch("/api/v1/exercises/{exerciseId}/deactivate", customAlphaExerciseId)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isOk());

        MvcResult release1Result =
                mockMvc.perform(
                                patch("/api/v1/workout-plans/{workoutPlanId}/release", plan1Id)
                                        .header("Authorization", "Bearer " + multiToken)
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                academyAlpha.getId().toString()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.id").value(plan1Id.toString()))
                        .andExpect(jsonPath("$.status").value("RELEASED"))
                        .andExpect(jsonPath("$.releasedAt").isNotEmpty())
                        .andExpect(jsonPath("$.archivedAt").value(Matchers.nullValue()))
                        .andReturn();
        assertThat(release1Result.getResponse().getContentAsString()).doesNotContain("academyId");

        // 2) Rascunhos coexistem com RELEASED; falhas (sem divisão / endsOn vencido) não arquivam plan1
        UUID expiredDraftId =
                createWorkoutPlanWithDates(
                        profAlphaToken,
                        activeStudent.student().getId(),
                        "Ciclo Expirado",
                        todayUtc.minusDays(10),
                        todayUtc.minusDays(1));
        UUID expiredDayId = createDay(profAlphaToken, expiredDraftId, "A", "Full");
        addExerciseToDay(profAlphaToken, expiredDraftId, expiredDayId, seededSupinoRetoId);
        mockMvc.perform(
                        patch("/api/v1/workout-plans/{workoutPlanId}/release", expiredDraftId)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isUnprocessableEntity());

        UUID plan2Id =
                createWorkoutPlanWithDates(
                        profAlphaToken,
                        activeStudent.student().getId(),
                        "Ciclo 2",
                        todayUtc,
                        todayUtc);
        UUID plan2DayId = createDay(profAlphaToken, plan2Id, "A", "Superior");
        addExerciseToDay(profAlphaToken, plan2Id, plan2DayId, seededSupinoRetoId);

        // Antes de liberar plan2, plan1 segue RELEASED e plan2 segue DRAFT
        mockMvc.perform(
                        get("/api/v1/workout-plans/{workoutPlanId}", plan1Id)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RELEASED"));

        // Libera plan2 -> arquiva plan1 automaticamente na mesma transação
        mockMvc.perform(
                        patch("/api/v1/workout-plans/{workoutPlanId}/release", plan2Id)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RELEASED"))
                .andExpect(jsonPath("$.releasedAt").isNotEmpty());

        mockMvc.perform(
                        get("/api/v1/workout-plans/{workoutPlanId}", plan1Id)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ARCHIVED"))
                .andExpect(jsonPath("$.releasedAt").isNotEmpty())
                .andExpect(jsonPath("$.archivedAt").isNotEmpty());

        // Já RELEASED e ARCHIVED retornam 422 no /release
        mockMvc.perform(
                        patch("/api/v1/workout-plans/{workoutPlanId}/release", plan2Id)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        patch("/api/v1/workout-plans/{workoutPlanId}/release", plan1Id)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isUnprocessableEntity());

        // 3) Concorrência real em 2 liberações simultâneas para o mesmo aluno
        UUID concurrentPlanAId =
                createPopulatedDraft(
                        profAlphaToken,
                        activeStudent.student().getId(),
                        "Concorrente A",
                        seededSupinoRetoId);
        UUID concurrentPlanBId =
                createPopulatedDraft(
                        profAlphaToken,
                        activeStudent.student().getId(),
                        "Concorrente B",
                        seededSupinoRetoId);

        CyclicBarrier barrier = new CyclicBarrier(2);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> releaseTaskA =
                    () -> {
                        barrier.await(5, TimeUnit.SECONDS);
                        return mockMvc.perform(
                                        patch(
                                                        "/api/v1/workout-plans/{workoutPlanId}/release",
                                                        concurrentPlanAId)
                                                .header("Authorization", "Bearer " + profAlphaToken))
                                .andReturn()
                                .getResponse()
                                .getStatus();
                    };
            Callable<Integer> releaseTaskB =
                    () -> {
                        barrier.await(5, TimeUnit.SECONDS);
                        return mockMvc.perform(
                                        patch(
                                                        "/api/v1/workout-plans/{workoutPlanId}/release",
                                                        concurrentPlanBId)
                                                .header("Authorization", "Bearer " + profAlphaToken))
                                .andReturn()
                                .getResponse()
                                .getStatus();
                    };
            Future<Integer> statusA = executor.submit(releaseTaskA);
            Future<Integer> statusB = executor.submit(releaseTaskB);
            assertThat(statusA.get(15, TimeUnit.SECONDS)).isEqualTo(200);
            assertThat(statusB.get(15, TimeUnit.SECONDS)).isEqualTo(200);
        } finally {
            executor.shutdownNow();
        }

        List<WorkoutPlan> studentPlans =
                workoutPlanRepository.findAllByStudentIdAndAcademyIdOrderByCreatedAtDescIdDesc(
                        activeStudent.student().getId(), academyAlpha.getId());
        long releasedCount = studentPlans.stream().filter(WorkoutPlan::isReleased).count();
        assertThat(releasedCount).isEqualTo(1);
        assertThat(workoutPlanRepository.findReleasedByStudentIdAndAcademyId(
                        activeStudent.student().getId(), academyAlpha.getId()))
                .get()
                .extracting(WorkoutPlan::getId)
                .isIn(concurrentPlanAId, concurrentPlanBId);
        assertThat(workoutPlanRepository.findById(plan2Id)).get().matches(WorkoutPlan::isArchived);

        // 3b) Concorrência real em 2 liberações simultâneas da MESMA ficha (200 + 422, valida ausencia de L1 stale)
        UUID samePlanConcurrentId =
                createPopulatedDraft(
                        profAlphaToken,
                        activeStudent.student().getId(),
                        "Concorrente Mesmo ID",
                        seededSupinoRetoId);
        CyclicBarrier samePlanBarrier = new CyclicBarrier(2);
        ExecutorService samePlanExecutor = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> samePlanReleaseTask =
                    () -> {
                        samePlanBarrier.await(5, TimeUnit.SECONDS);
                        return mockMvc.perform(
                                        patch(
                                                        "/api/v1/workout-plans/{workoutPlanId}/release",
                                                        samePlanConcurrentId)
                                                .header("Authorization", "Bearer " + profAlphaToken))
                                .andReturn()
                                .getResponse()
                                .getStatus();
                    };
            Future<Integer> firstAttempt = samePlanExecutor.submit(samePlanReleaseTask);
            Future<Integer> secondAttempt = samePlanExecutor.submit(samePlanReleaseTask);
            assertThat(
                            List.of(
                                    firstAttempt.get(15, TimeUnit.SECONDS),
                                    secondAttempt.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(200, 422);
        } finally {
            samePlanExecutor.shutdownNow();
        }
        assertThat(workoutPlanRepository.findById(samePlanConcurrentId))
                .get()
                .matches(WorkoutPlan::isReleased);

        // 4) PENDING_ACTIVATION libera OK; aluno desativado e UserStatus.INACTIVE bloqueiam com 422 sem arquivar atual
        UUID pendingPlan1Id =
                createPopulatedDraft(
                        profAlphaToken,
                        pendingStudent.student().getId(),
                        "Pendente 1",
                        seededSupinoRetoId);
        UUID pendingPlan2Id =
                createPopulatedDraft(
                        profAlphaToken,
                        pendingStudent.student().getId(),
                        "Pendente 2",
                        seededSupinoRetoId);
        mockMvc.perform(
                        patch("/api/v1/workout-plans/{workoutPlanId}/release", pendingPlan1Id)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RELEASED"));

        mockMvc.perform(
                        patch(
                                        "/api/v1/students/{studentId}/deactivate",
                                        pendingStudent.student().getId())
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isOk());
        mockMvc.perform(
                        patch("/api/v1/workout-plans/{workoutPlanId}/release", pendingPlan2Id)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isUnprocessableEntity());
        assertThat(workoutPlanRepository.findById(pendingPlan1Id))
                .get()
                .matches(WorkoutPlan::isReleased);

        StudentFixture inactiveUserStudent =
                createActiveStudent(
                        academyAlpha, "Aluno User Inativo T8", "user.inativo.t8@fitmanager.com", password);
        UUID inactiveUserPlan1Id =
                createPopulatedDraft(
                        profAlphaToken,
                        inactiveUserStudent.student().getId(),
                        "User Inativo 1",
                        seededSupinoRetoId);
        UUID inactiveUserPlan2Id =
                createPopulatedDraft(
                        profAlphaToken,
                        inactiveUserStudent.student().getId(),
                        "User Inativo 2",
                        seededSupinoRetoId);
        mockMvc.perform(
                        patch("/api/v1/workout-plans/{workoutPlanId}/release", inactiveUserPlan1Id)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isOk());
        inactiveUserStudent.user().deactivate();
        userRepository.saveAndFlush(inactiveUserStudent.user());
        mockMvc.perform(
                        patch("/api/v1/workout-plans/{workoutPlanId}/release", inactiveUserPlan2Id)
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isUnprocessableEntity());
        assertThat(workoutPlanRepository.findById(inactiveUserPlan1Id))
                .get()
                .matches(WorkoutPlan::isReleased);

        // 5) Anti-enumeração 404 cross-academy e matriz 401/403/422/400
        UUID betaPlanId =
                createPopulatedDraft(
                        profBetaToken, betaStudent.student().getId(), "Ficha Beta", seededSupinoRetoId);
        MvcResult crossRelease =
                mockMvc.perform(
                                patch("/api/v1/workout-plans/{workoutPlanId}/release", betaPlanId)
                                        .header("Authorization", "Bearer " + profAlphaToken))
                        .andExpect(status().isNotFound())
                        .andReturn();
        MvcResult missingRelease =
                mockMvc.perform(
                                patch(
                                                "/api/v1/workout-plans/{workoutPlanId}/release",
                                                UUID.randomUUID())
                                        .header("Authorization", "Bearer " + profAlphaToken))
                        .andExpect(status().isNotFound())
                        .andReturn();
        assertThat(readDetail(crossRelease)).isEqualTo(readDetail(missingRelease));

        mockMvc.perform(patch("/api/v1/workout-plans/{workoutPlanId}/release", plan2Id))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        patch("/api/v1/workout-plans/{workoutPlanId}/release", plan2Id)
                                .header("Authorization", "Bearer " + studentAlphaToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        patch("/api/v1/workout-plans/{workoutPlanId}/release", plan2Id)
                                .header("Authorization", "Bearer " + multiToken))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        patch("/api/v1/workout-plans/{workoutPlanId}/release", "invalid-uuid")
                                .header("Authorization", "Bearer " + profAlphaToken))
                .andExpect(status().isBadRequest());
    }

    private UUID createWorkoutPlanWithDates(
            String token, UUID studentId, String title, LocalDate startsOn, LocalDate endsOn)
            throws Exception {
        String payload =
                startsOn == null && endsOn == null
                        ? "{\"title\":\"" + title + "\"}"
                        : "{\"title\":\""
                                + title
                                + "\",\"startsOn\":\""
                                + startsOn
                                + "\",\"endsOn\":\""
                                + endsOn
                                + "\"}";
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/students/{studentId}/workout-plans", studentId)
                                        .header("Authorization", "Bearer " + token)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(payload))
                        .andExpect(status().isCreated())
                        .andReturn();
        return readId(result);
    }

    private UUID createDay(String token, UUID planId, String divisionCode, String title)
            throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/workout-plans/{workoutPlanId}/days", planId)
                                        .header("Authorization", "Bearer " + token)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"divisionCode\":\""
                                                        + divisionCode
                                                        + "\",\"title\":\""
                                                        + title
                                                        + "\"}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        return readId(result);
    }

    private void addExerciseToDay(String token, UUID planId, UUID dayId, UUID exerciseId)
            throws Exception {
        mockMvc.perform(
                        post(
                                        "/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises",
                                        planId,
                                        dayId)
                                .header("Authorization", "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"exerciseId\":\""
                                                + exerciseId
                                                + "\",\"sets\":3,\"reps\":\"10\"}"))
                .andExpect(status().isCreated());
    }

    private UUID createPopulatedDraft(String token, UUID studentId, String title, UUID exerciseId)
            throws Exception {
        UUID planId = createPlan(token, studentId, title);
        UUID dayId = createDay(token, planId, "A", "Sessão A");
        addExerciseToDay(token, planId, dayId, exerciseId);
        return planId;
    }

    private UUID createPlan(String token, UUID studentId, String title) throws Exception {
        return createWorkoutPlanWithDates(token, studentId, title, null, null);
    }

    private record StudentFixture(User user, UserAcademyMembership membership, Student student) {}

    private StudentFixture createActiveStudent(
            Academy academy, String name, String email, String rawPassword) {
        User user =
                userRepository.saveAndFlush(
                        User.createActive(name, email, passwordEncoder.encode(rawPassword), false));
        UserAcademyMembership membership =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(user, academy, MembershipRole.STUDENT, FIXED_NOW));
        Student student =
                studentRepository.saveAndFlush(
                        Student.register(
                                academy.getId(),
                                membership.getId(),
                                user.getId(),
                                user.getName(),
                                user.getEmail(),
                                null,
                                FIXED_NOW));
        return new StudentFixture(user, membership, student);
    }

    private StudentFixture createPendingStudent(Academy academy, String name, String email) {
        User user =
                userRepository.saveAndFlush(
                        User.createPendingActivation(name, email, false, FIXED_NOW));
        UserAcademyMembership membership =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(user, academy, MembershipRole.STUDENT, FIXED_NOW));
        Student student =
                studentRepository.saveAndFlush(
                        Student.register(
                                academy.getId(),
                                membership.getId(),
                                user.getId(),
                                user.getName(),
                                user.getEmail(),
                                null,
                                FIXED_NOW));
        return new StudentFixture(user, membership, student);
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

    private String createProfessionalAndLogin(Academy academy, String email, String password)
            throws Exception {
        User prof =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Prof " + academy.getName(),
                                email,
                                passwordEncoder.encode(password),
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(prof, academy, MembershipRole.PROFESSIONAL));
        return loginAndExtractToken(email, password);
    }

    private UUID readId(MvcResult result) throws Exception {
        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private String readDetail(MvcResult result) throws Exception {
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("detail").asText();
    }
}
