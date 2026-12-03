package com.fitmanager.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fitmanager.academy.Academy;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;

@Tag("unit")
class FitManagerUserDetailsServiceTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final UserAcademyMembershipRepository membershipRepository =
            mock(UserAcademyMembershipRepository.class);
    private final FitManagerUserDetailsService userDetailsService =
            new FitManagerUserDetailsService(userRepository, membershipRepository);

    @Test
    void loadsActiveUserWithAuthoritiesAndTenancyMembershipsWithoutExposingPasswordInToString() {
        Academy academy = Academy.create("FitManager Matriz");
        User user = User.createActive("Joao", "joao@fitmanager.com", "$2a$10$secrethash", true);
        UserAcademyMembership activeMembership =
                UserAcademyMembership.grant(user, academy, MembershipRole.PROFESSIONAL);

        when(userRepository.findByEmailIgnoreCase("joao@fitmanager.com"))
                .thenReturn(Optional.of(user));
        when(membershipRepository.findAllWithAcademyByUserId(user.getId()))
                .thenReturn(List.of(activeMembership));

        UserDetails loaded = userDetailsService.loadUserByUsername("  JOAO@FitManager.com  ");

        assertThat(loaded).isInstanceOf(AuthenticatedUser.class);
        AuthenticatedUser authenticated = (AuthenticatedUser) loaded;
        assertThat(authenticated.getUserId()).isEqualTo(user.getId());
        assertThat(authenticated.getName()).isEqualTo("Joao");
        assertThat(authenticated.getUsername()).isEqualTo("joao@fitmanager.com");
        assertThat(authenticated.getPassword()).isEqualTo("$2a$10$secrethash");
        assertThat(authenticated.isEnabled()).isTrue();
        assertThat(authenticated.isPlatformAdmin()).isTrue();
        assertThat(authenticated.getActiveMemberships())
                .singleElement()
                .satisfies(
                        summary -> {
                            assertThat(summary.academyId()).isEqualTo(academy.getId());
                            assertThat(summary.academyName()).isEqualTo("FitManager Matriz");
                            assertThat(summary.role()).isEqualTo(MembershipRole.PROFESSIONAL);
                        });
        assertThat(authenticated.getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder("ROLE_PLATFORM_ADMIN", "ROLE_PROFESSIONAL");
        assertThat(authenticated.toString()).doesNotContain("$2a$10$secrethash");

        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        AuthenticatedUser reloadedById = userDetailsService.loadActiveUserById(user.getId());
        assertThat(reloadedById.getUserId()).isEqualTo(user.getId());
        assertThat(reloadedById.isEnabled()).isTrue();

        user.deactivate();
        assertThatThrownBy(() -> userDetailsService.loadActiveUserById(user.getId()))
                .isInstanceOf(UsernameNotFoundException.class);

        AcademyScope scope = authenticated.resolveAcademyScope(null);
        assertThat(scope.academyId()).isEqualTo(academy.getId());
    }

    @Test
    void disablesInactiveOrPendingUsersWhenLoadingUserDetails() {
        User pending = User.createPendingActivation("Pendente", "pendente@fitmanager.com", false);
        User inactive = User.createActive("Inativa", "inativa@fitmanager.com", "$2a$10$hash", false);
        inactive.deactivate();

        when(userRepository.findByEmailIgnoreCase("pendente@fitmanager.com"))
                .thenReturn(Optional.of(pending));
        when(membershipRepository.findAllWithAcademyByUserId(pending.getId()))
                .thenReturn(List.of());

        when(userRepository.findByEmailIgnoreCase("inativa@fitmanager.com"))
                .thenReturn(Optional.of(inactive));
        when(membershipRepository.findAllWithAcademyByUserId(inactive.getId()))
                .thenReturn(List.of());

        assertThat(userDetailsService.loadUserByUsername("pendente@fitmanager.com").isEnabled())
                .isFalse();
        assertThat(userDetailsService.loadUserByUsername("inativa@fitmanager.com").isEnabled())
                .isFalse();
    }

    @Test
    void throwsUsernameNotFoundForBlankOrUnknownEmail() {
        when(userRepository.findByEmailIgnoreCase("ausente@fitmanager.com"))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> userDetailsService.loadUserByUsername("ausente@fitmanager.com"))
                .isInstanceOf(UsernameNotFoundException.class);
        assertThatThrownBy(() -> userDetailsService.loadUserByUsername("   "))
                .isInstanceOf(UsernameNotFoundException.class);

        verifyNoInteractions(membershipRepository);
    }

    @Test
    void rejectsInactiveOrPendingUserByIdWithoutQueryingMemberships() {
        User inactive = User.createActive("Inativa", "inativa@fitmanager.com", "$2a$10$hash", false);
        inactive.deactivate();
        User pending = User.createPendingActivation("Pendente", "pendente@fitmanager.com", false);

        when(userRepository.findById(inactive.getId())).thenReturn(Optional.of(inactive));
        when(userRepository.findById(pending.getId())).thenReturn(Optional.of(pending));

        assertThatThrownBy(() -> userDetailsService.loadActiveUserById(inactive.getId()))
                .isInstanceOf(UsernameNotFoundException.class);
        assertThatThrownBy(() -> userDetailsService.loadActiveUserById(pending.getId()))
                .isInstanceOf(UsernameNotFoundException.class);

        verifyNoInteractions(membershipRepository);
    }

    @Test
    void configuresBcryptPasswordEncoder() {
        PasswordEncoder encoder = new SecurityConfig().passwordEncoder();

        String hash = encoder.encode("SenhaForte123!");

        assertThat(hash).isNotEqualTo("SenhaForte123!");
        assertThat(hash).startsWith("$2");
        assertThat(encoder.matches("SenhaForte123!", hash)).isTrue();
        assertThat(encoder.matches("OutraSenha!", hash)).isFalse();
    }
}
