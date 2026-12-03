package com.fitmanager.common.logging;

import ch.qos.logback.classic.PatternLayout;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.encoder.Encoder;
import ch.qos.logback.core.encoder.EncoderBase;
import ch.qos.logback.core.encoder.LayoutWrappingEncoder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.springframework.boot.logging.logback.StructuredLogEncoder;
import org.springframework.core.env.Environment;

/**
 * Seleciona entre o {@link StructuredLogEncoder} JSON sanitizado do Spring Boot 3.5 (padrão *fail-closed*
 * fora do perfil {@code dev}) e o layout console legível ({@code console}) com correlação
 * {@code requestId} e sanitização de dados sensíveis.
 */
public class FitManagerConsoleEncoder extends EncoderBase<ILoggingEvent> {

    private static final String CONSOLE_PATTERN =
            "%d{yyyy-MM-dd'T'HH:mm:ss.SSSXXX} %5p --- [requestId=%maskedReqId] "
                    + "[%15.15t] %-40.40logger{39} : %maskedMsg%n%maskedWEx";

    private String format = FitManagerStructuredLogFormatter.class.getName();
    private Charset charset = StandardCharsets.UTF_8;
    private Encoder<ILoggingEvent> delegate;

    public void setFormat(String format) {
        this.format = format;
    }

    public void setCharset(Charset charset) {
        if (charset != null) {
            this.charset = charset;
        }
    }

    @Override
    public void start() {
        String resolvedFormat = normalizeFormat(format);
        boolean hasSpringEnvironment =
                getContext() != null
                        && getContext().getObject(Environment.class.getName()) != null;

        if (!hasSpringEnvironment || isReadableConsoleFormat(resolvedFormat)) {
            this.delegate = buildPatternEncoder();
        } else {
            this.delegate = buildStructuredEncoder();
        }

        this.delegate.start();
        super.start();
    }

    @Override
    public byte[] headerBytes() {
        return delegate != null ? delegate.headerBytes() : new byte[0];
    }

    @Override
    public byte[] encode(ILoggingEvent event) {
        return delegate.encode(event);
    }

    @Override
    public byte[] footerBytes() {
        return delegate != null ? delegate.footerBytes() : new byte[0];
    }

    @Override
    public void stop() {
        if (delegate != null && delegate.isStarted()) {
            delegate.stop();
        }
        super.stop();
    }

    private Encoder<ILoggingEvent> buildStructuredEncoder() {
        StructuredLogEncoder structuredEncoder = new StructuredLogEncoder();
        structuredEncoder.setContext(getContext());
        structuredEncoder.setCharset(charset);
        structuredEncoder.setFormat(FitManagerStructuredLogFormatter.class.getName());
        return structuredEncoder;
    }

    private Encoder<ILoggingEvent> buildPatternEncoder() {
        PatternLayout layout = new PatternLayout();
        layout.setContext(getContext());
        layout.getInstanceConverterMap().put("maskedReqId", MaskingRequestIdConverter::new);
        layout.getInstanceConverterMap().put("maskedMsg", MaskingMessageConverter::new);
        layout.getInstanceConverterMap().put("maskedWEx", MaskingThrowableConverter::new);
        layout.setPattern(CONSOLE_PATTERN);
        layout.start();

        LayoutWrappingEncoder<ILoggingEvent> encoder = new LayoutWrappingEncoder<>();
        encoder.setContext(getContext());
        encoder.setCharset(charset);
        encoder.setLayout(layout);
        return encoder;
    }

    private String normalizeFormat(String raw) {
        return raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
    }

    private boolean isReadableConsoleFormat(String normalized) {
        return "console".equals(normalized);
    }

    /** Sanitiza o valor de {@code requestId} no MDC contra segredos e quebras de linha em logs texto. */
    public static class MaskingRequestIdConverter extends ch.qos.logback.classic.pattern.ClassicConverter {

        @Override
        public String convert(ILoggingEvent event) {
            String requestId = event.getMDCPropertyMap().get(RequestLoggingFilter.MDC_REQUEST_ID_KEY);
            if (requestId == null || requestId.isBlank()) {
                return "none";
            }
            return SensitiveDataMasker.mask(requestId).replace("\r", "").replace("\n", "");
        }
    }
}
