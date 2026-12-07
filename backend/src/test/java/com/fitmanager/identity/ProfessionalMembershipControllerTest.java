package com.fitmanager.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitmanager.academy.Academy;
import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ConflictException;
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
        controllers = ProfessionalMembershipController.class)
@Import({
    GlobalExceptionHandler.class,
    SecurityConfig.class,
    SecurityWebConfig.class,
    SecurityAuthorizationService.class,
    ProfessionalMembershipController.class
})
@ExtendWith(OutputCaptureExtension.class)
class ProfessionalMembershipControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AccessProvisioningService accessProvisioningService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private JwtToAuthenticatedUserConverter jwtToAuthenticatedUserConverter;

    @Test
    void enforcesAuthenticationRoleAndAcademyScopeAuthorization() throws Exception {
        Academy academyA = Academy.create("Academia A");
        Academy academyB = Academy.create("Academia B");

        mockMvc.perform(
                        post("/api/v1/admin/academies/{academyId}/professionals", academyA.getId())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Ana\",\"email\":\"ana@fitmanager.com\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", Matchers.startsWith("Bearer")))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(
                        post("/api/v1/professionals")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Ana\",\"email\":\"ana@fitmanager.com\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        Authentication adminAuth = platformAdminAuth();
        Authentication professionalAuth = singleProfessionalAuth(academyA);
        Authentication studentAuth = singleStudentAuth(academyA);
        Authentication multiAcademyAuth = multiAcademyAuth(academyA, academyB);

        mockMvc.perform(
                        post("/api/v1/admin/academies/{academyId}/professionals", academyA.getId())
                                .with(authentication(professionalAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Ana\",\"email\":\"ana@fitmanager.com\"}"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(
                        post("/api/v1/admin/academies/{academyId}/professionals", academyA.getId())
                                .with(authentication(studentAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Ana\",\"email\":\"ana@fitmanager.com\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(
                        post("/api/v1/professionals")
                                .with(authentication(studentAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Ana\",\"email\":\"ana@fitmanager.com\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(
                        post("/api/v1/professionals")
                                .with(authentication(adminAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Ana\",\"email\":\"ana@fitmanager.com\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(
                        post("/api/v1/professionals")
                                .with(authentication(multiAcademyAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Ana\",\"email\":\"ana@fitmanager.com\"}"))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(
                        post("/api/v1/professionals")
                                .with(authentication(multiAcademyAuth))
                                .header(SecurityAuthorizationService.ACADEMY_ID_HEADER, "uuid-invalido")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Ana\",\"email\":\"ana@fitmanager.com\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(
                        post("/api/v1/professionals")
                                .with(authentication(multiAcademyAuth))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyA.getId().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Ana\",\"email\":\"ana@fitmanager.com\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(
                        post("/api/v1/professionals")
                                .with(authentication(multiAcademyAuth))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        UUID.randomUUID().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Ana\",\"email\":\"ana@fitmanager.com\"}"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(accessProvisioningService);
    }

    @Test
    void linksProfessionalsValidatesPayloadsPropagatesErrorsAndDoesNotLeakSensitiveTokens(
            CapturedOutput output) throws Exception {
        int logBaseline = output.getOut().length();
        Academy academyA = Academy.create("Academia A");
        Academy academyB = Academy.create("Academia B");
        UUID membershipId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        UUID userId = UUID.fromString("22222222-2222-2222-2222-222222222222");
        Instant expiresAt = Instant.parse("2026-12-08T15:00:00Z");
        String secretInviteToken = "tok-aca02-secret-invite-xyz";

        Authentication adminAuth = platformAdminAuth();
        Authentication professionalAuth = singleProfessionalAuth(academyA);
        Authentication multiAcademyAuth = multiAcademyAuth(academyA, academyB);
        UUID adminActorId = ((AuthenticatedUser) adminAuth.getPrincipal()).getUserId();
        UUID professionalActorId =
                ((AuthenticatedUser) professionalAuth.getPrincipal()).getUserId();
        UUID multiActorId = ((AuthenticatedUser) multiAcademyAuth.getPrincipal()).getUserId();

        ProvisionAccessResult pendingResult =
                new ProvisionAccessResult(
                        membershipId,
                        userId,
                        academyA.getId(),
                        MembershipRole.PROFESSIONAL,
                        UserStatus.PENDING_ACTIVATION,
                        true,
                        secretInviteToken,
                        expiresAt);
        assertThat(ProfessionalMembershipResponse.from(pendingResult).toString())
                .contains(membershipId.toString())
                .doesNotContain(secretInviteToken);

        when(accessProvisioningService.provisionByPlatformAdmin(
                        eq(true),
                        eq(adminActorId),
                        eq(academyA.getId()),
                        eq(
                                new ProvisionAcademyAccessCommand(
                                        "Ana Silva",
                                        "ana@fitmanager.com",
                                        MembershipRole.PROFESSIONAL))))
                .thenReturn(pendingResult);

        mockMvc.perform(
                        post("/api/v1/admin/academies/{academyId}/professionals", academyA.getId())
                                .with(authentication(adminAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"  Ana Silva  \",\"email\":\"  ANA@FitManager.COM  \"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.membershipId").value(membershipId.toString()))
                .andExpect(jsonPath("$.userId").value(userId.toString()))
                .andExpect(jsonPath("$.academyId").value(academyA.getId().toString()))
                .andExpect(jsonPath("$.role").value("PROFESSIONAL"))
                .andExpect(jsonPath("$.userStatus").value("PENDING_ACTIVATION"))
                .andExpect(jsonPath("$.activationRequired").value(true))
                .andExpect(jsonPath("$.activationToken").value(secretInviteToken))
                .andExpect(jsonPath("$.expiresAt").value(expiresAt.toString()));

        UUID existingMembershipId = UUID.fromString("33333333-3333-3333-3333-333333333333");
        UUID existingUserId = UUID.fromString("44444444-4444-4444-4444-444444444444");
        when(accessProvisioningService.provisionInAcademy(
                        eq(new AcademyScope(academyA.getId(), Set.of(MembershipRole.PROFESSIONAL))),
                        eq(professionalActorId),
                        eq(
                                new ProvisionAcademyAccessCommand(
                                        "Bruno Costa",
                                        "bruno@fitmanager.com",
                                        MembershipRole.PROFESSIONAL))))
                .thenReturn(
                        new ProvisionAccessResult(
                                existingMembershipId,
                                existingUserId,
                                academyA.getId(),
                                MembershipRole.PROFESSIONAL,
                                UserStatus.ACTIVE,
                                false,
                                null,
                                null));

        mockMvc.perform(
                        post("/api/v1/professionals")
                                .with(authentication(professionalAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Bruno Costa\",\"email\":\"bruno@fitmanager.com\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.membershipId").value(existingMembershipId.toString()))
                .andExpect(jsonPath("$.userStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.activationRequired").value(false))
                .andExpect(jsonPath("$.activationToken").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.expiresAt").value(Matchers.nullValue()));

        when(accessProvisioningService.provisionInAcademy(
                        eq(new AcademyScope(academyB.getId(), Set.of(MembershipRole.PROFESSIONAL))),
                        eq(multiActorId),
                        any(ProvisionAcademyAccessCommand.class)))
                .thenReturn(
                        new ProvisionAccessResult(
                                existingMembershipId,
                                existingUserId,
                                academyB.getId(),
                                MembershipRole.PROFESSIONAL,
                                UserStatus.ACTIVE,
                                false,
                                null,
                                null));

        mockMvc.perform(
                        post("/api/v1/professionals")
                                .with(authentication(multiAcademyAuth))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyB.getId().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Bruno Costa\",\"email\":\"bruno@fitmanager.com\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.academyId").value(academyB.getId().toString()));

        verify(accessProvisioningService)
                .provisionInAcademy(
                        eq(new AcademyScope(academyB.getId(), Set.of(MembershipRole.PROFESSIONAL))),
                        eq(multiActorId),
                        any(ProvisionAcademyAccessCommand.class));

        MvcResult blankResult =
                mockMvc.perform(
                                post("/api/v1/professionals")
                                        .with(authentication(professionalAuth))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"   \",\"email\":\"   \"}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                        .andExpect(jsonPath("$.errors.length()").value(2))
                        .andExpect(jsonPath("$.errors[0].field").value("email"))
                        .andExpect(jsonPath("$.errors[1].field").value("name"))
                        .andReturn();
        assertThat(blankResult.getResponse().getContentAsString()).doesNotContain("rejectedValue");

        for (String badEmail : List.of("invalido", "contato@localhost", "a@.com")) {
            MvcResult emailResult =
                    mockMvc.perform(
                                    post("/api/v1/professionals")
                                            .with(authentication(professionalAuth))
                                            .contentType(MediaType.APPLICATION_JSON)
                                            .content(
                                                    "{\"name\":\"Ana\",\"email\":\""
                                                            + badEmail
                                                            + "\"}"))
                            .andExpect(status().isBadRequest())
                            .andExpect(jsonPath("$.errors.length()").value(1))
                            .andExpect(jsonPath("$.errors[0].field").value("email"))
                            .andReturn();
            assertThat(emailResult.getResponse().getContentAsString())
                    .doesNotContain("rejectedValue")
                    .doesNotContain(badEmail);
        }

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
        MvcResult maxLengthResult =
                mockMvc.perform(
                                post("/api/v1/professionals")
                                        .with(authentication(professionalAuth))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"name\":\""
                                                        + longName
                                                        + "\",\"email\":\""
                                                        + longEmail
                                                        + "\"}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.errors.length()").value(2))
                        .andExpect(jsonPath("$.errors[0].field").value("email"))
                        .andExpect(jsonPath("$.errors[1].field").value("name"))
                        .andReturn();
        assertThat(maxLengthResult.getResponse().getContentAsString())
                .doesNotContain("rejectedValue")
                .doesNotContain(longName)
                .doesNotContain(longEmail);

        UUID missingAcademyId = UUID.randomUUID();
        when(accessProvisioningService.provisionByPlatformAdmin(
                        eq(true),
                        eq(adminActorId),
                        eq(missingAcademyId),
                        any(ProvisionAcademyAccessCommand.class)))
                .thenThrow(new ResourceNotFoundException("Academia não encontrada."));
        mockMvc.perform(
                        post("/api/v1/admin/academies/{academyId}/professionals", missingAcademyId)
                                .with(authentication(adminAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Ana\",\"email\":\"ana@fitmanager.com\"}"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        when(accessProvisioningService.provisionByPlatformAdmin(
                        eq(true),
                        eq(adminActorId),
                        eq(academyA.getId()),
                        any(ProvisionAcademyAccessCommand.class)))
                .thenThrow(
                        new ConflictException(
                                "Vínculo ativo já existe para este usuário na academia."));
        mockMvc.perform(
                        post("/api/v1/admin/academies/{academyId}/professionals", academyA.getId())
                                .with(authentication(adminAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Ana\",\"email\":\"ana@fitmanager.com\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        when(accessProvisioningService.provisionInAcademy(
                        eq(new AcademyScope(academyA.getId(), Set.of(MembershipRole.PROFESSIONAL))),
                        eq(professionalActorId),
                        any()))
                .thenThrow(
                        new BusinessRuleException("Academia inativa não pode receber novos acessos."));
        mockMvc.perform(
                        post("/api/v1/professionals")
                                .with(authentication(professionalAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Ana\",\"email\":\"ana@fitmanager.com\"}"))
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
