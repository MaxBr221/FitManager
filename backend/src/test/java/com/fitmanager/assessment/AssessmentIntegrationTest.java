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

        // Criação com assessedOn explícito
        mockMvc.perform(
                        post("/api/v1/students/{studentId}/assessments", studentA.getId())
                                .header("Authorization", "Bearer " + profAToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"assessedOn\": \"2026-12-01\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.assessedOn").value("2026-12-01"))
                .andExpect(jsonPath("$.weightKg").doesNotExist());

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
