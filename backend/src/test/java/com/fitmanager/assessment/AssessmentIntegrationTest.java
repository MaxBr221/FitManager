package com.fitmanager.assessment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import com.fitmanager.student.Student;
import com.fitmanager.student.StudentRepository;
import com.fitmanager.support.IntegrationTest;
import com.fitmanager.support.TestDatabaseCleaner;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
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
class AssessmentIntegrationTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-23T14:00:00Z");

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired private MockMvc mockMvc;
    @Autowired private AcademyRepository academyRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserAcademyMembershipRepository membershipRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private AssessmentRepository assessmentRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbcTemplate;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        TestDatabaseCleaner.cleanPreservingSeededStandardLibrary(jdbcTemplate);
    }

    @Test
    void fullBiometricsLifecycleRespectsAcademyIsolationStudentBlockAndDeactivatedHistory()
            throws Exception {
        String password = "Assessment!2026";
        Academy academyA = academyRepository.saveAndFlush(Academy.create("Academia Alpha"));
        Academy academyB = academyRepository.saveAndFlush(Academy.create("Academia Beta"));

        User profA = createActiveUser("Prof Alpha", "prof.a@ava.local", password, false);
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(profA, academyA, MembershipRole.PROFESSIONAL));
        String profAToken = login("prof.a@ava.local", password);

        User profB = createActiveUser("Prof Beta", "prof.b@ava.local", password, false);
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(profB, academyB, MembershipRole.PROFESSIONAL));
        String profBToken = login("prof.b@ava.local", password);

        User studentUserA = createActiveUser("Aluno A", "aluno.a@ava.local", password, false);
        UserAcademyMembership studentMemA =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(
                                studentUserA, academyA, MembershipRole.STUDENT));
        Student studentA =
                studentRepository.saveAndFlush(
                        Student.register(
                                academyA.getId(),
                                studentMemA.getId(),
                                studentUserA.getId(),
                                "Aluno A",
                                "aluno.a@ava.local",
                                null,
                                FIXED_NOW));
        String studentAToken = login("aluno.a@ava.local", password);

        // Cria avaliação com peso e altura
        MvcResult createResult =
                mockMvc.perform(
                                post("/api/v1/students/{studentId}/assessments", studentA.getId())
                                        .header("Authorization", "Bearer " + profAToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {
                                                  "weightKg": 78.5,
                                                  "heightCm": 176,
                                                  "bodyFatPercent": 15.2
                                                }
                                                """))
                        .andExpect(status().isCreated())
                        .andExpect(header().exists("Location"))
                        .andExpect(jsonPath("$.authorUserId").value(profA.getId().toString()))
                        .andExpect(
                                jsonPath("$.assessedOn")
                                        .value(LocalDate.now(ZoneOffset.UTC).toString()))
                        .andExpect(jsonPath("$.weightKg").value(78.5))
                        .andExpect(jsonPath("$.heightCm").value(176.0))
                        .andExpect(jsonPath("$.bodyFatPercent").value(15.2))
                        .andExpect(jsonPath("$.academyId").doesNotExist())
                        .andReturn();

        UUID assessmentId =
                UUID.fromString(
                        objectMapper
                                .readTree(createResult.getResponse().getContentAsString())
                                .get("id")
                                .asText());
        assertThat(createResult.getResponse().getHeader("Location"))
                .isEqualTo("http://localhost/api/v1/assessments/" + assessmentId);

        // Aluno é bloqueado com 403
        mockMvc.perform(
                        post("/api/v1/students/{studentId}/assessments", studentA.getId())
                                .header("Authorization", "Bearer " + studentAToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/assessments/{id}", assessmentId)
                                .header("Authorization", "Bearer " + studentAToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        patch("/api/v1/assessments/{id}/biometrics", assessmentId)
                                .header("Authorization", "Bearer " + studentAToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"weightKg\": 70}"))
                .andExpect(status().isForbidden());

        // Plataforma admin bloqueado com 403 (ADR-0001)
        createActiveUser("Admin Global", "admin@ava.local", password, true);
        String adminToken = login("admin@ava.local", password);
        mockMvc.perform(
                        get("/api/v1/assessments/{id}", assessmentId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());

        // Profissional de outra academia recebe 404 anti-enumeração em POST, GET e PATCH
        mockMvc.perform(
                        post("/api/v1/students/{studentId}/assessments", studentA.getId())
                                .header("Authorization", "Bearer " + profBToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        get("/api/v1/assessments/{id}", assessmentId)
                                .header("Authorization", "Bearer " + profBToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        patch("/api/v1/assessments/{id}/biometrics", assessmentId)
                                .header("Authorization", "Bearer " + profBToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"weightKg\": 90}"))
                .andExpect(status().isNotFound());

        // Profissional multi-academia: sem X-Academy-Id -> 422, com A -> 200, com B -> 404
        User multiProf = createActiveUser("Multi Prof", "multi@ava.local", password, false);
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(multiProf, academyA, MembershipRole.PROFESSIONAL));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(multiProf, academyB, MembershipRole.PROFESSIONAL));
        String multiToken = login("multi@ava.local", password);
        mockMvc.perform(
                        get("/api/v1/assessments/{id}", assessmentId)
                                .header("Authorization", "Bearer " + multiToken))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        get("/api/v1/assessments/{id}", assessmentId)
                                .header("Authorization", "Bearer " + multiToken)
                                .header("X-Academy-Id", academyA.getId()))
                .andExpect(status().isOk());
        mockMvc.perform(
                        get("/api/v1/assessments/{id}", assessmentId)
                                .header("Authorization", "Bearer " + multiToken)
                                .header("X-Academy-Id", academyB.getId()))
                .andExpect(status().isNotFound());

        // Criação com assessedOn explícito, medidas e observações opcionais
        MvcResult fullCreateResult =
                mockMvc.perform(
                                post("/api/v1/students/{studentId}/assessments", studentA.getId())
                                        .header("Authorization", "Bearer " + profAToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {
                                                  "assessedOn": "2026-12-01",
                                                  "measurements": {
                                                    "waistCm": 84.5,
                                                    "rightArmCm": 35.25
                                                  },
                                                  "observations": "  Sem dores.\\nFoco em mobilidade.  "
                                                }
                                                """))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.assessedOn").value("2026-12-01"))
                        .andExpect(jsonPath("$.weightKg").doesNotExist())
                        .andExpect(jsonPath("$.measurements.waistCm").value(84.5))
                        .andExpect(jsonPath("$.measurements.rightArmCm").value(35.25))
                        .andExpect(
                                jsonPath("$.observations")
                                        .value("Sem dores.\nFoco em mobilidade."))
                        .andReturn();
        UUID fullAssessmentId =
                UUID.fromString(
                        objectMapper
                                .readTree(fullCreateResult.getResponse().getContentAsString())
                                .get("id")
                                .asText());

        // Substitui e limpa medidas; atualiza e limpa observações; rejeita controle inválido (422)
        mockMvc.perform(
                        patch("/api/v1/assessments/{id}/measurements", fullAssessmentId)
                                .header("Authorization", "Bearer " + profAToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"chestCm\": 102.5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.measurements.chestCm").value(102.5))
                .andExpect(jsonPath("$.measurements.waistCm").doesNotExist())
                .andExpect(jsonPath("$.measurements.rightArmCm").doesNotExist());

        mockMvc.perform(
                        patch("/api/v1/assessments/{id}/observations", fullAssessmentId)
                                .header("Authorization", "Bearer " + profAToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"observations\": \"Obs\\u0000invalida\"}"))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(
                        patch("/api/v1/assessments/{id}/observations", fullAssessmentId)
                                .header("Authorization", "Bearer " + profAToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"observations\": \"   \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.observations").doesNotExist());

        // Aluno -> 403, admin -> 403 e outra academia -> 404 em measurements/observations
        mockMvc.perform(
                        patch("/api/v1/assessments/{id}/measurements", fullAssessmentId)
                                .header("Authorization", "Bearer " + studentAToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        patch("/api/v1/assessments/{id}/observations", fullAssessmentId)
                                .header("Authorization", "Bearer " + studentAToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        patch("/api/v1/assessments/{id}/measurements", fullAssessmentId)
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        patch("/api/v1/assessments/{id}/observations", fullAssessmentId)
                                .header("Authorization", "Bearer " + profBToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"observations\": \"x\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        patch("/api/v1/assessments/{id}/measurements", fullAssessmentId)
                                .header("Authorization", "Bearer " + profBToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"chestCm\": 100}"))
                .andExpect(status().isNotFound());

        // Verifica estado persistido no banco após replace/clear
        Assessment fullPersisted = assessmentRepository.findById(fullAssessmentId).orElseThrow();
        assertThat(fullPersisted.getMeasurements().getChestCm()).isEqualByComparingTo("102.50");
        assertThat(fullPersisted.getMeasurements().getWaistCm()).isNull();
        assertThat(fullPersisted.getMeasurements().getRightArmCm()).isNull();
        assertThat(fullPersisted.getObservations()).isNull();

        // Terceira avaliação mais antiga + outro aluno B na mesma academia (isolamento A x B)
        mockMvc.perform(
                        post("/api/v1/students/{studentId}/assessments", studentA.getId())
                                .header("Authorization", "Bearer " + profAToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"assessedOn\": \"2026-11-10\", \"observations\": \"Privada A\"}"))
                .andExpect(status().isCreated());

        User studentUserB = createActiveUser("Aluno B", "aluno.b@ava.local", password, false);
        UserAcademyMembership studentMemB =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(
                                studentUserB, academyA, MembershipRole.STUDENT));
        Student studentB =
                studentRepository.saveAndFlush(
                        Student.register(
                                academyA.getId(),
                                studentMemB.getId(),
                                studentUserB.getId(),
                                "Aluno B",
                                "aluno.b@ava.local",
                                null,
                                FIXED_NOW));
        mockMvc.perform(
                        post("/api/v1/students/{studentId}/assessments", studentB.getId())
                                .header("Authorization", "Bearer " + profAToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"assessedOn\": \"2026-12-15\", \"weightKg\": 92.0}"))
                .andExpect(status().isCreated());

        // Paginação e filtro from/to para o profissional A
        mockMvc.perform(
                        get("/api/v1/students/{studentId}/assessments", studentA.getId())
                                .header("Authorization", "Bearer " + profAToken)
                                .param("page", "0")
                                .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].id").value(assessmentId.toString()))
                .andExpect(jsonPath("$.items[1].id").value(fullAssessmentId.toString()));

        mockMvc.perform(
                        get("/api/v1/students/{studentId}/assessments", studentA.getId())
                                .header("Authorization", "Bearer " + profAToken)
                                .param("page", "1")
                                .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].observations").value("Privada A"));

        mockMvc.perform(
                        get("/api/v1/students/{studentId}/assessments", studentA.getId())
                                .header("Authorization", "Bearer " + profAToken)
                                .param("page", "5")
                                .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.items.length()").value(0));

        mockMvc.perform(
                        get("/api/v1/students/{studentId}/assessments", studentA.getId())
                                .header("Authorization", "Bearer " + profAToken)
                                .param("from", "2026-11-01")
                                .param("to", "2026-11-30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].observations").value("Privada A"));

        // Histórico vazio em janela sem registros + fronteira inclusiva from == to
        mockMvc.perform(
                        get("/api/v1/students/{studentId}/assessments", studentA.getId())
                                .header("Authorization", "Bearer " + profAToken)
                                .param("from", "2025-01-01")
                                .param("to", "2025-01-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.items.length()").value(0));

        mockMvc.perform(
                        get("/api/v1/students/{studentId}/assessments", studentA.getId())
                                .header("Authorization", "Bearer " + profAToken)
                                .param("from", "2026-11-10")
                                .param("to", "2026-11-10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        // Histórico cross-academy -> 404
        mockMvc.perform(
                        get("/api/v1/students/{studentId}/assessments", studentA.getId())
                                .header("Authorization", "Bearer " + profBToken))
                .andExpect(status().isNotFound());

        // Comparação cronológica e deltas (profissional e aluno)
        mockMvc.perform(
                        get("/api/v1/students/{studentId}/assessments/comparison", studentA.getId())
                                .header("Authorization", "Bearer " + profAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAssessments").value(3))
                .andExpect(jsonPath("$.series[0].assessedOn").value("2026-11-10"))
                .andExpect(jsonPath("$.series[2].id").value(assessmentId.toString()))
                .andExpect(jsonPath("$.series[2].observations").doesNotExist())
                .andExpect(jsonPath("$.series[2].authorUserId").doesNotExist())
                .andExpect(jsonPath("$.series[2].studentId").doesNotExist())
                .andExpect(jsonPath("$.series[2].academyId").doesNotExist())
                .andExpect(jsonPath("$.targetAssessmentId").value(assessmentId.toString()));

        mockMvc.perform(
                        get("/api/v1/students/me/assessments/comparison")
                                .header("Authorization", "Bearer " + studentAToken)
                                .param("baseId", fullAssessmentId.toString())
                                .param("targetId", assessmentId.toString())
                                .param("studentId", studentB.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.baseAssessmentId").value(fullAssessmentId.toString()))
                .andExpect(jsonPath("$.targetAssessmentId").value(assessmentId.toString()))
                .andExpect(jsonPath("$.totalAssessments").value(3));

        // ID de outro aluno da mesma academia no comparativo próprio -> 404
        UUID studentBAssessmentId =
                assessmentRepository
                        .findAllByStudentIdAndAcademyIdOrderByAssessedOnDescCreatedAtDescIdDesc(
                                studentB.getId(), academyA.getId())
                        .getFirst()
                        .getId();
        mockMvc.perform(
                        get("/api/v1/students/me/assessments/comparison")
                                .header("Authorization", "Bearer " + studentAToken)
                                .param("baseId", studentBAssessmentId.toString())
                                .param("targetId", assessmentId.toString()))
                .andExpect(status().isNotFound());

        // Datas invertidas -> 422; apenas um ID -> 422; outra academia -> 404
        mockMvc.perform(
                        get("/api/v1/students/me/assessments/comparison")
                                .header("Authorization", "Bearer " + studentAToken)
                                .param("from", "2026-12-20")
                                .param("to", "2026-12-01"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        get("/api/v1/students/me/assessments/comparison")
                                .header("Authorization", "Bearer " + studentAToken)
                                .param("baseId", fullAssessmentId.toString()))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        get("/api/v1/students/{studentId}/assessments/comparison", studentA.getId())
                                .header("Authorization", "Bearer " + profBToken))
                .andExpect(status().isNotFound());

        // Autoatendimento do aluno A ignora ?studentId=studentB e omite observations/authorUserId
        mockMvc.perform(
                        get("/api/v1/students/me/assessments")
                                .header("Authorization", "Bearer " + studentAToken)
                                .param("studentId", studentB.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.items[0].id").value(assessmentId.toString()))
                .andExpect(jsonPath("$.items[0].observations").doesNotExist())
                .andExpect(jsonPath("$.items[1].observations").doesNotExist())
                .andExpect(jsonPath("$.items[2].observations").doesNotExist())
                .andExpect(jsonPath("$.items[2].authorUserId").doesNotExist())
                .andExpect(jsonPath("$.items[2].studentId").doesNotExist())
                .andExpect(jsonPath("$.items[2].academyId").doesNotExist());

        // Atualiza e limpa altura
        mockMvc.perform(
                        patch("/api/v1/assessments/{id}/biometrics", assessmentId)
                                .header("Authorization", "Bearer " + profAToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "weightKg": 77.25,
                                          "heightCm": null,
                                          "bodyFatPercent": 14.0
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.weightKg").value(77.25))
                .andExpect(jsonPath("$.heightCm").doesNotExist())
                .andExpect(jsonPath("$.bodyFatPercent").value(14.0));

        // Desativa vínculo do aluno: leitura histórica continua 200, criação/mutação retornam 422
        studentMemA.deactivate(Instant.now());
        membershipRepository.saveAndFlush(studentMemA);

        mockMvc.perform(
                        get("/api/v1/assessments/{id}", assessmentId)
                                .header("Authorization", "Bearer " + profAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.weightKg").value(77.25));

        mockMvc.perform(
                        get("/api/v1/students/{studentId}/assessments", studentA.getId())
                                .header("Authorization", "Bearer " + profAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3));

        mockMvc.perform(
                        get("/api/v1/students/me/assessments")
                                .header("Authorization", "Bearer " + studentAToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(
                        post("/api/v1/students/{studentId}/assessments", studentA.getId())
                                .header("Authorization", "Bearer " + profAToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"weightKg\": 76}"))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(
                        patch("/api/v1/assessments/{id}/biometrics", assessmentId)
                                .header("Authorization", "Bearer " + profAToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"weightKg\": 76}"))
                .andExpect(status().isUnprocessableEntity());

        Assessment persisted = assessmentRepository.findById(assessmentId).orElseThrow();
        assertThat(persisted.getWeightKg()).isEqualByComparingTo("77.25");
        assertThat(persisted.getHeightCm()).isNull();
    }

    private User createActiveUser(String name, String email, String password, boolean admin) {
        return userRepository.saveAndFlush(
                User.createActive(name, email, passwordEncoder.encode(password), admin));
    }

    private String login(String email, String password) throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                { "email": "%s", "password": "%s" }
                                                """
                                                        .formatted(email, password)))
                        .andExpect(status().isOk())
                        .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("accessToken").asText();
    }
}
