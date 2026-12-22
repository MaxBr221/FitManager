package com.fitmanager.identity;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitmanager.common.exception.GlobalExceptionHandler;
import com.fitmanager.security.AuthenticatedUser;
import com.fitmanager.security.JwtToAuthenticatedUserConverter;
import com.fitmanager.security.SecurityAuthorizationService;
import com.fitmanager.security.SecurityConfig;
import com.fitmanager.support.TestPasswordHashes;
import java.util.List;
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
        controllers = PasswordManagementController.class)
@Import({
    GlobalExceptionHandler.class,
    SecurityConfig.class,
    SecurityAuthorizationService.class
})
class PasswordManagementControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private PasswordManagementService passwordManagementService;
    @MockitoBean private JwtDecoder jwtDecoder;
    @MockitoBean private JwtToAuthenticatedUserConverter jwtToAuthenticatedUserConverter;

    @Test
    void enforcesAuthOnChangePasswordAndAllowsPublicResetEndpoints() throws Exception {
        mockMvc.perform(
                        post("/api/v1/auth/change-password")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"currentPassword\":\"Old!1234\",\"newPassword\":\"New!1234\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(
                        post("/api/v1/auth/password-reset/request")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"email\":\"ana@fit.com\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.message").value(PasswordResetRequestedResponse.NEUTRAL_MESSAGE));

        mockMvc.perform(
                        post("/api/v1/auth/password-reset/confirm")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"token\":\"tok-123\",\"newPassword\":\"NewPass!9\"}"))
                .andExpect(status().isNoContent());

        verify(passwordManagementService).requestPasswordReset("ana@fit.com");
        verify(passwordManagementService).confirmPasswordReset("tok-123", "NewPass!9");
    }

    @Test
    void handlesAuthenticatedChangePasswordAndValidationErrors() throws Exception {
        User user =
                User.createActive(
                        "Ana", "ana@fit.com", TestPasswordHashes.VALID_BCRYPT_HASH, false);
        AuthenticatedUser principal = AuthenticatedUser.from(user, List.of());
        Authentication auth =
                new UsernamePasswordAuthenticationToken(
                        principal, null, principal.getAuthorities());

        mockMvc.perform(
                        post("/api/v1/auth/change-password")
                                .with(authentication(auth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"currentPassword\":\"OldPass!1\",\"newPassword\":\"NewPass!2\"}"))
                .andExpect(status().isNoContent());
        verify(passwordManagementService).changePassword(user.getId(), "OldPass!1", "NewPass!2");

        mockMvc.perform(
                        post("/api/v1/auth/password-reset/request")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"email\":\"not-an-email\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(
                        post("/api/v1/auth/password-reset/confirm")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"token\":\"\",\"newPassword\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsBlankChangePasswordBodyBeforeService() throws Exception {
        User user =
                User.createActive(
                        "Ana", "ana@fit.com", TestPasswordHashes.VALID_BCRYPT_HASH, false);
        AuthenticatedUser principal = AuthenticatedUser.from(user, List.of());
        Authentication auth =
                new UsernamePasswordAuthenticationToken(
                        principal, null, principal.getAuthorities());

        mockMvc.perform(
                        post("/api/v1/auth/change-password")
                                .with(authentication(auth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"currentPassword\":\"\",\"newPassword\":\"\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(passwordManagementService);
    }
}
