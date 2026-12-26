package com.fitmanager.academy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.exercise.Equipment;
import com.fitmanager.exercise.MuscleGroup;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserRepository;
import com.fitmanager.security.JwtTokenService;
import com.fitmanager.support.IntegrationTest;
import com.fitmanager.support.TestDatabaseCleaner;
import com.fitmanager.support.TestPasswordHashes;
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
class PlanAndLimitsIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private AcademyRepository academyRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserAcademyMembershipRepository membershipRepository;
    @Autowired private JwtTokenService jwtTokenService;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        TestDatabaseCleaner.cleanPreservingSeededStandardLibrary(jdbcTemplate);
    }

    @Test
    void enforcesPlanCrudAssignmentUsageAndHardLimitsAcrossResources() throws Exception {
        User admin =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Admin SaaS",
                                "admin.saas05@fitmanager.local",
                                TestPasswordHashes.VALID_BCRYPT_HASH,
                                true));
        String adminToken =
                jwtTokenService
                        .issueAccessToken(admin.getId(), admin.getEmail(), admin.getTokenVersion())
                        .token();

        // 1. Seed V22 presente (FREE, STARTER, PRO, ENTERPRISE)
        mockMvc.perform(
                        get("/api/v1/admin/plans")
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4));

        // 2. Criar plano customizado enxuto (1 aluno, 1 prof, 1 exercício personalizado)
        String createPlanJson =
                mockMvc.perform(
                                post("/api/v1/admin/plans")
                                        .header("Authorization", "Bearer " + adminToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "code", "micro",
                                                                "name", "Micro Studio",
                                                                "monthlyPriceBrl", 39.90,
                                                                "maxActiveStudents", 1,
                                                                "maxActiveProfessionals", 1,
                                                                "maxCustomExercises", 1))))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.code").value("MICRO"))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        UUID microPlanId = UUID.fromString(objectMapper.readTree(createPlanJson).get("id").asText());

        // Código duplicado -> 409
        mockMvc.perform(
                        post("/api/v1/admin/plans")
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "code", "MICRO",
                                                        "name", "Outro",
                                                        "monthlyPriceBrl", 10.00))))
                .andExpect(status().isConflict());

        // Desativar plano -> não pode ser atribuído (422) -> reativar
        Academy academy = academyRepository.saveAndFlush(Academy.create("Studio Alpha"));
        mockMvc.perform(
                        patch("/api/v1/admin/plans/{id}/deactivate", microPlanId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(
                        patch("/api/v1/admin/academies/{id}/plan", academy.getId())
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"planId\":\"" + microPlanId + "\"}"))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(
                        patch("/api/v1/admin/plans/{id}/reactivate", microPlanId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));

        // 3. Atribuir plano MICRO à academia
        mockMvc.perform(
                        patch("/api/v1/admin/academies/{id}/plan", academy.getId())
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"planId\":\"" + microPlanId + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.planId").value(microPlanId.toString()));

        // 4. Criar 1º profissional (ok), 2º profissional (bloqueado 422)
        User pro1 =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Pro Um",
                                "pro1.saas05@fitmanager.local",
                                TestPasswordHashes.VALID_BCRYPT_HASH,
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(pro1, academy, MembershipRole.PROFESSIONAL));
        String proToken =
                jwtTokenService
                        .issueAccessToken(pro1.getId(), pro1.getEmail(), pro1.getTokenVersion())
                        .token();

        mockMvc.perform(
                        post("/api/v1/admin/academies/{id}/professionals", academy.getId())
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Pro Dois\",\"email\":\"pro2.saas05@fitmanager.local\"}"))
                .andExpect(status().isUnprocessableEntity());

        // 5. Criar 1º aluno (ok), 2º aluno (bloqueado 422)
        String student1Json =
                mockMvc.perform(
                                post("/api/v1/students")
                                        .header("Authorization", "Bearer " + proToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"Aluno Um\",\"email\":\"alu1.saas05@fitmanager.local\"}"))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        JsonNode stu1Node = objectMapper.readTree(student1Json);
        UUID student1Id = UUID.fromString(stu1Node.get("studentId").asText());

        mockMvc.perform(
                        post("/api/v1/students")
                                .header("Authorization", "Bearer " + proToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Aluno Dois\",\"email\":\"alu2.saas05@fitmanager.local\"}"))
                .andExpect(status().isUnprocessableEntity());

        // Reativação idempotente de aluno já ativo NÃO deve ser bloqueada mesmo no limite
        mockMvc.perform(
                        patch("/api/v1/students/{id}/reactivate", student1Id)
                                .header("Authorization", "Bearer " + proToken))
                .andExpect(status().isOk());

        // 6. Criar 1º exercício personalizado (ok), 2º (bloqueado 422)
        mockMvc.perform(
                        post("/api/v1/exercises")
                                .header("Authorization", "Bearer " + proToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "name", "Agachamento Custom 1",
                                                        "muscleGroup", MuscleGroup.QUADRICEPS.name(),
                                                        "equipment", Equipment.BARBELL.name()))))
                .andExpect(status().isCreated());

        mockMvc.perform(
                        post("/api/v1/exercises")
                                .header("Authorization", "Bearer " + proToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "name", "Agachamento Custom 2",
                                                        "muscleGroup", MuscleGroup.QUADRICEPS.name(),
                                                        "equipment", Equipment.BARBELL.name()))))
                .andExpect(status().isUnprocessableEntity());

        // 7. Usage agregado confirma 1/1 em todos os recursos
        mockMvc.perform(
                        get("/api/v1/admin/academies/{id}/plan-usage", academy.getId())
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.plan.code").value("MICRO"))
                .andExpect(jsonPath("$.activeStudents").value(1))
                .andExpect(jsonPath("$.activeProfessionals").value(1))
                .andExpect(jsonPath("$.activeCustomExercises").value(1));

        // 8. Desativar aluno 1 libera vaga para criar aluno 2; reativar aluno 1 agora dá 422
        mockMvc.perform(
                        patch("/api/v1/students/{id}/deactivate", student1Id)
                                .header("Authorization", "Bearer " + proToken))
                .andExpect(status().isOk());

        mockMvc.perform(
                        post("/api/v1/students")
                                .header("Authorization", "Bearer " + proToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Aluno Dois\",\"email\":\"alu2.saas05@fitmanager.local\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(
                        patch("/api/v1/students/{id}/reactivate", student1Id)
                                .header("Authorization", "Bearer " + proToken))
                .andExpect(status().isUnprocessableEntity());

        // 9. Profissional (não-admin) recebe 403 em /api/v1/admin/plans
        mockMvc.perform(
                        get("/api/v1/admin/plans")
                                .header("Authorization", "Bearer " + proToken))
                .andExpect(status().isForbidden());

        // 10. Downgrade via PUT reduz limite para 0 sem apagar dados existentes
        mockMvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                                        "/api/v1/admin/plans/{id}", microPlanId)
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "code", "MICRO",
                                                        "name", "Micro Zero",
                                                        "monthlyPriceBrl", 0.00,
                                                        "maxActiveStudents", 0,
                                                        "maxActiveProfessionals", 1,
                                                        "maxCustomExercises", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.maxActiveStudents").value(0));

        mockMvc.perform(
                        get("/api/v1/admin/academies/{id}/plan-usage", academy.getId())
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeStudents").value(1));

        // 11. Remover plano (planId: null) volta a academia para modo ilimitado
        mockMvc.perform(
                        patch("/api/v1/admin/academies/{id}/plan", academy.getId())
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"planId\":null}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.planId").doesNotExist());

        mockMvc.perform(
                        patch("/api/v1/students/{id}/reactivate", student1Id)
                                .header("Authorization", "Bearer " + proToken))
                .andExpect(status().isOk());

        // 12. Auditoria global registra eventos de PLAN e ACADEMY_PLAN_ASSIGNED sem PII
        Long planAuditCount =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM administrative_audit_events"
                                + " WHERE target_type = 'PLAN' AND academy_id IS NULL",
                        Long.class);
        Long assignedAuditCount =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM administrative_audit_events"
                                + " WHERE target_type = 'ACADEMY' AND action = 'ACADEMY_PLAN_ASSIGNED'",
                        Long.class);
        assertThat(planAuditCount).isGreaterThanOrEqualTo(4L);
        assertThat(assignedAuditCount).isEqualTo(2L);
    }
}
