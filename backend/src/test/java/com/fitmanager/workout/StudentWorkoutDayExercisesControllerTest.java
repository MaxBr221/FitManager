package com.fitmanager.workout;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitmanager.academy.Academy;
import com.fitmanager.common.exception.GlobalExceptionHandler;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.exercise.Equipment;
import com.fitmanager.exercise.ExerciseOrigin;
import com.fitmanager.exercise.MuscleGroup;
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
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.hamcrest.Matchers;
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
        controllers = StudentWorkoutDayExercisesController.class)
@Import({
    GlobalExceptionHandler.class,
    SecurityConfig.class,
    SecurityWebConfig.class,
    SecurityAuthorizationService.class,
    StudentWorkoutDayExercisesController.class
})
class StudentWorkoutDayExercisesControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private PrescribedExerciseService prescribedExerciseService;
    @MockitoBean private JwtDecoder jwtDecoder;
    @MockitoBean private JwtToAuthenticatedUserConverter jwtToAuthenticatedUserConverter;

    @Test
    void enforcesStudentRoleAndReturnsOrderedPrescribedExercisesOrUniformNotFound()
            throws Exception {
        Academy academy = Academy.create("Academia Alpha");
        User studentUser =
                User.createActive(
                        "Ana", "ana@fit.com", TestPasswordHashes.VALID_BCRYPT_HASH, false);
        User profUser =
                User.createActive(
                        "Carlos", "carlos@fit.com", TestPasswordHashes.VALID_BCRYPT_HASH, false);
        User adminUser =
                User.createActive(
                        "Admin", "admin@fit.com", TestPasswordHashes.VALID_BCRYPT_HASH, true);

        Authentication studentAuth = auth(studentUser, academy, MembershipRole.STUDENT);
        Authentication profAuth = auth(profUser, academy, MembershipRole.PROFESSIONAL);
        Authentication adminAuth =
                UsernamePasswordAuthenticationToken.authenticated(
                        AuthenticatedUser.from(adminUser, List.of()),
                        null,
                        AuthenticatedUser.from(adminUser, List.of()).getAuthorities());

        UUID dayId = UUID.fromString("40000000-0000-4000-8000-000000000040");
        UUID missingDayId = UUID.fromString("50000000-0000-4000-8000-000000000050");
        String path = "/api/v1/students/me/workout-plan/days/{workoutDayId}/exercises";

        mockMvc.perform(get(path, dayId)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(path, dayId).with(authentication(profAuth)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(path, dayId).with(authentication(adminAuth)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(path, "invalid-uuid").with(authentication(studentAuth)))
                .andExpect(status().isBadRequest());

        AcademyScope studentScope = new AcademyScope(academy.getId(), Set.of(MembershipRole.STUDENT));
        Instant now = Instant.parse("2026-12-22T12:00:00Z");
        UUID itemId = UUID.fromString("60000000-0000-4000-8000-000000000060");
        UUID exerciseId = UUID.fromString("70000000-0000-4000-8000-000000000070");
        PrescribedExerciseResponse response =
                new PrescribedExerciseResponse(
                        itemId,
                        dayId,
                        exerciseId,
                        new PrescribedExerciseResponse.ExerciseSummary(
                                exerciseId,
                                "Supino Reto",
                                MuscleGroup.CHEST,
                                Equipment.BARBELL,
                                null,
                                ExerciseOrigin.GLOBAL,
                                true),
                        1,
                        4,
                        "8-10",
                        new BigDecimal("60.00"),
                        90,
                        "Descida controlada",
                        now,
                        now);

        when(prescribedExerciseService.listOwnCurrentDayExercises(
                        studentScope, studentUser.getId(), dayId))
                .thenReturn(List.of(response));
        mockMvc.perform(get(path, dayId).with(authentication(studentAuth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", Matchers.hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(itemId.toString()))
                .andExpect(jsonPath("$[0].exercise.name").value("Supino Reto"))
                .andExpect(jsonPath("$[0].sets").value(4))
                .andExpect(jsonPath("$[0].reps").value("8-10"))
                .andExpect(jsonPath("$[0].suggestedLoadKg").value(60.00))
                .andExpect(jsonPath("$[0].restSeconds").value(90))
                .andExpect(jsonPath("$[0].notes").value("Descida controlada"))
                .andExpect(jsonPath("$[0].academyId").doesNotExist());

        when(prescribedExerciseService.listOwnCurrentDayExercises(
                        studentScope, studentUser.getId(), missingDayId))
                .thenThrow(new ResourceNotFoundException("Divisão de treino não encontrada."));
        mockMvc.perform(get(path, missingDayId).with(authentication(studentAuth)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Divisão de treino não encontrada."));
    }

    private static Authentication auth(User user, Academy academy, MembershipRole role) {
        AuthenticatedUser principal =
                AuthenticatedUser.from(
                        user, List.of(UserAcademyMembership.grant(user, academy, role)));
        return UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities());
    }
}
