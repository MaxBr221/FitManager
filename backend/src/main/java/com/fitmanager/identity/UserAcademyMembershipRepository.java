package com.fitmanager.identity;

import com.fitmanager.common.tenancy.MembershipRole;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserAcademyMembershipRepository extends JpaRepository<UserAcademyMembership, UUID> {

    @Query("SELECT m FROM UserAcademyMembership m JOIN FETCH m.academy WHERE m.user.id = :userId")
    List<UserAcademyMembership> findAllWithAcademyByUserId(@Param("userId") UUID userId);

    Optional<UserAcademyMembership> findByUserIdAndAcademyIdAndRole(
            UUID userId, UUID academyId, MembershipRole role);

    boolean existsByUserIdAndAcademyIdAndActiveTrue(UUID userId, UUID academyId);
}
