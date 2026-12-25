package com.fitmanager.common.logging;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sanitiza mensagens de log, stacktraces e contextos para impedir exposição de segredos e PII.
 */
public final class SensitiveDataMasker {

    private static final String REDACTED = "[REDACTED]";
    private static final String REDACTED_CPF = "[REDACTED_CPF]";
    private static final String REDACTED_JWT = "[REDACTED_JWT]";

    // Ordenado do padrão mais específico para o mais genérico para evitar redação parcial
    // (ex.: jwt_secret= antes de jwt= e currentPassword= antes de password=).
    private static final String SENSITIVE_FIELD_NAMES =
            "current[_-]?password|new[_-]?password|password[_-]?hash|password|passwd|pwd|senha|"
                    + "client[_-]?secret|private[_-]?key|jwt[_-]?secret|"
                    + "access[_-]?token|refresh[_-]?token|id[_-]?token|"
                    + "raw[_-]?token|activation[_-]?token|reset[_-]?token|token[_-]?hash|"
                    + "api[_-]?key|set[_-]?cookie|authorization|credentials?|secret|token|jwt|cookie|"
                    + "[a-z0-9_-]*(?:phone|telefone|celular)|"
                    + "from[_-]?address|postal[_-]?address|street[_-]?address|home[_-]?address|"
                    + "address|endere[cç]o|observations?|observa[cç](?:[aã]o|[oõ]es)";

    private static final Pattern BEARER_OR_BASIC_PATTERN =
            Pattern.compile("(?i)\\b(Bearer|Basic)\\s+[A-Za-z0-9._~+/=-]+");

    private static final Pattern RAW_JWT_PATTERN =
            Pattern.compile(
                    "eyJ[A-Za-z0-9_-]{6,}\\.eyJ[A-Za-z0-9_-]{6,}\\.[A-Za-z0-9_-]{6,}");

    private static final Pattern JSON_KEY_VALUE_PATTERN =
            Pattern.compile(
                    "(?i)\"("
                            + SENSITIVE_FIELD_NAMES
                            + ")\"\\s*:\\s*(\"(?:\\\\.|[^\"\\\\])*\"|[^\\s,}\\]]+)");

    private static final Pattern KEY_VALUE_PATTERN =
            Pattern.compile(
                    "(?i)\\b("
                            + SENSITIVE_FIELD_NAMES
                            + ")\\b(\\s*[:=]\\s*)(?!Bearer\\b|Basic\\b)"
                            + "(\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'|[^\\s,;&)}\\]]+)");

    private static final Pattern JSON_CPF_PATTERN =
            Pattern.compile("(?i)\"(cpf)\"\\s*:\\s*\"?\\d{11}\"?");

    private static final Pattern KEYED_CPF_PATTERN =
            Pattern.compile(
                    "(?i)\\b(cpf)\\b(\\s*[:=]\\s*)(?:\"\\d{11}\"|'\\d{11}'|\\d{11})(?!\\d)");

    private static final Pattern FORMATTED_CPF_PATTERN =
            Pattern.compile("\\b\\d{3}\\.\\d{3}\\.\\d{3}-\\d{2}\\b");

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile(
                    "\\b([A-Za-z0-9._%+-]{1,64})@([A-Za-z0-9.-]{1,253}\\.[A-Za-z]{2,63})\\b");

    private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{M}+");

    private static final Set<String> NON_PII_ADDRESS_KEYS =
            Set.of("ipaddress", "remoteaddress", "macaddress", "serveraddress", "localaddress");

    private static final List<String> SENSITIVE_KEY_TOKENS =
            List.of(
                    "password",
                    "passwd",
                    "pwd",
                    "senha",
                    "secret",
                    "token",
                    "jwt",
                    "authorization",
                    "apikey",
                    "cookie",
                    "cpf",
                    "credential",
                    "privatekey",
                    "email",
                    "phone",
                    "telefone",
                    "celular",
                    "endereco",
                    "observation",
                    "observacao",
                    "observacoes");

    private SensitiveDataMasker() {}

    /**
     * Mascara tokens, JWTs crus, credenciais, CPF, dados de contato/observações e e-mails em texto
     * livre, mantendo o valor {@code null} inalterado.
     */
    public static String mask(String input) {
        if (input == null || input.isEmpty()) {
            return input;
        }

        String sanitized = BEARER_OR_BASIC_PATTERN.matcher(input).replaceAll("$1 " + REDACTED);
        sanitized = RAW_JWT_PATTERN.matcher(sanitized).replaceAll(REDACTED_JWT);
        sanitized =
                JSON_KEY_VALUE_PATTERN
                        .matcher(sanitized)
                        .replaceAll("\"$1\":\"" + REDACTED + "\"");
        sanitized = KEY_VALUE_PATTERN.matcher(sanitized).replaceAll("$1$2" + REDACTED);
        sanitized =
                JSON_CPF_PATTERN.matcher(sanitized).replaceAll("\"$1\":\"" + REDACTED_CPF + "\"");
        sanitized = KEYED_CPF_PATTERN.matcher(sanitized).replaceAll("$1$2" + REDACTED_CPF);
        sanitized = FORMATTED_CPF_PATTERN.matcher(sanitized).replaceAll(REDACTED_CPF);
        return maskEmails(sanitized);
    }

    /**
     * Sanitiza qualquer valor estruturado preservando tipos numéricos e booleanos e mascarando
     * strings, mapas e representações textuais de objetos compostos.
     */
    public static Object sanitizeValue(Object value) {
        if (value == null || value instanceof Number || value instanceof Boolean) {
            return value;
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> sanitizedMap = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                String key = entry.getKey() != null ? entry.getKey().toString() : null;
                if (key != null && !key.isBlank() && !isSensitiveKey(key) && entry.getValue() != null) {
                    sanitizedMap.put(key, sanitizeValue(entry.getValue()));
                }
            }
            return sanitizedMap;
        }
        if (value instanceof Collection<?> collection) {
            List<Object> sanitizedList = new ArrayList<>(collection.size());
            for (Object item : collection) {
                sanitizedList.add(sanitizeValue(item));
            }
            return sanitizedList;
        }
        return mask(value.toString());
    }

    /**
     * Indica se o nome de chave de MDC ou atributo estruturado representa dado sensível que não deve
     * ser emitido em logs.
     */
    public static boolean isSensitiveKey(String key) {
        if (key == null || key.isBlank()) {
            return false;
        }
        String withoutMarks =
                COMBINING_MARKS
                        .matcher(Normalizer.normalize(key, Normalizer.Form.NFD))
                        .replaceAll("");
        String normalized = withoutMarks.toLowerCase(Locale.ROOT).replace("_", "").replace("-", "");
        if (SENSITIVE_KEY_TOKENS.stream().anyMatch(normalized::contains)) {
            return true;
        }
        return normalized.contains("address") && !NON_PII_ADDRESS_KEYS.contains(normalized);
    }

    private static String maskEmails(String text) {
        Matcher matcher = EMAIL_PATTERN.matcher(text);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            String localPart = matcher.group(1);
            String domainPart = matcher.group(2);
            String maskedLocal = localPart.length() > 1 ? localPart.charAt(0) + "***" : "***";
            matcher.appendReplacement(
                    result, Matcher.quoteReplacement(maskedLocal + "@" + domainPart));
        }
        matcher.appendTail(result);
        return result.toString();
    }
}
