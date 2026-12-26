package com.fitmanager.exercise;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.validation.DomainText;
import java.net.URI;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Normalização determinística e allowlist de provedores incorporáveis confiáveis (YouTube e Vimeo)
 * para vídeos demonstrativos de exercícios (EXE-04, EXE-08, CONTEXTO_PROJETO §7).
 */
final class ExerciseVideoUrl {

    record ParsedVideo(VideoProvider provider, String externalVideoId, String embedUrl) {}

    private static final String INVALID_CONTROL_MESSAGE =
            "URL do vídeo demonstrativo contém caracteres de controle inválidos.";
    private static final String MAX_LENGTH_MESSAGE =
            "URL do vídeo demonstrativo deve ter no máximo 500 caracteres.";
    private static final String INVALID_HTTPS_MESSAGE =
            "URL do vídeo demonstrativo deve usar HTTPS válido.";
    private static final String INVALID_PROVIDER_VIDEO_MESSAGE =
            "URL do vídeo demonstrativo deve apontar para um vídeo válido do YouTube ou Vimeo.";
    private static final String REQUIRED_VIDEO_URL_MESSAGE =
            "URL do vídeo demonstrativo é obrigatória.";

    private static final Set<String> YOUTUBE_STANDARD_HOSTS =
            Set.of("youtube.com", "www.youtube.com", "m.youtube.com");
    private static final Set<String> YOUTUBE_EMBED_PREFIXES = Set.of("embed", "shorts", "live");
    private static final Pattern YOUTUBE_VIDEO_ID_PATTERN =
            Pattern.compile("^[A-Za-z0-9_-]{3,64}$");
    private static final Pattern VIMEO_VIDEO_ID_PATTERN = Pattern.compile("^[0-9]{4,15}$");

    private ExerciseVideoUrl() {}

    static String normalize(String rawVideoUrl) {
        ParsedVideo parsed = parseOptional(rawVideoUrl);
        return parsed == null ? null : parsed.embedUrl();
    }

    static ParsedVideo parseRequired(String rawVideoUrl) {
        ParsedVideo parsed = parseOptional(rawVideoUrl);
        if (parsed == null) {
            throw new BusinessRuleException(REQUIRED_VIDEO_URL_MESSAGE);
        }
        return parsed;
    }

    static ParsedVideo parseOptional(String rawVideoUrl) {
        DomainText.rejectControlCharacters(rawVideoUrl, false, INVALID_CONTROL_MESSAGE);
        String normalized =
                DomainText.normalizeOptionalWithMaxLength(
                        rawVideoUrl, Exercise.MAX_VIDEO_URL_LENGTH, MAX_LENGTH_MESSAGE);
        if (normalized == null) {
            return null;
        }
        URI uri = parseHttpsUri(normalized);
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        String[] segments = pathSegments(uri.getRawPath());

        if ("youtu.be".equals(host)) {
            return canonicalYouTube(singleSegment(segments));
        }
        if ("www.youtube-nocookie.com".equals(host)) {
            return canonicalYouTube(secondSegmentIfPrefix(segments, Set.of("embed")));
        }
        if (YOUTUBE_STANDARD_HOSTS.contains(host)) {
            if (segments.length == 1 && "watch".equals(segments[0])) {
                return canonicalYouTube(extractSingleQueryParam(uri.getRawQuery(), "v"));
            }
            return canonicalYouTube(secondSegmentIfPrefix(segments, YOUTUBE_EMBED_PREFIXES));
        }
        if ("vimeo.com".equals(host)) {
            return canonicalVimeo(singleSegment(segments));
        }
        if ("player.vimeo.com".equals(host)) {
            return canonicalVimeo(secondSegmentIfPrefix(segments, Set.of("video")));
        }
        throw invalidProviderVideo();
    }

    private static URI parseHttpsUri(String value) {
        try {
            URI uri = URI.create(value);
            if (!"https".equalsIgnoreCase(uri.getScheme())
                    || uri.getHost() == null
                    || uri.getHost().isBlank()
                    || uri.getRawUserInfo() != null
                    || uri.getPort() != -1) {
                throw new BusinessRuleException(INVALID_HTTPS_MESSAGE);
            }
            return uri;
        } catch (IllegalArgumentException ex) {
            throw new BusinessRuleException(INVALID_HTTPS_MESSAGE);
        }
    }

    private static String[] pathSegments(String rawPath) {
        if (rawPath == null || rawPath.isEmpty() || "/".equals(rawPath)) {
            return new String[0];
        }
        String trimmed = rawPath.startsWith("/") ? rawPath.substring(1) : rawPath;
        if (trimmed.isEmpty() || trimmed.endsWith("/")) {
            return new String[0];
        }
        return trimmed.split("/", -1);
    }

    private static String singleSegment(String[] segments) {
        return segments.length == 1 ? segments[0] : null;
    }

    private static String secondSegmentIfPrefix(String[] segments, Set<String> prefixes) {
        if (segments.length == 2 && prefixes.contains(segments[0])) {
            return segments[1];
        }
        return null;
    }

    private static String extractSingleQueryParam(String rawQuery, String paramName) {
        if (rawQuery == null || rawQuery.isEmpty()) {
            return null;
        }
        String found = null;
        for (String pair : rawQuery.split("&")) {
            int eqIndex = pair.indexOf('=');
            if (eqIndex <= 0) {
                continue;
            }
            String key = pair.substring(0, eqIndex);
            if (paramName.equals(key)) {
                if (found != null) {
                    return null;
                }
                found = pair.substring(eqIndex + 1);
            }
        }
        return found;
    }

    private static ParsedVideo canonicalYouTube(String videoId) {
        return canonicalVideo(
                VideoProvider.YOUTUBE,
                videoId,
                YOUTUBE_VIDEO_ID_PATTERN,
                "https://www.youtube.com/embed/");
    }

    private static ParsedVideo canonicalVimeo(String videoId) {
        return canonicalVideo(
                VideoProvider.VIMEO,
                videoId,
                VIMEO_VIDEO_ID_PATTERN,
                "https://player.vimeo.com/video/");
    }

    private static ParsedVideo canonicalVideo(
            VideoProvider provider, String videoId, Pattern pattern, String embedPrefix) {
        if (videoId == null || !pattern.matcher(videoId).matches()) {
            throw invalidProviderVideo();
        }
        return new ParsedVideo(provider, videoId, embedPrefix + videoId);
    }

    private static BusinessRuleException invalidProviderVideo() {
        return new BusinessRuleException(INVALID_PROVIDER_VIDEO_MESSAGE);
    }
}
