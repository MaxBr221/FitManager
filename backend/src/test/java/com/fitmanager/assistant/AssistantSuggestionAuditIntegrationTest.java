package com.fitmanager.assistant;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
class AssistantSuggestionAuditIntegrationTest {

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
    void recordsImmutableEventsForGeneratedSuggestionsAndHumanDecisions() throws Exception {
        Academy academyA = academyRepository.saveAndFlush(Academy.create("Academia IA06 A"));
        Academy academyB = academyRepository.saveAndFlush(Academy.create("Academia IA06 B"));

        User proA = createUser("Pro A", "proa.ia06@fitmanager.local", false);
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(proA, academyA, MembershipRole.PROFESSIONAL));
        String proAToken = issueToken(proA);

        User proB = createUser("Pro B", "prob.ia06@fitmanager.local", false);
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(proB, academyB, MembershipRole.PROFESSIONAL));
        String proBToken = issueToken(proB);

        User admin = createUser("Admin", "admin.ia06@fitmanager.local", true);
        String adminToken = issueToken(admin);

        User stuUser = createUser("Aluno IA06", "stu.ia06@fitmanager.local", false);
        UserAcademyMembership memStu =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(stuUser, academyA, MembershipRole.STUDENT));
        Student student =
                studentRepository.saveAndFlush(
                        Student.register(
                                academyA.getId(),
                                memStu.getId(),
                                stuUser.getId(),
                                "Aluno IA06",
                                stuUser.getEmail(),
                                null,
                                Instant.now()));
        String stuToken = issueToken(stuUser);

        String generated =
                mockMvc.perform(
                                post(
                                                "/api/v1/students/{id}/assistant/suggestions/generate?windowDays=30",
                                                student.getId())
                                        .header("Authorization", "Bearer " + proAToken))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        UUID suggestionId = UUID.fromString(objectMapper.readTree(generated).get(0).get("id").asText());

        mockMvc.perform(
                        patch("/api/v1/assistant/suggestions/{id}/decision", suggestionId)
                                .header("Authorization", "Bearer " + proAToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "decision", "REJECTED",
                                                        "explicitConfirmation", true,
                                                        "note", "Aluno esteve viajando."))))
                .andExpect(status().isOk());

        // Trilha imutável da sugestão: CREATED -> REJECTED com nota
        mockMvc.perform(
                        get("/api/v1/assistant/suggestions/{id}/events", suggestionId)
                                .header("Authorization", "Bearer " + proAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].eventType").value("CREATED"))
                .andExpect(jsonPath("$[1].eventType").value("REJECTED"))
                .andExpect(jsonPath("$[1].note").value("Aluno esteve viajando."))
                .andExpect(jsonPath("$[1].actorUserId").value(proA.getId().toString()));

        // Listagem filtrada da academia e do aluno
        mockMvc.perform(
                        get("/api/v1/assistant/suggestions?status=REJECTED")
                                .header("Authorization", "Bearer " + proAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(
                        get(
                                        "/api/v1/students/{id}/assistant/suggestions/history?status=PENDING_REVIEW",
                                        student.getId())
                                .header("Authorization", "Bearer " + proAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(
                        get("/api/v1/students/{id}/assistant/events", student.getId())
                                .header("Authorization", "Bearer " + proAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));

        // Isolamento e autorização
        mockMvc.perform(
                        get("/api/v1/assistant/suggestions/{id}/events", suggestionId)
                                .header("Authorization", "Bearer " + proBToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        get("/api/v1/assistant/suggestions")
                                .header("Authorization", "Bearer " + stuToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/assistant/suggestions")
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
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
