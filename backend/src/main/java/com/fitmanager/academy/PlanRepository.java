package com.fitmanager.academy;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PlanRepository extends JpaRepository<Plan, UUID> {

    List<Plan> findAllByOrderByMonthlyPriceBrlAscNameAscIdAsc();

    List<Plan> findAllByActiveOrderByMonthlyPriceBrlAscNameAscIdAsc(boolean active);

    @Query("SELECT COUNT(p) > 0 FROM Plan p WHERE UPPER(p.code) = UPPER(:code)")
    boolean existsByNormalizedCode(@Param("code") String code);

    @Query(
            "SELECT COUNT(p) > 0 FROM Plan p"
                    + " WHERE UPPER(p.code) = UPPER(:code) AND p.id <> :excludedId")
    boolean existsByNormalizedCodeAndIdNot(
            @Param("code") String code, @Param("excludedId") UUID excludedId);

    @Query("SELECT p FROM Plan p WHERE UPPER(p.code) = UPPER(:code)")
    Optional<Plan> findByNormalizedCode(@Param("code") String code);
}
