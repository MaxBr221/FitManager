package com.fitmanager.common.logging;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import org.slf4j.event.KeyValuePair;
import org.springframework.boot.json.JsonWriter;
import org.springframework.boot.logging.structured.StructuredLogFormatter;
import org.springframework.core.env.Environment;

/**
 * Formata eventos de log em JSON estruturado de linha única aplicando sanitização de dados
 * sensíveis.
 */
public class FitManagerStructuredLogFormatter implements StructuredLogFormatter<ILoggingEvent> {

    private static final Set<String> RESERVED_FIELDS =
            Set.of("timestamp", "level", "service", "logger", "thread", "message", "error");

    private final JsonWriter<ILoggingEvent> writer;

    public FitManagerStructuredLogFormatter(Environment environment) {
        String serviceName =
                environment.getProperty("spring.application.name", "fitmanager-backend");
        this.writer =
                JsonWriter.<ILoggingEvent>of(
                                members -> {
                                    members.add(
                                            "timestamp",
                                            event ->
                                                    Instant.ofEpochMilli(event.getTimeStamp())
                                                            .toString());
                                    members.add("level", event -> event.getLevel().toString());
                                    members.add("service", serviceName);
                                    members.add("logger", ILoggingEvent::getLoggerName);
                                    members.add("thread", ILoggingEvent::getThreadName);
                                    members.add(
                                            "message",
                                            event ->
                                                    SensitiveDataMasker.mask(
                                                            event.getFormattedMessage()));
                                    members.from(ILoggingEvent::getMDCPropertyMap)
                                            .whenNotEmpty()
                                            .usingPairs(this::writeSanitizedMdcPairs);
                                    members.from(ILoggingEvent::getKeyValuePairs)
                                            .whenNotEmpty()
                                            .usingPairs(this::writeSanitizedKeyValuePairs);
                                    members.add("error", ILoggingEvent::getThrowableProxy)
                                            .whenNotNull()
                                            .usingMembers(
                                                    errorMembers -> {
                                                        errorMembers.add(
                                                                "type",
                                                                IThrowableProxy::getClassName);
                                                        errorMembers.add(
                                                                "message",
                                                                proxy ->
                                                                        SensitiveDataMasker.mask(
                                                                                proxy.getMessage()));
                                                        errorMembers.add(
                                                                "stackTrace",
                                                                proxy ->
                                                                        SensitiveDataMasker.mask(
                                                                                ThrowableProxyUtil
                                                                                        .asString(
                                                                                                proxy)));
                                                    });
                                })
                        .withNewLineAtEnd();
    }

    @Override
    public String format(ILoggingEvent event) {
        return writer.writeToString(event);
    }

    private void writeSanitizedMdcPairs(
            Map<String, String> mdc, BiConsumer<String, Object> consumer) {
        for (Map.Entry<String, String> entry : mdc.entrySet()) {
            writeSanitizedPair(entry.getKey(), entry.getValue(), consumer);
        }
    }

    private void writeSanitizedKeyValuePairs(
            List<KeyValuePair> pairs, BiConsumer<String, Object> consumer) {
        for (KeyValuePair pair : pairs) {
            writeSanitizedPair(pair.key, pair.value, consumer);
        }
    }

    private void writeSanitizedPair(
            String key, Object value, BiConsumer<String, Object> consumer) {
        if (isAllowedField(key) && value != null) {
            consumer.accept(key, SensitiveDataMasker.sanitizeValue(value));
        }
    }

    private boolean isAllowedField(String key) {
        return key != null
                && !key.isBlank()
                && !RESERVED_FIELDS.contains(key)
                && !SensitiveDataMasker.isSensitiveKey(key);
    }
}
