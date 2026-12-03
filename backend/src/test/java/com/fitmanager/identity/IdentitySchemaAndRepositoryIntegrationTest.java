package com.fitmanager.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.academy.Academy;
import com.fitmanager.academy.AcademyRepository;
import com.fitmanager.common.tenancy.AcademyMembership;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.AcademyScopeResolver;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.security.AuthenticatedUser;
import com.fitmanager.security.FitManagerUserDetailsService;
import com.fitmanager.support.IntegrationTest;
import com.fitmanager.support.TestPasswordHashes;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;

@IntegrationTest
class IdentitySchemaAndRepositoryIntegrationTest {

    @Autowired
    private Flyway flyway;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AcademyRepository academyRepository;

    @Autowired
    private UserAcademyMembershipRepository membershipRepository;

    @Autowired
    private ActivationTokenRepository activationTokenRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private FitManagerUserDetailsService userDetailsService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void cleanDatabase() {
        activationTokenRepository.deleteAllInBatch();
        membershipRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
        academyRepository.deleteAllInBatch();
    }

    @Test
    void flywayAppliesV2IdentitySchemaAndRejectsActiveUserWithoutPasswordHash() {
        assertThat(flyway.info().applied())
                .extracting(m -> m.getVersion().getVersion())
                .contains("1", "2");

        User pending =
                User.createPendingActivation("Joana Convite", "Joana@FitManager.com", false);
        userRepository.saveAndFlush(pending);

        assertThat(userRepository.findByEmailIgnoreCase("JOANA@FITMANAGER.COM"))
                .contains(pending);

        Instant now = Instant.now();
        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        """
                                        INSERT INTO users (id, name, email, password_hash, status, platform_admin, created_at, updated_at)
                                        VALUES (?, ?, ?, NULL, 'ACTIVE', FALSE, ?, ?)
                                        """,
                                        UUID.randomUUID(),
                                        "Sem Senha",
                                        "semsenha@fitmanager.com",
                                        Timestamp.from(now),
                                        Timestamp.from(now)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void enforcesCaseInsensitiveUniqueEmailConstraintInPostgres() {
        userRepository.saveAndFlush(
                User.createActive(
                        "Marcos Lima",
                        "marcos@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false));

        Instant now = Instant.now();
        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        """
                                        INSERT INTO users (id, name, email, password_hash, status, platform_admin, created_at, updated_at)
                                        VALUES (?, ?, ?, ?, 'ACTIVE', FALSE, ?, ?)
                                        """,
                                        UUID.randomUUID(),
                                        "Marcos Outro",
                                        "MARCOS@FITMANAGER.COM",
                                        TestPasswordHashes.ALTERNATE_BCRYPT_HASH,
                                        Timestamp.from(now),
                                        Timestamp.from(now)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void persistsMultiRoleAndMultiAcademyMembershipsWithoutDuplicateRoleInSameAcademy() {
        Academy academyA = academyRepository.saveAndFlush(Academy.create("Fit Norte"));
        Academy academyB = academyRepository.saveAndFlush(Academy.create("Fit Sul"));
        User user =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Helena",
                                "helena@fitmanager.com",
                                TestPasswordHashes.VALID_BCRYPT_HASH,
                                false));

        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(user, academyA, MembershipRole.PROFESSIONAL));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(user, academyA, MembershipRole.STUDENT));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(user, academyB, MembershipRole.STUDENT));

        assertThatThrownBy(
                        () ->
                                membershipRepository.saveAndFlush(
                                        UserAcademyMembership.grant(
                                                user, academyA, MembershipRole.PROFESSIONAL)))
                .isInstanceOf(DataIntegrityViolationException.class);

        List<AcademyMembership> loadedMemberships =
                membershipRepository.findAllWithAcademyByUserId(user.getId()).stream()
                        .map(UserAcademyMembership::toTenancyMembership)
                        .toList();

        AcademyScope scopeA = AcademyScopeResolver.resolve(loadedMemberships, academyA.getId());
        assertThat(scopeA.roles())
                .containsExactlyInAnyOrder(MembershipRole.PROFESSIONAL, MembershipRole.STUDENT);

        AcademyScope scopeB = AcademyScopeResolver.resolve(loadedMemberships, academyB.getId());
        assertThat(scopeB.roles()).containsExactly(MembershipRole.STUDENT);
    }

    @Test
    void loadsAuthenticatedUserFromPostgresWithMembershipsWhenOpenInViewIsDisabled() {
        Academy academy = academyRepository.saveAndFlush(Academy.create("FitManager Sul"));
        String hash = passwordEncoder.encode("SenhaSegura123!");
        User user =
                userRepository.saveAndFlush(
                        User.createActive("Lucia", "Lucia@FitManager.com", hash, false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(user, academy, MembershipRole.PROFESSIONAL));

        UserDetails loaded = userDetailsService.loadUserByUsername("  LUCIA@fitmanager.com ");

        assertThat(loaded).isInstanceOf(AuthenticatedUser.class);
        AuthenticatedUser authenticated = (AuthenticatedUser) loaded;
        assertThat(authenticated.isEnabled()).isTrue();
        assertThat(passwordEncoder.matches("SenhaSegura123!", authenticated.getPassword()))
                .isTrue();
        assertThat(authenticated.resolveAcademyScope(null).academyId()).isEqualTo(academy.getId());
    }
}
