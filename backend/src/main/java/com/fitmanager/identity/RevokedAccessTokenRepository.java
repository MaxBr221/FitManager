package com.fitmanager.identity;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RevokedAccessTokenRepository extends JpaRepository<RevokedAccessToken, String> {

    @Modifying
    @Query(
            value =
                    """
                    INSERT INTO revoked_access_tokens (jti, user_id, expires_at, revoked_at)
                    VALUES (:jti, :userId, :expiresAt, :revokedAt)
                    ON CONFLICT (jti) DO NOTHING
                    """,
            nativeQuery = true)
    int insertIfAbsent(
            @Param("jti") String jti,
            @Param("userId") UUID userId,
            @Param("expiresAt") Instant expiresAt,
            @Param("revokedAt") Instant revokedAt);

    @Modifying
    @Query("DELETE FROM RevokedAccessToken r WHERE r.expiresAt <= :now")
    int deleteExpired(@Param("now") Instant now);
}
