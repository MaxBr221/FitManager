package com.fitmanager.common.logging;

import ch.qos.logback.classic.spi.IThrowableProxy;
import org.springframework.boot.logging.logback.ExtendedWhitespaceThrowableProxyConverter;

/**
 * Conversor Logback que sanitiza mensagens e stacktraces de exceções em logs de texto.
 */
public class MaskingThrowableConverter extends ExtendedWhitespaceThrowableProxyConverter {

    @Override
    protected String throwableProxyToString(IThrowableProxy tp) {
        String rendered = super.throwableProxyToString(tp);
        return rendered == null ? "" : SensitiveDataMasker.mask(rendered);
    }
}
