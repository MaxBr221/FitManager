package com.fitmanager.notification;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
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
        controllers = ReminderController.class)
@Import({
    GlobalExceptionHandler.class,
    SecurityConfig.class,
    SecurityWebConfig.class,
    SecurityAuthorizationService.class,
    ReminderController.class
})
class ReminderControllerTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-24T16:00:00Z");

    @Autowired private MockMvc mockMvc;
    @MockitoBean private ReminderService reminderService;
    @MockitoBean private JwtDecoder jwtDecoder;
    @MockitoBean private JwtToAuthenticatedUserConverter jwtToAuthenticatedUserConverter;

    @Test
    void servesCrudEndpointsAndEnforcesAuthAndValidation() throws Exception {
        Academy academy = Academy.create("Academia Alfa");
        AuthFixture student = academyAuth(academy, MembershipRole.STUDENT);
        AcademyScope scope = new AcademyScope(academy.getId(), Set.of(MembershipRole.STUDENT));
        UUID reminderId = UUID.randomUUID();

        ReminderResponse resp =
                new ReminderResponse(
                        reminderId,
                        "Treino matinal",
                        "Hora de treinar!",
                        List.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY),
                        LocalTime.of(7, 30),
                        "America/Sao_Paulo",
                        true,
                        true,
                        FIXED_NOW.plusSeconds(3600),
                        null,
                        FIXED_NOW,
                        FIXED_NOW);

        when(reminderService.list(scope, student.userId())).thenReturn(List.of(resp));
        when(reminderService.create(eq(scope), eq(student.userId()), any())).thenReturn(resp);
        when(reminderService.update(eq(scope), eq(student.userId()), eq(reminderId), any()))
                .thenReturn(resp);
        when(reminderService.toggle(scope, student.userId(), reminderId, false))
                .thenReturn(
                        new ReminderResponse(
                                reminderId,
                                "Treino matinal",
                                "Hora de treinar!",
                                List.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY),
                                LocalTime.of(7, 30),
                                "America/Sao_Paulo",
                                false,
                                true,
                                null,
                                null,
                                FIXED_NOW,
                                FIXED_NOW));

        mockMvc.perform(get("/api/v1/reminders").with(authentication(student.auth())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(reminderId.toString()))
                .andExpect(jsonPath("$[0].timeOfDay").value("07:30"))
                .andExpect(jsonPath("$[0].academyId").doesNotExist())
                .andExpect(jsonPath("$[0].userId").doesNotExist());

        String validBody =
                """
                {
                  "title": "Treino matinal",
                  "message": "Hora de treinar!",
                  "daysOfWeek": ["MONDAY", "WEDNESDAY"],
                  "timeOfDay": "07:30",
                  "timezone": "America/Sao_Paulo",
                  "sendEmail": true
                }
                """;
        mockMvc.perform(
                        post("/api/v1/reminders")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validBody)
                                .with(authentication(student.auth())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(reminderId.toString()));

        mockMvc.perform(
                        put("/api/v1/reminders/{id}", reminderId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validBody)
                                .with(authentication(student.auth())))
                .andExpect(status().isOk());

        mockMvc.perform(
                        patch("/api/v1/reminders/{id}/toggle", reminderId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"enabled\": false}")
                                .with(authentication(student.auth())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));

        mockMvc.perform(
                        delete("/api/v1/reminders/{id}", reminderId)
                                .with(authentication(student.auth())))
                .andExpect(status().isNoContent());
        verify(reminderService).delete(scope, student.userId(), reminderId);

        // 400 validação
        mockMvc.perform(
                        post("/api/v1/reminders")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"\",\"daysOfWeek\":[]}")
                                .with(authentication(student.auth())))
                .andExpect(status().isBadRequest());

        // 404 anti-enumeração
        UUID foreignId = UUID.randomUUID();
        when(reminderService.toggle(scope, student.userId(), foreignId, true))
                .thenThrow(new ResourceNotFoundException("Lembrete não encontrado."));
        mockMvc.perform(
                        patch("/api/v1/reminders/{id}/toggle", foreignId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"enabled\": true}")
                                .with(authentication(student.auth())))
                .andExpect(status().isNotFound());

        // 401 anônimo e 403 PLATFORM_ADMIN
        mockMvc.perform(get("/api/v1/reminders")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/reminders").with(authentication(platformAdminAuth())))
                .andExpect(status().isForbidden());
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
}
