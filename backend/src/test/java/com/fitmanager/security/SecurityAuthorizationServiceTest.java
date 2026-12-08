package com.fitmanager.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.academy.Academy;
import com.fitmanager.common.exception.BadRequestException;
import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.exception.UnauthorizedException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.support.TestPasswordHashes;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Tag("unit")
class SecurityAuthorizationServiceTest {

    private final SecurityAuthorizationService authz = new SecurityAuthorizationService();

    @AfterEach
    void clearRequestContext() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void grantsPlatformAdminAccessDeniesAcademyRolesAndRejectsInactiveUserWith401() {
        User admin =
                User.createActive(
                        "Admin Global",
                        "admin@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        true);
        AuthenticatedUser adminPrincipal = AuthenticatedUser.from(admin, List.of());
        Authentication adminAuth =
                UsernamePasswordAuthenticationToken.authenticated(
                        adminPrincipal, null, adminPrincipal.getAuthorities());

        assertThat(authz.isPlatformAdmin(adminAuth)).isTrue();
        assertThat(authz.requirePlatformAdmin(adminPrincipal)).isEqualTo(adminPrincipal);

        // ADR-0001 §4: Administrador da Plataforma sem vínculo não herda acesso a academia
        assertThatThrownBy(() -> authz.isAcademyProfessional(adminAuth))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("Usuário não possui vínculo ativo com nenhuma academia.");

        admin.deactivate();
        AuthenticatedUser inactiveAdmin = AuthenticatedUser.from(admin, List.of());
        Authentication inactiveAuth =
                UsernamePasswordAuthenticationToken.authenticated(
                        inactiveAdmin, null, inactiveAdmin.getAuthorities());

        assertThatThrownBy(() -> authz.isPlatformAdmin(inactiveAuth))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> authz.hasAcademyRole(inactiveAuth, MembershipRole.PROFESSIONAL))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> authz.requirePlatformAdmin(inactiveAdmin))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(
                        () ->
                                authz.resolveAcademyScope(
                                        inactiveAdmin, null, MembershipRole.PROFESSIONAL))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void autoResolvesSingleAcademyAndEnforcesScopedRoleAcrossMultipleAcademies() {
        Academy academyA = Academy.create("Academia A");
        Academy academyB = Academy.create("Academia B");
        Academy foreignAcademy = Academy.create("Academia C");

        User singleAcademyPro =
                User.createActive(
                        "Clara",
                        "clara@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        AuthenticatedUser singlePrincipal =
                AuthenticatedUser.from(
                        singleAcademyPro,
                        List.of(
                                UserAcademyMembership.grant(
                                        singleAcademyPro, academyA, MembershipRole.PROFESSIONAL)));
        Authentication singleAuth =
                UsernamePasswordAuthenticationToken.authenticated(
                        singlePrincipal, null, singlePrincipal.getAuthorities());

        setHeader(null);
        assertThat(authz.isAcademyProfessional(singleAuth)).isTrue();
        assertThat(authz.resolveCurrentRequestAcademyScope(singlePrincipal).academyId())
                .isEqualTo(academyA.getId());

        RequestContextHolder.resetRequestAttributes();

        User multiRoleUser =
                User.createActive(
                        "Marcos",
                        "marcos@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        AuthenticatedUser multiPrincipal =
                AuthenticatedUser.from(
                        multiRoleUser,
                        List.of(
                                UserAcademyMembership.grant(
                                        multiRoleUser, academyA, MembershipRole.STUDENT),
                                UserAcademyMembership.grant(
                                        multiRoleUser, academyB, MembershipRole.PROFESSIONAL)));
        Authentication multiAuth =
                UsernamePasswordAuthenticationToken.authenticated(
                        multiPrincipal, null, multiPrincipal.getAuthorities());

        assertThat(authz.isPlatformAdmin(multiAuth)).isFalse();
        assertThatThrownBy(() -> authz.requirePlatformAdmin(multiPrincipal))
                .isInstanceOf(ForbiddenException.class);

        // Sem header X-Academy-Id para usuário multi-academia -> 422
        setHeader(null);
        assertThatThrownBy(() -> authz.isAcademyProfessional(multiAuth))
                .isInstanceOf(BusinessRuleException.class);

        // Header em branco tratado como omitido -> 422
        setHeader("   ");
        assertThatThrownBy(() -> authz.isAcademyProfessional(multiAuth))
                .isInstanceOf(BusinessRuleException.class);

        // Header com UUID inválido -> 400
        setHeader("nao-e-uuid");
        assertThatThrownBy(() -> authz.isAcademyProfessional(multiAuth))
                .isInstanceOf(BadRequestException.class);

        // Na Academia A (onde é STUDENT), rota de PROFESSIONAL deve falhar com 403 mesmo tendo ROLE_PROFESSIONAL na B
        setHeader(academyA.getId().toString());
        assertThatThrownBy(() -> authz.isAcademyProfessional(multiAuth))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("Acesso negado para o papel informado nesta academia.");

        assertThat(authz.isAcademyMember(multiAuth)).isTrue();
        AcademyScope scopeA =
                authz.resolveCurrentRequestAcademyScope(multiPrincipal, MembershipRole.STUDENT);
        assertThat(scopeA.academyId()).isEqualTo(academyA.getId());

        // Na Academia B (onde é PROFESSIONAL), rota de PROFESSIONAL deve passar e retornar escopo exato em cache do request
        setHeader(academyB.getId().toString());
        assertThat(authz.isAcademyProfessional(multiAuth)).isTrue();
        AcademyScope cachedScopeB =
                authz.resolveCurrentRequestAcademyScope(
                        multiPrincipal, MembershipRole.PROFESSIONAL);
        assertThat(cachedScopeB.academyId()).isEqualTo(academyB.getId());

        // Mesmo escopo em cache deve rejeitar se outro papel incompatível for exigido em camada inferior
        setHeader(academyA.getId().toString());
        assertThat(authz.isAcademyMember(multiAuth)).isTrue();
        assertThatThrownBy(
                        () ->
                                authz.resolveCurrentRequestAcademyScope(
                                        multiPrincipal, MembershipRole.PROFESSIONAL))
                .isInstanceOf(ForbiddenException.class);

        // Academia estrangeira sem vínculo -> 403
        setHeader(foreignAcademy.getId().toString());
        assertThatThrownBy(() -> authz.hasAcademyRole(multiAuth))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void handlesUnauthenticatedAnonymousForeignPrincipalAndNullRoleElementSafely() {
        Authentication anonymous =
                new AnonymousAuthenticationToken(
                        "key", "anonymousUser", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS"));
        Authentication stringPrincipal =
                UsernamePasswordAuthenticationToken.authenticated("raw-user", null, List.of());

        assertThat(authz.isPlatformAdmin(null)).isFalse();
        assertThat(authz.isPlatformAdmin(anonymous)).isFalse();
        assertThat(authz.hasAcademyRole(anonymous, MembershipRole.STUDENT)).isFalse();
        assertThatThrownBy(() -> authz.isPlatformAdmin(stringPrincipal))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> authz.hasAcademyRole(stringPrincipal, MembershipRole.STUDENT))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> authz.requirePlatformAdmin(null))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> authz.resolveAcademyScope(null, UUID.randomUUID()))
                .isInstanceOf(UnauthorizedException.class);

        User user =
                User.createActive(
                        "Ana", "ana@fitmanager.com", TestPasswordHashes.VALID_BCRYPT_HASH, false);
        AuthenticatedUser principal = AuthenticatedUser.from(user, List.of());
        Authentication auth =
                UsernamePasswordAuthenticationToken.authenticated(
                        principal, null, principal.getAuthorities());
        assertThatThrownBy(() -> authz.hasAcademyRole(auth, new MembershipRole[] {null}))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void grantsAcademyStudentAccessWhileBlockingAdminAndProfessionalOnlyScopes() {
        Academy academyA = Academy.create("Academia Alpha");
        Academy academyB = Academy.create("Academia Beta");

        User admin =
                User.createActive(
                        "Admin Global",
                        "admin@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        true);
        AuthenticatedUser adminPrincipal = AuthenticatedUser.from(admin, List.of());
        Authentication adminAuth =
                UsernamePasswordAuthenticationToken.authenticated(
                        adminPrincipal, null, adminPrincipal.getAuthorities());

        setHeader(null);
        assertThatThrownBy(() -> authz.isAcademyStudent(adminAuth))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("Usuário não possui vínculo ativo com nenhuma academia.");

        User singleStudent =
                User.createActive(
                        "Sofia Aluna",
                        "sofia@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        AuthenticatedUser singleStudentPrincipal =
                AuthenticatedUser.from(
                        singleStudent,
                        List.of(
                                UserAcademyMembership.grant(
                                        singleStudent, academyA, MembershipRole.STUDENT)));
        Authentication singleStudentAuth =
                UsernamePasswordAuthenticationToken.authenticated(
                        singleStudentPrincipal, null, singleStudentPrincipal.getAuthorities());
        assertThat(authz.isAcademyStudent(singleStudentAuth)).isTrue();
        assertThat(authz.resolveCurrentRequestAcademyScope(singleStudentPrincipal).academyId())
                .isEqualTo(academyA.getId());

        RequestContextHolder.resetRequestAttributes();

        User singleProfessionalOnly =
                User.createActive(
                        "Rafael Prof",
                        "rafael@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        AuthenticatedUser singleProPrincipal =
                AuthenticatedUser.from(
                        singleProfessionalOnly,
                        List.of(
                                UserAcademyMembership.grant(
                                        singleProfessionalOnly,
                                        academyA,
                                        MembershipRole.PROFESSIONAL)));
        Authentication singleProAuth =
                UsernamePasswordAuthenticationToken.authenticated(
                        singleProPrincipal, null, singleProPrincipal.getAuthorities());
        setHeader(null);
        assertThatThrownBy(() -> authz.isAcademyStudent(singleProAuth))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("Acesso negado para o papel informado nesta academia.");

        RequestContextHolder.resetRequestAttributes();

        User dualRoleSameAcademy =
                User.createActive(
                        "Lucas Duplo",
                        "lucas@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        AuthenticatedUser dualPrincipal =
                AuthenticatedUser.from(
                        dualRoleSameAcademy,
                        List.of(
                                UserAcademyMembership.grant(
                                        dualRoleSameAcademy,
                                        academyA,
                                        MembershipRole.PROFESSIONAL),
                                UserAcademyMembership.grant(
                                        dualRoleSameAcademy, academyA, MembershipRole.STUDENT)));
        Authentication dualAuth =
                UsernamePasswordAuthenticationToken.authenticated(
                        dualPrincipal, null, dualPrincipal.getAuthorities());

        assertThat(authz.isAcademyStudent(dualAuth)).isTrue();
        AcademyScope resolvedDual = authz.resolveCurrentRequestAcademyScope(dualPrincipal);
        assertThat(resolvedDual.academyId()).isEqualTo(academyA.getId());
        assertThat(resolvedDual.hasRole(MembershipRole.STUDENT)).isTrue();

        RequestContextHolder.resetRequestAttributes();

        User multiAcademy =
                User.createActive(
                        "Marcos Multi",
                        "marcos@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        AuthenticatedUser multiPrincipal =
                AuthenticatedUser.from(
                        multiAcademy,
                        List.of(
                                UserAcademyMembership.grant(
                                        multiAcademy, academyA, MembershipRole.STUDENT),
                                UserAcademyMembership.grant(
                                        multiAcademy, academyB, MembershipRole.PROFESSIONAL)));
        Authentication multiAuth =
                UsernamePasswordAuthenticationToken.authenticated(
                        multiPrincipal, null, multiPrincipal.getAuthorities());

        setHeader(null);
        assertThatThrownBy(() -> authz.isAcademyStudent(multiAuth))
                .isInstanceOf(BusinessRuleException.class);

        setHeader("invalido");
        assertThatThrownBy(() -> authz.isAcademyStudent(multiAuth))
                .isInstanceOf(BadRequestException.class);

        setHeader(academyB.getId().toString());
        assertThatThrownBy(() -> authz.isAcademyStudent(multiAuth))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("Acesso negado para o papel informado nesta academia.");

        setHeader(academyA.getId().toString());
        assertThat(authz.isAcademyStudent(multiAuth)).isTrue();

        multiAcademy.deactivate();
        AuthenticatedUser inactiveStudent = AuthenticatedUser.from(multiAcademy, List.of());
        Authentication inactiveAuth =
                UsernamePasswordAuthenticationToken.authenticated(
                        inactiveStudent, null, inactiveStudent.getAuthorities());
        assertThatThrownBy(() -> authz.isAcademyStudent(inactiveAuth))
                .isInstanceOf(UnauthorizedException.class);
    }

    private static void setHeader(String rawAcademyId) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (rawAcademyId != null) {
            request.addHeader(SecurityAuthorizationService.ACADEMY_ID_HEADER, rawAcademyId);
        }
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }
}
