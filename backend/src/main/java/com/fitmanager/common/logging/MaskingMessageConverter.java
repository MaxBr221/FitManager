package com.fitmanager.common.logging;

import ch.qos.logback.classic.pattern.ClassicConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;

/**
 * Conversor Logback que aplica {@link SensitiveDataMasker} na mensagem formatada em logs de texto.
 */
public class MaskingMessageConverter extends ClassicConverter {

    @Override
    public String convert(ILoggingEvent event) {
        String formatted = event.getFormattedMessage();
        return formatted == null ? "" : SensitiveDataMasker.mask(formatted);
    }
}
