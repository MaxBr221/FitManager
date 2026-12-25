package com.fitmanager.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

@Tag("unit")
class NoSecretsInRepositoryTest {

    private static final Set<String> SCANNED_EXACT_NAMES =
            Set.of("Dockerfile", ".env.example", ".npmrc", ".yarnrc", ".pypirc", ".netrc");

    private static final Set<String> IGNORED_LOCAL_SECRET_FILENAMES =
            Set.of(
                    "application-local.yml",
                    "application-local.yaml",
                    "application-local.properties",
                    "application-secrets.yml",
                    "application-secrets.yaml",
                    "application-secrets.properties",
                    "secret.yml",
                    "secret.yaml",
                    "secrets.yml",
                    "secrets.yaml");

    private static final Set<String> SCANNED_EXTENSIONS =
            Set.of(
                    ".java",
                    ".yml",
                    ".yaml",
                    ".properties",
                    ".ts",
                    ".tsx",
                    ".js",
                    ".jsx",
                    ".mjs",
                    ".cjs",
                    ".json",
                    ".sql",
                    ".md",
                    ".xml",
                    ".sh",
                    ".conf",
                    ".example",
                    ".toml",
                    ".html",
                    ".css",
                    ".ini",
                    ".cfg",
                    ".txt");

    private static final Set<String> IGNORED_DIRS =
            Set.of(
                    ".git",
                    "target",
                    "node_modules",
                    "dist",
                    "dist-ssr",
                    "coverage",
                    "jacoco",
                    ".scratch");

    private static final Map<String, Pattern> SECRET_PATTERNS = buildSecretPatterns();

    private static final Pattern VITE_ENV_DOT =
            Pattern.compile("import\\.meta\\.env\\.([A-Za-z0-9_]+)");

    private static final Pattern VITE_ENV_BRACKET =
            Pattern.compile("import\\.meta\\.env\\[['\"]([A-Za-z0-9_]+)['\"]]");

    private static final Pattern VITE_ENV_DESTRUCT =
            Pattern.compile("\\{([^}]*)}\\s*=\\s*import\\.meta\\.env\\b");

    private static final Pattern VITE_IDENT = Pattern.compile("\\b(VITE_[A-Za-z0-9_]+)\\b");

    private static final Pattern SENSITIVE_ENV_NAME =
            Pattern.compile("(?i)(SECRET|PASSWORD|PASSWD|TOKEN|PRIVATE|API_KEY|CREDENTIAL)");

    private static Map<String, Pattern> buildSecretPatterns() {
        Map<String, Pattern> patterns = new LinkedHashMap<>();
        patterns.put(
                "private_key_header",
                Pattern.compile(
                        "-----BEGIN (RSA |EC |DSA |OPENSSH |PGP |ENCRYPTED )?PRIVATE KEY-----"));
        patterns.put(
                "aws_access_key", Pattern.compile("(?<![A-Za-z0-9_-])(AKIA|ASIA)[0-9A-Z]{16}"));
        patterns.put(
                "github_token",
                Pattern.compile(
                        "(?<![A-Za-z0-9_-])(gh[pousr]_[A-Za-z0-9_]{36,}|github_pat_[A-Za-z0-9_]{20,})"));
        patterns.put(
                "slack_token", Pattern.compile("(?<![A-Za-z0-9_-])xox[baprs]-[A-Za-z0-9-]{10,}"));
        patterns.put("google_api_key", Pattern.compile("AIza[0-9A-Za-z_-]{35}"));
        patterns.put(
                "stripe_live_key",
                Pattern.compile("(?<![A-Za-z0-9_-])(sk|rk)_live_[0-9A-Za-z]{20,}"));
        patterns.put(
                "openai_key",
                Pattern.compile("(?<![A-Za-z0-9_-])sk-(proj-)?[A-Za-z0-9_-]{32,}"));
        patterns.put(
                "hardcoded_jwt",
                Pattern.compile(
                        "eyJ[A-Za-z0-9_-]{10,}\\.eyJ[A-Za-z0-9_-]{10,}\\.[A-Za-z0-9_-]{10,}"));
        patterns.put(
                "sendgrid_key",
                Pattern.compile(
                        "(?<![A-Za-z0-9_-])SG\\.[A-Za-z0-9_-]{20,}\\.[A-Za-z0-9_-]{20,}"));
        patterns.put(
                "mailgun_key", Pattern.compile("(?<![A-Za-z0-9_-])key-[0-9a-zA-Z]{32}"));
        return patterns;
    }

    @Test
    void gitignoreAndDockerignoreExcludeSensitiveFiles() throws IOException {
        Path root = locateRepositoryRoot();

        List<String> gitignoreLines = readNonEmptyTrimmedLines(root.resolve(".gitignore"));
        assertThat(gitignoreLines)
                .as(".gitignore deve ignorar arquivos de ambiente, chaves, certificados e credenciais")
                .contains(
                        ".env",
                        ".env.*",
                        "!.env.example",
                        "*.pem",
                        "*.key",
                        "*.p12",
                        "*.jks",
                        "*.keystore",
                        "id_rsa",
                        "id_ed25519",
                        "credentials.json",
                        "service-account*.json",
                        "application-local.yml",
                        "application-local.yaml",
                        "application-local.properties",
                        "application-secrets.yml",
                        "application-secrets.yaml",
                        "application-secrets.properties",
                        "secret.yml",
                        "secret.yaml",
                        "secrets.yml",
                        "secrets.yaml");

        List<String> backendDockerignore =
                readNonEmptyTrimmedLines(root.resolve("backend/.dockerignore"));
        assertThat(backendDockerignore)
                .as("backend/.dockerignore deve excluir env, chaves, certificados e credenciais")
                .contains(
                        ".env",
                        ".env.*",
                        "*.pem",
                        "*.key",
                        "*.p12",
                        "*.jks",
                        "*.keystore",
                        "id_rsa",
                        "id_ed25519",
                        "credentials.json",
                        "service-account*.json",
                        "application-local.yml",
                        "application-local.yaml",
                        "application-local.properties",
                        "application-secrets.yml",
                        "application-secrets.yaml",
                        "application-secrets.properties",
                        "secret.yml",
                        "secret.yaml",
                        "secrets.yml",
                        "secrets.yaml");

        List<String> frontendDockerignore =
                readNonEmptyTrimmedLines(root.resolve("frontend/.dockerignore"));
        assertThat(frontendDockerignore)
                .as("frontend/.dockerignore deve excluir env, chaves, certificados e credenciais")
                .contains(
                        ".env",
                        ".env.*",
                        "*.pem",
                        "*.key",
                        "*.p12",
                        "*.jks",
                        "*.keystore",
                        "id_rsa",
                        "id_ed25519",
                        "credentials.json",
                        "service-account*.json");
    }

    @Test
    @SuppressWarnings("unchecked")
    void baseApplicationConfigIsFailClosedForSecrets() throws IOException {
        Path root = locateRepositoryRoot();
        String yamlContent =
                Files.readString(
                        root.resolve("backend/src/main/resources/application.yml"),
                        StandardCharsets.UTF_8);

        Yaml yaml = new Yaml();
        Map<String, Object> config = yaml.load(yamlContent);

        assertThat(resolveYamlValue(config, "spring", "datasource", "url"))
                .isEqualTo("${DB_URL}");
        assertThat(resolveYamlValue(config, "spring", "datasource", "username"))
                .isEqualTo("${DB_USERNAME}");
        assertThat(resolveYamlValue(config, "spring", "datasource", "password"))
                .isEqualTo("${DB_PASSWORD}");
        assertThat(resolveYamlValue(config, "spring", "mail", "password"))
                .isEqualTo("${MAIL_PASSWORD:}");
        assertThat(resolveYamlValue(config, "fitmanager", "auth", "jwt-secret"))
                .isEqualTo("${JWT_SECRET}");
    }

    @Test
    void repositorySourcesContainNoRealSecretPatternsAndFrontendUsesOnlyPublicEnvVars()
            throws IOException {
        Path root = locateRepositoryRoot();
        List<String> findings = new ArrayList<>();

        List<Path> candidateFiles = collectCandidateFiles(root);
        for (Path file : candidateFiles) {
            Path relative = root.relativize(file);
            String relString = relative.toString().replace('\\', '/');
            String content = readUtf8Lenient(file);
            List<String> lines = Arrays.asList(content.split("\\R", -1));

            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i);
                for (Map.Entry<String, Pattern> entry : SECRET_PATTERNS.entrySet()) {
                    if (entry.getValue().matcher(line).find()) {
                        // Nunca registrar o conteudo da linha para evitar vazamento em logs de teste
                        findings.add(entry.getKey() + " @ " + relString + ":" + (i + 1));
                    }
                }

                if (isFrontendEnvFile(relString)) {
                    checkSensitiveEnvMatches(
                            VITE_ENV_DOT.matcher(line), relString, i + 1, findings);
                    checkSensitiveEnvMatches(
                            VITE_ENV_BRACKET.matcher(line), relString, i + 1, findings);
                }
            }

            if (isFrontendEnvFile(relString)) {
                Matcher destructMatcher = VITE_ENV_DESTRUCT.matcher(content);
                while (destructMatcher.find()) {
                    Matcher identMatcher = VITE_IDENT.matcher(destructMatcher.group(1));
                    while (identMatcher.find()) {
                        String varName = identMatcher.group(1);
                        if (SENSITIVE_ENV_NAME.matcher(varName).find()) {
                            findings.add(
                                    "sensitive_frontend_env(" + varName + ") @ " + relString);
                        }
                    }
                }
            }
        }

        assertThat(findings)
                .as("Nenhum padrao de segredo ou env sensivel no frontend deve existir no repositorio")
                .isEmpty();
    }

    private static List<Path> collectCandidateFiles(Path root) throws IOException {
        List<Path> result = new ArrayList<>();
        Files.walkFileTree(
                root,
                new SimpleFileVisitor<>() {
                    @Override
                    public FileVisitResult preVisitDirectory(
                            Path dir, BasicFileAttributes attrs) {
                        if (!dir.equals(root)
                                && IGNORED_DIRS.contains(dir.getFileName().toString())) {
                            return FileVisitResult.SKIP_SUBTREE;
                        }
                        return FileVisitResult.CONTINUE;
                    }

                    @Override
                    public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                        if (shouldScanFile(file)) {
                            result.add(file);
                        }
                        return FileVisitResult.CONTINUE;
                    }
                });
        return result;
    }

    private static void checkSensitiveEnvMatches(
            Matcher matcher, String relString, int lineNumber, List<String> findings) {
        while (matcher.find()) {
            String varName = matcher.group(1);
            if (SENSITIVE_ENV_NAME.matcher(varName).find()) {
                findings.add(
                        "sensitive_frontend_env("
                                + varName
                                + ") @ "
                                + relString
                                + ":"
                                + lineNumber);
            }
        }
    }

    private static boolean isFrontendEnvFile(String relString) {
        return relString.startsWith("frontend/src/")
                || relString.equals("frontend/vite.config.ts")
                || relString.equals("frontend/index.html");
    }

    @SuppressWarnings("unchecked")
    private static Object resolveYamlValue(Map<String, Object> root, String... keys) {
        Object current = root;
        for (String key : keys) {
            if (!(current instanceof Map<?, ?> map)) {
                return null;
            }
            current = map.get(key);
        }
        return current;
    }

    private static String readUtf8Lenient(Path file) throws IOException {
        byte[] bytes = Files.readAllBytes(file);
        try {
            return StandardCharsets.UTF_8
                    .newDecoder()
                    .onMalformedInput(CodingErrorAction.REPLACE)
                    .onUnmappableCharacter(CodingErrorAction.REPLACE)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
        } catch (CharacterCodingException ex) {
            return new String(bytes, StandardCharsets.UTF_8);
        }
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

    private static List<String> readNonEmptyTrimmedLines(Path path) throws IOException {
        return Files.readAllLines(path, StandardCharsets.UTF_8).stream()
                .map(String::trim)
                .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                .toList();
    }

    private static boolean shouldScanFile(Path file) {
        String name = file.getFileName().toString();
        if (IGNORED_LOCAL_SECRET_FILENAMES.contains(name)) {
            return false;
        }
        if (SCANNED_EXACT_NAMES.contains(name) || name.startsWith("Dockerfile.")) {
            return true;
        }
        int dot = name.lastIndexOf('.');
        if (dot < 0) {
            return false;
        }
        return SCANNED_EXTENSIONS.contains(name.substring(dot).toLowerCase());
    }
}
