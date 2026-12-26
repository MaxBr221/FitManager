package com.fitmanager.common.tenancy;

import static org.assertj.core.api.Assertions.assertThat;

import com.fitmanager.security.RequireAcademyMember;
import com.fitmanager.security.RequireAcademyProfessional;
import com.fitmanager.security.RequireAcademyStudent;
import com.fitmanager.security.RequirePlatformAdmin;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.type.classreading.CachingMetadataReaderFactory;
import org.springframework.core.type.classreading.MetadataReader;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Guarda arquitetural automatizada garantindo que toda nova entidade pertencente à academia e todo
 * novo endpoint REST de produção declarem explicitamente seu escopo multi-academia (SAAS-02,
 * ADR-0001).
 */
@Tag("unit")
class AcademyScopingArchitectureTest {

    private static final String BASE_PACKAGE = "com.fitmanager";

    private static final Set<String> GLOBAL_TABLES =
            Set.of(
                    "academies",
                    "plans",
                    "billing_webhook_events",
                    "users",
                    "activation_tokens",
                    "password_reset_tokens",
                    "revoked_access_tokens");

    // exercises: null apenas para Exercício Padrão global (V11)
    // exercise_video_assets: espelha exercises.academy_id (null apenas para Exercício Padrão global, V26)
    // administrative_audit_events: null apenas para target_type IN ('USER', 'PLAN') globais (V21/V22 CHECK)
    private static final Set<String> NULLABLE_ACADEMY_TABLES =
            Set.of("exercises", "exercise_video_assets", "administrative_audit_events");

    /** Allowlist explícita por FQN e nome do método para endpoints de autenticação/self-service. */
    private static final Map<String, Set<String>> AUTH_SELF_SERVICE_ENDPOINTS =
            Map.of(
                    "com.fitmanager.identity.AuthController",
                    Set.of("activate", "login", "me"),
                    "com.fitmanager.identity.PasswordManagementController",
                    Set.of("changePassword", "requestReset", "confirmReset"),
                    "com.fitmanager.identity.TokenRevocationController",
                    Set.of("logout", "logoutAll"),
                    // Autenticado exclusivamente via HMAC-SHA256 fail-closed (SAAS-06)
                    "com.fitmanager.billing.BillingWebhookController",
                    Set.of("handleWebhook"));

    private static final List<Class<? extends Annotation>> SCOPE_ANNOTATIONS =
            List.of(
                    RequirePlatformAdmin.class,
                    RequireAcademyMember.class,
                    RequireAcademyProfessional.class,
                    RequireAcademyStudent.class);

    @Test
    void everyAcademyOwnedEntityDeclaresNonNullAcademyIdColumn() throws Exception {
        Set<Class<?>> entities = scanProductionClasses(Entity.class);
        assertThat(entities.size()).isGreaterThanOrEqualTo(19);

        for (Class<?> entity : entities) {
            Table table = entity.getAnnotation(Table.class);
            assertThat(table)
                    .as("Entidade %s deve declarar @Table explícito", entity.getName())
                    .isNotNull();
            String tableName = normalizeTableName(table.name());
            if (GLOBAL_TABLES.contains(tableName)) {
                continue;
            }

            Field academyField = findAcademyIdField(entity);
            assertThat(academyField)
                    .as(
                            "Entidade %s (tabela %s) deve mapear academy_id ou estar na allowlist"
                                    + " global",
                            entity.getName(), tableName)
                    .isNotNull();

            boolean expectNullable = NULLABLE_ACADEMY_TABLES.contains(tableName);
            Column col = academyField.getAnnotation(Column.class);
            JoinColumn joinCol = academyField.getAnnotation(JoinColumn.class);
            boolean isNullable =
                    col != null ? col.nullable() : (joinCol == null || joinCol.nullable());
            assertThat(isNullable)
                    .as(
                            "Coluna academy_id em %s (tabela %s) deve ter nullable=%s",
                            entity.getSimpleName(), tableName, expectNullable)
                    .isEqualTo(expectNullable);
        }
    }

    @Test
    void everyProductionRestEndpointDeclaresExplicitAuthorizationScope() throws Exception {
        Set<Class<?>> controllers = new LinkedHashSet<>();
        controllers.addAll(scanProductionClasses(RestController.class));
        controllers.addAll(scanProductionClasses(Controller.class));
        assertThat(controllers.size()).isGreaterThanOrEqualTo(20);

        for (Class<?> controller : controllers) {
            if (hasAnyAnnotation(controller, SCOPE_ANNOTATIONS)) {
                continue;
            }
            Set<String> allowedMethods =
                    AUTH_SELF_SERVICE_ENDPOINTS.getOrDefault(controller.getName(), Set.of());

            for (Method method : controller.getMethods()) {
                if (method.getDeclaringClass() == Object.class) {
                    continue;
                }
                if (!AnnotatedElementUtils.hasAnnotation(method, RequestMapping.class)) {
                    continue;
                }
                if (allowedMethods.contains(method.getName())) {
                    continue;
                }
                assertThat(hasAnyAnnotation(method, SCOPE_ANNOTATIONS))
                        .as(
                                "Endpoint %s#%s deve declarar @RequirePlatformAdmin ou"
                                        + " @RequireAcademy*",
                                controller.getName(), method.getName())
                        .isTrue();
            }
        }
    }

    private static String normalizeTableName(String rawName) {
        String lower = rawName.toLowerCase(Locale.ROOT);
        int dotIndex = lower.lastIndexOf('.');
        return dotIndex >= 0 ? lower.substring(dotIndex + 1) : lower;
    }

    private static Field findAcademyIdField(Class<?> entity) {
        Class<?> current = entity;
        while (current != null && current != Object.class) {
            for (Field field : current.getDeclaredFields()) {
                Column col = field.getAnnotation(Column.class);
                if (col != null && "academy_id".equals(col.name())) {
                    return field;
                }
                JoinColumn joinCol = field.getAnnotation(JoinColumn.class);
                if (joinCol != null && "academy_id".equals(joinCol.name())) {
                    return field;
                }
            }
            current = current.getSuperclass();
        }
        return null;
    }

    private static boolean hasAnyAnnotation(
            Class<?> type, List<Class<? extends Annotation>> annotations) {
        return annotations.stream()
                .anyMatch(ann -> AnnotatedElementUtils.hasAnnotation(type, ann));
    }

    private static boolean hasAnyAnnotation(
            Method method, List<Class<? extends Annotation>> annotations) {
        return annotations.stream()
                .anyMatch(ann -> AnnotatedElementUtils.hasAnnotation(method, ann));
    }

    private static Set<Class<?>> scanProductionClasses(Class<? extends Annotation> annotation)
            throws Exception {
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        CachingMetadataReaderFactory readerFactory = new CachingMetadataReaderFactory(resolver);
        AnnotationTypeFilter filter = new AnnotationTypeFilter(annotation);
        String pattern = "classpath*:" + BASE_PACKAGE.replace('.', '/') + "/**/*.class";
        Set<Class<?>> classes = new LinkedHashSet<>();

        for (Resource resource : resolver.getResources(pattern)) {
            if (!resource.isReadable()) {
                continue;
            }
            String path = resource.getURL().getPath();
            if (path.contains("/test-classes/")) {
                continue;
            }
            MetadataReader reader = readerFactory.getMetadataReader(resource);
            if (!filter.match(reader, readerFactory)) {
                continue;
            }
            classes.add(Class.forName(reader.getClassMetadata().getClassName()));
        }
        return classes;
    }
}
