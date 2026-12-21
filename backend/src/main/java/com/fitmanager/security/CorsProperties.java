package com.fitmanager.security;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Propriedades de CORS validadas em modo fail-closed. Por padrão, nenhuma origem cross-origin é
 * permitida fora do perfil {@code dev} (SEG-05).
 */
@ConfigurationProperties(prefix = "fitmanager.cors")
public record CorsProperties(List<String> allowedOrigins) {

    public CorsProperties {
        Set<String> normalized = new LinkedHashSet<>();
        if (allowedOrigins != null) {
            for (String rawOrigin : allowedOrigins) {
                if (rawOrigin == null || rawOrigin.isBlank()) {
                    continue;
                }
                normalized.add(normalizeAndValidateOrigin(rawOrigin));
            }
        }
        allowedOrigins = List.copyOf(normalized);
    }

    private static String normalizeAndValidateOrigin(String rawOrigin) {
        String candidate = rawOrigin.strip();
        if (candidate.endsWith("/")) {
            candidate = candidate.substring(0, candidate.length() - 1);
        }
        if (candidate.contains("*")) {
            throw new IllegalArgumentException(
                    "fitmanager.cors.allowed-origins não aceita wildcard (*).");
        }
        if (candidate.endsWith(":")) {
            throw new IllegalArgumentException(
                    "Origem CORS em fitmanager.cors.allowed-origins possui porta vazia.");
        }

        URI uri;
        try {
            uri = new URI(candidate);
        } catch (URISyntaxException ex) {
            throw new IllegalArgumentException(
                    "Origem CORS inválida em fitmanager.cors.allowed-origins.", ex);
        }

        String scheme = uri.getScheme() == null ? null : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            throw new IllegalArgumentException("Origem CORS deve usar esquema http ou https.");
        }
        if (uri.getHost() == null || uri.getHost().isBlank()) {
            throw new IllegalArgumentException("Origem CORS deve informar um host válido.");
        }
        if (uri.getRawUserInfo() != null) {
            throw new IllegalArgumentException("Origem CORS não pode conter credenciais/userinfo.");
        }
        if (uri.getRawPath() != null && !uri.getRawPath().isEmpty()) {
            throw new IllegalArgumentException("Origem CORS não pode conter caminho (path).");
        }
        if (uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw new IllegalArgumentException("Origem CORS não pode conter query ou fragment.");
        }

        int port = uri.getPort();
        if (port != -1 && (port < 1 || port > 65535)) {
            throw new IllegalArgumentException("Origem CORS possui porta fora da faixa 1..65535.");
        }
        boolean isDefaultPort =
                ("http".equals(scheme) && port == 80) || ("https".equals(scheme) && port == 443);

        String host = uri.getHost().toLowerCase(Locale.ROOT);
        return (port == -1 || isDefaultPort)
                ? scheme + "://" + host
                : scheme + "://" + host + ":" + port;
    }
}
