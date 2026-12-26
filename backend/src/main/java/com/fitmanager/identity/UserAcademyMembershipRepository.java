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

    long countByAcademyIdAndRoleAndActiveTrue(UUID academyId, MembershipRole role);

    @Query(
            "SELECT COUNT(m) > 0 FROM UserAcademyMembership m"
                    + " WHERE m.user.id = :userId"
                    + " AND m.academy.id = :academyId"
                    + " AND m.active = TRUE"
                    + " AND m.user.status = com.fitmanager.identity.UserStatus.ACTIVE"
                    + " AND m.academy.active = TRUE")
    boolean existsEligibleActiveMember(
            @Param("userId") UUID userId, @Param("academyId") UUID academyId);

    boolean existsByUserIdAndAcademyIdNot(UUID userId, UUID academyId);

    @Query(
            "SELECT m FROM UserAcademyMembership m JOIN FETCH m.user JOIN FETCH m.academy "
                    + "WHERE m.academy.id = :academyId AND m.role = :role "
                    + "ORDER BY LOWER(m.user.name) ASC, m.user.name ASC, m.id ASC")
    List<UserAcademyMembership> findAllWithUserAndAcademyByAcademyIdAndRoleOrderByName(
            @Param("academyId") UUID academyId, @Param("role") MembershipRole role);

    @Query(
            "SELECT m FROM UserAcademyMembership m JOIN FETCH m.user JOIN FETCH m.academy "
                    + "WHERE m.academy.id = :academyId AND m.role = :role AND m.active = :active "
                    + "ORDER BY LOWER(m.user.name) ASC, m.user.name ASC, m.id ASC")
    List<UserAcademyMembership> findAllWithUserAndAcademyByAcademyIdAndRoleAndActiveOrderByName(
            @Param("academyId") UUID academyId,
            @Param("role") MembershipRole role,
            @Param("active") boolean active);

    @Query(
            "SELECT m FROM UserAcademyMembership m JOIN FETCH m.user JOIN FETCH m.academy "
                    + "WHERE m.id = :membershipId AND m.academy.id = :academyId AND m.role = :role")
    Optional<UserAcademyMembership> findWithUserAndAcademyByIdAndAcademyIdAndRole(
            @Param("membershipId") UUID membershipId,
            @Param("academyId") UUID academyId,
            @Param("role") MembershipRole role);

    @Query(
            "SELECT new com.fitmanager.identity.MembershipAggregateRow("
                    + "m.role, m.active, m.user.status, COUNT(m)) "
                    + "FROM UserAcademyMembership m "
                    + "WHERE m.academy.id = :academyId "
                    + "GROUP BY m.role, m.active, m.user.status")
    List<MembershipAggregateRow> aggregateByAcademyId(@Param("academyId") UUID academyId);
}
