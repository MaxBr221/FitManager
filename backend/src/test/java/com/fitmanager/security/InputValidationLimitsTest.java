package com.fitmanager.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.fitmanager.identity.ActivateAccessRequest;
import com.fitmanager.identity.ChangePasswordRequest;
import com.fitmanager.identity.ConfirmPasswordResetRequest;
import com.fitmanager.identity.LoginRequest;
import com.fitmanager.workout.ReorderPrescribedExercisesRequest;
import com.fitmanager.workout.ReorderWorkoutDaysRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Valid;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.type.classreading.CachingMetadataReaderFactory;
import org.springframework.core.type.classreading.MetadataReader;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Valida limites máximos nos payloads de entrada e exige {@code @Valid} em todo {@code
 * @RequestBody} dos controllers de produção (SEG-03).
 */
@Tag("unit")
class InputValidationLimitsTest {

    private static final ValidatorFactory VALIDATOR_FACTORY =
            Validation.buildDefaultValidatorFactory();
    private final Validator validator = VALIDATOR_FACTORY.getValidator();

    @AfterAll
    static void closeValidatorFactory() {
        VALIDATOR_FACTORY.close();
    }

    @Test
    void everyProductionRequestBodyUsesValidAnnotation() throws Exception {
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        CachingMetadataReaderFactory readerFactory = new CachingMetadataReaderFactory(resolver);
        AnnotationTypeFilter restFilter = new AnnotationTypeFilter(RestController.class);
        AnnotationTypeFilter ctrlFilter = new AnnotationTypeFilter(Controller.class);
        Set<Class<?>> controllers = new LinkedHashSet<>();

        for (Resource resource : resolver.getResources("classpath*:com/fitmanager/**/*.class")) {
            if (!resource.isReadable() || resource.getURL().getPath().contains("/test-classes/")) {
                continue;
            }
            MetadataReader reader = readerFactory.getMetadataReader(resource);
            if (restFilter.match(reader, readerFactory)
                    || ctrlFilter.match(reader, readerFactory)) {
                controllers.add(Class.forName(reader.getClassMetadata().getClassName()));
            }
        }

        int checkedBodies = 0;
        for (Class<?> controller : controllers) {
            for (Method method : controller.getDeclaredMethods()) {
                for (Parameter param : method.getParameters()) {
                    if (param.isAnnotationPresent(RequestBody.class)) {
                        checkedBodies++;
                        assertThat(param.isAnnotationPresent(Valid.class))
                                .as(
                                        "@RequestBody em %s#%s(%s) deve declarar @Valid",
                                        controller.getSimpleName(),
                                        method.getName(),
                                        param.getName())
                                .isTrue();
                    }
                }
            }
        }
        assertThat(checkedBodies).isGreaterThanOrEqualTo(44);
    }

    @Test
    void enforcesExactUpperBoundsOnAuthTokensPasswordsAndReorderLists() {
        String maxValidEmail = "a".repeat(248) + "@b.com"; // 254 chars
        String tooLongEmail = "a".repeat(249) + "@b.com"; // 255 chars
        String maxValidPassword = "P".repeat(256);
        String tooLongPassword = "P".repeat(257);
        String maxValidToken = "t".repeat(512);
        String tooLongToken = "t".repeat(513);

        // Fronteiras válidas exatas
        assertThat(validator.validate(new LoginRequest(maxValidEmail, maxValidPassword))).isEmpty();
        assertThat(
                        validator.validate(
                                new ChangePasswordRequest(maxValidPassword, maxValidPassword)))
                .isEmpty();
        assertThat(
                        validator.validate(
                                new ConfirmPasswordResetRequest(maxValidToken, maxValidPassword)))
                .isEmpty();
        assertThat(
                        validator.validate(
                                new ActivateAccessRequest(maxValidToken, maxValidPassword)))
                .isEmpty();

        // Acima do limite -> violação no campo exato
        assertViolatesField(validator.validate(new LoginRequest(tooLongEmail, "ok")), "email");
        assertViolatesField(
                validator.validate(new LoginRequest("a@b.com", tooLongPassword)), "password");
        assertViolatesField(
                validator.validate(new ChangePasswordRequest(tooLongPassword, "ok")),
                "currentPassword");
        assertViolatesField(
                validator.validate(new ChangePasswordRequest("ok", tooLongPassword)),
                "newPassword");
        assertViolatesField(
                validator.validate(new ConfirmPasswordResetRequest(tooLongToken, "ok")), "token");
        assertViolatesField(
                validator.validate(new ConfirmPasswordResetRequest("tok", tooLongPassword)),
                "newPassword");
        assertViolatesField(
                validator.validate(new ActivateAccessRequest(tooLongToken, "Valid!2026")), "token");
        assertViolatesField(
                validator.validate(new ActivateAccessRequest("tok", tooLongPassword)), "password");

        List<UUID> maxDays = createUuids(100);
        assertThat(validator.validate(new ReorderWorkoutDaysRequest(maxDays))).isEmpty();
        assertViolatesField(
                validator.validate(new ReorderWorkoutDaysRequest(createUuids(101))), "dayIds");

        List<UUID> maxExercises = createUuids(200);
        assertThat(validator.validate(new ReorderPrescribedExercisesRequest(maxExercises)))
                .isEmpty();
        assertViolatesField(
                validator.validate(new ReorderPrescribedExercisesRequest(createUuids(201))),
                "prescribedExerciseIds");
    }

    private static List<UUID> createUuids(int count) {
        List<UUID> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            list.add(UUID.randomUUID());
        }
        return list;
    }

    private static <T> void assertViolatesField(
            Set<ConstraintViolation<T>> violations, String expectedField) {
        assertThat(violations)
                .extracting(v -> v.getPropertyPath().toString())
                .contains(expectedField);
    }
}
