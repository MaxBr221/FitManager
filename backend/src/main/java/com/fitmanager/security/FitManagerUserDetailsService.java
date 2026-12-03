package com.fitmanager.security;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserRepository;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Carrega a identidade autenticável e seus vínculos por academia a partir do e-mail ou ID. */
@Service
@Transactional(readOnly = true)
public class FitManagerUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;
    private final UserAcademyMembershipRepository membershipRepository;

    public FitManagerUserDetailsService(
            UserRepository userRepository, UserAcademyMembershipRepository membershipRepository) {
        this.userRepository = userRepository;
        this.membershipRepository = membershipRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String rawEmail) throws UsernameNotFoundException {
        String normalizedEmail;
        try {
            normalizedEmail = User.normalizeEmail(rawEmail);
        } catch (BusinessRuleException ex) {
            throw new UsernameNotFoundException("Usuário não encontrado.", ex);
        }

        User user =
                userRepository
                        .findByEmailIgnoreCase(normalizedEmail)
                        .orElseThrow(() -> new UsernameNotFoundException("Usuário não encontrado."));

        return toAuthenticatedUser(user);
    }

    public AuthenticatedUser loadActiveUserById(UUID userId) throws UsernameNotFoundException {
        Objects.requireNonNull(userId, "userId não pode ser nulo.");
        User user =
                userRepository
                        .findById(userId)
                        .orElseThrow(() -> new UsernameNotFoundException("Usuário não encontrado."));
        if (!AuthenticatedUser.isAccountEnabled(user)) {
            throw new UsernameNotFoundException("Usuário inativo ou pendente de ativação.");
        }
        return toAuthenticatedUser(user);
    }

    private AuthenticatedUser toAuthenticatedUser(User user) {
        List<UserAcademyMembership> memberships =
                membershipRepository.findAllWithAcademyByUserId(user.getId());
        return AuthenticatedUser.from(user, memberships);
    }
}
