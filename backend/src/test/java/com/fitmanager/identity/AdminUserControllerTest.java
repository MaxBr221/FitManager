package com.fitmanager.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitmanager.academy.Academy;
import com.fitmanager.common.exception.GlobalExceptionHandler;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.security.AuthenticatedUser;
import com.fitmanager.security.JwtToAuthenticatedUserConverter;
import com.fitmanager.security.SecurityAuthorizationService;
import com.fitmanager.security.SecurityConfig;
import com.fitmanager.support.TestPasswordHashes;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@Tag("unit")
@WebMvcTest(
        properties = {
            "FITMANAGER_DOTENV_IMPORT=",
            "JWT_SECRET=fitmanager-test-jwt-secret-key-min-32-bytes-long"
        },
        controllers = AdminUserController.class)
@Import({
    GlobalExceptionHandler.class,
    SecurityConfig.class,
    SecurityAuthorizationService.class,
    AdminUserController.class
})
class AdminUserControllerTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-22T00:00:00Z");

    @Autowired private MockMvc mockMvc;

    @MockitoBean private AdminUserService adminUserService;
    @MockitoBean private JwtDecoder jwtDecoder;
    @MockitoBean private JwtToAuthenticatedUserConverter jwtToAuthenticatedUserConverter;

    @Test
    void enforcesPlatformAdminAuthorization() throws Exception {
        Academy alpha = Academy.create("Alpha");
        Authentication profAuth = academyAuth(alpha, MembershipRole.PROFESSIONAL);
        Authentication studentAuth = academyAuth(alpha, MembershipRole.STUDENT);
        UUID targetId = UUID.randomUUID();

        mockMvc.perform(get("/api/v1/admin/users")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/users/{id}", targetId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/v1/admin/users/{id}/deactivate", targetId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/v1/admin/users/{id}/reactivate", targetId))
                .andExpect(status().isUnauthorized());

        for (Authentication disallowed : List.of(profAuth, studentAuth)) {
            mockMvc.perform(get("/api/v1/admin/users").with(authentication(disallowed)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            get("/api/v1/admin/users/{id}", targetId)
                                    .with(authentication(disallowed)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            patch("/api/v1/admin/users/{id}/deactivate", targetId)
                                    .with(authentication(disallowed)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            patch("/api/v1/admin/users/{id}/reactivate", targetId)
                                    .with(authentication(disallowed)))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(adminUserService);
    }

    @Test
    void handlesListingDetailValidationAndLifecycleWithoutExposingPasswordHash() throws Exception {
        User admin =
                User.createActive(
                        "Admin", "admin@fit.com", TestPasswordHashes.VALID_BCRYPT_HASH, true);
        Authentication adminAuth = adminAuth(admin);
        UUID targetId = UUID.fromString("10000000-0000-4000-8000-000000000055");
        AdminUserResponse inactive =
                new AdminUserResponse(
                        targetId,
                        "Ana",
                        "ana@fit.com",
                        UserStatus.INACTIVE,
                        false,
                        FIXED_NOW,
                        FIXED_NOW);
        AdminUserResponse active =
                new AdminUserResponse(
                        targetId,
                        "Ana",
                        "ana@fit.com",
                        UserStatus.ACTIVE,
                        false,
                        FIXED_NOW,
                        FIXED_NOW);
        when(adminUserService.list(true, UserStatus.INACTIVE, 0, 10))
                .thenReturn(new AdminUserPageResponse(List.of(inactive), 0, 10, 1, 1));
        when(adminUserService.getById(true, targetId)).thenReturn(inactive);
        when(adminUserService.deactivate(true, admin.getId(), targetId)).thenReturn(inactive);
        when(adminUserService.reactivate(true, admin.getId(), targetId)).thenReturn(active);

        MvcResult listResult =
                mockMvc.perform(
                                get("/api/v1/admin/users")
                                        .with(authentication(adminAuth))
                                        .param("status", "INACTIVE")
                                        .param("page", "0")
                                        .param("size", "10"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.items[0].id").value(targetId.toString()))
                        .andExpect(jsonPath("$.items[0].status").value("INACTIVE"))
                        .andReturn();
        assertThat(listResult.getResponse().getContentAsString()).doesNotContain("passwordHash");

        MvcResult detailResult =
                mockMvc.perform(
                                get("/api/v1/admin/users/{id}", targetId)
                                        .with(authentication(adminAuth)))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.id").value(targetId.toString()))
                        .andReturn();
        assertThat(detailResult.getResponse().getContentAsString()).doesNotContain("passwordHash");

        mockMvc.perform(
                        patch("/api/v1/admin/users/{id}/deactivate", targetId)
                                .with(authentication(adminAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"));

        MvcResult reactivateResult =
                mockMvc.perform(
                                patch("/api/v1/admin/users/{id}/reactivate", targetId)
                                        .with(authentication(adminAuth)))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.status").value("ACTIVE"))
                        .andReturn();
        assertThat(reactivateResult.getResponse().getContentAsString())
                .doesNotContain("passwordHash");

        for (String[] params :
                List.of(
                        new String[] {"status", "UNKNOWN"},
                        new String[] {"page", "-1"},
                        new String[] {"size", "0"},
                        new String[] {"size", "101"})) {
            mockMvc.perform(
                            get("/api/v1/admin/users")
                                    .with(authentication(adminAuth))
                                    .param(params[0], params[1]))
                    .andExpect(status().isBadRequest())
                    .andExpect(
                            content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        }

        verify(adminUserService).list(true, UserStatus.INACTIVE, 0, 10);
        verify(adminUserService).getById(true, targetId);
        verify(adminUserService).deactivate(true, admin.getId(), targetId);
        verify(adminUserService).reactivate(true, admin.getId(), targetId);
    }

    private static Authentication adminAuth(User admin) {
        AuthenticatedUser principal = AuthenticatedUser.from(admin, List.of());
        return new UsernamePasswordAuthenticationToken(
                principal, null, principal.getAuthorities());
    }

    private static Authentication academyAuth(Academy academy, MembershipRole role) {
        User user =
                User.createActive(
                        "Membro", "membro@fit.com", TestPasswordHashes.VALID_BCRYPT_HASH, false);
        UserAcademyMembership membership = UserAcademyMembership.grant(user, academy, role);
        AuthenticatedUser principal = AuthenticatedUser.from(user, List.of(membership));
        return new UsernamePasswordAuthenticationToken(
                principal, null, principal.getAuthorities());
    }
}
