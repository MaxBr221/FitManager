package com.fitmanager.exercise;

import static org.assertj.core.api.Assertions.assertThat;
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
class ExerciseRequestIntegrationTest {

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
    void enforcesStudentCreationIsolationProfessionalReviewAndNotification() throws Exception {
        Academy academy = academyRepository.saveAndFlush(Academy.create("Academia EXE09"));

        User pro =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Pro EXE09",
                                "pro.exe09@fitmanager.local",
                                TestPasswordHashes.VALID_BCRYPT_HASH,
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(pro, academy, MembershipRole.PROFESSIONAL));
        String proToken = issueToken(pro);

        User userA =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Aluno A",
                                "a.exe09@fitmanager.local",
                                TestPasswordHashes.VALID_BCRYPT_HASH,
                                false));
        UserAcademyMembership memA =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(userA, academy, MembershipRole.STUDENT));
        studentRepository.saveAndFlush(
                Student.register(
                        academy.getId(),
                        memA.getId(),
                        userA.getId(),
                        "Aluno A",
                        userA.getEmail(),
                        null,
                        Instant.now()));
        String tokenA = issueToken(userA);

        User userB =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Aluno B",
                                "b.exe09@fitmanager.local",
                                TestPasswordHashes.VALID_BCRYPT_HASH,
                                false));
        UserAcademyMembership memB =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(userB, academy, MembershipRole.STUDENT));
        studentRepository.saveAndFlush(
                Student.register(
                        academy.getId(),
                        memB.getId(),
                        userB.getId(),
                        "Aluno B",
                        userB.getEmail(),
                        null,
                        Instant.now()));
        String tokenB = issueToken(userB);

        // Aluno A cria solicitação ADD_EXERCISE
        String body =
                mockMvc.perform(
                                post("/api/v1/students/me/exercise-requests")
                                        .header("Authorization", "Bearer " + tokenA)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "requestType", "ADD_EXERCISE",
                                                                "requestedExerciseName", "Elevação Pélvica",
                                                                "reason", "Quero focar mais em glúteos."))))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.status").value("PENDING"))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        UUID requestId = UUID.fromString(objectMapper.readTree(body).get("id").asText());

        // Isolamento: Aluno B não vê solicitação de A nem acessa rota profissional
        mockMvc.perform(
                        get("/api/v1/students/me/exercise-requests")
                                .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(
                        get("/api/v1/exercise-requests")
                                .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isForbidden());

        // Profissional lista e aprova com nota
        mockMvc.perform(
                        get("/api/v1/exercise-requests?status=PENDING")
                                .header("Authorization", "Bearer " + proToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(
                        patch("/api/v1/exercise-requests/{id}/review", requestId)
                                .header("Authorization", "Bearer " + proToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "decision", "APPROVED",
                                                        "note", "Vou incluir no próximo ciclo."))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.reviewNote").value("Vou incluir no próximo ciclo."));

        // Segunda revisão -> 422
        mockMvc.perform(
                        patch("/api/v1/exercise-requests/{id}/review", requestId)
                                .header("Authorization", "Bearer " + proToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"decision\":\"REJECTED\"}"))
                .andExpect(status().isUnprocessableEntity());

        // Notificação interna criada para Aluno A
        Long notifCount =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM notifications"
                                + " WHERE recipient_user_id = ?"
                                + " AND type = 'EXERCISE_REQUEST_REVIEWED'",
                        Long.class,
                        userA.getId());
        assertThat(notifCount).isEqualTo(1L);

        // Nenhuma ficha ou exercício prescrito é alterado automaticamente após aprovação
        Long planCount =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM workout_plans WHERE academy_id = ?",
                        Long.class,
                        academy.getId());
        assertThat(planCount).isZero();

        // Quebra de linha / caractere de controle no nome é rejeitada na criação (422)
        mockMvc.perform(
                        post("/api/v1/students/me/exercise-requests")
                                .header("Authorization", "Bearer " + tokenA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "requestType", "ADD_EXERCISE",
                                                        "requestedExerciseName", "Supino\nReto",
                                                        "reason", "Teste de validação."))))
                .andExpect(status().isUnprocessableEntity());

        // PLATFORM_ADMIN recebe 403 nas rotas de aluno e profissional
        User admin =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Admin EXE09",
                                "admin.exe09@fitmanager.local",
                                TestPasswordHashes.VALID_BCRYPT_HASH,
                                true));
        String adminToken = issueToken(admin);
        mockMvc.perform(
                        get("/api/v1/students/me/exercise-requests")
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/exercise-requests")
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());

        // Isolamento cross-academy: profissional B recebe 404 ao revisar solicitação da academia A
        Academy academyB = academyRepository.saveAndFlush(Academy.create("Academia B EXE09"));
        User proB =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Pro B EXE09",
                                "prob.exe09@fitmanager.local",
                                TestPasswordHashes.VALID_BCRYPT_HASH,
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(proB, academyB, MembershipRole.PROFESSIONAL));
        String proBToken = issueToken(proB);

        mockMvc.perform(
                        patch("/api/v1/exercise-requests/{id}/review", requestId)
                                .header("Authorization", "Bearer " + proBToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"decision\":\"REJECTED\"}"))
                .andExpect(status().isNotFound());

        // Recusa gera notificação EXERCISE_REQUEST_REVIEWED para Aluno B
        String rejectedBody =
                mockMvc.perform(
                                post("/api/v1/students/me/exercise-requests")
                                        .header("Authorization", "Bearer " + tokenB)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "requestType", "REPLACE_EXERCISE",
                                                                "requestedExerciseName", "Afundo",
                                                                "reason", "Desconforto no joelho."))))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        UUID rejectedId = UUID.fromString(objectMapper.readTree(rejectedBody).get("id").asText());

        mockMvc.perform(
                        patch("/api/v1/exercise-requests/{id}/review", rejectedId)
                                .header("Authorization", "Bearer " + proToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "decision", "REJECTED",
                                                        "note", "Vamos ajustar a carga primeiro."))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));

        Long notifBCount =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM notifications"
                                + " WHERE recipient_user_id = ?"
                                + " AND type = 'EXERCISE_REQUEST_REVIEWED'",
                        Long.class,
                        userB.getId());
        assertThat(notifBCount).isEqualTo(1L);

        // Exercício customizado de outra academia retorna 404 na criação
        UUID foreignExerciseId = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO exercises (id, academy_id, name, muscle_group,"
                        + " active, created_at, updated_at)"
                        + " VALUES (?, ?, 'Exercicio B', 'CHEST',"
                        + " TRUE, NOW(), NOW())",
                foreignExerciseId,
                academyB.getId());
        mockMvc.perform(
                        post("/api/v1/students/me/exercise-requests")
                                .header("Authorization", "Bearer " + tokenA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "requestType", "REPLACE_EXERCISE",
                                                        "currentExerciseId",
                                                                foreignExerciseId.toString(),
                                                        "requestedExerciseName", "Crucifixo",
                                                        "reason", "Quero trocar."))))
                .andExpect(status().isNotFound());

        // Limite de 20 solicitações pendentes simultâneas -> 21ª retorna 422
        for (int i = 1; i <= ExerciseRequestService.MAX_PENDING_PER_STUDENT; i++) {
            mockMvc.perform(
                            post("/api/v1/students/me/exercise-requests")
                                    .header("Authorization", "Bearer " + tokenA)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(
                                            objectMapper.writeValueAsString(
                                                    Map.of(
                                                            "requestType", "ADD_EXERCISE",
                                                            "requestedExerciseName",
                                                                    "Exercicio " + i,
                                                            "reason", "Sugestão " + i))))
                    .andExpect(status().isCreated());
        }
        mockMvc.perform(
                        post("/api/v1/students/me/exercise-requests")
                                .header("Authorization", "Bearer " + tokenA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "requestType", "ADD_EXERCISE",
                                                        "requestedExerciseName", "Exercicio 21",
                                                        "reason", "Acima do limite."))))
                .andExpect(status().isUnprocessableEntity());
    }

    private String issueToken(User user) {
        return jwtTokenService
                .issueAccessToken(user.getId(), user.getEmail(), user.getTokenVersion())
                .token();
    }
}
