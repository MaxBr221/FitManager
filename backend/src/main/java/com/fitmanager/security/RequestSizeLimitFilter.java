package com.fitmanager.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitmanager.common.exception.ProblemDetailSupport;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Impõe limite máximo de tamanho ao corpo de requisições HTTP (incluindo {@code application/json}
 * e {@code Transfer-Encoding: chunked}) antes da desserialização Jackson, respondendo com {@code
 * 413 Payload Too Large} em formato {@link ProblemDetail} (SEG-03).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class RequestSizeLimitFilter extends OncePerRequestFilter {

    public static final long DEFAULT_MAX_BYTES = 1_048_576L; // 1 MiB

    private final long maxBytes;
    private final ObjectMapper objectMapper;

    public RequestSizeLimitFilter(
            @Value("${fitmanager.http.max-request-body-bytes:1048576}") long maxBytes,
            ObjectMapper objectMapper) {
        if (maxBytes <= 0) {
            throw new IllegalArgumentException(
                    "fitmanager.http.max-request-body-bytes deve ser maior que zero.");
        }
        this.maxBytes = maxBytes;
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper não pode ser nulo.");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        long contentLength = request.getContentLengthLong();
        if (contentLength > maxBytes) {
            writePayloadTooLarge(request, response);
            return;
        }

        BoundedServletRequest wrapped = new BoundedServletRequest(request, maxBytes);
        try {
            filterChain.doFilter(wrapped, response);
        } catch (RequestBodyTooLargeException ex) {
            if (!response.isCommitted()) {
                writePayloadTooLarge(request, response);
            }
        }
    }

    private void writePayloadTooLarge(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        ProblemDetail problem =
                ProblemDetailSupport.create(
                        HttpStatus.PAYLOAD_TOO_LARGE,
                        "Corpo da requisição muito grande",
                        "O corpo da requisição excede o limite máximo permitido.",
                        URI.create(request.getRequestURI()),
                        Instant.now());
        response.setStatus(HttpStatus.PAYLOAD_TOO_LARGE.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getWriter(), problem);
    }

    private static final class RequestBodyTooLargeException extends RuntimeException {
        private RequestBodyTooLargeException() {
            super("Corpo da requisição excedeu o limite máximo.");
        }
    }

    private static final class BoundedServletRequest extends HttpServletRequestWrapper {
        private final long maxBytes;
        private ServletInputStream stream;

        private BoundedServletRequest(HttpServletRequest request, long maxBytes) {
            super(request);
            this.maxBytes = maxBytes;
        }

        @Override
        public ServletInputStream getInputStream() throws IOException {
            if (stream == null) {
                stream = new BoundedInputStream(super.getInputStream(), maxBytes);
            }
            return stream;
        }
    }

    private static final class BoundedInputStream extends ServletInputStream {
        private final ServletInputStream delegate;
        private final long maxBytes;
        private long bytesRead;

        private BoundedInputStream(ServletInputStream delegate, long maxBytes) {
            this.delegate = delegate;
            this.maxBytes = maxBytes;
        }

        @Override
        public int read() throws IOException {
            int data = delegate.read();
            if (data != -1) {
                incrementAndCheck(1);
            }
            return data;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            int read = delegate.read(b, off, len);
            if (read > 0) {
                incrementAndCheck(read);
            }
            return read;
        }

        private void incrementAndCheck(int count) {
            bytesRead += count;
            if (bytesRead > maxBytes) {
                throw new RequestBodyTooLargeException();
            }
        }

        @Override
        public boolean isFinished() {
            return delegate.isFinished();
        }

        @Override
        public boolean isReady() {
            return delegate.isReady();
        }

        @Override
        public void setReadListener(ReadListener readListener) {
            delegate.setReadListener(readListener);
        }
    }
}
