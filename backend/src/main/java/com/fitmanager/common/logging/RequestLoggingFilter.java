package com.fitmanager.common.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.slf4j.spi.LoggingEventBuilder;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Garante correlação via {@code X-Request-Id} sanitizado no MDC e registra metadados HTTP
 * seguros ao final de cada requisição, sem expor cabeçalhos, cookies, query strings ou payloads.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestLoggingFilter extends OncePerRequestFilter {

    public static final String REQUEST_ID_HEADER = "X-Request-Id";
    public static final String MDC_REQUEST_ID_KEY = "requestId";

    private static final Logger log = LoggerFactory.getLogger(RequestLoggingFilter.class);
    private static final Pattern VALID_REQUEST_ID = Pattern.compile("^[A-Za-z0-9._-]{1,64}$");
    private static final Pattern CONTROL_CHARS = Pattern.compile("[\\p{Cntrl}]");

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String requestId = resolveRequestId(request.getHeader(REQUEST_ID_HEADER));
        String previousRequestId = MDC.get(MDC_REQUEST_ID_KEY);
        long startNanos = System.nanoTime();

        response.setHeader(REQUEST_ID_HEADER, requestId);
        MDC.put(MDC_REQUEST_ID_KEY, requestId);

        try {
            filterChain.doFilter(request, response);
        } finally {
            long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
            logCompletion(request.getMethod(), request.getRequestURI(), response.getStatus(), durationMs);
            restoreMdc(previousRequestId);
        }
    }

    private String resolveRequestId(String candidate) {
        if (candidate != null && VALID_REQUEST_ID.matcher(candidate).matches()) {
            return candidate;
        }
        return UUID.randomUUID().toString();
    }

    private void logCompletion(String method, String rawPath, int status, long durationMs) {
        String safeMethod = sanitizeToken(method);
        String safePath = sanitizeToken(rawPath);
        boolean isHealthEndpoint =
                "/actuator/health".equals(safePath) || safePath.startsWith("/actuator/health/");

        LoggingEventBuilder builder = isHealthEndpoint ? log.atDebug() : log.atInfo();
        builder.addKeyValue("method", safeMethod)
                .addKeyValue("path", safePath)
                .addKeyValue("status", status)
                .addKeyValue("durationMs", durationMs)
                .log(
                        "HTTP {} {} completed status={} durationMs={}",
                        safeMethod,
                        safePath,
                        status,
                        durationMs);
    }

    private String sanitizeToken(String value) {
        if (value == null) {
            return "";
        }
        String withoutControlChars = CONTROL_CHARS.matcher(value).replaceAll("");
        return SensitiveDataMasker.mask(withoutControlChars);
    }

    private void restoreMdc(String previousRequestId) {
        if (previousRequestId != null) {
            MDC.put(MDC_REQUEST_ID_KEY, previousRequestId);
        } else {
            MDC.remove(MDC_REQUEST_ID_KEY);
        }
    }
}
