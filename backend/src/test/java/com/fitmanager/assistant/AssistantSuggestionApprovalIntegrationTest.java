package com.fitmanager.assistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitmanager.academy.Academy;
import com.fitmanager.academy.AcademyRepository;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserRepository;
import com.fitmanager.security.JwtTokenService;
import com.fitmanager.student.Student;
import com.fitmanager.student.StudentRepository;
import com.fitmanager.support.IntegrationTest;
import com.fitmanager.support.TestDatabaseCleaner;
import com.fitmanager.support.TestPasswordHashes;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class AssistantSuggestionApprovalIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private AcademyRepository academyRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserAcademyMembershipRepository membershipRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private JwtTokenService jwtTokenService;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        TestDatabaseCleaner.cleanPreservingSeededStandardLibrary(jdbcTemplate);
    }

    @Test
    void enforcesExplicitHumanApprovalWithoutMutatingWorkoutPlans() throws Exception {
        Academy academyA = academyRepository.saveAndFlush(Academy.create("Academia IA05 A"));
        Academy academyB = academyRepository.saveAndFlush(Academy.create("Academia IA05 B"));

        User proA = createUser("Pro A", "proa.ia05@fitmanager.local", false);
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(proA, academyA, MembershipRole.PROFESSIONAL));
        String proAToken = issueToken(proA);

        User proB = createUser("Pro B", "prob.ia05@fitmanager.local", false);
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(proB, academyB, MembershipRole.PROFESSIONAL));
        String proBToken = issueToken(proB);

        User admin = createUser("Admin", "admin.ia05@fitmanager.local", true);
        String adminToken = issueToken(admin);

        User stuUser = createUser("Aluno IA05", "stu.ia05@fitmanager.local", false);
        UserAcademyMembership memStu =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(stuUser, academyA, MembershipRole.STUDENT));
        Student student =
                studentRepository.saveAndFlush(
                        Student.register(
                                academyA.getId(),
                                memStu.getId(),
                                stuUser.getId(),
                                "Aluno IA05",
                                stuUser.getEmail(),
                                null,
                                Instant.now()));
        String stuToken = issueToken(stuUser);

        String generatedBody =
                mockMvc.perform(
                                post(
                                                "/api/v1/students/{id}/assistant/suggestions/generate?windowDays=30",
                                                student.getId())
                                        .header("Authorization", "Bearer " + proAToken))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$[0].status").value("PENDING_REVIEW"))
                        .andExpect(jsonPath("$[0].requiresHumanApproval").value(true))
                        .andExpect(jsonPath("$[0].autoApplied").value(false))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        UUID suggestionId = UUID.fromString(objectMapper.readTree(generatedBody).get(0).get("id").asText());

        // Sem confirmação explícita -> 422
        mockMvc.perform(
                        patch("/api/v1/assistant/suggestions/{id}/decision", suggestionId)
                                .header("Authorization", "Bearer " + proAToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "decision", "APPROVED",
                                                        "explicitConfirmation", false))))
                .andExpect(status().isUnprocessableEntity());

        // Isolamento: aluno e admin recebem 403; pro B recebe 404
        mockMvc.perform(
                        patch("/api/v1/assistant/suggestions/{id}/decision", suggestionId)
                                .header("Authorization", "Bearer " + stuToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"decision\":\"APPROVED\",\"explicitConfirmation\":true}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        patch("/api/v1/assistant/suggestions/{id}/decision", suggestionId)
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"decision\":\"APPROVED\",\"explicitConfirmation\":true}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        patch("/api/v1/assistant/suggestions/{id}/decision", suggestionId)
                                .header("Authorization", "Bearer " + proBToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"decision\":\"APPROVED\",\"explicitConfirmation\":true}"))
                .andExpect(status().isNotFound());

        // Aprovação explícita -> APPROVED, autoApplied=false, zero mutação em workout_plans
        mockMvc.perform(
                        patch("/api/v1/assistant/suggestions/{id}/decision", suggestionId)
                                .header("Authorization", "Bearer " + proAToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "decision", "APPROVED",
                                                        "explicitConfirmation", true,
                                                        "note", "Vou agendar conversa semanal."))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.autoApplied").value(false))
                .andExpect(jsonPath("$.decidedByUserId").value(proA.getId().toString()))
                .andExpect(jsonPath("$.decisionNote").value("Vou agendar conversa semanal."));

        // Segunda decisão -> 422
        mockMvc.perform(
                        patch("/api/v1/assistant/suggestions/{id}/decision", suggestionId)
                                .header("Authorization", "Bearer " + proAToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"decision\":\"REJECTED\",\"explicitConfirmation\":true}"))
                .andExpect(status().isUnprocessableEntity());

        Long workoutPlansCount =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM workout_plans WHERE academy_id = ?",
                        Long.class,
                        academyA.getId());
        assertThat(workoutPlansCount).isZero();
    }

    private User createUser(String name, String email, boolean platformAdmin) {
        return userRepository.saveAndFlush(
                User.createActive(name, email, TestPasswordHashes.VALID_BCRYPT_HASH, platformAdmin));
    }

    private String issueToken(User user) {
        return jwtTokenService
                .issueAccessToken(user.getId(), user.getEmail(), user.getTokenVersion())
                .token();
    }
}
