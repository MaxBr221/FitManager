package com.fitmanager.identity;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ActivationTokenRepository extends JpaRepository<ActivationToken, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM ActivationToken t JOIN FETCH t.user WHERE t.tokenHash = :tokenHash")
    Optional<ActivationToken> findForUpdateWithUserByTokenHash(
            @Param("tokenHash") String tokenHash);

    @Modifying
    @Query(
            """
            UPDATE ActivationToken t
            SET t.revokedAt = :revokedAt
            WHERE t.user.id = :userId
              AND t.usedAt IS NULL
              AND t.revokedAt IS NULL
            """)
    int revokeOpenTokensByUserId(@Param("userId") UUID userId, @Param("revokedAt") Instant revokedAt);
}
