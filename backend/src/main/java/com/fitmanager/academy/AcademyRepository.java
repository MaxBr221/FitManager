package com.fitmanager.academy;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AcademyRepository extends JpaRepository<Academy, UUID> {

    List<Academy> findAllByOrderByNameAscIdAsc();

    List<Academy> findAllByActiveOrderByNameAscIdAsc(boolean active);
}
