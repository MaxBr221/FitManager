package com.fitmanager.audit;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitmanager.academy.Academy;
import com.fitmanager.common.exception.GlobalExceptionHandler;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.security.AuthenticatedUser;
import com.fitmanager.security.JwtToAuthenticatedUserConverter;
import com.fitmanager.security.SecurityAuthorizationService;
import com.fitmanager.security.SecurityConfig;
import com.fitmanager.security.SecurityWebConfig;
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

@Tag("unit")
@WebMvcTest(
        properties = {
            "FITMANAGER_DOTENV_IMPORT=",
            "JWT_SECRET=fitmanager-test-jwt-secret-key-min-32-bytes-long"
        },
        controllers = AdminAuditController.class)
@Import({
    GlobalExceptionHandler.class,
    SecurityConfig.class,
    SecurityWebConfig.class,
    SecurityAuthorizationService.class,
    AdminAuditController.class
})
class AdminAuditControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private AdministrativeAuditService auditService;
    @MockitoBean private JwtDecoder jwtDecoder;
    @MockitoBean private JwtToAuthenticatedUserConverter jwtToAuthenticatedUserConverter;

    @Test
    void enforcesPlatformAdminValidatesFiltersAndReturnsAuditPage() throws Exception {
        Academy academy = Academy.create("Academia A");
        User admin =
                User.createActive(
                        "Admin", "admin@fit.com", TestPasswordHashes.VALID_BCRYPT_HASH, true);
        User prof =
                User.createActive(
                        "Prof", "prof@fit.com", TestPasswordHashes.VALID_BCRYPT_HASH, false);
        UserAcademyMembership profMembership =
                UserAcademyMembership.grant(prof, academy, MembershipRole.PROFESSIONAL, Instant.now());

        Authentication adminAuth = auth(admin, List.of());
        Authentication profAuth = auth(prof, List.of(profMembership));

        mockMvc.perform(get("/api/v1/admin/audit-events")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/audit-events").with(authentication(profAuth)))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        verifyNoInteractions(auditService);

        for (String[] param :
                List.of(
                        new String[] {"academyId", "not-a-uuid"},
                        new String[] {"targetType", "INVALID"},
                        new String[] {"action", "UNKNOWN"},
                        new String[] {"page", "-1"},
                        new String[] {"size", "0"},
                        new String[] {"size", "101"})) {
            mockMvc.perform(
                            get("/api/v1/admin/audit-events")
                                    .with(authentication(adminAuth))
                                    .param(param[0], param[1]))
                    .andExpect(status().isBadRequest())
                    .andExpect(
                            content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        }

        UUID eventId = UUID.randomUUID();
        UUID targetId = UUID.randomUUID();
        Instant occurredAt = Instant.parse("2026-12-24T12:00:00Z");
        when(auditService.search(
                        academy.getId(),
                        AuditTargetType.WORKOUT_PLAN,
                        AdministrativeAction.WORKOUT_PLAN_RELEASED,
                        0,
                        10))
                .thenReturn(
                        new AdministrativeAuditEventPageResponse(
                                List.of(
                                        new AdministrativeAuditEventResponse(
                                                eventId,
                                                occurredAt,
                                                admin.getId(),
                                                AuditOrigin.ACADEMY_SCOPE,
                                                academy.getId(),
                                                AdministrativeAction.WORKOUT_PLAN_RELEASED,
                                                AuditTargetType.WORKOUT_PLAN,
                                                targetId)),
                                0,
                                10,
                                1,
                                1));

        mockMvc.perform(
                        get("/api/v1/admin/audit-events")
                                .with(authentication(adminAuth))
                                .param("academyId", academy.getId().toString())
                                .param("targetType", "WORKOUT_PLAN")
                                .param("action", "WORKOUT_PLAN_RELEASED")
                                .param("page", "0")
                                .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(eventId.toString()))
                .andExpect(jsonPath("$.items[0].action").value("WORKOUT_PLAN_RELEASED"));

        verify(auditService)
                .search(
                        academy.getId(),
                        AuditTargetType.WORKOUT_PLAN,
                        AdministrativeAction.WORKOUT_PLAN_RELEASED,
                        0,
                        10);
    }

    private static Authentication auth(User user, List<UserAcademyMembership> memberships) {
        AuthenticatedUser principal = AuthenticatedUser.from(user, memberships);
        return new UsernamePasswordAuthenticationToken(
                principal, null, principal.getAuthorities());
    }
}
