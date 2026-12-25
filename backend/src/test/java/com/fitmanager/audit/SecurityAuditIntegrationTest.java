package com.fitmanager.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitmanager.academy.Academy;
import com.fitmanager.academy.AcademyRepository;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.exercise.Exercise;
import com.fitmanager.exercise.ExerciseRepository;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserRepository;
import com.fitmanager.security.AuthenticatedUser;
import com.fitmanager.security.JwtTokenService;
import com.fitmanager.student.Student;
import com.fitmanager.student.StudentRepository;
import com.fitmanager.support.IntegrationTest;
import com.fitmanager.support.TestDatabaseCleaner;
import com.fitmanager.support.TestPasswordHashes;
import com.fitmanager.workout.DuplicateWorkoutPlanCommand;
import com.fitmanager.workout.PrescribedExercise;
import com.fitmanager.workout.PrescribedExerciseRepository;
import com.fitmanager.workout.SaveWorkoutPlanCommand;
import com.fitmanager.workout.WorkoutDay;
import com.fitmanager.workout.WorkoutDayRepository;
import com.fitmanager.workout.WorkoutPlanResponse;
import com.fitmanager.workout.WorkoutPlanService;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@IntegrationTest
class SecurityAuditIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private AcademyRepository academyRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserAcademyMembershipRepository membershipRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private ExerciseRepository exerciseRepository;
    @Autowired private WorkoutDayRepository workoutDayRepository;
    @Autowired private PrescribedExerciseRepository prescribedExerciseRepository;
    @Autowired private WorkoutPlanService workoutPlanService;
    @Autowired private AdministrativeAuditEventRepository auditRepository;
    @Autowired private JwtTokenService jwtTokenService;
    @Autowired private Clock clock;
    @Autowired private JdbcTemplate jdbcTemplate;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        TestDatabaseCleaner.cleanPreservingSeededStandardLibrary(jdbcTemplate);
    }

    @Test
    void auditsWorkoutPlanLifecycleAndGlobalUserPermissionsWithStrictConstraintsAndFilters()
            throws Exception {
        Instant now = clock.instant();
        Academy academy = academyRepository.saveAndFlush(Academy.create("Academia SEG10"));
        User admin =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Admin SEG10",
                                "admin.seg10@fit.local",
                                TestPasswordHashes.VALID_BCRYPT_HASH,
                                true));
        User prof =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Prof SEG10",
                                "prof.seg10@fit.local",
                                TestPasswordHashes.VALID_BCRYPT_HASH,
                                false));
        User studentUser =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Aluno SEG10",
                                "aluno.seg10@fit.local",
                                TestPasswordHashes.VALID_BCRYPT_HASH,
                                false));

        UserAcademyMembership profMembership =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(
                                prof, academy, MembershipRole.PROFESSIONAL, now));
        UserAcademyMembership studentMembership =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(
                                studentUser, academy, MembershipRole.STUDENT, now));
        Student student =
                studentRepository.saveAndFlush(
                        Student.register(
                                academy.getId(),
                                studentMembership.getId(),
                                studentUser.getId(),
                                studentUser.getName(),
                                studentUser.getEmail(),
                                null,
                                now));
        Exercise exercise = exerciseRepository.findAll().getFirst();

        String adminToken = issueToken(admin, List.of());
        String profToken = issueToken(prof, List.of(profMembership));
        String studentToken = issueToken(studentUser, List.of(studentMembership));

        // 1. CHECK constraints V21 no PostgreSQL
        Timestamp ts = Timestamp.from(now);
        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        "INSERT INTO administrative_audit_events"
                                                + " (id, occurred_at, actor_user_id, origin,"
                                                + " academy_id, action, target_type, target_id)"
                                                + " VALUES (?, ?, ?, 'PLATFORM_ADMIN', ?,"
                                                + " 'USER_DEACTIVATED', 'USER', ?)",
                                        UUID.randomUUID(),
                                        ts,
                                        admin.getId(),
                                        academy.getId(),
                                        studentUser.getId()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("chk_administrative_audit_events_academy_scope");

        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        "INSERT INTO administrative_audit_events"
                                                + " (id, occurred_at, actor_user_id, origin,"
                                                + " academy_id, action, target_type, target_id)"
                                                + " VALUES (?, ?, ?, 'ACADEMY_SCOPE', NULL,"
                                                + " 'WORKOUT_PLAN_CREATED', 'WORKOUT_PLAN', ?)",
                                        UUID.randomUUID(),
                                        ts,
                                        prof.getId(),
                                        UUID.randomUUID()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("chk_administrative_audit_events_academy_scope");

        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        "INSERT INTO administrative_audit_events"
                                                + " (id, occurred_at, actor_user_id, origin,"
                                                + " academy_id, action, target_type, target_id)"
                                                + " VALUES (?, ?, ?, 'ACADEMY_SCOPE', ?,"
                                                + " 'USER_DEACTIVATED', 'WORKOUT_PLAN', ?)",
                                        UUID.randomUUID(),
                                        ts,
                                        prof.getId(),
                                        academy.getId(),
                                        UUID.randomUUID()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("chk_administrative_audit_events_target_action_pair");

        // 2. Ciclo de vida completo da ficha -> eventos WORKOUT_PLAN_*
        AcademyScope proScope =
                new AcademyScope(academy.getId(), Set.of(MembershipRole.PROFESSIONAL));
        WorkoutPlanResponse plan1 =
                workoutPlanService.create(
                        proScope,
                        prof.getId(),
                        student.getId(),
                        new SaveWorkoutPlanCommand(
                                "Ficha Secreta Título",
                                "Objetivo Confidencial",
                                "Observação Sensível",
                                null,
                                null));
        workoutPlanService.update(
                proScope,
                prof.getId(),
                plan1.id(),
                new SaveWorkoutPlanCommand(
                        "Ficha Editada", "Novo Objetivo", "Obs 2", null, null));
        populateMinimumDayAndExercise(academy.getId(), plan1.id(), exercise.getId(), now);
        workoutPlanService.release(proScope, prof.getId(), plan1.id());

        WorkoutPlanResponse plan2 =
                workoutPlanService.duplicate(
                        proScope,
                        prof.getId(),
                        plan1.id(),
                        new DuplicateWorkoutPlanCommand(
                                student.getId(), "Ficha 2", null, null, null, null));
        // Liberar plan2 arquiva plan1 automaticamente -> WORKOUT_PLAN_ARCHIVED(plan1) + RELEASED(plan2)
        workoutPlanService.release(proScope, prof.getId(), plan2.id());
        // Arquivar plan1 já arquivada -> idempotente, não duplica evento
        workoutPlanService.archive(proScope, prof.getId(), plan1.id());
        // Arquivar plan2 -> WORKOUT_PLAN_ARCHIVED(plan2)
        workoutPlanService.archive(proScope, prof.getId(), plan2.id());

        // 3. Alterações globais de permissão -> USER_DEACTIVATED e USER_REACTIVATED (idempotentes)
        mockMvc.perform(
                        patch("/api/v1/admin/users/{userId}/deactivate", studentUser.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(
                        patch("/api/v1/admin/users/{userId}/deactivate", studentUser.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(
                        patch("/api/v1/admin/users/{userId}/reactivate", studentUser.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(
                        patch("/api/v1/admin/users/{userId}/reactivate", studentUser.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());

        // 4. Autorização estrita e validação 400 em GET /api/v1/admin/audit-events
        mockMvc.perform(get("/api/v1/admin/audit-events")).andExpect(status().isUnauthorized());
        mockMvc.perform(
                        get("/api/v1/admin/audit-events")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + profToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/admin/audit-events")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/admin/audit-events")
                                .param("academyId", "not-a-uuid")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isBadRequest());
        mockMvc.perform(
                        get("/api/v1/admin/audit-events")
                                .param("targetType", "UNKNOWN")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isBadRequest());
        mockMvc.perform(
                        get("/api/v1/admin/audit-events")
                                .param("size", "101")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isBadRequest());

        // 5. Consulta global + filtros sem vazar PII nem conteúdo textual das fichas
        MvcResult allResult =
                mockMvc.perform(
                                get("/api/v1/admin/audit-events")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.totalElements").value(9))
                        .andReturn();
        String body = allResult.getResponse().getContentAsString();
        assertThat(body)
                .doesNotContain("Ficha Secreta Título")
                .doesNotContain("Objetivo Confidencial")
                .doesNotContain("Observação Sensível")
                .doesNotContain("aluno.seg10@fit.local")
                .doesNotContain("Aluno SEG10");

        mockMvc.perform(
                        get("/api/v1/admin/audit-events")
                                .param("targetType", "WORKOUT_PLAN")
                                .param("academyId", academy.getId().toString())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(7));

        mockMvc.perform(
                        get("/api/v1/admin/audit-events")
                                .param("targetType", "USER")
                                .param("action", "USER_DEACTIVATED")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].academyId").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.items[0].targetId").value(studentUser.getId().toString()))
                .andExpect(jsonPath("$.items[0].actorUserId").value(admin.getId().toString()));

        List<AdministrativeAuditEvent> plan1Archived =
                auditRepository.findAll().stream()
                        .filter(
                                e ->
                                        e.getAction() == AdministrativeAction.WORKOUT_PLAN_ARCHIVED
                                                && plan1.id().equals(e.getTargetId()))
                        .toList();
        assertThat(plan1Archived).hasSize(1);
    }

    private void populateMinimumDayAndExercise(
            UUID academyId, UUID workoutPlanId, UUID exerciseId, Instant now) {
        WorkoutDay day =
                workoutDayRepository.saveAndFlush(
                        WorkoutDay.create(academyId, workoutPlanId, "A", "Superiores", 1, null, now));
        prescribedExerciseRepository.saveAndFlush(
                PrescribedExercise.create(
                        academyId, day.getId(), exerciseId, 1, 3, "10", null, 60, null, now));
    }

    private String issueToken(User user, List<UserAcademyMembership> memberships) {
        return jwtTokenService
                .issueAccessToken(user.getId(), user.getEmail(), user.getTokenVersion())
                .token();
    }
}
