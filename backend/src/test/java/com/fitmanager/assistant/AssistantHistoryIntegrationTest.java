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
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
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
class AssistantHistoryIntegrationTest {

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
    void summarizesHistoryWithStrictPrivacyAndTenantIsolation() throws Exception {
        Academy academyA = academyRepository.saveAndFlush(Academy.create("Academia IA02 A"));
        Academy academyB = academyRepository.saveAndFlush(Academy.create("Academia IA02 B"));

        User proA =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Pro A",
                                "proa.ia02@fitmanager.local",
                                TestPasswordHashes.VALID_BCRYPT_HASH,
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(proA, academyA, MembershipRole.PROFESSIONAL));
        String proAToken = issueToken(proA);

        User proB =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Pro B",
                                "prob.ia02@fitmanager.local",
                                TestPasswordHashes.VALID_BCRYPT_HASH,
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(proB, academyB, MembershipRole.PROFESSIONAL));
        String proBToken = issueToken(proB);

        User admin =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Admin",
                                "admin.ia02@fitmanager.local",
                                TestPasswordHashes.VALID_BCRYPT_HASH,
                                true));
        String adminToken = issueToken(admin);

        User stuUser =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Aluno IA02",
                                "stu.ia02@fitmanager.local",
                                TestPasswordHashes.VALID_BCRYPT_HASH,
                                false));
        UserAcademyMembership memStu =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(stuUser, academyA, MembershipRole.STUDENT));
        Student student =
                studentRepository.saveAndFlush(
                        Student.register(
                                academyA.getId(),
                                memStu.getId(),
                                stuUser.getId(),
                                "Aluno IA02",
                                stuUser.getEmail(),
                                null,
                                Instant.now()));
        String stuToken = issueToken(stuUser);

        // Seed 1 sessão concluída com 2 séries (10x40 + 8x50 = 800.00 kg) e 1 avaliação com nota privada
        Instant sessionStart = Instant.now().minus(2, ChronoUnit.DAYS);
        Instant sessionEnd = sessionStart.plus(45, ChronoUnit.MINUTES);
        UUID sessionId = UUID.randomUUID();
        UUID exId =
                jdbcTemplate.queryForObject(
                        "SELECT id FROM exercises WHERE academy_id IS NULL LIMIT 1", UUID.class);
        assertThat(exId).isNotNull();
        UUID execExId = UUID.randomUUID();

        jdbcTemplate.update(
                "INSERT INTO workout_sessions (id, academy_id, student_id, status,"
                        + " started_at, completed_at, created_at, updated_at)"
                        + " VALUES (?, ?, ?, 'COMPLETED', ?, ?, ?, ?)",
                sessionId,
                academyA.getId(),
                student.getId(),
                Timestamp.from(sessionStart),
                Timestamp.from(sessionEnd),
                Timestamp.from(sessionStart),
                Timestamp.from(sessionEnd));
        jdbcTemplate.update(
                "INSERT INTO executed_exercises (id, academy_id, workout_session_id, exercise_id,"
                        + " position, status, created_at, updated_at)"
                        + " VALUES (?, ?, ?, ?, 1, 'COMPLETED', ?, ?)",
                execExId,
                academyA.getId(),
                sessionId,
                exId,
                Timestamp.from(sessionStart),
                Timestamp.from(sessionEnd));
        jdbcTemplate.update(
                "INSERT INTO executed_sets (id, academy_id, executed_exercise_id, set_number,"
                        + " performed_reps, performed_load_kg, completed, created_at, updated_at)"
                        + " VALUES (?, ?, ?, 1, 10, 40.00, TRUE, ?, ?),"
                        + " (?, ?, ?, 2, 8, 50.00, TRUE, ?, ?)",
                UUID.randomUUID(),
                academyA.getId(),
                execExId,
                Timestamp.from(sessionStart),
                Timestamp.from(sessionEnd),
                UUID.randomUUID(),
                academyA.getId(),
                execExId,
                Timestamp.from(sessionStart),
                Timestamp.from(sessionEnd));

        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        jdbcTemplate.update(
                "INSERT INTO assessments (id, academy_id, student_id, author_user_id, assessed_on,"
                        + " weight_kg, observations, created_at, updated_at)"
                        + " VALUES (?, ?, ?, ?, ?, 78.50, 'Nota clínica confidencial', NOW(), NOW())",
                UUID.randomUUID(),
                academyA.getId(),
                student.getId(),
                proA.getId(),
                Date.valueOf(today));

        // Profissional recebe resumo completo com volume 800.00 e observação privada
        mockMvc.perform(
                        get("/api/v1/students/{studentId}/assistant/summary?windowDays=30",
                                        student.getId())
                                .header("Authorization", "Bearer " + proAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completedSessions").value(1))
                .andExpect(jsonPath("$.completedSets").value(2))
                .andExpect(jsonPath("$.totalVolumeKg").value(800.00))
                .andExpect(jsonPath("$.assessmentsCount").value(1))
                .andExpect(jsonPath("$.includesPrivateAssessmentObservations").value(true))
                .andExpect(jsonPath("$.latestPrivateAssessmentNote")
                        .value("Nota clínica confidencial"))
                .andExpect(jsonPath("$.provider").value("LOCAL_DETERMINISTIC"));

        // Aluno recebe próprio resumo SEM observações privadas
        mockMvc.perform(
                        get("/api/v1/students/me/assistant/summary?windowDays=30")
                                .header("Authorization", "Bearer " + stuToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completedSessions").value(1))
                .andExpect(jsonPath("$.totalVolumeKg").value(800.00))
                .andExpect(jsonPath("$.includesPrivateAssessmentObservations").value(false))
                .andExpect(jsonPath("$.latestPrivateAssessmentNote").doesNotExist());

        // Autorização e isolamento
        mockMvc.perform(
                        get("/api/v1/students/{studentId}/assistant/summary", student.getId())
                                .header("Authorization", "Bearer " + stuToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/students/{studentId}/assistant/summary", student.getId())
                                .header("Authorization", "Bearer " + proBToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        get("/api/v1/students/{studentId}/assistant/summary", student.getId())
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/students/me/assistant/summary?windowDays=3")
                                .header("Authorization", "Bearer " + stuToken))
                .andExpect(status().isUnprocessableEntity());

        // Usuário duplo-papel (PROFESSIONAL + STUDENT) na rota /me TAMBÉM nunca recebe nota privada
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(stuUser, academyA, MembershipRole.PROFESSIONAL));
        mockMvc.perform(
                        get("/api/v1/students/me/assistant/summary?windowDays=30")
                                .header("Authorization", "Bearer " + stuToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.includesPrivateAssessmentObservations").value(false))
                .andExpect(jsonPath("$.latestPrivateAssessmentNote").doesNotExist());
    }

    private String issueToken(User user) {
        return jwtTokenService
                .issueAccessToken(user.getId(), user.getEmail(), user.getTokenVersion())
                .token();
    }
}
