package com.fitmanager.assistant;

import static org.assertj.core.api.Assertions.assertThat;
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
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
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
class AssistantTrendsIntegrationTest {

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
    void detectsVolumeAndLoadTrendsAndEnforcesAuthAndMinimumSessions() throws Exception {
        Academy academyA = academyRepository.saveAndFlush(Academy.create("Academia IA03 A"));
        Academy academyB = academyRepository.saveAndFlush(Academy.create("Academia IA03 B"));

        User proA = createUser("Pro A", "proa.ia03@fitmanager.local", false);
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(proA, academyA, MembershipRole.PROFESSIONAL));
        String proAToken = issueToken(proA);

        User proB = createUser("Pro B", "prob.ia03@fitmanager.local", false);
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(proB, academyB, MembershipRole.PROFESSIONAL));
        String proBToken = issueToken(proB);

        User admin = createUser("Admin", "admin.ia03@fitmanager.local", true);
        String adminToken = issueToken(admin);

        User stuUser = createUser("Aluno IA03", "stu.ia03@fitmanager.local", false);
        UserAcademyMembership memStu =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(stuUser, academyA, MembershipRole.STUDENT));
        Student student =
                studentRepository.saveAndFlush(
                        Student.register(
                                academyA.getId(),
                                memStu.getId(),
                                stuUser.getId(),
                                "Aluno IA03",
                                stuUser.getEmail(),
                                null,
                                Instant.now()));
        String stuToken = issueToken(stuUser);

        // Sem sessões suficientes -> INSUFFICIENT_DATA
        mockMvc.perform(
                        get("/api/v1/students/{id}/assistant/trends?windowDays=30", student.getId())
                                .header("Authorization", "Bearer " + proAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCompletedSessions").value(0))
                .andExpect(jsonPath("$.volumeTrend.direction").value("INSUFFICIENT_DATA"))
                .andExpect(jsonPath("$.adherenceTrend.direction").value("INSUFFICIENT_DATA"));

        UUID exId =
                jdbcTemplate.queryForObject(
                        "SELECT id FROM exercises WHERE academy_id IS NULL LIMIT 1", UUID.class);
        assertThat(exId).isNotNull();

        // 1 sessão na 1ª metade (20d atrás): 10x40 = 400
        insertSession(academyA.getId(), student.getId(), exId, Instant.now().minus(20, ChronoUnit.DAYS), 10, new BigDecimal("40.00"));
        // 2 sessões na 2ª metade (5d e 2d atrás): 10x50 = 500 cada (total 1000)
        insertSession(academyA.getId(), student.getId(), exId, Instant.now().minus(5, ChronoUnit.DAYS), 10, new BigDecimal("50.00"));
        insertSession(academyA.getId(), student.getId(), exId, Instant.now().minus(2, ChronoUnit.DAYS), 10, new BigDecimal("50.00"));

        mockMvc.perform(
                        get("/api/v1/students/{id}/assistant/trends?windowDays=30", student.getId())
                                .header("Authorization", "Bearer " + proAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCompletedSessions").value(3))
                .andExpect(jsonPath("$.adherenceTrend.direction").value("IMPROVING"))
                .andExpect(jsonPath("$.volumeTrend.direction").value("IMPROVING"))
                .andExpect(jsonPath("$.volumeTrend.previousValue").value(400.00))
                .andExpect(jsonPath("$.volumeTrend.currentValue").value(1000.00))
                .andExpect(jsonPath("$.exerciseTrends.length()").value(1))
                .andExpect(jsonPath("$.exerciseTrends[0].direction").value("IMPROVING"))
                .andExpect(jsonPath("$.exerciseTrends[0].deltaLoadKg").value(10.00));

        // Isolamento e autorização
        mockMvc.perform(
                        get("/api/v1/students/{id}/assistant/trends", student.getId())
                                .header("Authorization", "Bearer " + stuToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/students/{id}/assistant/trends", student.getId())
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/students/{id}/assistant/trends", student.getId())
                                .header("Authorization", "Bearer " + proBToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        get("/api/v1/students/{id}/assistant/trends?windowDays=2", student.getId())
                                .header("Authorization", "Bearer " + proAToken))
                .andExpect(status().isUnprocessableEntity());
    }

    private void insertSession(
            UUID academyId, UUID studentId, UUID exerciseId, Instant start, int reps, BigDecimal load) {
        UUID sessionId = UUID.randomUUID();
        UUID execExId = UUID.randomUUID();
        Instant end = start.plus(45, ChronoUnit.MINUTES);
        jdbcTemplate.update(
                "INSERT INTO workout_sessions (id, academy_id, student_id, status,"
                        + " started_at, completed_at, created_at, updated_at)"
                        + " VALUES (?, ?, ?, 'COMPLETED', ?, ?, ?, ?)",
                sessionId,
                academyId,
                studentId,
                Timestamp.from(start),
                Timestamp.from(end),
                Timestamp.from(start),
                Timestamp.from(end));
        jdbcTemplate.update(
                "INSERT INTO executed_exercises (id, academy_id, workout_session_id, exercise_id,"
                        + " position, status, created_at, updated_at)"
                        + " VALUES (?, ?, ?, ?, 1, 'COMPLETED', ?, ?)",
                execExId,
                academyId,
                sessionId,
                exerciseId,
                Timestamp.from(start),
                Timestamp.from(end));
        jdbcTemplate.update(
                "INSERT INTO executed_sets (id, academy_id, executed_exercise_id, set_number,"
                        + " performed_reps, performed_load_kg, completed, created_at, updated_at)"
                        + " VALUES (?, ?, ?, 1, ?, ?, TRUE, ?, ?)",
                UUID.randomUUID(),
                academyId,
                execExId,
                reps,
                load,
                Timestamp.from(start),
                Timestamp.from(end));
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
