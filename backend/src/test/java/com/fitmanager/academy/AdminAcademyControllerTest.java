package com.fitmanager.academy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.hamcrest.Matchers;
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
        controllers = AdminAcademyController.class)
@Import({
    GlobalExceptionHandler.class,
    SecurityConfig.class,
    SecurityWebConfig.class,
    SecurityAuthorizationService.class,
    AdminAcademyController.class
})
class AdminAcademyControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AcademyService academyService;

    @MockitoBean
    private AcademyPlanUsageService planUsageService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private JwtToAuthenticatedUserConverter jwtToAuthenticatedUserConverter;

    @Test
    void enforcesAuthenticationAndPlatformAdminAuthorizationOnAdminAcademyEndpoints()
            throws Exception {
        mockMvc.perform(get("/api/v1/admin/academies"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", Matchers.startsWith("Bearer")))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        Authentication regularUserAuth = regularProfessionalAuth();

        mockMvc.perform(
                        post("/api/v1/admin/academies")
                                .with(authentication(regularUserAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"FitManager Centro\"}"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.title").value("Acesso negado"));

        mockMvc.perform(get("/api/v1/admin/academies").with(authentication(regularUserAuth)))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/admin/academies/{id}", UUID.randomUUID())
                                .with(authentication(regularUserAuth)))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        put("/api/v1/admin/academies/{id}", UUID.randomUUID())
                                .with(authentication(regularUserAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Atualizada\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        patch("/api/v1/admin/academies/{id}/deactivate", UUID.randomUUID())
                                .with(authentication(regularUserAuth)))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        patch("/api/v1/admin/academies/{id}/reactivate", UUID.randomUUID())
                                .with(authentication(regularUserAuth)))
                .andExpect(status().isForbidden());

        verifyNoInteractions(academyService);
    }

    @Test
    void handlesCrudRequestsValidationErrorsAndNotFoundAsPlatformAdmin() throws Exception {
        Authentication adminAuth = platformAdminAuth();
        UUID adminId = ((AuthenticatedUser) adminAuth.getPrincipal()).getUserId();
        UUID academyId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        Instant now = Instant.parse("2026-12-04T15:30:00Z");

        AcademyResponse response =
                new AcademyResponse(
                        academyId,
                        "FitManager Matriz",
                        "matriz@fitmanager.com",
                        "+55 11 99999-0000",
                        "Av. Paulista, 1000",
                        true,
                        now,
                        now);
        when(academyService.create(eq(adminId), any(SaveAcademyCommand.class))).thenReturn(response);

        mockMvc.perform(
                        post("/api/v1/admin/academies")
                                .with(authentication(adminAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "name": "FitManager Matriz",
                                          "email": "matriz@fitmanager.com",
                                          "phone": "+55 11 99999-0000",
                                          "address": "Av. Paulista, 1000"
                                        }
                                        """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", Matchers.endsWith("/api/v1/admin/academies/" + academyId)))
                .andExpect(jsonPath("$.id").value(academyId.toString()))
                .andExpect(jsonPath("$.name").value("FitManager Matriz"))
                .andExpect(jsonPath("$.email").value("matriz@fitmanager.com"))
                .andExpect(jsonPath("$.active").value(true));

        MvcResult validationResult =
                mockMvc.perform(
                                post("/api/v1/admin/academies")
                                        .with(authentication(adminAuth))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"\",\"email\":\"invalido\"}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                        .andExpect(jsonPath("$.status").value(400))
                        .andExpect(jsonPath("$.errors.length()").value(2))
                        .andExpect(jsonPath("$.errors[0].field").value("email"))
                        .andExpect(jsonPath("$.errors[1].field").value("name"))
                        .andReturn();
        assertThat(validationResult.getResponse().getContentAsString())
                .doesNotContain("rejectedValue")
                .doesNotContain("invalido");

        String longName = "N".repeat(121);
        String longEmail =
                "a".repeat(50)
                        + "@"
                        + "b".repeat(50)
                        + "."
                        + "c".repeat(50)
                        + "."
                        + "d".repeat(50)
                        + "."
                        + "e".repeat(50)
                        + ".com";
        String longPhone = "9".repeat(31);
        String longAddress = "R".repeat(256);
        MvcResult maxLengthValidationResult =
                mockMvc.perform(
                                post("/api/v1/admin/academies")
                                        .with(authentication(adminAuth))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"name\":\""
                                                        + longName
                                                        + "\",\"email\":\""
                                                        + longEmail
                                                        + "\",\"phone\":\""
                                                        + longPhone
                                                        + "\",\"address\":\""
                                                        + longAddress
                                                        + "\"}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                        .andExpect(jsonPath("$.status").value(400))
                        .andExpect(jsonPath("$.errors.length()").value(4))
                        .andExpect(jsonPath("$.errors[0].field").value("address"))
                        .andExpect(jsonPath("$.errors[1].field").value("email"))
                        .andExpect(jsonPath("$.errors[2].field").value("name"))
                        .andExpect(jsonPath("$.errors[3].field").value("phone"))
                        .andReturn();
        assertThat(maxLengthValidationResult.getResponse().getContentAsString())
                .doesNotContain("rejectedValue")
                .doesNotContain(longName)
                .doesNotContain(longEmail)
                .doesNotContain(longPhone)
                .doesNotContain(longAddress);

        mockMvc.perform(
                        post("/api/v1/admin/academies")
                                .with(authentication(adminAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"FitManager\",\"email\":\"contato@localhost\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors[0].field").value("email"));

        mockMvc.perform(
                        post("/api/v1/admin/academies")
                                .with(authentication(adminAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"FitManager\",\"email\":\"a@.com\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors[0].field").value("email"));

        when(academyService.list(true)).thenReturn(List.of(response));
        mockMvc.perform(get("/api/v1/admin/academies").param("active", "true").with(authentication(adminAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(academyId.toString()));

        when(academyService.getById(academyId)).thenReturn(response);
        mockMvc.perform(get("/api/v1/admin/academies/{id}", academyId).with(authentication(adminAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("FitManager Matriz"));

        UUID missingId = UUID.fromString("99999999-9999-9999-9999-999999999999");
        when(academyService.getById(missingId))
                .thenThrow(new ResourceNotFoundException("Academia não encontrada."));
        mockMvc.perform(get("/api/v1/admin/academies/{id}", missingId).with(authentication(adminAuth)))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));

        AcademyResponse updated =
                new AcademyResponse(
                        academyId, "FitManager Atualizada", null, null, null, true, now, now);
        when(academyService.update(eq(adminId), eq(academyId), any(SaveAcademyCommand.class)))
                .thenReturn(updated);
        mockMvc.perform(
                        put("/api/v1/admin/academies/{id}", academyId)
                                .with(authentication(adminAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"FitManager Atualizada\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("FitManager Atualizada"));

        AcademyResponse deactivated =
                new AcademyResponse(
                        academyId, "FitManager Atualizada", null, null, null, false, now, now);
        when(academyService.deactivate(adminId, academyId)).thenReturn(deactivated);
        mockMvc.perform(
                        patch("/api/v1/admin/academies/{id}/deactivate", academyId)
                                .with(authentication(adminAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        when(academyService.reactivate(adminId, academyId)).thenReturn(updated);
        mockMvc.perform(
                        patch("/api/v1/admin/academies/{id}/reactivate", academyId)
                                .with(authentication(adminAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));

        verify(academyService).deactivate(adminId, academyId);
        verify(academyService).reactivate(adminId, academyId);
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

    private static Authentication regularProfessionalAuth() {
        Academy academy = Academy.create("Academia Local");
        User user =
                User.createActive(
                        "Prof",
                        "prof@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        AuthenticatedUser principal =
                AuthenticatedUser.from(
                        user,
                        List.of(
                                UserAcademyMembership.grant(
                                        user, academy, MembershipRole.PROFESSIONAL)));
        return UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities());
    }
}
