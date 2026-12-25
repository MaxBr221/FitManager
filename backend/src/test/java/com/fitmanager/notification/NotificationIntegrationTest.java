package com.fitmanager.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;

import com.fitmanager.academy.Academy;
import com.fitmanager.academy.AcademyRepository;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.exercise.Equipment;
import com.fitmanager.exercise.Exercise;
import com.fitmanager.exercise.ExerciseRepository;
import com.fitmanager.exercise.MuscleGroup;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserRepository;
import com.fitmanager.student.Student;
import com.fitmanager.student.StudentRepository;
import com.fitmanager.support.IntegrationTest;
import com.fitmanager.support.TestDatabaseCleaner;
import com.fitmanager.support.TestPasswordHashes;
import com.fitmanager.workout.PrescribedExercise;
import com.fitmanager.workout.PrescribedExerciseRepository;
import com.fitmanager.workout.SaveWorkoutPlanCommand;
import com.fitmanager.workout.WorkoutDay;
import com.fitmanager.workout.WorkoutDayRepository;
import com.fitmanager.workout.WorkoutPlanResponse;
import com.fitmanager.workout.WorkoutPlanService;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

@IntegrationTest
class NotificationIntegrationTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-24T15:00:00Z");

    @Autowired private Flyway flyway;
    @Autowired private AcademyRepository academyRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserAcademyMembershipRepository membershipRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private ExerciseRepository exerciseRepository;
    @Autowired private WorkoutDayRepository workoutDayRepository;
    @Autowired private PrescribedExerciseRepository prescribedExerciseRepository;
    @Autowired private WorkoutPlanService workoutPlanService;
    @Autowired private NotificationService notificationService;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private MockMvc mockMvc;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private TransactionTemplate transactionTemplate;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        TestDatabaseCleaner.cleanPreservingSeededStandardLibrary(jdbcTemplate);
    }

    @Test
    void notifiesStudentOnReleaseAndReleasedUpdateButNotOnDraftUpdateAndRequiresTransaction() {
        assertThat(flyway.info().applied())
                .extracting(m -> m.getVersion().getVersion())
                .contains("17");

        Academy academy = academyRepository.saveAndFlush(Academy.create("Academia Notif"));
        User prof = createUser("prof-not01@fitmanager.local");
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(prof, academy, MembershipRole.PROFESSIONAL));
        User studentUser = createUser("aluno-not01@fitmanager.local");
        UserAcademyMembership studentMem =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(
                                studentUser, academy, MembershipRole.STUDENT));
        Student student =
                studentRepository.saveAndFlush(
                        Student.register(
                                academy.getId(),
                                studentMem.getId(),
                                studentUser.getId(),
                                "Aluno Notif",
                                "aluno-not01@fitmanager.local",
                                null,
                                FIXED_NOW));
        Exercise exercise =
                exerciseRepository.saveAndFlush(
                        Exercise.createCustom(
                                academy.getId(),
                                "Supino Notif",
                                MuscleGroup.CHEST,
                                Equipment.BARBELL,
                                null,
                                null,
                                FIXED_NOW));

        AcademyScope proScope =
                new AcademyScope(academy.getId(), Set.of(MembershipRole.PROFESSIONAL));

        // 1. Criar DRAFT e atualizar DRAFT -> zero notificações
        WorkoutPlanResponse draft =
                workoutPlanService.create(
                        proScope,
                        prof.getId(),
                        student.getId(),
                        new SaveWorkoutPlanCommand("Ficha Draft", null, null, null, null));
        workoutPlanService.update(
                proScope,
                prof.getId(),
                draft.id(),
                new SaveWorkoutPlanCommand("Ficha A/B", "Hipertrofia", null, null, null));

        assertThat(
                        notificationRepository
                                .findAllByAcademyIdAndRecipientUserIdOrderByCreatedAtDescIdDesc(
                                        academy.getId(), studentUser.getId()))
                .isEmpty();

        // Adiciona divisão + exercício para permitir liberação
        WorkoutDay day =
                workoutDayRepository.saveAndFlush(
                        WorkoutDay.create(
                                academy.getId(), draft.id(), "A", "Superiores", 1, null, FIXED_NOW));
        prescribedExerciseRepository.saveAndFlush(
                PrescribedExercise.create(
                        academy.getId(),
                        day.getId(),
                        exercise.getId(),
                        1,
                        3,
                        "10",
                        null,
                        60,
                        null,
                        FIXED_NOW));

        // 2. Liberar -> 1 notificação WORKOUT_PLAN_RELEASED
        workoutPlanService.release(proScope, prof.getId(), draft.id());

        List<Notification> afterRelease =
                notificationRepository
                        .findAllByAcademyIdAndRecipientUserIdOrderByCreatedAtDescIdDesc(
                                academy.getId(), studentUser.getId());
        assertThat(afterRelease).hasSize(1);
        assertThat(afterRelease.getFirst().getType())
                .isEqualTo(NotificationType.WORKOUT_PLAN_RELEASED);
        assertThat(afterRelease.getFirst().getReferenceId()).isEqualTo(draft.id());
        assertThat(afterRelease.getFirst().isRead()).isFalse();

        // 3. Atualizar ficha RELEASED -> +1 notificação WORKOUT_PLAN_UPDATED
        workoutPlanService.update(
                proScope,
                prof.getId(),
                draft.id(),
                new SaveWorkoutPlanCommand("Ficha A/B v2", "Força", null, null, null));

        List<Notification> afterUpdate =
                notificationRepository
                        .findAllByAcademyIdAndRecipientUserIdOrderByCreatedAtDescIdDesc(
                                academy.getId(), studentUser.getId());
        assertThat(afterUpdate).hasSize(2);
        assertThat(afterUpdate)
                .extracting(Notification::getType)
                .containsExactlyInAnyOrder(
                        NotificationType.WORKOUT_PLAN_UPDATED,
                        NotificationType.WORKOUT_PLAN_RELEASED);

        // Isolamento por destinatário e por academia
        assertThat(
                        notificationRepository
                                .findAllByAcademyIdAndRecipientUserIdOrderByCreatedAtDescIdDesc(
                                        academy.getId(), prof.getId()))
                .isEmpty();
        Academy otherAcademy = academyRepository.saveAndFlush(Academy.create("Academia Outra"));
        assertThat(
                        notificationRepository
                                .findAllByAcademyIdAndRecipientUserIdOrderByCreatedAtDescIdDesc(
                                        otherAcademy.getId(), studentUser.getId()))
                .isEmpty();

        // 4. Sem transação ativa, Propagation.MANDATORY rejeita chamada direta
        assertThatThrownBy(
                        () ->
                                notificationService.notifyWorkoutPlanReleased(
                                        academy.getId(),
                                        studentUser.getId(),
                                        UUID.randomUUID(),
                                        "Fora TX",
                                        FIXED_NOW))
                .isInstanceOf(IllegalTransactionStateException.class);

        // 5. Rollback reverte a notificação gravada na mesma transação
        assertThatThrownBy(
                        () ->
                                transactionTemplate.executeWithoutResult(
                                        status -> {
                                            notificationService.notifyWorkoutPlanReleased(
                                                    academy.getId(),
                                                    studentUser.getId(),
                                                    draft.id(),
                                                    "Rollback",
                                                    FIXED_NOW);
                                            status.setRollbackOnly();
                                            throw new RuntimeException("forced rollback");
                                        }))
                .isInstanceOf(RuntimeException.class);

        assertThat(
                        notificationRepository
                                .findAllByAcademyIdAndRecipientUserIdOrderByCreatedAtDescIdDesc(
                                        academy.getId(), studentUser.getId()))
                .hasSize(2);
    }

    @Test
    void inboxHttpEndpointsServeUnreadCountMarkReadMarkAllAndEnforceIsolation() throws Exception {
        String password = "Notifications!2026";
        Academy academyA = academyRepository.saveAndFlush(Academy.create("Academia A"));
        Academy academyB = academyRepository.saveAndFlush(Academy.create("Academia B"));

        User studentA =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Aluno A",
                                "aluno.a.not02@fitmanager.local",
                                passwordEncoder.encode(password),
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(studentA, academyA, MembershipRole.STUDENT));
        User studentB =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Aluno B",
                                "aluno.b.not02@fitmanager.local",
                                passwordEncoder.encode(password),
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(studentB, academyA, MembershipRole.STUDENT));
        User profB =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Prof B",
                                "prof.b.not02@fitmanager.local",
                                passwordEncoder.encode(password),
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(profB, academyB, MembershipRole.PROFESSIONAL));

        // Multi-vínculo: studentA também pertence à academyB
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(studentA, academyB, MembershipRole.STUDENT));
        Instant baseTime = Instant.now().truncatedTo(ChronoUnit.SECONDS).minusSeconds(120);

        UUID[] ids = new UUID[4];
        transactionTemplate.executeWithoutResult(
                status -> {
                    ids[0] =
                            notificationService
                                    .notifyWorkoutPlanReleased(
                                            academyA.getId(),
                                            studentA.getId(),
                                            UUID.randomUUID(),
                                            "Ficha 1",
                                            baseTime)
                                    .getId();
                    // Mesmo createdAt de ids[0] para validar desempate id DESC
                    ids[1] =
                            notificationService
                                    .notifyWorkoutPlanUpdated(
                                            academyA.getId(),
                                            studentA.getId(),
                                            UUID.randomUUID(),
                                            "Ficha 1",
                                            baseTime)
                                    .getId();
                    // CreatedAt ligeiramente futuro para validar guarda contra clock skew no
                    // markAllAsRead
                    ids[2] =
                            notificationService
                                    .notifyWorkoutPlanUpdated(
                                            academyA.getId(),
                                            studentA.getId(),
                                            UUID.randomUUID(),
                                            "Ficha Skew",
                                            Instant.now().plusSeconds(60))
                                    .getId();
                    // Notificação de outro aluno na mesma academia A (não deve ser afetada)
                    ids[3] =
                            notificationService
                                    .notifyWorkoutPlanReleased(
                                            academyA.getId(),
                                            studentB.getId(),
                                            UUID.randomUUID(),
                                            "Ficha B",
                                            baseTime)
                                    .getId();
                    // Notificação do próprio studentA na academia B (isolamento multi-academia)
                    notificationService.notifyWorkoutPlanReleased(
                            academyB.getId(),
                            studentA.getId(),
                            UUID.randomUUID(),
                            "Ficha AcB",
                            baseTime);
                });

        String tokenA = login("aluno.a.not02@fitmanager.local", password);
        String tokenB = login("aluno.b.not02@fitmanager.local", password);
        String tokenProfB = login("prof.b.not02@fitmanager.local", password);

        // Multi-academia sem X-Academy-Id -> 422
        mockMvc.perform(
                        get("/api/v1/notifications/unread-count")
                                .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(
                        get("/api/v1/notifications/unread-count")
                                .header("Authorization", "Bearer " + tokenA)
                                .header("X-Academy-Id", academyA.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(3));

        // Isolamento multi-academia para o mesmo usuário
        mockMvc.perform(
                        get("/api/v1/notifications/unread-count")
                                .header("Authorization", "Bearer " + tokenA)
                                .header("X-Academy-Id", academyB.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(1));

        // Paginação (size=2) + ordenação determinística (createdAt DESC, id DESC)
        // PostgreSQL ordena UUID de forma unsigned (byte a byte), diferente de UUID#compareTo (long
        // com sinal em Java).
        UUID higherTiedId =
                ids[0].toString().compareTo(ids[1].toString()) > 0 ? ids[0] : ids[1];
        UUID lowerTiedId =
                ids[0].toString().compareTo(ids[1].toString()) > 0 ? ids[1] : ids[0];
        mockMvc.perform(
                        get("/api/v1/notifications")
                                .header("Authorization", "Bearer " + tokenA)
                                .header("X-Academy-Id", academyA.getId().toString())
                                .param("unreadOnly", "true")
                                .param("page", "0")
                                .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.items[0].id").value(ids[2].toString()))
                .andExpect(jsonPath("$.items[1].id").value(higherTiedId.toString()))
                .andExpect(jsonPath("$.items[0].academyId").doesNotExist())
                .andExpect(jsonPath("$.items[0].recipientUserId").doesNotExist());

        mockMvc.perform(
                        get("/api/v1/notifications")
                                .header("Authorization", "Bearer " + tokenA)
                                .header("X-Academy-Id", academyA.getId().toString())
                                .param("unreadOnly", "true")
                                .param("page", "1")
                                .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(lowerTiedId.toString()));

        // Outro aluno e outra academia -> 404 anti-enumeração
        mockMvc.perform(
                        patch("/api/v1/notifications/{id}/read", ids[0])
                                .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        patch("/api/v1/notifications/{id}/read", ids[0])
                                .header("Authorization", "Bearer " + tokenProfB))
                .andExpect(status().isNotFound());

        // Marca uma como lida e valida idempotência HTTP (readAt preservado)
        MvcResult firstRead =
                mockMvc.perform(
                                patch("/api/v1/notifications/{id}/read", ids[0])
                                        .header("Authorization", "Bearer " + tokenA)
                                        .header("X-Academy-Id", academyA.getId().toString()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.readAt").isNotEmpty())
                        .andReturn();
        String originalReadAt =
                objectMapper
                        .readTree(firstRead.getResponse().getContentAsString())
                        .get("readAt")
                        .asText();

        MvcResult secondRead =
                mockMvc.perform(
                                patch("/api/v1/notifications/{id}/read", ids[0])
                                        .header("Authorization", "Bearer " + tokenA)
                                        .header("X-Academy-Id", academyA.getId().toString()))
                        .andExpect(status().isOk())
                        .andReturn();
        assertThat(
                        objectMapper
                                .readTree(secondRead.getResponse().getContentAsString())
                                .get("readAt")
                                .asText())
                .isEqualTo(originalReadAt);

        mockMvc.perform(
                        get("/api/v1/notifications/unread-count")
                                .header("Authorization", "Bearer " + tokenA)
                                .header("X-Academy-Id", academyA.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(2));

        // Marca todas como lidas -> 204, inclusive com item em clock skew futuro,
        // preserva readAt já gravado e não afeta outro aluno nem outra academia
        mockMvc.perform(
                        patch("/api/v1/notifications/read-all")
                                .header("Authorization", "Bearer " + tokenA)
                                .header("X-Academy-Id", academyA.getId().toString()))
                .andExpect(status().isNoContent());

        mockMvc.perform(
                        get("/api/v1/notifications/unread-count")
                                .header("Authorization", "Bearer " + tokenA)
                                .header("X-Academy-Id", academyA.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(0));

        assertThat(notificationRepository.findById(ids[0]).orElseThrow().getReadAt())
                .isEqualTo(Instant.parse(originalReadAt));
        assertThat(notificationRepository.findById(ids[2]).orElseThrow().isRead()).isTrue();
        assertThat(notificationRepository.findById(ids[3]).orElseThrow().isRead()).isFalse();

        mockMvc.perform(
                        get("/api/v1/notifications/unread-count")
                                .header("Authorization", "Bearer " + tokenA)
                                .header("X-Academy-Id", academyB.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(1));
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
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("accessToken")
                .asText();
    }

    private User createUser(String email) {
        return userRepository.saveAndFlush(
                User.createActive(
                        "Usuário Notif", email, TestPasswordHashes.VALID_BCRYPT_HASH, false));
    }
}
