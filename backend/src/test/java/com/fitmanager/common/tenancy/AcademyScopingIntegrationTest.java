package com.fitmanager.common.tenancy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.academy.Academy;
import com.fitmanager.academy.AcademyRepository;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserRepository;
import com.fitmanager.notification.Notification;
import com.fitmanager.notification.NotificationService;
import com.fitmanager.support.IntegrationTest;
import com.fitmanager.support.TestDatabaseCleaner;
import com.fitmanager.support.TestPasswordHashes;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

@IntegrationTest
class AcademyScopingIntegrationTest {

    private static final List<String> STRICT_ACADEMY_TABLES =
            List.of(
                    "academy_memberships",
                    "students",
                    "workout_plans",
                    "workout_days",
                    "prescribed_exercises",
                    "workout_sessions",
                    "executed_exercises",
                    "executed_sets",
                    "assessments",
                    "notifications",
                    "notification_email_outbox",
                    "reminders");

    @Autowired private Flyway flyway;
    @Autowired private AcademyRepository academyRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private NotificationService notificationService;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private JdbcTemplate jdbcTemplate;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        TestDatabaseCleaner.cleanPreservingSeededStandardLibrary(jdbcTemplate);
    }

    @Test
    void enforcesAcademyIdNotNullAcrossSchemaAndCompositeFkOnNotificationOutbox() {
        assertThat(flyway.info().applied())
                .extracting(m -> m.getVersion().getVersion())
                .contains("20", "21");

        for (String table : STRICT_ACADEMY_TABLES) {
            String isNullable =
                    jdbcTemplate.queryForObject(
                            "SELECT is_nullable FROM information_schema.columns"
                                    + " WHERE table_schema = 'public'"
                                    + " AND table_name = ?"
                                    + " AND column_name = 'academy_id'",
                            String.class,
                            table);
            assertThat(isNullable)
                    .as("Tabela %s deve ter academy_id NOT NULL", table)
                    .isEqualTo("NO");
        }

        // exercises permite academy_id NULL exclusivamente para Exercícios Padrão globais (V11)
        String exercisesNullable =
                jdbcTemplate.queryForObject(
                        "SELECT is_nullable FROM information_schema.columns"
                                + " WHERE table_schema = 'public'"
                                + " AND table_name = 'exercises'"
                                + " AND column_name = 'academy_id'",
                        String.class);
        assertThat(exercisesNullable).isEqualTo("YES");

        // administrative_audit_events permite academy_id NULL exclusivamente para target_type = 'USER' (V21)
        String auditNullable =
                jdbcTemplate.queryForObject(
                        "SELECT is_nullable FROM information_schema.columns"
                                + " WHERE table_schema = 'public'"
                                + " AND table_name = 'administrative_audit_events'"
                                + " AND column_name = 'academy_id'",
                        String.class);
        assertThat(auditNullable).isEqualTo("YES");

        // FK composta V20 impede outbox de referenciar notificação com academy_id ou user_id
        // divergente
        Academy academyA = academyRepository.saveAndFlush(Academy.create("Academia A"));
        Academy academyB = academyRepository.saveAndFlush(Academy.create("Academia B"));
        User userA =
                userRepository.saveAndFlush(
                        User.createActive(
                                "User A",
                                "a.saas02@fitmanager.local",
                                TestPasswordHashes.VALID_BCRYPT_HASH,
                                false));
        User userB =
                userRepository.saveAndFlush(
                        User.createActive(
                                "User B",
                                "b.saas02@fitmanager.local",
                                TestPasswordHashes.VALID_BCRYPT_HASH,
                                false));

        Instant now = Instant.now();
        Notification notifA =
                transactionTemplate.execute(
                        status ->
                                notificationService.notifyWorkoutPlanReleased(
                                        academyA.getId(),
                                        userA.getId(),
                                        UUID.randomUUID(),
                                        "Ficha A",
                                        now));
        assertThat(notifA).isNotNull();

        Timestamp ts = Timestamp.from(now);
        // academy_id divergente -> violação explícita da FK composta V20
        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        "INSERT INTO notification_email_outbox"
                                                + " (id, notification_id, academy_id,"
                                                + " recipient_user_id, status, attempt_count,"
                                                + " next_attempt_at, created_at, updated_at)"
                                                + " VALUES (?, ?, ?, ?, 'PENDING', 0, ?, ?, ?)",
                                        UUID.randomUUID(),
                                        notifA.getId(),
                                        academyB.getId(),
                                        userA.getId(),
                                        ts,
                                        ts,
                                        ts))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_notif_email_outbox_notification_scope");

        // recipient_user_id divergente -> violação explícita da FK composta V20
        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        "INSERT INTO notification_email_outbox"
                                                + " (id, notification_id, academy_id,"
                                                + " recipient_user_id, status, attempt_count,"
                                                + " next_attempt_at, created_at, updated_at)"
                                                + " VALUES (?, ?, ?, ?, 'PENDING', 0, ?, ?, ?)",
                                        UUID.randomUUID(),
                                        notifA.getId(),
                                        academyA.getId(),
                                        userB.getId(),
                                        ts,
                                        ts,
                                        ts))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_notif_email_outbox_notification_scope");

        // Controle positivo: tripla coerente (notifA, academyA, userA) é aceita
        int inserted =
                jdbcTemplate.update(
                        "INSERT INTO notification_email_outbox"
                                + " (id, notification_id, academy_id, recipient_user_id, status,"
                                + " attempt_count, next_attempt_at, created_at, updated_at)"
                                + " VALUES (?, ?, ?, ?, 'PENDING', 0, ?, ?, ?)",
                        UUID.randomUUID(),
                        notifA.getId(),
                        academyA.getId(),
                        userA.getId(),
                        ts,
                        ts,
                        ts);
        assertThat(inserted).isEqualTo(1);
    }
}
