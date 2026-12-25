package com.fitmanager.common.logging;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.RecordComponent;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.asm.ClassReader;
import org.springframework.asm.ClassVisitor;
import org.springframework.asm.Handle;
import org.springframework.asm.MethodVisitor;
import org.springframework.asm.Opcodes;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.type.classreading.CachingMetadataReaderFactory;
import org.springframework.core.type.classreading.MetadataReader;

@Tag("unit")
class LoggingPrivacyArchitectureTest {

    private static final Set<String> NON_SENSITIVE_METADATA_FIELDS =
            Set.of("tokenType", "tokenTtl", "activationTokenTtl", "passwordResetTokenTtl");

    private static final Set<String> SENSITIVE_PERSON_NAME_FIELDS =
            Set.of("studentName", "professionalName");

    private static final Pattern FORBIDDEN_JAVA_STDOUT =
            Pattern.compile(
                    "\\bSystem\\.(out|err)(\\.print|\\.format|\\.write|\\.append|::)|\\.printStackTrace\\s*\\(");

    private static final Pattern FORBIDDEN_FRONTEND_CONSOLE =
            Pattern.compile(
                    "\\bconsole\\??\\.(log|debug|info|warn|error|trace|table|dir|group)\\s*\\(");

    record SyntheticUnmaskedRecord(String email) {}

    record SyntheticMaskedRecord(String email) {
        @Override
        public String toString() {
            return "SyntheticMaskedRecord[redacted]";
        }
    }

    @Test
    void detectsSyntheticDefaultRecordToString() throws IOException {
        assertThat(usesCompilerGeneratedRecordToString(SyntheticUnmaskedRecord.class)).isTrue();
        assertThat(usesCompilerGeneratedRecordToString(SyntheticMaskedRecord.class)).isFalse();
    }

    @Test
    void productionJavaAndFrontendSourcesAvoidDirectConsoleOrStackTraceOutput()
            throws IOException {
        Path root = locateRepositoryRoot();
        List<String> violations = new ArrayList<>();

        scanDirectory(
                root.resolve("backend/src/main/java"),
                file -> file.getFileName().toString().endsWith(".java"),
                FORBIDDEN_JAVA_STDOUT,
                "stdout_or_printStackTrace",
                root,
                violations);

        scanDirectory(
                root.resolve("frontend/src"),
                file -> {
                    String name = file.getFileName().toString();
                    return (name.endsWith(".ts")
                                    || name.endsWith(".tsx")
                                    || name.endsWith(".js")
                                    || name.endsWith(".jsx")
                                    || name.endsWith(".mjs")
                                    || name.endsWith(".cjs"))
                            && !name.contains(".test.");
                },
                FORBIDDEN_FRONTEND_CONSOLE,
                "frontend_console",
                root,
                violations);

        assertThat(violations)
                .as("Código de produção não deve imprimir diretamente no console nem usar printStackTrace")
                .isEmpty();
    }

    @Test
    void allRecordsWithSensitiveOrPiiFieldsDeclareCustomToString() throws Exception {
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        CachingMetadataReaderFactory readerFactory = new CachingMetadataReaderFactory(resolver);
        Resource[] resources = resolver.getResources("classpath*:com/fitmanager/**/*.class");

        int checkedRecords = 0;
        List<String> violations = new ArrayList<>();

        for (Resource resource : resources) {
            String uri = resource.getURI().toString();
            if (uri.contains("/test-classes/")) {
                continue;
            }
            MetadataReader reader = readerFactory.getMetadataReader(resource);
            String className = reader.getClassMetadata().getClassName();
            Class<?> clazz =
                    Class.forName(className, false, Thread.currentThread().getContextClassLoader());
            if (!clazz.isRecord()) {
                continue;
            }
            checkedRecords++;

            List<String> matchedFields = new ArrayList<>();
            for (RecordComponent component : clazz.getRecordComponents()) {
                String fieldName = component.getName();
                if (NON_SENSITIVE_METADATA_FIELDS.contains(fieldName)) {
                    continue;
                }
                if (SENSITIVE_PERSON_NAME_FIELDS.contains(fieldName)
                        || SensitiveDataMasker.isSensitiveKey(fieldName)) {
                    matchedFields.add(fieldName);
                }
            }
            if (matchedFields.isEmpty()) {
                continue;
            }

            if (usesCompilerGeneratedRecordToString(clazz)) {
                violations.add(className + " campos=" + matchedFields);
            }
        }

        assertThat(checkedRecords)
                .as("Guarda deve inspecionar os records reais de produção")
                .isGreaterThanOrEqualTo(30);
        assertThat(violations)
                .as("Todo record com campo sensível ou PII deve sobrescrever toString()")
                .isEmpty();
    }

    private static boolean usesCompilerGeneratedRecordToString(Class<?> recordClass)
            throws IOException {
        String resourcePath = "/" + recordClass.getName().replace('.', '/') + ".class";
        AtomicBoolean usesObjectMethodsBootstrap = new AtomicBoolean(false);
        try (InputStream in = recordClass.getResourceAsStream(resourcePath)) {
            if (in == null) {
                throw new IllegalStateException("Bytecode não encontrado para " + recordClass);
            }
            ClassReader reader = new ClassReader(in);
            reader.accept(
                    new ClassVisitor(Opcodes.ASM9) {
                        @Override
                        public MethodVisitor visitMethod(
                                int access,
                                String name,
                                String descriptor,
                                String signature,
                                String[] exceptions) {
                            if ("toString".equals(name)
                                    && "()Ljava/lang/String;".equals(descriptor)) {
                                return new MethodVisitor(Opcodes.ASM9) {
                                    @Override
                                    public void visitInvokeDynamicInsn(
                                            String indyName,
                                            String indyDescriptor,
                                            Handle bootstrapMethodHandle,
                                            Object... bootstrapMethodArguments) {
                                        if ("toString".equals(indyName)
                                                && "java/lang/runtime/ObjectMethods"
                                                        .equals(bootstrapMethodHandle.getOwner())) {
                                            usesObjectMethodsBootstrap.set(true);
                                        }
                                    }
                                };
                            }
                            return null;
                        }
                    },
                    ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        return usesObjectMethodsBootstrap.get();
    }

    private static void scanDirectory(
            Path dir,
            java.util.function.Predicate<Path> matcher,
            Pattern pattern,
            String rule,
            Path root,
            List<String> violations)
            throws IOException {
        Files.walkFileTree(
                dir,
                new SimpleFileVisitor<>() {
                    @Override
                    public FileVisitResult visitFile(Path file, BasicFileAttributes attrs)
                            throws IOException {
                        if (!matcher.test(file)) {
                            return FileVisitResult.CONTINUE;
                        }
                        String rel = root.relativize(file).toString().replace('\\', '/');
                        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
                        for (int i = 0; i < lines.size(); i++) {
                            if (pattern.matcher(lines.get(i)).find()) {
                                violations.add(rule + " @ " + rel + ":" + (i + 1));
                            }
                        }
                        return FileVisitResult.CONTINUE;
                    }
                });
    }

    private static Path locateRepositoryRoot() {
        Path current = Paths.get("").toAbsolutePath().normalize();
        while (current != null) {
            if (Files.isRegularFile(current.resolve(".gitignore"))
                    && Files.isDirectory(current.resolve("backend"))
                    && Files.isDirectory(current.resolve("frontend"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Raiz do repositorio FitManager nao encontrada");
    }
}
