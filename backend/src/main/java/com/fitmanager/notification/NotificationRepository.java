package com.fitmanager.notification;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Repositório JPA de notificações estritamente isolado por academia e destinatário (NOT-01, NOT-02). */
public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    List<Notification> findAllByAcademyIdAndRecipientUserIdOrderByCreatedAtDescIdDesc(
            UUID academyId, UUID recipientUserId);

    Page<Notification> findByAcademyIdAndRecipientUserIdOrderByCreatedAtDescIdDesc(
            UUID academyId, UUID recipientUserId, Pageable pageable);

    Page<Notification> findByAcademyIdAndRecipientUserIdAndReadAtIsNullOrderByCreatedAtDescIdDesc(
            UUID academyId, UUID recipientUserId, Pageable pageable);

    long countByAcademyIdAndRecipientUserIdAndReadAtIsNull(UUID academyId, UUID recipientUserId);

    Optional<Notification> findByIdAndAcademyIdAndRecipientUserId(
            UUID id, UUID academyId, UUID recipientUserId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
            "UPDATE Notification n"
                    + " SET n.readAt = CASE WHEN n.createdAt > :readAt THEN n.createdAt ELSE"
                    + " :readAt END"
                    + " WHERE n.academyId = :academyId"
                    + " AND n.recipientUserId = :recipientUserId"
                    + " AND n.readAt IS NULL")
    int markAllAsRead(
            @Param("academyId") UUID academyId,
            @Param("recipientUserId") UUID recipientUserId,
            @Param("readAt") Instant readAt);
}
