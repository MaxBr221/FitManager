package com.fitmanager.notification;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Repositório JPA da outbox persistida de e-mail (NOT-03). */
public interface NotificationEmailOutboxRepository
        extends JpaRepository<NotificationEmailOutbox, UUID> {

    Optional<NotificationEmailOutbox> findByNotificationId(UUID notificationId);

    long countByStatus(NotificationEmailOutboxStatus status);

    /**
     * Reivindica atomicamente um lote de itens {@code PENDING} vencidos ou {@code PROCESSING}
     * expirados (recuperação de crash), usando {@code FOR UPDATE SKIP LOCKED} para segurança
     * multi-instância.
     */
    @Query(
            value =
                    "SELECT * FROM notification_email_outbox"
                            + " WHERE (status = 'PENDING' AND next_attempt_at <= :now)"
                            + " OR (status = 'PROCESSING' AND locked_at <= :staleBefore)"
                            + " ORDER BY next_attempt_at ASC, created_at ASC, id ASC"
                            + " LIMIT :batchSize"
                            + " FOR UPDATE SKIP LOCKED",
            nativeQuery = true)
    List<NotificationEmailOutbox> lockDueBatch(
            @Param("now") Instant now,
            @Param("staleBefore") Instant staleBefore,
            @Param("batchSize") int batchSize);
}
