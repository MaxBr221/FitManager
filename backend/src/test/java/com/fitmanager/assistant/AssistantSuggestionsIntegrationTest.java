package com.fitmanager.assistant;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class AssistantSuggestionsIntegrationTest {

    @Autowired private MockMvc mockMvc;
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
    void returnsHumanReviewSuggestionsAndEnforcesIsolation() throws Exception {
        Academy academyA = academyRepository.saveAndFlush(Academy.create("Academia IA04 A"));
        Academy academyB = academyRepository.saveAndFlush(Academy.create("Academia IA04 B"));

        User proA = createUser("Pro A", "proa.ia04@fitmanager.local", false);
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(proA, academyA, MembershipRole.PROFESSIONAL));
        String proAToken = issueToken(proA);

        User proB = createUser("Pro B", "prob.ia04@fitmanager.local", false);
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(proB, academyB, MembershipRole.PROFESSIONAL));
        String proBToken = issueToken(proB);

        User admin = createUser("Admin", "admin.ia04@fitmanager.local", true);
        String adminToken = issueToken(admin);

        User stuUser = createUser("Aluno IA04", "stu.ia04@fitmanager.local", false);
        UserAcademyMembership memStu =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(stuUser, academyA, MembershipRole.STUDENT));
        Student student =
                studentRepository.saveAndFlush(
                        Student.register(
                                academyA.getId(),
                                memStu.getId(),
                                stuUser.getId(),
                                "Aluno IA04",
                                stuUser.getEmail(),
                                null,
                                Instant.now()));
        String stuToken = issueToken(stuUser);

        // Solicitação EXE-09 pendente -> gera PENDING_EXERCISE_REQUESTS
        jdbcTemplate.update(
                "INSERT INTO exercise_requests (id, academy_id, student_id, request_type,"
                        + " requested_exercise_name, reason, status, created_at, updated_at)"
                        + " VALUES (?, ?, ?, 'ADD_EXERCISE', 'Elevação Lateral',"
                        + " 'Reforço de ombros', 'PENDING', NOW(), NOW())",
                UUID.randomUUID(),
                academyA.getId(),
                student.getId());

        // Sem sessões, sem avaliações e com 1 solicitação pendente -> 3 sugestões
        mockMvc.perform(
                        get(
                                        "/api/v1/students/{id}/assistant/suggestions?windowDays=30",
                                        student.getId())
                                .header("Authorization", "Bearer " + proAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.suggestions.length()").value(3))
                .andExpect(jsonPath("$.suggestions[0].category").value("LOW_FREQUENCY"))
                .andExpect(jsonPath("$.suggestions[0].requiresHumanApproval").value(true))
                .andExpect(jsonPath("$.suggestions[0].status").value("PENDING_REVIEW"))
                .andExpect(jsonPath("$.suggestions[1].category").value("PENDING_EXERCISE_REQUESTS"))
                .andExpect(jsonPath("$.suggestions[2].category").value("NO_RECENT_ASSESSMENT"));

        mockMvc.perform(
                        get("/api/v1/students/{id}/assistant/suggestions", student.getId())
                                .header("Authorization", "Bearer " + stuToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/students/{id}/assistant/suggestions", student.getId())
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/students/{id}/assistant/suggestions", student.getId())
                                .header("Authorization", "Bearer " + proBToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        get(
                                        "/api/v1/students/{id}/assistant/suggestions?windowDays=2",
                                        student.getId())
                                .header("Authorization", "Bearer " + proAToken))
                .andExpect(status().isUnprocessableEntity());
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
