package com.fitmanager.academy;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitmanager.audit.AdministrativeAction;
import com.fitmanager.audit.AdministrativeAuditEventPageResponse;
import com.fitmanager.audit.AdministrativeAuditEventResponse;
import com.fitmanager.audit.AuditOrigin;
import com.fitmanager.audit.AuditTargetType;
import com.fitmanager.common.exception.GlobalExceptionHandler;
import com.fitmanager.common.exception.ResourceNotFoundException;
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
        controllers = AdminAcademyAuditController.class)
@Import({
    GlobalExceptionHandler.class,
    SecurityConfig.class,
    SecurityWebConfig.class,
    SecurityAuthorizationService.class,
    AdminAcademyAuditController.class
})
class AdminAcademyAuditControllerTest {

    private static final String URL = "/api/v1/admin/academies/{academyId}/audit-events";

    @Autowired private MockMvc mockMvc;

    @MockitoBean private AcademyAuditQueryService academyAuditQueryService;

    @MockitoBean private JwtDecoder jwtDecoder;

    @MockitoBean private JwtToAuthenticatedUserConverter jwtToAuthenticatedUserConverter;

    @Test
    void enforcesAuthenticationPlatformAdminRoleAndParameterValidation() throws Exception {
        UUID academyId = UUID.randomUUID();

        mockMvc.perform(get(URL, academyId))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(get(URL, academyId).with(authentication(academyUserAuth(MembershipRole.PROFESSIONAL))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
        mockMvc.perform(get(URL, academyId).with(authentication(academyUserAuth(MembershipRole.STUDENT))))
                .andExpect(status().isForbidden());

        Authentication adminAuth = platformAdminAuth();
        mockMvc.perform(get(URL, "nao-e-uuid").with(authentication(adminAuth)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(get(URL, academyId).param("page", "-1").with(authentication(adminAuth)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        mockMvc.perform(get(URL, academyId).param("size", "0").with(authentication(adminAuth)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get(URL, academyId).param("size", "101").with(authentication(adminAuth)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(academyAuditQueryService);
    }

    @Test
    void returnsPagedEventsAndNotFoundAsPlatformAdmin() throws Exception {
        Authentication adminAuth = platformAdminAuth();
        UUID academyId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        UUID actorId = UUID.fromString("22222222-2222-2222-2222-222222222222");
        UUID membershipId = UUID.fromString("33333333-3333-3333-3333-333333333333");
        UUID eventId = UUID.fromString("44444444-4444-4444-4444-444444444444");
        Instant occurredAt = Instant.parse("2026-12-06T18:30:00Z");

        when(academyAuditQueryService.listByPlatformAdmin(true, academyId, 0, 20))
                .thenReturn(
                        new AdministrativeAuditEventPageResponse(
                                List.of(
                                        new AdministrativeAuditEventResponse(
                                                eventId,
                                                occurredAt,
                                                actorId,
                                                AuditOrigin.ACADEMY_SCOPE,
                                                academyId,
                                                AdministrativeAction.PROFESSIONAL_DEACTIVATED,
                                                AuditTargetType.MEMBERSHIP,
                                                membershipId)),
                                0,
                                20,
                                1,
                                1));

        mockMvc.perform(get(URL, academyId).with(authentication(adminAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(eventId.toString()))
                .andExpect(jsonPath("$.items[0].occurredAt").value("2026-12-06T18:30:00Z"))
                .andExpect(jsonPath("$.items[0].actorUserId").value(actorId.toString()))
                .andExpect(jsonPath("$.items[0].origin").value("ACADEMY_SCOPE"))
                .andExpect(jsonPath("$.items[0].academyId").value(academyId.toString()))
                .andExpect(jsonPath("$.items[0].action").value("PROFESSIONAL_DEACTIVATED"))
                .andExpect(jsonPath("$.items[0].targetType").value("MEMBERSHIP"))
                .andExpect(jsonPath("$.items[0].targetId").value(membershipId.toString()));

        when(academyAuditQueryService.listByPlatformAdmin(true, academyId, 2, 5))
                .thenReturn(new AdministrativeAuditEventPageResponse(List.of(), 2, 5, 1, 1));
        mockMvc.perform(
                        get(URL, academyId)
                                .param("page", "2")
                                .param("size", "5")
                                .with(authentication(adminAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(2))
                .andExpect(jsonPath("$.items.length()").value(0));

        UUID missingId = UUID.fromString("99999999-9999-9999-9999-999999999999");
        when(academyAuditQueryService.listByPlatformAdmin(true, missingId, 0, 20))
                .thenThrow(new ResourceNotFoundException("Academia não encontrada."));
        mockMvc.perform(get(URL, missingId).with(authentication(adminAuth)))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));
    }

    private static Authentication platformAdminAuth() {
        User admin =
                User.createActive(
                        "Admin",
                        "admin@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        true);
        AuthenticatedUser principal = AuthenticatedUser.from(admin, List.of());
        return UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities());
    }

    private static Authentication academyUserAuth(MembershipRole role) {
        Academy academy = Academy.create("Academia Local");
        User user =
                User.createActive(
                        "Pessoa",
                        "pessoa@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        AuthenticatedUser principal =
                AuthenticatedUser.from(
                        user, List.of(UserAcademyMembership.grant(user, academy, role)));
        return UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities());
    }
}
