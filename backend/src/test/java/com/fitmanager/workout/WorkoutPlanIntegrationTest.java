package com.fitmanager.workout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import java.time.Instant;
import java.util.List;
import java.util.UUID;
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

    private String readDetail(MvcResult result) throws Exception {
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("detail").asText();
    }
}
