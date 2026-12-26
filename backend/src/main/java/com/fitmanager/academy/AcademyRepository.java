package com.fitmanager.academy;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AcademyRepository extends JpaRepository<Academy, UUID> {

    List<Academy> findAllByOrderByNameAscIdAsc();

    List<Academy> findAllByActiveOrderByNameAscIdAsc(boolean active);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Academy a WHERE a.id = :id")
    Optional<Academy> findByIdForUpdate(@Param("id") UUID id);
}
