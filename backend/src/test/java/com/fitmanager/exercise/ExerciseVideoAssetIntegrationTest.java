package com.fitmanager.exercise;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
class ExerciseVideoAssetIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private AcademyRepository academyRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserAcademyMembershipRepository membershipRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private ExerciseRepository exerciseRepository;
    @Autowired private JwtTokenService jwtTokenService;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        TestDatabaseCleaner.cleanPreservingSeededStandardLibrary(jdbcTemplate);
    }

    @Test
    void managesStandardVideoAssetsSyncsPrimaryAndEnforcesLimitsAndIsolation() throws Exception {
        User admin =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Admin EXE08",
                                "admin.exe08@fitmanager.local",
                                TestPasswordHashes.VALID_BCRYPT_HASH,
                                true));
        String adminToken = issueToken(admin);

        Exercise standard =
                exerciseRepository.saveAndFlush(
                        Exercise.createGlobal(
                                "Supino EXE08",
                                MuscleGroup.CHEST,
                                Equipment.BARBELL,
                                null,
                                null,
                                Instant.now()));

        // 1º vídeo torna-se principal automaticamente e sincroniza exercises.video_url
        String firstBody =
                mockMvc.perform(
                                post("/api/v1/admin/exercises/{id}/video-assets", standard.getId())
                                        .header("Authorization", "Bearer " + adminToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "videoUrl",
                                                                        "https://www.youtube.com/watch?v=abc123XYZ",
                                                                "title", "Visão frontal",
                                                                "durationSeconds", 75))))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.provider").value("YOUTUBE"))
                        .andExpect(jsonPath("$.primary").value(true))
                        .andExpect(
                                jsonPath("$.embedUrl")
                                        .value("https://www.youtube.com/embed/abc123XYZ"))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        UUID firstId = UUID.fromString(objectMapper.readTree(firstBody).get("id").asText());

        assertThat(findVideoUrl(standard.getId()))
                .isEqualTo("https://www.youtube.com/embed/abc123XYZ");

        // Duplicado ativo -> 409
        mockMvc.perform(
                        post("/api/v1/admin/exercises/{id}/video-assets", standard.getId())
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "videoUrl",
                                                        "https://youtu.be/abc123XYZ"))))
                .andExpect(status().isConflict());

        // 2º vídeo (Vimeo) com setPrimary=true assume principal e atualiza exercises.video_url
        String secondBody =
                mockMvc.perform(
                                post("/api/v1/admin/exercises/{id}/video-assets", standard.getId())
                                        .header("Authorization", "Bearer " + adminToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "videoUrl",
                                                                        "https://vimeo.com/987654321",
                                                                "title", "Visão lateral",
                                                                "durationSeconds", 60,
                                                                "setPrimary", true))))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.provider").value("VIMEO"))
                        .andExpect(jsonPath("$.primary").value(true))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        UUID secondId = UUID.fromString(objectMapper.readTree(secondBody).get("id").asText());

        assertThat(findVideoUrl(standard.getId()))
                .isEqualTo("https://player.vimeo.com/video/987654321");

        // Editar metadados
        mockMvc.perform(
                        patch(
                                        "/api/v1/admin/exercises/{exId}/video-assets/{aId}",
                                        standard.getId(),
                                        secondId)
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "title", "Execução lateral lenta",
                                                        "durationSeconds", 90))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Execução lateral lenta"))
                .andExpect(jsonPath("$.durationSeconds").value(90));

        // Remover principal -> promove automaticamente o 1º e sincroniza exercises.video_url
        mockMvc.perform(
                        delete(
                                        "/api/v1/admin/exercises/{exId}/video-assets/{aId}",
                                        standard.getId(),
                                        secondId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        assertThat(findVideoUrl(standard.getId()))
                .isEqualTo("https://www.youtube.com/embed/abc123XYZ");

        // Remover último ativo -> limpa exercises.video_url para null
        mockMvc.perform(
                        delete(
                                        "/api/v1/admin/exercises/{exId}/video-assets/{aId}",
                                        standard.getId(),
                                        firstId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        assertThat(findVideoUrl(standard.getId())).isNull();

        // Limite de 10 vídeos ativos por exercício -> 11º retorna 422
        for (int i = 1; i <= ExerciseVideoAssetService.MAX_ACTIVE_PER_EXERCISE; i++) {
            mockMvc.perform(
                            post("/api/v1/admin/exercises/{id}/video-assets", standard.getId())
                                    .header("Authorization", "Bearer " + adminToken)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(
                                            objectMapper.writeValueAsString(
                                                    Map.of(
                                                            "videoUrl",
                                                            "https://youtu.be/vid000" + i))))
                    .andExpect(status().isCreated());
        }
        mockMvc.perform(
                        post("/api/v1/admin/exercises/{id}/video-assets", standard.getId())
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of("videoUrl", "https://youtu.be/vidExtra"))))
                .andExpect(status().isUnprocessableEntity());

        // Isolamento multi-academia e papéis
        Academy academyA = academyRepository.saveAndFlush(Academy.create("Academia A EXE08"));
        Academy academyB = academyRepository.saveAndFlush(Academy.create("Academia B EXE08"));

        User proA =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Pro A",
                                "proa.exe08@fitmanager.local",
                                TestPasswordHashes.VALID_BCRYPT_HASH,
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(proA, academyA, MembershipRole.PROFESSIONAL));
        String proAToken = issueToken(proA);

        User proB =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Pro B",
                                "prob.exe08@fitmanager.local",
                                TestPasswordHashes.VALID_BCRYPT_HASH,
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(proB, academyB, MembershipRole.PROFESSIONAL));
        String proBToken = issueToken(proB);

        User stuA =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Aluno A",
                                "stua.exe08@fitmanager.local",
                                TestPasswordHashes.VALID_BCRYPT_HASH,
                                false));
        UserAcademyMembership memStuA =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(stuA, academyA, MembershipRole.STUDENT));
        studentRepository.saveAndFlush(
                Student.register(
                        academyA.getId(),
                        memStuA.getId(),
                        stuA.getId(),
                        "Aluno A",
                        stuA.getEmail(),
                        null,
                        Instant.now()));
        String stuAToken = issueToken(stuA);

        Exercise customA =
                exerciseRepository.saveAndFlush(
                        Exercise.createCustom(
                                academyA.getId(),
                                "Agachamento Custom A",
                                MuscleGroup.QUADRICEPS,
                                Equipment.BARBELL,
                                null,
                                null,
                                Instant.now()));

        // Profissional A não altera exercício padrão (404) e Admin não gerencia custom (404)
        mockMvc.perform(
                        post("/api/v1/exercises/{id}/video-assets", standard.getId())
                                .header("Authorization", "Bearer " + proAToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"videoUrl\":\"https://youtu.be/proStd1\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        post("/api/v1/admin/exercises/{id}/video-assets", customA.getId())
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"videoUrl\":\"https://youtu.be/admCus1\"}"))
                .andExpect(status().isNotFound());

        // Profissional A vincula vídeo no customA; Profissional B recebe 404; Aluno A lê 200 e escreve 403
        mockMvc.perform(
                        post("/api/v1/exercises/{id}/video-assets", customA.getId())
                                .header("Authorization", "Bearer " + proAToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"videoUrl\":\"https://youtu.be/customA1\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(
                        post("/api/v1/exercises/{id}/video-assets", customA.getId())
                                .header("Authorization", "Bearer " + proBToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"videoUrl\":\"https://youtu.be/customB1\"}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(
                        get("/api/v1/exercises/{id}/video-assets", customA.getId())
                                .header("Authorization", "Bearer " + stuAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(
                        post("/api/v1/exercises/{id}/video-assets", customA.getId())
                                .header("Authorization", "Bearer " + stuAToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"videoUrl\":\"https://youtu.be/stuTry1\"}"))
                .andExpect(status().isForbidden());
    }

    private String findVideoUrl(UUID exerciseId) {
        return jdbcTemplate.queryForObject(
                "SELECT video_url FROM exercises WHERE id = ?", String.class, exerciseId);
    }

    private String issueToken(User user) {
        return jwtTokenService
                .issueAccessToken(user.getId(), user.getEmail(), user.getTokenVersion())
                .token();
    }
}
