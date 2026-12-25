package com.fitmanager.identity;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmailIgnoreCase(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") UUID id);

    @Query("SELECT u FROM User u ORDER BY LOWER(u.name) ASC, u.id ASC")
    Page<User> findAllOrdered(Pageable pageable);

    @Query("SELECT u FROM User u WHERE u.status = :status ORDER BY LOWER(u.name) ASC, u.id ASC")
    Page<User> findAllByStatusOrdered(@Param("status") UserStatus status, Pageable pageable);
}
