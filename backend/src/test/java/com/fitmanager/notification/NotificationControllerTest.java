package com.fitmanager.notification;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitmanager.academy.Academy;
import com.fitmanager.common.exception.GlobalExceptionHandler;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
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
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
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
        controllers = NotificationController.class)
@Import({
    GlobalExceptionHandler.class,
    SecurityConfig.class,
    SecurityWebConfig.class,
    SecurityAuthorizationService.class,
    NotificationController.class
})
class NotificationControllerTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-24T16:00:00Z");

    @Autowired private MockMvc mockMvc;
    @MockitoBean private NotificationInboxService inboxService;
    @MockitoBean private JwtDecoder jwtDecoder;
    @MockitoBean private JwtToAuthenticatedUserConverter jwtToAuthenticatedUserConverter;

    @Test
    void servesInboxEndpointsForAcademyMembersAndBlocksAdminAndAnonymous() throws Exception {
        Academy academy = Academy.create("Academia Alfa");
        AuthFixture student = academyAuth(academy, MembershipRole.STUDENT);
        AcademyScope scope = new AcademyScope(academy.getId(), Set.of(MembershipRole.STUDENT));
        UUID notifId = UUID.randomUUID();
        UUID planId = UUID.randomUUID();

        NotificationResponse item =
                new NotificationResponse(
                        notifId,
                        NotificationType.WORKOUT_PLAN_RELEASED,
                        "WORKOUT_PLAN",
                        planId,
                        "Nova ficha liberada",
                        "Sua ficha foi liberada.",
                        null,
                        FIXED_NOW);

        when(inboxService.list(scope, student.userId(), false, null, null))
                .thenReturn(new NotificationPageResponse(List.of(item), 0, 20, 1, 1));
        when(inboxService.countUnread(scope, student.userId()))
                .thenReturn(new UnreadNotificationsCountResponse(1));
        when(inboxService.markAsRead(scope, student.userId(), notifId))
                .thenReturn(
                        new NotificationResponse(
                                notifId,
                                NotificationType.WORKOUT_PLAN_RELEASED,
                                "WORKOUT_PLAN",
                                planId,
                                "Nova ficha liberada",
                                "Sua ficha foi liberada.",
                                FIXED_NOW,
                                FIXED_NOW));

        mockMvc.perform(get("/api/v1/notifications").with(authentication(student.auth())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(notifId.toString()))
                .andExpect(jsonPath("$.items[0].academyId").doesNotExist())
                .andExpect(jsonPath("$.items[0].recipientUserId").doesNotExist());

        mockMvc.perform(
                        get("/api/v1/notifications/unread-count")
                                .with(authentication(student.auth())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(1));

        mockMvc.perform(
                        patch("/api/v1/notifications/{id}/read", notifId)
                                .with(authentication(student.auth())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.readAt").isNotEmpty());

        mockMvc.perform(
                        patch("/api/v1/notifications/read-all")
                                .with(authentication(student.auth())))
                .andExpect(status().isNoContent());
        verify(inboxService).markAllAsRead(scope, student.userId());

        // 404 anti-enumeração
        UUID foreignId = UUID.randomUUID();
        when(inboxService.markAsRead(scope, student.userId(), foreignId))
                .thenThrow(new ResourceNotFoundException("Notificação não encontrada."));
        mockMvc.perform(
                        patch("/api/v1/notifications/{id}/read", foreignId)
                                .with(authentication(student.auth())))
                .andExpect(status().isNotFound());

        // 401 anônimo e 403 PLATFORM_ADMIN (ADR-0001)
        mockMvc.perform(get("/api/v1/notifications")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/notifications").with(authentication(platformAdminAuth())))
                .andExpect(status().isForbidden());

        // Parâmetros unreadOnly/page/size repassados ao serviço
        when(inboxService.list(scope, student.userId(), true, 1, 5))
                .thenReturn(new NotificationPageResponse(List.of(), 1, 5, 0, 0));
        mockMvc.perform(
                        get("/api/v1/notifications")
                                .param("unreadOnly", "true")
                                .param("page", "1")
                                .param("size", "5")
                                .with(authentication(student.auth())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(5));

        // UUID inválido na rota e no header -> 400
        mockMvc.perform(
                        patch("/api/v1/notifications/not-a-uuid/read")
                                .with(authentication(student.auth())))
                .andExpect(status().isBadRequest());
        mockMvc.perform(
                        get("/api/v1/notifications")
                                .header("X-Academy-Id", "invalid-uuid")
                                .with(authentication(student.auth())))
                .andExpect(status().isBadRequest());

        // Academia estrangeira -> 403
        mockMvc.perform(
                        get("/api/v1/notifications")
                                .header("X-Academy-Id", UUID.randomUUID().toString())
                                .with(authentication(student.auth())))
                .andExpect(status().isForbidden());

        // Multi-academia sem X-Academy-Id -> 422
        Academy academyB = Academy.create("Academia Beta");
        AuthFixture multi = multiAcademyAuth(academy, academyB, MembershipRole.STUDENT);
        mockMvc.perform(get("/api/v1/notifications").with(authentication(multi.auth())))
                .andExpect(status().isUnprocessableEntity());

        // PROFESSIONAL também é membro ativo da academia (@RequireAcademyMember)
        AuthFixture pro = academyAuth(academy, MembershipRole.PROFESSIONAL);
        AcademyScope proScope =
                new AcademyScope(academy.getId(), Set.of(MembershipRole.PROFESSIONAL));
        when(inboxService.countUnread(proScope, pro.userId()))
                .thenReturn(new UnreadNotificationsCountResponse(0));
        mockMvc.perform(
                        get("/api/v1/notifications/unread-count")
                                .with(authentication(pro.auth())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(0));
    }

    private record AuthFixture(UUID userId, Authentication auth) {}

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

    private static AuthFixture academyAuth(Academy academy, MembershipRole role) {
        User user =
                User.createActive(
                        "Membro",
                        "membro@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        AuthenticatedUser principal =
                AuthenticatedUser.from(
                        user, List.of(UserAcademyMembership.grant(user, academy, role)));
        Authentication auth =
                UsernamePasswordAuthenticationToken.authenticated(
                        principal, null, principal.getAuthorities());
        return new AuthFixture(user.getId(), auth);
    }

    private static AuthFixture multiAcademyAuth(
            Academy academyA, Academy academyB, MembershipRole role) {
        User user =
                User.createActive(
                        "Multi",
                        "multi@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        AuthenticatedUser principal =
                AuthenticatedUser.from(
                        user,
                        List.of(
                                UserAcademyMembership.grant(user, academyA, role),
                                UserAcademyMembership.grant(user, academyB, role)));
        Authentication auth =
                UsernamePasswordAuthenticationToken.authenticated(
                        principal, null, principal.getAuthorities());
        return new AuthFixture(user.getId(), auth);
    }
}
