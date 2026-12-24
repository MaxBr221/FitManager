package com.fitmanager.assessment;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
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
        controllers = AssessmentController.class)
@Import({
    GlobalExceptionHandler.class,
    SecurityConfig.class,
    SecurityWebConfig.class,
    SecurityAuthorizationService.class,
    AssessmentController.class
})
class AssessmentControllerTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-23T22:00:00Z");

    @Autowired private MockMvc mockMvc;
    @MockitoBean private AssessmentService assessmentService;
    @MockitoBean private JwtDecoder jwtDecoder;
    @MockitoBean private JwtToAuthenticatedUserConverter jwtToAuthenticatedUserConverter;

    @Test
    void createsReadsAndUpdatesAssessmentBiometricsForProfessionalWithoutExposingAcademyId()
            throws Exception {
        Academy academy = Academy.create("Academia Alfa");
        AuthFixture prof = academyAuth(academy, MembershipRole.PROFESSIONAL);
        AcademyScope scope = new AcademyScope(academy.getId(), Set.of(MembershipRole.PROFESSIONAL));
        UUID studentId = UUID.randomUUID();
        UUID assessmentId = UUID.randomUUID();

        AssessmentResponse created =
                new AssessmentResponse(
                        assessmentId,
                        studentId,
                        prof.userId(),
                        LocalDate.of(2026, 12, 23),
                        new BigDecimal("78.50"),
                        new BigDecimal("176.00"),
                        new BigDecimal("15.20"),
                        BodyMeasurementsResponse.from(BodyMeasurements.empty()),
                        null,
                        FIXED_NOW,
                        FIXED_NOW);

        when(assessmentService.create(
                        eq(scope),
                        eq(prof.userId()),
                        eq(studentId),
                        any(CreateAssessmentCommand.class)))
                .thenReturn(created);
        when(assessmentService.getById(scope, assessmentId)).thenReturn(created);
        when(assessmentService.updateBiometrics(
                        eq(scope), eq(assessmentId), any(UpdateAssessmentBiometricsCommand.class)))
                .thenReturn(
                        new AssessmentResponse(
                                assessmentId,
                                studentId,
                                prof.userId(),
                                LocalDate.of(2026, 12, 23),
                                new BigDecimal("77.90"),
                                null,
                                new BigDecimal("14.80"),
                                BodyMeasurementsResponse.from(BodyMeasurements.empty()),
                                null,
                                FIXED_NOW,
                                FIXED_NOW.plusSeconds(60)));

        mockMvc.perform(
                        post("/api/v1/students/{studentId}/assessments", studentId)
                                .with(authentication(prof.auth()))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "assessedOn": "2026-12-23",
                                          "weightKg": 78.5,
                                          "heightCm": 176,
                                          "bodyFatPercent": 15.2
                                        }
                                        """))
                .andExpect(status().isCreated())
                .andExpect(
                        header().string(
                                        "Location",
                                        "http://localhost/api/v1/assessments/" + assessmentId))
                .andExpect(jsonPath("$.id").value(assessmentId.toString()))
                .andExpect(jsonPath("$.studentId").value(studentId.toString()))
                .andExpect(jsonPath("$.weightKg").value(78.5))
                .andExpect(jsonPath("$.heightCm").value(176.0))
                .andExpect(jsonPath("$.bodyFatPercent").value(15.2))
                .andExpect(jsonPath("$.academyId").doesNotExist());

        mockMvc.perform(
                        get("/api/v1/assessments/{assessmentId}", assessmentId)
                                .with(authentication(prof.auth())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(assessmentId.toString()))
                .andExpect(jsonPath("$.academyId").doesNotExist());

        mockMvc.perform(
                        patch("/api/v1/assessments/{assessmentId}/biometrics", assessmentId)
                                .with(authentication(prof.auth()))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "weightKg": 77.9,
                                          "heightCm": null,
                                          "bodyFatPercent": 14.8
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.weightKg").value(77.9))
                .andExpect(jsonPath("$.heightCm").doesNotExist())
                .andExpect(jsonPath("$.bodyFatPercent").value(14.8));
    }

    @Test
    void enforcesAuthenticationRolesValidationAnd404ProblemDetail() throws Exception {
        Academy academy = Academy.create("Academia Alfa");
        AuthFixture prof = academyAuth(academy, MembershipRole.PROFESSIONAL);
        AuthFixture student = academyAuth(academy, MembershipRole.STUDENT);
        AcademyScope scope = new AcademyScope(academy.getId(), Set.of(MembershipRole.PROFESSIONAL));
        UUID studentId = UUID.randomUUID();
        UUID assessmentId = UUID.randomUUID();

        // Anônimo -> 401
        mockMvc.perform(
                        post("/api/v1/students/{studentId}/assessments", studentId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isUnauthorized());

        // Aluno -> 403
        mockMvc.perform(
                        post("/api/v1/students/{studentId}/assessments", studentId)
                                .with(authentication(student.auth()))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isForbidden());

        // Admin da Plataforma -> 403 (ADR-0001)
        mockMvc.perform(
                        get("/api/v1/assessments/{assessmentId}", assessmentId)
                                .with(authentication(platformAdminAuth())))
                .andExpect(status().isForbidden());

        // Bean Validation -> 400 sem acionar service
        mockMvc.perform(
                        post("/api/v1/students/{studentId}/assessments", studentId)
                                .with(authentication(prof.auth()))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "weightKg": 0,
                                          "heightCm": 350,
                                          "bodyFatPercent": 12.125
                                        }
                                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(assessmentService);

        when(assessmentService.getById(scope, assessmentId))
                .thenThrow(new ResourceNotFoundException("Avaliação física não encontrada."));
        mockMvc.perform(
                        get("/api/v1/assessments/{assessmentId}", assessmentId)
                                .with(authentication(prof.auth())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Avaliação física não encontrada."));

        // 401 em GET e PATCH sem autenticação
        mockMvc.perform(get("/api/v1/assessments/{assessmentId}", assessmentId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        patch("/api/v1/assessments/{assessmentId}/biometrics", assessmentId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isUnauthorized());

        // 403 para aluno em PATCH
        mockMvc.perform(
                        patch("/api/v1/assessments/{assessmentId}/biometrics", assessmentId)
                                .with(authentication(student.auth()))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isForbidden());

        // 400 Bean Validation em PATCH
        mockMvc.perform(
                        patch("/api/v1/assessments/{assessmentId}/biometrics", assessmentId)
                                .with(authentication(prof.auth()))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"weightKg\": 500.01}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        // 404 em PATCH e POST
        when(assessmentService.updateBiometrics(
                        eq(scope), eq(assessmentId), any(UpdateAssessmentBiometricsCommand.class)))
                .thenThrow(new ResourceNotFoundException("Avaliação física não encontrada."));
        mockMvc.perform(
                        patch("/api/v1/assessments/{assessmentId}/biometrics", assessmentId)
                                .with(authentication(prof.auth()))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"weightKg\": 70}"))
                .andExpect(status().isNotFound());

        when(assessmentService.create(
                        eq(scope),
                        eq(prof.userId()),
                        eq(studentId),
                        any(CreateAssessmentCommand.class)))
                .thenThrow(new ResourceNotFoundException("Aluno não encontrado."));
        mockMvc.perform(
                        post("/api/v1/students/{studentId}/assessments", studentId)
                                .with(authentication(prof.auth()))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isNotFound());

        // Multi-academia: sem X-Academy-Id -> 422, academia não autorizada -> 403
        Academy second = Academy.create("Academia Beta");
        AuthFixture multi = multiAcademyAuth(academy, second);
        mockMvc.perform(
                        get("/api/v1/assessments/{assessmentId}", assessmentId)
                                .with(authentication(multi.auth())))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        get("/api/v1/assessments/{assessmentId}", assessmentId)
                                .with(authentication(multi.auth()))
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        UUID.randomUUID()))
                .andExpect(status().isForbidden());
    }

    private static AuthFixture multiAcademyAuth(Academy first, Academy second) {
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
                                        user, first, MembershipRole.PROFESSIONAL),
                                UserAcademyMembership.grant(
                                        user, second, MembershipRole.PROFESSIONAL)));
        Authentication auth =
                UsernamePasswordAuthenticationToken.authenticated(
                        principal, null, principal.getAuthorities());
        return new AuthFixture(user.getId(), auth);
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
