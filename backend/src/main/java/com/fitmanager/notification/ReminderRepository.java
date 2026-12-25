package com.fitmanager.notification;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Repositório JPA de lembretes configuráveis isolado por academia e usuário (NOT-04). */
public interface ReminderRepository extends JpaRepository<Reminder, UUID> {

    List<Reminder> findAllByAcademyIdAndUserIdOrderByCreatedAtDescIdDesc(
            UUID academyId, UUID userId);

    Optional<Reminder> findByIdAndAcademyIdAndUserId(UUID id, UUID academyId, UUID userId);

    long countByAcademyIdAndUserId(UUID academyId, UUID userId);

    @Query(value = "SELECT pg_advisory_xact_lock(hashtextextended(:lockKey, 0))", nativeQuery = true)
    void acquireUserScopeLock(@Param("lockKey") String lockKey);

    @Query(
            value =
                    "SELECT id FROM reminders"
                            + " WHERE enabled = TRUE AND next_trigger_at <= :now"
                            + " ORDER BY next_trigger_at ASC, id ASC"
                            + " LIMIT :batchSize",
            nativeQuery = true)
    List<UUID> findDueIds(@Param("now") Instant now, @Param("batchSize") int batchSize);

    @Query(
            value =
                    "SELECT * FROM reminders"
                            + " WHERE id = :id AND enabled = TRUE AND next_trigger_at <= :now"
                            + " FOR UPDATE SKIP LOCKED",
            nativeQuery = true)
    Optional<Reminder> lockDueById(@Param("id") UUID id, @Param("now") Instant now);
}
