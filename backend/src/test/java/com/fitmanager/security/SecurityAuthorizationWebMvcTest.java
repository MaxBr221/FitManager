package com.fitmanager.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitmanager.academy.Academy;
import com.fitmanager.common.exception.GlobalExceptionHandler;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.support.TestPasswordHashes;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag("unit")
@WebMvcTest(
        properties = {
            "FITMANAGER_DOTENV_IMPORT=",
            "JWT_SECRET=fitmanager-test-jwt-secret-key-min-32-bytes-long"
        },
        controllers = SecurityAuthorizationWebMvcTest.AuthorizationProbeController.class)
@Import({
    GlobalExceptionHandler.class,
    SecurityConfig.class,
    SecurityWebConfig.class,
    SecurityAuthorizationService.class,
    SecurityAuthorizationWebMvcTest.AuthorizationProbeController.class
})
class SecurityAuthorizationWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private JwtToAuthenticatedUserConverter jwtToAuthenticatedUserConverter;

    @RestController
    static class AuthorizationProbeController {

        @RequirePlatformAdmin
        @GetMapping("/api/v1/admin/probe")
        String adminOnly() {
            return "admin-ok";
        }

        @RequirePlatformAdmin
        @GetMapping("/api/v1/method-admin-probe")
        String methodAdminOnly() {
            return "method-admin-ok";
        }

        @RequireAcademyProfessional
        @GetMapping("/api/v1/academy-professional-probe")
        String academyProfessionalOnly(AcademyScope scope) {
            return scope.academyId().toString();
        }

        @RequireAcademyStudent
        @GetMapping("/api/v1/academy-student-probe")
        String academyStudentOnly(AcademyScope scope) {
            return scope.academyId().toString();
        }

        @RequireAcademyMember
        @GetMapping("/api/v1/academy-member-probe")
        String academyMemberOnly(AcademyScope scope) {
            return scope.academyId().toString();
        }
    }

    @Test
    void enforcesHttpAndMethodAuthorizationWithAcademyScopeArgumentResolution() throws Exception {
        Academy academyA = Academy.create("Academia A");
        Academy academyB = Academy.create("Academia B");
        User admin =
                User.createActive(
                        "Admin",
                        "admin@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        true);
        User multiRoleUser =
                User.createActive(
                        "Marcos",
                        "marcos@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);

        AuthenticatedUser adminPrincipal = AuthenticatedUser.from(admin, List.of());
        AuthenticatedUser multiRolePrincipal =
                AuthenticatedUser.from(
                        multiRoleUser,
                        List.of(
                                UserAcademyMembership.grant(
                                        multiRoleUser, academyA, MembershipRole.STUDENT),
                                UserAcademyMembership.grant(
                                        multiRoleUser, academyB, MembershipRole.PROFESSIONAL)));

        var adminAuth =
                UsernamePasswordAuthenticationToken.authenticated(
                        adminPrincipal, null, adminPrincipal.getAuthorities());
        var multiRoleAuth =
                UsernamePasswordAuthenticationToken.authenticated(
                        multiRolePrincipal, null, multiRolePrincipal.getAuthorities());
        var foreignPrincipalAuth =
                UsernamePasswordAuthenticationToken.authenticated("raw-principal", null, List.of());

        mockMvc.perform(get("/api/v1/admin/probe")).andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/admin/probe").with(authentication(adminAuth)))
                .andExpect(status().isOk())
                .andExpect(content().string("admin-ok"));

        mockMvc.perform(get("/api/v1/admin/probe").with(authentication(multiRoleAuth)))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.title").value("Acesso negado"));

        mockMvc.perform(get("/api/v1/method-admin-probe").with(authentication(multiRoleAuth)))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.title").value("Acesso negado"));

        mockMvc.perform(get("/api/v1/method-admin-probe").with(authentication(foreignPrincipalAuth)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(
                        get("/api/v1/academy-professional-probe")
                                .with(authentication(multiRoleAuth))
                                .header("X-Academy-Id", academyA.getId().toString()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(
                        get("/api/v1/academy-member-probe")
                                .with(authentication(multiRoleAuth))
                                .header("X-Academy-Id", academyA.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(content().string(academyA.getId().toString()));

        mockMvc.perform(
                        get("/api/v1/academy-professional-probe")
                                .with(authentication(multiRoleAuth))
                                .header("X-Academy-Id", academyB.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(content().string(academyB.getId().toString()));

        mockMvc.perform(
                        get("/api/v1/academy-professional-probe")
                                .with(authentication(multiRoleAuth)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422));

        mockMvc.perform(
                        get("/api/v1/academy-professional-probe")
                                .with(authentication(multiRoleAuth))
                                .header("X-Academy-Id", "not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(get("/api/v1/academy-professional-probe").with(authentication(adminAuth)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(
                        get("/api/v1/academy-student-probe")
                                .with(authentication(multiRoleAuth))
                                .header("X-Academy-Id", academyA.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(content().string(academyA.getId().toString()));

        mockMvc.perform(
                        get("/api/v1/academy-student-probe")
                                .with(authentication(multiRoleAuth))
                                .header("X-Academy-Id", academyB.getId().toString()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(get("/api/v1/academy-student-probe").with(authentication(adminAuth)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(get("/api/v1/academy-student-probe").with(authentication(multiRoleAuth)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422));
    }
}
