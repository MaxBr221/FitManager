package com.fitmanager.identity;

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

import com.fitmanager.academy.Academy;
import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.GlobalExceptionHandler;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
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
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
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
        controllers = ProfessionalManagementController.class)
@Import({
    GlobalExceptionHandler.class,
    SecurityConfig.class,
    SecurityWebConfig.class,
    SecurityAuthorizationService.class,
    ProfessionalManagementController.class
})
@ExtendWith(OutputCaptureExtension.class)
class ProfessionalManagementControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProfessionalManagementService professionalManagementService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private JwtToAuthenticatedUserConverter jwtToAuthenticatedUserConverter;

    @Test
    void enforcesAuthenticationRoleAndAcademyScopeIsolationOnManagementRoutes()
            throws Exception {
        Academy academyA = Academy.create("Academia A");
        Academy academyB = Academy.create("Academia B");
        UUID membershipId = UUID.randomUUID();

        mockMvc.perform(get("/api/v1/professionals"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", Matchers.startsWith("Bearer")))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(
                        get("/api/v1/admin/academies/{academyId}/professionals", academyA.getId()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/v1/professionals/{id}/deactivate", membershipId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/v1/professionals/{id}/reactivate", membershipId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        patch(
                                "/api/v1/admin/academies/{academyId}/professionals/{id}/deactivate",
                                academyA.getId(),
                                membershipId))
                .andExpect(status().isUnauthorized());

        Authentication adminAuth = platformAdminAuth();
        Authentication professionalAuth = singleProfessionalAuth(academyA);
        Authentication studentAuth = singleStudentAuth(academyA);
        Authentication multiAcademyAuth = multiAcademyAuth(academyA, academyB);

        mockMvc.perform(get("/api/v1/professionals").with(authentication(studentAuth)))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        get("/api/v1/professionals/{id}", membershipId)
                                .with(authentication(studentAuth)))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        put("/api/v1/professionals/{id}", membershipId)
                                .with(authentication(studentAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"X\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        post("/api/v1/professionals/{id}/reissue-invite", membershipId)
                                .with(authentication(studentAuth)))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        patch("/api/v1/professionals/{id}/deactivate", membershipId)
                                .with(authentication(studentAuth)))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        patch("/api/v1/professionals/{id}/reactivate", membershipId)
                                .with(authentication(studentAuth)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/professionals").with(authentication(adminAuth)))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        patch("/api/v1/professionals/{id}/deactivate", membershipId)
                                .with(authentication(adminAuth)))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        patch("/api/v1/professionals/{id}/reactivate", membershipId)
                                .with(authentication(adminAuth)))
                .andExpect(status().isForbidden());

        mockMvc.perform(
                        get("/api/v1/admin/academies/{academyId}/professionals", academyA.getId())
                                .with(authentication(professionalAuth)))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get(
                                        "/api/v1/admin/academies/{academyId}/professionals/{id}",
                                        academyA.getId(),
                                        membershipId)
                                .with(authentication(professionalAuth)))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        put(
                                        "/api/v1/admin/academies/{academyId}/professionals/{id}",
                                        academyA.getId(),
                                        membershipId)
                                .with(authentication(professionalAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"X\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        post(
                                        "/api/v1/admin/academies/{academyId}/professionals/{id}/reissue-invite",
                                        academyA.getId(),
                                        membershipId)
                                .with(authentication(professionalAuth)))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        patch(
                                        "/api/v1/admin/academies/{academyId}/professionals/{id}/deactivate",
                                        academyA.getId(),
                                        membershipId)
                                .with(authentication(professionalAuth)))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        patch(
                                        "/api/v1/admin/academies/{academyId}/professionals/{id}/reactivate",
                                        academyA.getId(),
                                        membershipId)
                                .with(authentication(professionalAuth)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/professionals").with(authentication(multiAcademyAuth)))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        get("/api/v1/professionals")
                                .with(authentication(multiAcademyAuth))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        "uuid-invalido"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(
                        get("/api/v1/professionals")
                                .with(authentication(multiAcademyAuth))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyA.getId().toString()))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        patch("/api/v1/professionals/{id}/deactivate", "uuid-invalido")
                                .with(authentication(professionalAuth)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(professionalManagementService);
    }

    @Test
    void handlesProfessionalsManagementLifecycleValidationAndErrors(
            CapturedOutput output) throws Exception {
        int logBaseline = output.getOut().length();
        Academy academyA = Academy.create("Academia A");
        Academy academyB = Academy.create("Academia B");
        UUID membershipId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        UUID userId = UUID.fromString("22222222-2222-2222-2222-222222222222");
        Instant createdAt = Instant.parse("2026-12-06T12:00:00Z");
        Instant updatedAt = Instant.parse("2026-12-06T13:00:00Z");
        Instant expiresAt = Instant.parse("2026-12-08T13:00:00Z");
        String secretInviteToken = "tok-aca03-secret-reissue-xyz";

        Authentication adminAuth = platformAdminAuth();
        Authentication professionalAuth = singleProfessionalAuth(academyA);
        Authentication multiAcademyAuth = multiAcademyAuth(academyA, academyB);
        AcademyScope academyAScope =
                new AcademyScope(academyA.getId(), Set.of(MembershipRole.PROFESSIONAL));
        AcademyScope academyBScope =
                new AcademyScope(academyB.getId(), Set.of(MembershipRole.PROFESSIONAL));

        ProfessionalResponse activeSummary =
                new ProfessionalResponse(
                        membershipId,
                        userId,
                        academyA.getId(),
                        "Ana Silva",
                        "ana@fitmanager.com",
                        MembershipRole.PROFESSIONAL,
                        true,
                        UserStatus.ACTIVE,
                        createdAt,
                        updatedAt,
                        null);

        when(professionalManagementService.listInAcademy(academyAScope, null))
                .thenReturn(List.of(activeSummary));
        mockMvc.perform(get("/api/v1/professionals").with(authentication(professionalAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].membershipId").value(membershipId.toString()))
                .andExpect(jsonPath("$[0].name").value("Ana Silva"))
                .andExpect(jsonPath("$[0].email").value("ana@fitmanager.com"))
                .andExpect(jsonPath("$[0].active").value(true));

        when(professionalManagementService.listInAcademy(academyBScope, true))
                .thenReturn(List.of());
        mockMvc.perform(
                        get("/api/v1/professionals")
                                .param("active", "true")
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyB.getId().toString())
                                .with(authentication(multiAcademyAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        when(professionalManagementService.listByPlatformAdmin(true, academyA.getId(), false))
                .thenReturn(List.of());
        mockMvc.perform(
                        get("/api/v1/admin/academies/{academyId}/professionals", academyA.getId())
                                .param("active", "false")
                                .with(authentication(adminAuth)))
                .andExpect(status().isOk());

        when(professionalManagementService.getByIdInAcademy(academyAScope, membershipId))
                .thenReturn(activeSummary);
        mockMvc.perform(
                        get("/api/v1/professionals/{id}", membershipId)
                                .with(authentication(professionalAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userStatus").value("ACTIVE"));

        when(professionalManagementService.getByIdByPlatformAdmin(
                        true, academyA.getId(), membershipId))
                .thenReturn(activeSummary);
        mockMvc.perform(
                        get(
                                        "/api/v1/admin/academies/{academyId}/professionals/{id}",
                                        academyA.getId(),
                                        membershipId)
                                .with(authentication(adminAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.membershipId").value(membershipId.toString()));

        UUID professionalActorId =
                ((AuthenticatedUser) professionalAuth.getPrincipal()).getUserId();
        UUID adminActorId = ((AuthenticatedUser) adminAuth.getPrincipal()).getUserId();
        ProfessionalResponse updatedSummary =
                new ProfessionalResponse(
                        membershipId,
                        userId,
                        academyA.getId(),
                        "Ana Atualizada",
                        "ana@fitmanager.com",
                        MembershipRole.PROFESSIONAL,
                        true,
                        UserStatus.ACTIVE,
                        createdAt,
                        updatedAt.plusSeconds(60),
                        null);
        when(professionalManagementService.updateInAcademy(
                        eq(academyAScope),
                        eq(professionalActorId),
                        eq(membershipId),
                        eq(new UpdateProfessionalCommand("Ana Atualizada"))))
                .thenReturn(updatedSummary);
        mockMvc.perform(
                        put("/api/v1/professionals/{id}", membershipId)
                                .with(authentication(professionalAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"  Ana Atualizada  \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Ana Atualizada"));

        when(professionalManagementService.updateByPlatformAdmin(
                        eq(true),
                        eq(adminActorId),
                        eq(academyA.getId()),
                        eq(membershipId),
                        eq(new UpdateProfessionalCommand("Ana Admin"))))
                .thenReturn(updatedSummary);
        mockMvc.perform(
                        put(
                                        "/api/v1/admin/academies/{academyId}/professionals/{id}",
                                        academyA.getId(),
                                        membershipId)
                                .with(authentication(adminAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Ana Admin\"}"))
                .andExpect(status().isOk());

        ReissueProfessionalInviteResponse reissueResponse =
                new ReissueProfessionalInviteResponse(
                        membershipId,
                        userId,
                        academyA.getId(),
                        UserStatus.PENDING_ACTIVATION,
                        secretInviteToken,
                        expiresAt);
        assertThat(reissueResponse.toString())
                .contains(membershipId.toString())
                .doesNotContain(secretInviteToken);

        when(professionalManagementService.reissueInviteInAcademy(
                        academyAScope, professionalActorId, membershipId))
                .thenReturn(reissueResponse);
        mockMvc.perform(
                        post("/api/v1/professionals/{id}/reissue-invite", membershipId)
                                .with(authentication(professionalAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.membershipId").value(membershipId.toString()))
                .andExpect(jsonPath("$.userStatus").value("PENDING_ACTIVATION"))
                .andExpect(jsonPath("$.activationToken").value(secretInviteToken))
                .andExpect(jsonPath("$.expiresAt").value(expiresAt.toString()));

        when(professionalManagementService.reissueInviteByPlatformAdmin(
                        true, adminActorId, academyA.getId(), membershipId))
                .thenReturn(reissueResponse);
        mockMvc.perform(
                        post(
                                        "/api/v1/admin/academies/{academyId}/professionals/{id}/reissue-invite",
                                        academyA.getId(),
                                        membershipId)
                                .with(authentication(adminAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activationToken").value(secretInviteToken));

        MvcResult blankValidation =
                mockMvc.perform(
                                put("/api/v1/professionals/{id}", membershipId)
                                        .with(authentication(professionalAuth))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"   \"}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                        .andExpect(jsonPath("$.errors.length()").value(1))
                        .andExpect(jsonPath("$.errors[0].field").value("name"))
                        .andReturn();
        assertThat(blankValidation.getResponse().getContentAsString())
                .doesNotContain("rejectedValue");

        String longName = "N".repeat(121);
        MvcResult maxLengthValidation =
                mockMvc.perform(
                                put("/api/v1/professionals/{id}", membershipId)
                                        .with(authentication(professionalAuth))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"" + longName + "\"}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.errors.length()").value(1))
                        .andExpect(jsonPath("$.errors[0].field").value("name"))
                        .andReturn();
        assertThat(maxLengthValidation.getResponse().getContentAsString())
                .doesNotContain("rejectedValue")
                .doesNotContain(longName);

        UUID foreignMembershipId = UUID.randomUUID();
        when(professionalManagementService.getByIdInAcademy(academyAScope, foreignMembershipId))
                .thenThrow(new ResourceNotFoundException("Profissional não encontrado."));
        mockMvc.perform(
                        get("/api/v1/professionals/{id}", foreignMembershipId)
                                .with(authentication(professionalAuth)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        when(professionalManagementService.updateInAcademy(
                        eq(academyAScope), eq(professionalActorId), eq(membershipId), any()))
                .thenThrow(
                        new BusinessRuleException(
                                "Não é permitido alterar os dados de usuário vinculado a outra"
                                        + " academia."));
        mockMvc.perform(
                        put("/api/v1/professionals/{id}", membershipId)
                                .with(authentication(professionalAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Tentativa\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422));

        verify(professionalManagementService)
                .listInAcademy(academyBScope, true);

        Instant deactivatedAt = updatedAt.plusSeconds(120);
        ProfessionalResponse deactivatedSummary =
                new ProfessionalResponse(
                        membershipId,
                        userId,
                        academyA.getId(),
                        "Ana Atualizada",
                        "ana@fitmanager.com",
                        MembershipRole.PROFESSIONAL,
                        false,
                        UserStatus.ACTIVE,
                        createdAt,
                        deactivatedAt,
                        deactivatedAt);
        when(professionalManagementService.deactivateInAcademy(
                        academyAScope, professionalActorId, membershipId))
                .thenReturn(deactivatedSummary);
        mockMvc.perform(
                        patch("/api/v1/professionals/{id}/deactivate", membershipId)
                                .with(authentication(professionalAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.deactivatedAt").value(deactivatedAt.toString()));

        when(professionalManagementService.reactivateInAcademy(
                        academyAScope, professionalActorId, membershipId))
                .thenReturn(updatedSummary);
        mockMvc.perform(
                        patch("/api/v1/professionals/{id}/reactivate", membershipId)
                                .with(authentication(professionalAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.deactivatedAt").value(Matchers.nullValue()));

        when(professionalManagementService.deactivateByPlatformAdmin(
                        true, adminActorId, academyA.getId(), membershipId))
                .thenReturn(deactivatedSummary);
        mockMvc.perform(
                        patch(
                                        "/api/v1/admin/academies/{academyId}/professionals/{id}/deactivate",
                                        academyA.getId(),
                                        membershipId)
                                .with(authentication(adminAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        when(professionalManagementService.reactivateByPlatformAdmin(
                        true, adminActorId, academyA.getId(), membershipId))
                .thenReturn(updatedSummary);
        mockMvc.perform(
                        patch(
                                        "/api/v1/admin/academies/{academyId}/professionals/{id}/reactivate",
                                        academyA.getId(),
                                        membershipId)
                                .with(authentication(adminAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));

        UUID multiUserId =
                ((AuthenticatedUser) multiAcademyAuth.getPrincipal()).getUserId();
        when(professionalManagementService.deactivateInAcademy(
                        academyBScope, multiUserId, membershipId))
                .thenReturn(deactivatedSummary);
        mockMvc.perform(
                        patch("/api/v1/professionals/{id}/deactivate", membershipId)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyB.getId().toString())
                                .with(authentication(multiAcademyAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        when(professionalManagementService.deactivateInAcademy(
                        academyAScope, professionalActorId, foreignMembershipId))
                .thenThrow(new ResourceNotFoundException("Profissional não encontrado."));
        mockMvc.perform(
                        patch("/api/v1/professionals/{id}/deactivate", foreignMembershipId)
                                .with(authentication(professionalAuth)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        when(professionalManagementService.deactivateInAcademy(
                        academyAScope, professionalActorId, membershipId))
                .thenThrow(
                        new BusinessRuleException(
                                "Não é permitido desativar o próprio vínculo profissional pelo"
                                        + " escopo da academia."));
        mockMvc.perform(
                        patch("/api/v1/professionals/{id}/deactivate", membershipId)
                                .with(authentication(professionalAuth)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422));

        String logs = output.getOut().substring(logBaseline);
        assertThat(logs).doesNotContain(secretInviteToken);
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

    private static Authentication singleProfessionalAuth(Academy academy) {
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

    private static Authentication singleStudentAuth(Academy academy) {
        User user =
                User.createActive(
                        "Aluno",
                        "aluno@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        AuthenticatedUser principal =
                AuthenticatedUser.from(
                        user,
                        List.of(UserAcademyMembership.grant(user, academy, MembershipRole.STUDENT)));
        return UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities());
    }

    private static Authentication multiAcademyAuth(Academy academyA, Academy academyB) {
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
                                UserAcademyMembership.grant(
                                        user, academyA, MembershipRole.STUDENT),
                                UserAcademyMembership.grant(
                                        user, academyB, MembershipRole.PROFESSIONAL)));
        return UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities());
    }
}
