package com.fitmanager.student;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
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
import com.fitmanager.common.exception.ConflictException;
import com.fitmanager.common.exception.GlobalExceptionHandler;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserStatus;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@Tag("unit")
@WebMvcTest(
        properties = {
            "FITMANAGER_DOTENV_IMPORT=",
            "JWT_SECRET=fitmanager-test-jwt-secret-key-min-32-bytes-long"
        },
        controllers = StudentController.class)
@Import({
    GlobalExceptionHandler.class,
    SecurityConfig.class,
    SecurityWebConfig.class,
    SecurityAuthorizationService.class,
    StudentController.class
})
@ExtendWith(OutputCaptureExtension.class)
class StudentControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private StudentService studentService;

    @MockitoBean private JwtDecoder jwtDecoder;

    @MockitoBean private JwtToAuthenticatedUserConverter jwtToAuthenticatedUserConverter;

    @Test
    void enforcesAuthenticationRoleAndAcademyScopeAuthorization(CapturedOutput output)
            throws Exception {
        int logBaseline = output.getOut().length();
        Academy academyA = Academy.create("Academia A");
        Academy academyB = Academy.create("Academia B");

        mockMvc.perform(
                        post("/api/v1/students")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Lucas\",\"email\":\"lucas@fitmanager.com\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", Matchers.startsWith("Bearer")))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        Authentication adminAuth = platformAdminAuth();
        Authentication studentAuth = singleRoleAuth(academyA, MembershipRole.STUDENT);
        Authentication multiAcademyAuth = multiAcademyAuth(academyA, academyB);

        mockMvc.perform(
                        post("/api/v1/students")
                                .with(authentication(studentAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Lucas\",\"email\":\"lucas@fitmanager.com\"}"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(
                        post("/api/v1/students")
                                .with(authentication(adminAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Lucas\",\"email\":\"lucas@fitmanager.com\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(
                        post("/api/v1/students")
                                .with(authentication(multiAcademyAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Lucas\",\"email\":\"lucas@fitmanager.com\"}"))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(
                        post("/api/v1/students")
                                .with(authentication(multiAcademyAuth))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        "uuid-invalido")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Lucas\",\"email\":\"lucas@fitmanager.com\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(
                        post("/api/v1/students")
                                .with(authentication(multiAcademyAuth))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyA.getId().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Lucas\",\"email\":\"lucas@fitmanager.com\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(
                        post("/api/v1/students")
                                .with(authentication(multiAcademyAuth))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        UUID.randomUUID().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Lucas\",\"email\":\"lucas@fitmanager.com\"}"))
                .andExpect(status().isForbidden());

        UUID anyStudentId = UUID.randomUUID();
        mockMvc.perform(
                        put("/api/v1/students/{id}", anyStudentId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Lucas\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        put("/api/v1/students/{id}", anyStudentId)
                                .with(authentication(studentAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Lucas\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        put("/api/v1/students/{id}", anyStudentId)
                                .with(authentication(adminAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Lucas\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        put("/api/v1/students/{id}", anyStudentId)
                                .with(authentication(multiAcademyAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Lucas\"}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        put("/api/v1/students/{id}", "nao-e-uuid")
                                .with(authentication(multiAcademyAuth))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyB.getId().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Lucas\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/students")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/students").with(authentication(studentAuth)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/students").with(authentication(adminAuth)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/students").with(authentication(multiAcademyAuth)))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        get("/api/v1/students")
                                .with(authentication(multiAcademyAuth))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        "uuid-invalido"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(
                        get("/api/v1/students")
                                .with(authentication(multiAcademyAuth))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyA.getId().toString()))
                .andExpect(status().isForbidden());

        for (String path :
                List.of("/api/v1/students/{id}", "/api/v1/students/{id}/profile")) {
            mockMvc.perform(get(path, anyStudentId))
                    .andExpect(status().isUnauthorized())
                    .andExpect(
                            content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
            mockMvc.perform(get(path, anyStudentId).with(authentication(studentAuth)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.status").value(403));
            mockMvc.perform(get(path, anyStudentId).with(authentication(adminAuth)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get(path, anyStudentId).with(authentication(multiAcademyAuth)))
                    .andExpect(status().isUnprocessableEntity());
            mockMvc.perform(
                            get(path, anyStudentId)
                                    .with(authentication(multiAcademyAuth))
                                    .header(
                                            SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                            "uuid-invalido"))
                    .andExpect(status().isBadRequest())
                    .andExpect(
                            content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
            mockMvc.perform(
                            get(path, anyStudentId)
                                    .with(authentication(multiAcademyAuth))
                                    .header(
                                            SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                            academyA.getId().toString()))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            get(path, "nao-e-uuid")
                                    .with(authentication(multiAcademyAuth))
                                    .header(
                                            SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                            academyB.getId().toString()))
                    .andExpect(status().isBadRequest())
                    .andExpect(
                            content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        }

        Authentication professionalAuth = singleRoleAuth(academyA, MembershipRole.PROFESSIONAL);
        mockMvc.perform(
                        get("/api/v1/students")
                                .param("page", "-1")
                                .with(authentication(professionalAuth)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.errors[0].field").value("page"));
        mockMvc.perform(
                        get("/api/v1/students")
                                .param("size", "0")
                                .with(authentication(professionalAuth)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.errors[0].field").value("size"));
        mockMvc.perform(
                        get("/api/v1/students")
                                .param("size", "101")
                                .with(authentication(professionalAuth)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.errors[0].field").value("size"));
        mockMvc.perform(
                        get("/api/v1/students")
                                .param("userStatus", "DESCONHECIDO")
                                .with(authentication(professionalAuth)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400));
        mockMvc.perform(
                        get("/api/v1/students")
                                .param("active", "invalido")
                                .with(authentication(professionalAuth)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400));
        String rejectedSearchMarker = "SecretaPiiBuscaLonga";
        MvcResult longQueryResult =
                mockMvc.perform(
                                get("/api/v1/students")
                                        .param("q", rejectedSearchMarker + "a".repeat(240))
                                        .with(authentication(professionalAuth)))
                        .andExpect(status().isBadRequest())
                        .andExpect(
                                content()
                                        .contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                        .andExpect(jsonPath("$.status").value(400))
                        .andExpect(jsonPath("$.errors[0].field").value("q"))
                        .andReturn();

        assertThat(longQueryResult.getResponse().getContentAsString())
                .doesNotContain("rejectedValue")
                .doesNotContain(rejectedSearchMarker);
        assertThat(output.getOut().substring(logBaseline)).doesNotContain(rejectedSearchMarker);

        for (String action : List.of("deactivate", "reactivate", "training-goal", "training-context")) {
            String payload =
                    switch (action) {
                        case "training-goal" -> "{\"trainingGoal\":\"Força\"}";
                        case "training-context" -> "{\"experienceLevel\":\"BEGINNER\"}";
                        default -> null;
                    };
            mockMvc.perform(patchStudentRequest(action, anyStudentId.toString(), payload))
                    .andExpect(status().isUnauthorized())
                    .andExpect(
                            content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
            mockMvc.perform(
                            patchStudentRequest(action, anyStudentId.toString(), payload)
                                    .with(authentication(studentAuth)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.status").value(403));
            mockMvc.perform(
                            patchStudentRequest(action, anyStudentId.toString(), payload)
                                    .with(authentication(adminAuth)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            patchStudentRequest(action, anyStudentId.toString(), payload)
                                    .with(authentication(multiAcademyAuth)))
                    .andExpect(status().isUnprocessableEntity());
            mockMvc.perform(
                            patchStudentRequest(action, anyStudentId.toString(), payload)
                                    .with(authentication(multiAcademyAuth))
                                    .header(
                                            SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                            academyA.getId().toString()))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            patchStudentRequest(action, anyStudentId.toString(), payload)
                                    .with(authentication(multiAcademyAuth))
                                    .header(
                                            SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                            UUID.randomUUID().toString()))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            patchStudentRequest(action, "nao-e-uuid", payload)
                                    .with(authentication(multiAcademyAuth))
                                    .header(
                                            SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                            academyB.getId().toString()))
                    .andExpect(status().isBadRequest())
                    .andExpect(
                            content()
                                    .contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
            mockMvc.perform(
                            patchStudentRequest(action, anyStudentId.toString(), payload)
                                    .with(authentication(multiAcademyAuth))
                                    .header(
                                            SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                            "uuid-invalido"))
                    .andExpect(status().isBadRequest())
                    .andExpect(
                            content()
                                    .contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        }

        verifyNoInteractions(studentService);
    }

    @Test
    void enforcesStudentSelfEndpointAuthorizationAndRoutingWithoutCallingService() throws Exception {
        Academy academyA = Academy.create("Academia A");
        Academy academyB = Academy.create("Academia B");

        Authentication professionalOnlyAuth = singleRoleAuth(academyA, MembershipRole.PROFESSIONAL);
        Authentication adminAuth = platformAdminAuth();
        Authentication multiAcademyAuth = multiAcademyAuth(academyA, academyB);

        mockMvc.perform(get("/api/v1/students/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(get("/api/v1/students/me").with(authentication(professionalOnlyAuth)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
        mockMvc.perform(get("/api/v1/students/me").with(authentication(adminAuth)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/students/me").with(authentication(multiAcademyAuth)))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        get("/api/v1/students/me")
                                .with(authentication(multiAcademyAuth))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        "uuid-invalido"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        get("/api/v1/students/me")
                                .with(authentication(multiAcademyAuth))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyB.getId().toString()))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/students/me")
                                .with(authentication(multiAcademyAuth))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        UUID.randomUUID().toString()))
                .andExpect(status().isForbidden());

        verifyNoInteractions(studentService);
    }

    @Test
    void registersStudentsValidatesPayloadsPropagatesDomainErrorsAndProtectsLogs(
            CapturedOutput output) throws Exception {
        int logBaseline = output.getOut().length();
        Academy academyA = Academy.create("Academia A");
        Academy academyB = Academy.create("Academia B");

        Authentication professionalAuth = singleRoleAuth(academyA, MembershipRole.PROFESSIONAL);
        Authentication multiAcademyAuth = multiAcademyAuth(academyA, academyB);
        UUID professionalActorId =
                ((AuthenticatedUser) professionalAuth.getPrincipal()).getUserId();
        UUID multiActorId = ((AuthenticatedUser) multiAcademyAuth.getPrincipal()).getUserId();

        UUID studentId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        UUID membershipId = UUID.fromString("22222222-2222-2222-2222-222222222222");
        UUID userId = UUID.fromString("33333333-3333-3333-3333-333333333333");
        Instant now = Instant.parse("2026-12-06T22:15:00Z");
        Instant expiresAt = now.plusSeconds(48 * 3600L);
        String secretInviteToken = "tok-alu01-secret-invite-xyz";

        StudentRegistrationResponse created =
                new StudentRegistrationResponse(
                        studentId,
                        membershipId,
                        userId,
                        academyA.getId(),
                        "Lucas Pereira",
                        "lucas@fitmanager.com",
                        "+55 11 98888-7777",
                        true,
                        UserStatus.PENDING_ACTIVATION,
                        true,
                        secretInviteToken,
                        expiresAt,
                        now,
                        now);

        when(studentService.register(
                        eq(new AcademyScope(academyA.getId(), Set.of(MembershipRole.PROFESSIONAL))),
                        eq(professionalActorId),
                        eq(
                                new RegisterStudentCommand(
                                        "Lucas Pereira",
                                        "lucas@fitmanager.com",
                                        "+55 11 98888-7777"))))
                .thenReturn(created);

        mockMvc.perform(
                        post("/api/v1/students")
                                .with(authentication(professionalAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "name": "  Lucas Pereira  ",
                                          "email": "  LUCAS@FitManager.COM ",
                                          "phone": "  +55 11 98888-7777  "
                                        }
                                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.studentId").value(studentId.toString()))
                .andExpect(jsonPath("$.membershipId").value(membershipId.toString()))
                .andExpect(jsonPath("$.userId").value(userId.toString()))
                .andExpect(jsonPath("$.academyId").value(academyA.getId().toString()))
                .andExpect(jsonPath("$.name").value("Lucas Pereira"))
                .andExpect(jsonPath("$.email").value("lucas@fitmanager.com"))
                .andExpect(jsonPath("$.phone").value("+55 11 98888-7777"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.userStatus").value("PENDING_ACTIVATION"))
                .andExpect(jsonPath("$.activationRequired").value(true))
                .andExpect(jsonPath("$.activationToken").value(secretInviteToken))
                .andExpect(jsonPath("$.expiresAt").value(expiresAt.toString()))
                .andExpect(jsonPath("$.createdAt").value(now.toString()))
                .andExpect(jsonPath("$.updatedAt").value(now.toString()));

        when(studentService.register(
                        eq(new AcademyScope(academyB.getId(), Set.of(MembershipRole.PROFESSIONAL))),
                        eq(multiActorId),
                        eq(new RegisterStudentCommand("Carla Dias", "carla@fitmanager.com", null))))
                .thenReturn(
                        new StudentRegistrationResponse(
                                UUID.randomUUID(),
                                UUID.randomUUID(),
                                UUID.randomUUID(),
                                academyB.getId(),
                                "Carla Dias",
                                "carla@fitmanager.com",
                                null,
                                true,
                                UserStatus.ACTIVE,
                                false,
                                null,
                                null,
                                now,
                                now));

        mockMvc.perform(
                        post("/api/v1/students")
                                .with(authentication(multiAcademyAuth))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyB.getId().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "name": "Carla Dias",
                                          "email": "carla@fitmanager.com",
                                          "phone": "   "
                                        }
                                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.academyId").value(academyB.getId().toString()))
                .andExpect(jsonPath("$.phone").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.activationRequired").value(false))
                .andExpect(jsonPath("$.activationToken").value(Matchers.nullValue()));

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
        MvcResult validationResult =
                mockMvc.perform(
                                post("/api/v1/students")
                                        .with(authentication(professionalAuth))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"name\":\""
                                                        + longName
                                                        + "\",\"email\":\""
                                                        + longEmail
                                                        + "\",\"phone\":\""
                                                        + longPhone
                                                        + "\"}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                        .andExpect(jsonPath("$.errors.length()").value(3))
                        .andExpect(jsonPath("$.errors[0].field").value("email"))
                        .andExpect(jsonPath("$.errors[1].field").value("name"))
                        .andExpect(jsonPath("$.errors[2].field").value("phone"))
                        .andReturn();
        assertThat(validationResult.getResponse().getContentAsString())
                .doesNotContain("rejectedValue")
                .doesNotContain(longName)
                .doesNotContain(longEmail)
                .doesNotContain(longPhone);

        for (String badEmail : List.of("invalido", "a@localhost", "a@.com")) {
            mockMvc.perform(
                            post("/api/v1/students")
                                    .with(authentication(professionalAuth))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"name\":\"   \",\"email\":\"" + badEmail + "\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.length()").value(2));
        }

        when(studentService.register(
                        eq(new AcademyScope(academyA.getId(), Set.of(MembershipRole.PROFESSIONAL))),
                        eq(professionalActorId),
                        any()))
                .thenThrow(
                        new ConflictException(
                                "Vínculo ativo já existe para este usuário na academia."))
                .thenThrow(
                        new BusinessRuleException("Academia inativa não pode receber novos acessos."));

        mockMvc.perform(
                        post("/api/v1/students")
                                .with(authentication(professionalAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Lucas\",\"email\":\"lucas@fitmanager.com\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        mockMvc.perform(
                        post("/api/v1/students")
                                .with(authentication(professionalAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Lucas\",\"email\":\"lucas@fitmanager.com\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422));

        String logs = output.getOut().substring(logBaseline);
        assertThat(logs).doesNotContain(secretInviteToken);
    }

    @Test
    void updatesStudentValidatesPayloadsAndPropagatesDomainErrors(CapturedOutput output)
            throws Exception {
        int logBaseline = output.getOut().length();
        Academy academyA = Academy.create("Academia A");
        Academy academyB = Academy.create("Academia B");
        Authentication professionalAuth = singleRoleAuth(academyA, MembershipRole.PROFESSIONAL);
        Authentication multiAcademyAuth = multiAcademyAuth(academyA, academyB);

        UUID studentId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        UUID membershipId = UUID.fromString("22222222-2222-2222-2222-222222222222");
        UUID userId = UUID.fromString("33333333-3333-3333-3333-333333333333");
        Instant createdAt = Instant.parse("2026-12-06T22:15:00Z");
        Instant updatedAt = Instant.parse("2026-12-07T09:00:00Z");

        when(studentService.update(
                        eq(new AcademyScope(academyA.getId(), Set.of(MembershipRole.PROFESSIONAL))),
                        eq(studentId),
                        eq(new UpdateStudentCommand("Lucas Atualizado", "+55 11 98888-1111"))))
                .thenReturn(
                        new StudentResponse(
                                studentId,
                                membershipId,
                                userId,
                                academyA.getId(),
                                "Lucas Atualizado",
                                "lucas@fitmanager.com",
                                "+55 11 98888-1111",
                                null,
                                null,
                                null,
                                null,
                                true,
                                UserStatus.PENDING_ACTIVATION,
                                createdAt,
                                updatedAt,
                                null));

        mockMvc.perform(
                        put("/api/v1/students/{id}", studentId)
                                .with(authentication(professionalAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "name": "  Lucas Atualizado  ",
                                          "phone": "  +55 11 98888-1111  "
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentId").value(studentId.toString()))
                .andExpect(jsonPath("$.membershipId").value(membershipId.toString()))
                .andExpect(jsonPath("$.userId").value(userId.toString()))
                .andExpect(jsonPath("$.academyId").value(academyA.getId().toString()))
                .andExpect(jsonPath("$.name").value("Lucas Atualizado"))
                .andExpect(jsonPath("$.email").value("lucas@fitmanager.com"))
                .andExpect(jsonPath("$.phone").value("+55 11 98888-1111"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.userStatus").value("PENDING_ACTIVATION"))
                .andExpect(jsonPath("$.createdAt").value(createdAt.toString()))
                .andExpect(jsonPath("$.updatedAt").value(updatedAt.toString()))
                .andExpect(jsonPath("$.deactivatedAt").value(Matchers.nullValue()));

        when(studentService.update(
                        eq(new AcademyScope(academyB.getId(), Set.of(MembershipRole.PROFESSIONAL))),
                        eq(studentId),
                        eq(new UpdateStudentCommand("Lucas Filial", null))))
                .thenReturn(
                        new StudentResponse(
                                studentId,
                                membershipId,
                                userId,
                                academyB.getId(),
                                "Lucas Filial",
                                "lucas@fitmanager.com",
                                null,
                                null,
                                null,
                                null,
                                null,
                                true,
                                UserStatus.ACTIVE,
                                createdAt,
                                updatedAt,
                                null));

        mockMvc.perform(
                        put("/api/v1/students/{id}", studentId)
                                .with(authentication(multiAcademyAuth))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyB.getId().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Lucas Filial\",\"phone\":\"   \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.academyId").value(academyB.getId().toString()))
                .andExpect(jsonPath("$.name").value("Lucas Filial"))
                .andExpect(jsonPath("$.phone").value(Matchers.nullValue()));

        String longName = "N".repeat(121);
        String longPhone = "9".repeat(31);
        MvcResult validationResult =
                mockMvc.perform(
                                put("/api/v1/students/{id}", studentId)
                                        .with(authentication(professionalAuth))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"name\":\""
                                                        + longName
                                                        + "\",\"phone\":\""
                                                        + longPhone
                                                        + "\"}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                        .andExpect(jsonPath("$.errors.length()").value(2))
                        .andExpect(jsonPath("$.errors[0].field").value("name"))
                        .andExpect(jsonPath("$.errors[1].field").value("phone"))
                        .andReturn();
        assertThat(validationResult.getResponse().getContentAsString())
                .doesNotContain("rejectedValue")
                .doesNotContain(longName)
                .doesNotContain(longPhone);

        mockMvc.perform(
                        put("/api/v1/students/{id}", studentId)
                                .with(authentication(professionalAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors[0].field").value("name"));

        UUID missingStudentId = UUID.randomUUID();
        when(studentService.update(
                        eq(new AcademyScope(academyA.getId(), Set.of(MembershipRole.PROFESSIONAL))),
                        eq(missingStudentId),
                        any()))
                .thenThrow(new ResourceNotFoundException("Aluno não encontrado."));
        mockMvc.perform(
                        put("/api/v1/students/{id}", missingStudentId)
                                .with(authentication(professionalAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Outro\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        when(studentService.update(
                        eq(new AcademyScope(academyA.getId(), Set.of(MembershipRole.PROFESSIONAL))),
                        eq(studentId),
                        any()))
                .thenThrow(
                        new BusinessRuleException("Vínculo de aluno inativo não pode ser editado."));
        mockMvc.perform(
                        put("/api/v1/students/{id}", studentId)
                                .with(authentication(professionalAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Inativo\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422));

        String logs = output.getOut().substring(logBaseline);
        assertThat(logs)
                .doesNotContain("Lucas Atualizado")
                .doesNotContain("lucas@fitmanager.com")
                .doesNotContain("+55 11 98888-1111");
    }

    @Test
    void listsAndConsultsStudentsWithinAcademyScopeWithoutLeakingPiiInLogs(CapturedOutput output)
            throws Exception {
        int logBaseline = output.getOut().length();
        Academy academyA = Academy.create("Academia A");
        Academy academyB = Academy.create("Academia B");
        Authentication professionalAuth = singleRoleAuth(academyA, MembershipRole.PROFESSIONAL);
        Authentication multiAcademyAuth = multiAcademyAuth(academyA, academyB);

        UUID studentId1 = UUID.fromString("11111111-1111-1111-1111-111111111111");
        UUID membershipId1 = UUID.fromString("22222222-2222-2222-2222-222222222222");
        UUID userId1 = UUID.fromString("33333333-3333-3333-3333-333333333333");
        UUID studentId2 = UUID.fromString("44444444-4444-4444-4444-444444444444");
        UUID membershipId2 = UUID.fromString("55555555-5555-5555-5555-555555555555");
        UUID userId2 = UUID.fromString("66666666-6666-6666-6666-666666666666");
        Instant createdAt = Instant.parse("2026-12-06T22:15:00Z");
        Instant deactivatedAt = Instant.parse("2026-12-07T10:00:00Z");

        StudentResponse activeStudent =
                new StudentResponse(
                        studentId1,
                        membershipId1,
                        userId1,
                        academyA.getId(),
                        "Ana Aluna",
                        "ana.aluna@fitmanager.com",
                        "+55 11 98888-0001",
                        null,
                        null,
                        null,
                        null,
                        true,
                        UserStatus.ACTIVE,
                        createdAt,
                        createdAt,
                        null);
        StudentResponse inactiveStudent =
                new StudentResponse(
                        studentId2,
                        membershipId2,
                        userId2,
                        academyA.getId(),
                        "Bruno Inativo",
                        "bruno.inativo@fitmanager.com",
                        null,
                        null,
                        null,
                        null,
                        null,
                        false,
                        UserStatus.INACTIVE,
                        createdAt,
                        deactivatedAt,
                        deactivatedAt);

        AcademyScope academyAScope =
                new AcademyScope(academyA.getId(), Set.of(MembershipRole.PROFESSIONAL));
        AcademyScope academyBScope =
                new AcademyScope(academyB.getId(), Set.of(MembershipRole.PROFESSIONAL));

        when(studentService.list(eq(academyAScope), eq(StudentSearchQuery.defaults())))
                .thenReturn(
                        new StudentPageResponse(
                                List.of(activeStudent, inactiveStudent), 0, 20, 2, 1));

        mockMvc.perform(get("/api/v1/students").with(authentication(professionalAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].studentId").value(studentId1.toString()))
                .andExpect(jsonPath("$.items[0].name").value("Ana Aluna"))
                .andExpect(jsonPath("$.items[0].email").value("ana.aluna@fitmanager.com"))
                .andExpect(jsonPath("$.items[0].phone").value("+55 11 98888-0001"))
                .andExpect(jsonPath("$.items[0].active").value(true))
                .andExpect(jsonPath("$.items[0].userStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.items[1].studentId").value(studentId2.toString()))
                .andExpect(jsonPath("$.items[1].active").value(false))
                .andExpect(jsonPath("$.items[1].userStatus").value("INACTIVE"))
                .andExpect(jsonPath("$.items[1].deactivatedAt").value(deactivatedAt.toString()));

        mockMvc.perform(
                        get("/api/v1/students")
                                .param("q", "   ")
                                .with(authentication(professionalAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        StudentSearchQuery filteredQuery =
                new StudentSearchQuery("BuscarAnaSecreta", true, UserStatus.ACTIVE, 1, 5);
        when(studentService.list(eq(academyAScope), eq(filteredQuery)))
                .thenReturn(new StudentPageResponse(List.of(activeStudent), 1, 5, 6, 2));
        mockMvc.perform(
                        get("/api/v1/students")
                                .param("q", "  BuscarAnaSecreta  ")
                                .param("active", "true")
                                .param("userStatus", "ACTIVE")
                                .param("page", "1")
                                .param("size", "5")
                                .with(authentication(professionalAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(5))
                .andExpect(jsonPath("$.totalElements").value(6))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].studentId").value(studentId1.toString()));

        when(studentService.list(eq(academyBScope), eq(StudentSearchQuery.defaults())))
                .thenReturn(new StudentPageResponse(List.of(), 0, 20, 0, 0));
        mockMvc.perform(
                        get("/api/v1/students")
                                .with(authentication(multiAcademyAuth))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyB.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0))
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.totalPages").value(0));

        when(studentService.getById(
                        eq(new AcademyScope(academyA.getId(), Set.of(MembershipRole.PROFESSIONAL))),
                        eq(studentId2)))
                .thenReturn(inactiveStudent);
        mockMvc.perform(
                        get("/api/v1/students/{id}", studentId2)
                                .with(authentication(professionalAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentId").value(studentId2.toString()))
                .andExpect(jsonPath("$.name").value("Bruno Inativo"))
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.deactivatedAt").value(deactivatedAt.toString()));

        when(studentService.getById(
                        eq(new AcademyScope(academyB.getId(), Set.of(MembershipRole.PROFESSIONAL))),
                        eq(studentId1)))
                .thenReturn(activeStudent);
        mockMvc.perform(
                        get("/api/v1/students/{id}", studentId1)
                                .with(authentication(multiAcademyAuth))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyB.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentId").value(studentId1.toString()))
                .andExpect(jsonPath("$.name").value("Ana Aluna"));

        UUID missingId = UUID.randomUUID();
        when(studentService.getById(
                        eq(new AcademyScope(academyB.getId(), Set.of(MembershipRole.PROFESSIONAL))),
                        eq(missingId)))
                .thenThrow(new ResourceNotFoundException("Aluno não encontrado."));
        mockMvc.perform(
                        get("/api/v1/students/{id}", missingId)
                                .with(authentication(multiAcademyAuth))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyB.getId().toString()))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));

        String logs = output.getOut().substring(logBaseline);
        assertThat(logs)
                .doesNotContain("Ana Aluna")
                .doesNotContain("ana.aluna@fitmanager.com")
                .doesNotContain("Bruno Inativo")
                .doesNotContain("bruno.inativo@fitmanager.com")
                .doesNotContain("BuscarAnaSecreta")
                .doesNotContain("+55 11 98888-0001");
    }

    @Test
    void deactivatesAndReactivatesStudentsWithinAcademyScopeWithoutLeakingPii(
            CapturedOutput output) throws Exception {
        int logBaseline = output.getOut().length();
        Academy academyA = Academy.create("Academia A");
        Academy academyB = Academy.create("Academia B");
        Authentication professionalAuth = singleRoleAuth(academyA, MembershipRole.PROFESSIONAL);
        Authentication multiAcademyAuth = multiAcademyAuth(academyA, academyB);
        UUID professionalActorId =
                ((AuthenticatedUser) professionalAuth.getPrincipal()).getUserId();
        UUID multiActorId = ((AuthenticatedUser) multiAcademyAuth.getPrincipal()).getUserId();

        UUID studentId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        UUID membershipId = UUID.fromString("22222222-2222-2222-2222-222222222222");
        UUID userId = UUID.fromString("33333333-3333-3333-3333-333333333333");
        Instant createdAt = Instant.parse("2026-12-06T22:15:00Z");
        Instant deactivatedAt = Instant.parse("2026-12-07T15:30:00Z");

        StudentResponse deactivated =
                new StudentResponse(
                        studentId,
                        membershipId,
                        userId,
                        academyA.getId(),
                        "Lucas Desativado",
                        "lucas.desativado@fitmanager.com",
                        "+55 11 97777-0001",
                        null,
                        null,
                        null,
                        null,
                        false,
                        UserStatus.ACTIVE,
                        createdAt,
                        createdAt,
                        deactivatedAt);
        StudentResponse reactivated =
                new StudentResponse(
                        studentId,
                        membershipId,
                        userId,
                        academyB.getId(),
                        "Lucas Desativado",
                        "lucas.desativado@fitmanager.com",
                        "+55 11 97777-0001",
                        null,
                        null,
                        null,
                        null,
                        true,
                        UserStatus.ACTIVE,
                        createdAt,
                        createdAt,
                        null);

        when(studentService.deactivate(
                        new AcademyScope(academyA.getId(), Set.of(MembershipRole.PROFESSIONAL)),
                        professionalActorId,
                        studentId))
                .thenReturn(deactivated);
        mockMvc.perform(
                        patch("/api/v1/students/{id}/deactivate", studentId)
                                .with(authentication(professionalAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentId").value(studentId.toString()))
                .andExpect(jsonPath("$.membershipId").value(membershipId.toString()))
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.deactivatedAt").value(deactivatedAt.toString()));

        when(studentService.reactivate(
                        new AcademyScope(academyB.getId(), Set.of(MembershipRole.PROFESSIONAL)),
                        multiActorId,
                        studentId))
                .thenReturn(reactivated);
        mockMvc.perform(
                        patch("/api/v1/students/{id}/reactivate", studentId)
                                .with(authentication(multiAcademyAuth))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyB.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentId").value(studentId.toString()))
                .andExpect(jsonPath("$.academyId").value(academyB.getId().toString()))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.deactivatedAt").value(Matchers.nullValue()));

        UUID missingId = UUID.randomUUID();
        when(studentService.deactivate(
                        new AcademyScope(academyA.getId(), Set.of(MembershipRole.PROFESSIONAL)),
                        professionalActorId,
                        missingId))
                .thenThrow(new ResourceNotFoundException("Aluno não encontrado."));
        when(studentService.reactivate(
                        new AcademyScope(academyA.getId(), Set.of(MembershipRole.PROFESSIONAL)),
                        professionalActorId,
                        missingId))
                .thenThrow(new ResourceNotFoundException("Aluno não encontrado."));
        mockMvc.perform(
                        patch("/api/v1/students/{id}/deactivate", missingId)
                                .with(authentication(professionalAuth)))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));
        mockMvc.perform(
                        patch("/api/v1/students/{id}/reactivate", missingId)
                                .with(authentication(professionalAuth)))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));

        when(studentService.deactivate(
                        new AcademyScope(academyA.getId(), Set.of(MembershipRole.PROFESSIONAL)),
                        professionalActorId,
                        studentId))
                .thenThrow(new BusinessRuleException("Academia inativa não permite alterar alunos."));
        when(studentService.reactivate(
                        new AcademyScope(academyA.getId(), Set.of(MembershipRole.PROFESSIONAL)),
                        professionalActorId,
                        studentId))
                .thenThrow(
                        new BusinessRuleException(
                                "Conta desativada não pode ter vínculo de aluno reativado."));
        mockMvc.perform(
                        patch("/api/v1/students/{id}/deactivate", studentId)
                                .with(authentication(professionalAuth)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(422));
        mockMvc.perform(
                        patch("/api/v1/students/{id}/reactivate", studentId)
                                .with(authentication(professionalAuth)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(422));

        String logs = output.getOut().substring(logBaseline);
        assertThat(logs)
                .doesNotContain("Lucas Desativado")
                .doesNotContain("lucas.desativado@fitmanager.com")
                .doesNotContain("+55 11 97777-0001");
    }

    @Test
    void updatesAndClearsStudentTrainingGoalEnforcingValidationAndSafeLogs(
            CapturedOutput output) throws Exception {
        int logBaseline = output.getOut().length();
        Academy academyA = Academy.create("Academia A");
        Academy academyB = Academy.create("Academia B");
        Authentication professionalAuth = singleRoleAuth(academyA, MembershipRole.PROFESSIONAL);
        Authentication multiAcademyAuth = multiAcademyAuth(academyA, academyB);

        UUID studentId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        UUID membershipId = UUID.fromString("22222222-2222-2222-2222-222222222222");
        UUID userId = UUID.fromString("33333333-3333-3333-3333-333333333333");
        Instant createdAt = Instant.parse("2026-12-06T22:15:00Z");
        Instant updatedAt = Instant.parse("2026-12-07T21:40:00Z");

        AcademyScope scopeA =
                new AcademyScope(academyA.getId(), Set.of(MembershipRole.PROFESSIONAL));
        AcademyScope scopeB =
                new AcademyScope(academyB.getId(), Set.of(MembershipRole.PROFESSIONAL));
        when(studentService.updateTrainingGoal(
                        eq(scopeA),
                        eq(studentId),
                        eq(new UpdateStudentTrainingGoalCommand("Hipertrofia e condicionamento"))))
                .thenReturn(
                        trainingGoalResponse(
                                studentId,
                                membershipId,
                                userId,
                                academyA.getId(),
                                "Hipertrofia e condicionamento",
                                createdAt,
                                updatedAt));

        mockMvc.perform(
                        patch("/api/v1/students/{id}/training-goal", studentId)
                                .with(authentication(professionalAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"trainingGoal\":\"  Hipertrofia e condicionamento  \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentId").value(studentId.toString()))
                .andExpect(jsonPath("$.trainingGoal").value("Hipertrofia e condicionamento"))
                .andExpect(jsonPath("$.updatedAt").value(updatedAt.toString()));

        String exact200 = "m".repeat(Student.MAX_TRAINING_GOAL_LENGTH);
        when(studentService.updateTrainingGoal(
                        eq(scopeA), eq(studentId), eq(new UpdateStudentTrainingGoalCommand(exact200))))
                .thenReturn(
                        trainingGoalResponse(
                                studentId,
                                membershipId,
                                userId,
                                academyA.getId(),
                                exact200,
                                createdAt,
                                updatedAt));
        mockMvc.perform(
                        patch("/api/v1/students/{id}/training-goal", studentId)
                                .with(authentication(professionalAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"trainingGoal\":\"  " + exact200 + "  \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trainingGoal").value(exact200));

        when(studentService.updateTrainingGoal(
                        eq(scopeB),
                        eq(studentId),
                        eq(new UpdateStudentTrainingGoalCommand(null))))
                .thenReturn(
                        trainingGoalResponse(
                                studentId,
                                membershipId,
                                userId,
                                academyB.getId(),
                                null,
                                createdAt,
                                updatedAt));

        mockMvc.perform(
                        patch("/api/v1/students/{id}/training-goal", studentId)
                                .with(authentication(multiAcademyAuth))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyB.getId().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"trainingGoal\":\"   \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.academyId").value(academyB.getId().toString()))
                .andExpect(jsonPath("$.trainingGoal").value(Matchers.nullValue()));

        when(studentService.updateTrainingGoal(
                        eq(scopeA),
                        eq(studentId),
                        eq(new UpdateStudentTrainingGoalCommand(null))))
                .thenReturn(
                        trainingGoalResponse(
                                studentId,
                                membershipId,
                                userId,
                                academyA.getId(),
                                null,
                                createdAt,
                                updatedAt));
        mockMvc.perform(
                        patch("/api/v1/students/{id}/training-goal", studentId)
                                .with(authentication(professionalAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"trainingGoal\":null}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trainingGoal").value(Matchers.nullValue()));

        String rejectedGoalMarker = "ObjetivoSegredo201";
        MvcResult validationResult =
                mockMvc.perform(
                                patch("/api/v1/students/{id}/training-goal", studentId)
                                        .with(authentication(professionalAuth))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"trainingGoal\":\""
                                                        + rejectedGoalMarker
                                                        + "x".repeat(200)
                                                        + "\"}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(
                                content()
                                        .contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                        .andExpect(jsonPath("$.status").value(400))
                        .andExpect(jsonPath("$.errors[0].field").value("trainingGoal"))
                        .andReturn();
        assertThat(validationResult.getResponse().getContentAsString())
                .doesNotContain("rejectedValue")
                .doesNotContain(rejectedGoalMarker);

        mockMvc.perform(
                        patch("/api/v1/students/{id}/training-goal", studentId)
                                .with(authentication(professionalAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        verify(studentService, times(4)).updateTrainingGoal(any(), any(), any());
        verifyNoMoreInteractions(studentService);

        UUID missingId = UUID.randomUUID();
        when(studentService.updateTrainingGoal(
                        eq(new AcademyScope(academyA.getId(), Set.of(MembershipRole.PROFESSIONAL))),
                        eq(missingId),
                        any()))
                .thenThrow(new ResourceNotFoundException("Aluno não encontrado."));
        mockMvc.perform(
                        patch("/api/v1/students/{id}/training-goal", missingId)
                                .with(authentication(professionalAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"trainingGoal\":\"Resistência\"}"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));

        when(studentService.updateTrainingGoal(
                        eq(new AcademyScope(academyA.getId(), Set.of(MembershipRole.PROFESSIONAL))),
                        eq(studentId),
                        eq(new UpdateStudentTrainingGoalCommand("Resistência"))))
                .thenThrow(new BusinessRuleException("Vínculo de aluno inativo não pode ser editado."));
        mockMvc.perform(
                        patch("/api/v1/students/{id}/training-goal", studentId)
                                .with(authentication(professionalAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"trainingGoal\":\"Resistência\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(422));

        assertThat(new UpdateStudentTrainingGoalRequest("SegredoObjetivo").toString())
                .doesNotContain("SegredoObjetivo");

        String logs = output.getOut().substring(logBaseline);
        assertThat(logs)
                .doesNotContain("Lucas Objetivo")
                .doesNotContain("lucas.objetivo@fitmanager.com")
                .doesNotContain("+55 11 97777-2222")
                .doesNotContain("Hipertrofia e condicionamento")
                .doesNotContain(exact200)
                .doesNotContain(rejectedGoalMarker)
                .doesNotContain("Resistência");
    }

    @Test
    void updatesAndClearsStudentTrainingContextEnforcingValidationAndSafeLogs(
            CapturedOutput output) throws Exception {
        int logBaseline = output.getOut().length();
        Academy academyA = Academy.create("Academia A");
        Academy academyB = Academy.create("Academia B");
        Authentication professionalAuth = singleRoleAuth(academyA, MembershipRole.PROFESSIONAL);
        Authentication multiAcademyAuth = multiAcademyAuth(academyA, academyB);

        UUID studentId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        UUID membershipId = UUID.fromString("22222222-2222-2222-2222-222222222222");
        UUID userId = UUID.fromString("33333333-3333-3333-3333-333333333333");
        Instant createdAt = Instant.parse("2026-12-06T22:15:00Z");
        Instant updatedAt = Instant.parse("2026-12-08T11:50:00Z");

        AcademyScope scopeA =
                new AcademyScope(academyA.getId(), Set.of(MembershipRole.PROFESSIONAL));
        AcademyScope scopeB =
                new AcademyScope(academyB.getId(), Set.of(MembershipRole.PROFESSIONAL));
        when(studentService.updateTrainingContext(
                        eq(scopeA),
                        eq(studentId),
                        eq(
                                new UpdateStudentTrainingContextCommand(
                                        ExperienceLevel.INTERMEDIATE,
                                        "Seg/Qua/Sex 18h",
                                        "Cirurgia antiga no ombro"))))
                .thenReturn(
                        trainingContextResponse(
                                studentId,
                                membershipId,
                                userId,
                                academyA.getId(),
                                "Hipertrofia",
                                ExperienceLevel.INTERMEDIATE,
                                "Seg/Qua/Sex 18h",
                                "Cirurgia antiga no ombro",
                                createdAt,
                                updatedAt));

        mockMvc.perform(
                        patch("/api/v1/students/{id}/training-context", studentId)
                                .with(authentication(professionalAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "experienceLevel": "INTERMEDIATE",
                                          "availability": "  Seg/Qua/Sex 18h  ",
                                          "observations": "  Cirurgia antiga no ombro  "
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentId").value(studentId.toString()))
                .andExpect(jsonPath("$.trainingGoal").value("Hipertrofia"))
                .andExpect(jsonPath("$.experienceLevel").value("INTERMEDIATE"))
                .andExpect(jsonPath("$.availability").value("Seg/Qua/Sex 18h"))
                .andExpect(jsonPath("$.observations").value("Cirurgia antiga no ombro"))
                .andExpect(jsonPath("$.updatedAt").value(updatedAt.toString()));

        String exact200 = "d".repeat(Student.MAX_AVAILABILITY_LENGTH);
        String exact1000 = "n".repeat(Student.MAX_OBSERVATIONS_LENGTH);
        when(studentService.updateTrainingContext(
                        eq(scopeA),
                        eq(studentId),
                        eq(
                                new UpdateStudentTrainingContextCommand(
                                        ExperienceLevel.ADVANCED, exact200, exact1000))))
                .thenReturn(
                        trainingContextResponse(
                                studentId,
                                membershipId,
                                userId,
                                academyA.getId(),
                                "Hipertrofia",
                                ExperienceLevel.ADVANCED,
                                exact200,
                                exact1000,
                                createdAt,
                                updatedAt));
        mockMvc.perform(
                        patch("/api/v1/students/{id}/training-context", studentId)
                                .with(authentication(professionalAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"experienceLevel\":\"ADVANCED\",\"availability\":\"  "
                                                + exact200
                                                + "  \",\"observations\":\"  "
                                                + exact1000
                                                + "  \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.experienceLevel").value("ADVANCED"))
                .andExpect(jsonPath("$.availability").value(exact200))
                .andExpect(jsonPath("$.observations").value(exact1000));

        when(studentService.updateTrainingContext(
                        eq(scopeB),
                        eq(studentId),
                        eq(new UpdateStudentTrainingContextCommand(null, null, null))))
                .thenReturn(
                        trainingContextResponse(
                                studentId,
                                membershipId,
                                userId,
                                academyB.getId(),
                                null,
                                null,
                                null,
                                null,
                                createdAt,
                                updatedAt));
        mockMvc.perform(
                        patch("/api/v1/students/{id}/training-context", studentId)
                                .with(authentication(multiAcademyAuth))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyB.getId().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"experienceLevel\":null,\"availability\":\"   \","
                                                + "\"observations\":\"   \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.academyId").value(academyB.getId().toString()))
                .andExpect(jsonPath("$.experienceLevel").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.availability").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.observations").value(Matchers.nullValue()));

        when(studentService.updateTrainingContext(
                        eq(scopeA),
                        eq(studentId),
                        eq(new UpdateStudentTrainingContextCommand(null, null, null))))
                .thenReturn(
                        trainingContextResponse(
                                studentId,
                                membershipId,
                                userId,
                                academyA.getId(),
                                "Hipertrofia",
                                null,
                                null,
                                null,
                                createdAt,
                                updatedAt));
        mockMvc.perform(
                        patch("/api/v1/students/{id}/training-context", studentId)
                                .with(authentication(professionalAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.experienceLevel").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.availability").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.observations").value(Matchers.nullValue()));

        String rejectedAvailabilityMarker = "DispSegredo201";
        String rejectedObservationsMarker = "ObsSegredo1001";
        MvcResult validationResult =
                mockMvc.perform(
                                patch("/api/v1/students/{id}/training-context", studentId)
                                        .with(authentication(professionalAuth))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"availability\":\""
                                                        + rejectedAvailabilityMarker
                                                        + "x".repeat(200)
                                                        + "\",\"observations\":\""
                                                        + rejectedObservationsMarker
                                                        + "y".repeat(1000)
                                                        + "\"}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(
                                content()
                                        .contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                        .andExpect(jsonPath("$.status").value(400))
                        .andExpect(jsonPath("$.errors.length()").value(2))
                        .andExpect(jsonPath("$.errors[0].field").value("availability"))
                        .andExpect(jsonPath("$.errors[1].field").value("observations"))
                        .andReturn();
        assertThat(validationResult.getResponse().getContentAsString())
                .doesNotContain("rejectedValue")
                .doesNotContain(rejectedAvailabilityMarker)
                .doesNotContain(rejectedObservationsMarker);

        MvcResult invalidEnumResult =
                mockMvc.perform(
                                patch("/api/v1/students/{id}/training-context", studentId)
                                        .with(authentication(professionalAuth))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"experienceLevel\":\"INVALID_ENUM_MARKER\"}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(
                                content()
                                        .contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                        .andReturn();
        assertThat(invalidEnumResult.getResponse().getContentAsString())
                .doesNotContain("INVALID_ENUM_MARKER");

        mockMvc.perform(
                        patch("/api/v1/students/{id}/training-context", studentId)
                                .with(authentication(professionalAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        verify(studentService, times(4)).updateTrainingContext(any(), any(), any());
        verifyNoMoreInteractions(studentService);

        UUID missingId = UUID.randomUUID();
        when(studentService.updateTrainingContext(
                        eq(scopeA),
                        eq(missingId),
                        eq(new UpdateStudentTrainingContextCommand(ExperienceLevel.BEGINNER, null, null))))
                .thenThrow(new ResourceNotFoundException("Aluno não encontrado."));
        mockMvc.perform(
                        patch("/api/v1/students/{id}/training-context", missingId)
                                .with(authentication(professionalAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"experienceLevel\":\"BEGINNER\"}"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));

        when(studentService.updateTrainingContext(
                        eq(scopeA),
                        eq(studentId),
                        eq(new UpdateStudentTrainingContextCommand(ExperienceLevel.BEGINNER, null, null))))
                .thenThrow(new BusinessRuleException("Vínculo de aluno inativo não pode ser editado."));
        mockMvc.perform(
                        patch("/api/v1/students/{id}/training-context", studentId)
                                .with(authentication(professionalAuth))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"experienceLevel\":\"BEGINNER\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(422));

        assertThat(
                        new UpdateStudentTrainingContextRequest(
                                        ExperienceLevel.INTERMEDIATE, "SegredoDisp", "SegredoObs")
                                .toString())
                .doesNotContain("INTERMEDIATE")
                .doesNotContain("SegredoDisp")
                .doesNotContain("SegredoObs");

        String logs = output.getOut().substring(logBaseline);
        assertThat(logs)
                .doesNotContain("Lucas Contexto")
                .doesNotContain("lucas.contexto@fitmanager.com")
                .doesNotContain("+55 11 97777-3333")
                .doesNotContain("Seg/Qua/Sex 18h")
                .doesNotContain("Cirurgia antiga no ombro")
                .doesNotContain(exact200)
                .doesNotContain(exact1000)
                .doesNotContain(rejectedAvailabilityMarker)
                .doesNotContain(rejectedObservationsMarker)
                .doesNotContain("INVALID_ENUM_MARKER");
    }

    @Test
    void returnsConsolidatedStudentProfileWithinAcademyScopeWithoutLeakingPii(
            CapturedOutput output) throws Exception {
        int logBaseline = output.getOut().length();
        Academy academyA = Academy.create("Academia Matriz");
        Academy academyB = Academy.create("Academia Filial");
        Authentication professionalAuth = singleRoleAuth(academyA, MembershipRole.PROFESSIONAL);
        Authentication multiAcademyAuth = multiAcademyAuth(academyA, academyB);

        UUID studentId1 = UUID.fromString("11111111-1111-1111-1111-111111111111");
        UUID membershipId1 = UUID.fromString("22222222-2222-2222-2222-222222222222");
        UUID userId1 = UUID.fromString("33333333-3333-3333-3333-333333333333");
        UUID studentId2 = UUID.fromString("44444444-4444-4444-4444-444444444444");
        UUID membershipId2 = UUID.fromString("55555555-5555-5555-5555-555555555555");
        UUID userId2 = UUID.fromString("66666666-6666-6666-6666-666666666666");
        Instant createdAt = Instant.parse("2026-12-06T22:15:00Z");
        Instant updatedAt = Instant.parse("2026-12-08T10:30:00Z");
        Instant deactivatedAt = Instant.parse("2026-12-08T11:00:00Z");
        Instant generatedAt = Instant.parse("2026-12-08T12:25:00Z");

        AcademyScope scopeA =
                new AcademyScope(academyA.getId(), Set.of(MembershipRole.PROFESSIONAL));
        AcademyScope scopeB =
                new AcademyScope(academyB.getId(), Set.of(MembershipRole.PROFESSIONAL));

        StudentProfileResponse activeProfile =
                new StudentProfileResponse(
                        studentId1,
                        membershipId1,
                        userId1,
                        new StudentProfileResponse.AcademySummary(
                                academyA.getId(), "Academia Matriz", true),
                        new StudentProfileResponse.RegistrationDetails(
                                "Ana Perfil",
                                "ana.perfil@fitmanager.com",
                                "+55 11 98888-1234",
                                createdAt,
                                updatedAt),
                        new StudentProfileResponse.MembershipDetails(
                                true, UserStatus.ACTIVE, createdAt, updatedAt, null),
                        new StudentProfileResponse.TrainingProfile(
                                "Hipertrofia",
                                ExperienceLevel.INTERMEDIATE,
                                "Seg/Qua/Sex 18h",
                                "Condromalácia leve"),
                        generatedAt);
        when(studentService.getProfile(eq(scopeA), eq(studentId1))).thenReturn(activeProfile);

        mockMvc.perform(
                        get("/api/v1/students/{id}/profile", studentId1)
                                .with(authentication(professionalAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentId").value(studentId1.toString()))
                .andExpect(jsonPath("$.membershipId").value(membershipId1.toString()))
                .andExpect(jsonPath("$.userId").value(userId1.toString()))
                .andExpect(jsonPath("$.academy.academyId").value(academyA.getId().toString()))
                .andExpect(jsonPath("$.academy.name").value("Academia Matriz"))
                .andExpect(jsonPath("$.academy.active").value(true))
                .andExpect(jsonPath("$.registration.name").value("Ana Perfil"))
                .andExpect(jsonPath("$.registration.email").value("ana.perfil@fitmanager.com"))
                .andExpect(jsonPath("$.registration.phone").value("+55 11 98888-1234"))
                .andExpect(jsonPath("$.registration.createdAt").value(createdAt.toString()))
                .andExpect(jsonPath("$.registration.updatedAt").value(updatedAt.toString()))
                .andExpect(jsonPath("$.membership.active").value(true))
                .andExpect(jsonPath("$.membership.userStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.membership.linkedAt").value(createdAt.toString()))
                .andExpect(jsonPath("$.membership.updatedAt").value(updatedAt.toString()))
                .andExpect(jsonPath("$.membership.deactivatedAt").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.trainingProfile.trainingGoal").value("Hipertrofia"))
                .andExpect(jsonPath("$.trainingProfile.experienceLevel").value("INTERMEDIATE"))
                .andExpect(jsonPath("$.trainingProfile.availability").value("Seg/Qua/Sex 18h"))
                .andExpect(
                        jsonPath("$.trainingProfile.observations").value("Condromalácia leve"))
                .andExpect(jsonPath("$.generatedAt").value(generatedAt.toString()));

        StudentProfileResponse inactiveProfile =
                new StudentProfileResponse(
                        studentId2,
                        membershipId2,
                        userId2,
                        new StudentProfileResponse.AcademySummary(
                                academyB.getId(), "Academia Filial", true),
                        new StudentProfileResponse.RegistrationDetails(
                                "Bruno Histórico",
                                "bruno.hist@fitmanager.com",
                                null,
                                createdAt,
                                deactivatedAt),
                        new StudentProfileResponse.MembershipDetails(
                                false,
                                UserStatus.INACTIVE,
                                createdAt,
                                deactivatedAt,
                                deactivatedAt),
                        new StudentProfileResponse.TrainingProfile(null, null, null, null),
                        generatedAt);
        when(studentService.getProfile(eq(scopeB), eq(studentId2))).thenReturn(inactiveProfile);

        mockMvc.perform(
                        get("/api/v1/students/{id}/profile", studentId2)
                                .with(authentication(multiAcademyAuth))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyB.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.academy.academyId").value(academyB.getId().toString()))
                .andExpect(jsonPath("$.registration.phone").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.membership.active").value(false))
                .andExpect(jsonPath("$.membership.userStatus").value("INACTIVE"))
                .andExpect(jsonPath("$.membership.deactivatedAt").value(deactivatedAt.toString()))
                .andExpect(jsonPath("$.trainingProfile.trainingGoal").value(Matchers.nullValue()))
                .andExpect(
                        jsonPath("$.trainingProfile.experienceLevel").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.trainingProfile.availability").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.trainingProfile.observations").value(Matchers.nullValue()));

        UUID missingId = UUID.randomUUID();
        when(studentService.getProfile(eq(scopeB), eq(missingId)))
                .thenThrow(new ResourceNotFoundException("Aluno não encontrado."));
        mockMvc.perform(
                        get("/api/v1/students/{id}/profile", missingId)
                                .with(authentication(multiAcademyAuth))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyB.getId().toString()))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));

        String logs = output.getOut().substring(logBaseline);
        assertThat(logs)
                .doesNotContain("Ana Perfil")
                .doesNotContain("ana.perfil@fitmanager.com")
                .doesNotContain("+55 11 98888-1234")
                .doesNotContain("Hipertrofia")
                .doesNotContain("Seg/Qua/Sex 18h")
                .doesNotContain("Condromalácia leve")
                .doesNotContain("Bruno Histórico")
                .doesNotContain("bruno.hist@fitmanager.com");
    }

    @Test
    void returnsOwnStudentBasicDataExcludingObservationsAndProtectingLogs(
            CapturedOutput output) throws Exception {
        int logBaseline = output.getOut().length();
        Academy academyA = Academy.create("Academia Matriz");
        Academy academyB = Academy.create("Academia Filial");
        Authentication studentAuth = singleRoleAuth(academyA, MembershipRole.STUDENT);
        Authentication dualSameAcademyAuth = dualSameAcademyAuth(academyA);
        Authentication multiAcademyAuth = multiAcademyAuth(academyA, academyB);

        UUID studentActorId = ((AuthenticatedUser) studentAuth.getPrincipal()).getUserId();
        UUID dualActorId = ((AuthenticatedUser) dualSameAcademyAuth.getPrincipal()).getUserId();
        UUID multiActorId = ((AuthenticatedUser) multiAcademyAuth.getPrincipal()).getUserId();

        UUID studentId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        UUID membershipId = UUID.fromString("22222222-2222-2222-2222-222222222222");
        Instant createdAt = Instant.parse("2026-12-06T22:15:00Z");
        Instant updatedAt = Instant.parse("2026-12-08T10:30:00Z");
        Instant generatedAt = Instant.parse("2026-12-08T13:30:00Z");

        AcademyScope studentScopeA =
                new AcademyScope(academyA.getId(), Set.of(MembershipRole.STUDENT));
        AcademyScope dualScopeA =
                new AcademyScope(
                        academyA.getId(),
                        Set.of(MembershipRole.PROFESSIONAL, MembershipRole.STUDENT));

        StudentSelfResponse selfResponse =
                new StudentSelfResponse(
                        studentId,
                        membershipId,
                        studentActorId,
                        new StudentProfileResponse.AcademySummary(
                                academyA.getId(), "Academia Matriz", true),
                        new StudentProfileResponse.RegistrationDetails(
                                "Ana AutoConsulta",
                                "ana.self@fitmanager.com",
                                "+55 11 98888-5555",
                                createdAt,
                                updatedAt),
                        new StudentProfileResponse.MembershipDetails(
                                true, UserStatus.ACTIVE, createdAt, updatedAt, null),
                        "Resistência",
                        ExperienceLevel.BEGINNER,
                        "Manhãs",
                        generatedAt);
        when(studentService.getOwnProfile(eq(studentActorId), eq(studentScopeA)))
                .thenReturn(selfResponse);

        mockMvc.perform(get("/api/v1/students/me").with(authentication(studentAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentId").value(studentId.toString()))
                .andExpect(jsonPath("$.membershipId").value(membershipId.toString()))
                .andExpect(jsonPath("$.userId").value(studentActorId.toString()))
                .andExpect(jsonPath("$.academy.academyId").value(academyA.getId().toString()))
                .andExpect(jsonPath("$.academy.name").value("Academia Matriz"))
                .andExpect(jsonPath("$.academy.active").value(true))
                .andExpect(jsonPath("$.registration.name").value("Ana AutoConsulta"))
                .andExpect(jsonPath("$.registration.email").value("ana.self@fitmanager.com"))
                .andExpect(jsonPath("$.registration.phone").value("+55 11 98888-5555"))
                .andExpect(jsonPath("$.membership.active").value(true))
                .andExpect(jsonPath("$.membership.userStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.trainingGoal").value("Resistência"))
                .andExpect(jsonPath("$.experienceLevel").value("BEGINNER"))
                .andExpect(jsonPath("$.availability").value("Manhãs"))
                .andExpect(jsonPath("$.observations").doesNotExist())
                .andExpect(jsonPath("$.trainingProfile").doesNotExist())
                .andExpect(jsonPath("$.generatedAt").value(generatedAt.toString()));

        when(studentService.getOwnProfile(eq(dualActorId), eq(dualScopeA)))
                .thenReturn(
                        new StudentSelfResponse(
                                studentId,
                                membershipId,
                                dualActorId,
                                selfResponse.academy(),
                                selfResponse.registration(),
                                selfResponse.membership(),
                                null,
                                null,
                                null,
                                generatedAt));
        mockMvc.perform(get("/api/v1/students/me").with(authentication(dualSameAcademyAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(dualActorId.toString()))
                .andExpect(jsonPath("$.trainingGoal").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.observations").doesNotExist());

        when(studentService.getOwnProfile(eq(multiActorId), eq(studentScopeA)))
                .thenReturn(
                        new StudentSelfResponse(
                                studentId,
                                membershipId,
                                multiActorId,
                                selfResponse.academy(),
                                selfResponse.registration(),
                                selfResponse.membership(),
                                "Condicionamento",
                                ExperienceLevel.INTERMEDIATE,
                                "Noites",
                                generatedAt));
        mockMvc.perform(
                        get("/api/v1/students/me")
                                .with(authentication(multiAcademyAuth))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyA.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(multiActorId.toString()))
                .andExpect(jsonPath("$.trainingGoal").value("Condicionamento"))
                .andExpect(jsonPath("$.observations").doesNotExist());

        when(studentService.getOwnProfile(eq(studentActorId), eq(studentScopeA)))
                .thenThrow(new ResourceNotFoundException("Aluno não encontrado."));
        mockMvc.perform(get("/api/v1/students/me").with(authentication(studentAuth)))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));

        String logs = output.getOut().substring(logBaseline);
        assertThat(logs)
                .doesNotContain("Ana AutoConsulta")
                .doesNotContain("ana.self@fitmanager.com")
                .doesNotContain("+55 11 98888-5555")
                .doesNotContain("Resistência")
                .doesNotContain("Condicionamento")
                .doesNotContain("Manhãs")
                .doesNotContain("Noites");
    }

    private static MockHttpServletRequestBuilder patchStudentRequest(
            String action, String studentId, String jsonBody) {
        MockHttpServletRequestBuilder builder =
                patch("/api/v1/students/{id}/" + action, studentId);
        if (jsonBody != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(jsonBody);
        }
        return builder;
    }

    private static StudentResponse trainingGoalResponse(
            UUID studentId,
            UUID membershipId,
            UUID userId,
            UUID academyId,
            String trainingGoal,
            Instant createdAt,
            Instant updatedAt) {
        return activeTrainingStudentResponse(
                studentId,
                membershipId,
                userId,
                academyId,
                "Lucas Objetivo",
                "lucas.objetivo@fitmanager.com",
                "+55 11 97777-2222",
                trainingGoal,
                null,
                null,
                null,
                createdAt,
                updatedAt);
    }

    private static StudentResponse trainingContextResponse(
            UUID studentId,
            UUID membershipId,
            UUID userId,
            UUID academyId,
            String trainingGoal,
            ExperienceLevel experienceLevel,
            String availability,
            String observations,
            Instant createdAt,
            Instant updatedAt) {
        return activeTrainingStudentResponse(
                studentId,
                membershipId,
                userId,
                academyId,
                "Lucas Contexto",
                "lucas.contexto@fitmanager.com",
                "+55 11 97777-3333",
                trainingGoal,
                experienceLevel,
                availability,
                observations,
                createdAt,
                updatedAt);
    }

    private static StudentResponse activeTrainingStudentResponse(
            UUID studentId,
            UUID membershipId,
            UUID userId,
            UUID academyId,
            String name,
            String email,
            String phone,
            String trainingGoal,
            ExperienceLevel experienceLevel,
            String availability,
            String observations,
            Instant createdAt,
            Instant updatedAt) {
        return new StudentResponse(
                studentId,
                membershipId,
                userId,
                academyId,
                name,
                email,
                phone,
                trainingGoal,
                experienceLevel,
                availability,
                observations,
                true,
                UserStatus.ACTIVE,
                createdAt,
                updatedAt,
                null);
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

    private static Authentication singleRoleAuth(Academy academy, MembershipRole role) {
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

    private static Authentication dualSameAcademyAuth(Academy academy) {
        User user =
                User.createActive(
                        "Duplo Papel",
                        "duplo@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        AuthenticatedUser principal =
                AuthenticatedUser.from(
                        user,
                        List.of(
                                UserAcademyMembership.grant(
                                        user, academy, MembershipRole.PROFESSIONAL),
                                UserAcademyMembership.grant(user, academy, MembershipRole.STUDENT)));
        return UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities());
    }
}
