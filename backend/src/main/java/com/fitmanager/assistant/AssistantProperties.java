package com.fitmanager.assistant;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuração fail-closed do Assistente Analítico (IA-01, ADR-0003). Por padrão opera 100% local e
 * determinístico em Java, sem custo e sem chamadas externas.
 */
@ConfigurationProperties(prefix = "fitmanager.assistant")
public record AssistantProperties(
        boolean externalProviderEnabled,
        String provider,
        int defaultWindowDays,
        int minSessionsForTrends) {

    public static final String LOCAL_PROVIDER = "LOCAL_DETERMINISTIC";
    public static final int MIN_WINDOW_DAYS = 7;
    public static final int MAX_WINDOW_DAYS = 180;
    public static final int DEFAULT_WINDOW_DAYS = 30;
    public static final int DEFAULT_MIN_SESSIONS_FOR_TRENDS = 3;

    public AssistantProperties {
        provider =
                (provider == null || provider.isBlank())
                        ? LOCAL_PROVIDER
                        : provider.trim().toUpperCase();
        if (defaultWindowDays == 0) {
            defaultWindowDays = DEFAULT_WINDOW_DAYS;
        }
        if (defaultWindowDays < MIN_WINDOW_DAYS || defaultWindowDays > MAX_WINDOW_DAYS) {
            throw new IllegalArgumentException(
                    "fitmanager.assistant.default-window-days deve estar entre "
                            + MIN_WINDOW_DAYS
                            + " e "
                            + MAX_WINDOW_DAYS
                            + ".");
        }
        if (minSessionsForTrends == 0) {
            minSessionsForTrends = DEFAULT_MIN_SESSIONS_FOR_TRENDS;
        }
        if (minSessionsForTrends < 2 || minSessionsForTrends > 30) {
            throw new IllegalArgumentException(
                    "fitmanager.assistant.min-sessions-for-trends deve estar entre 2 e 30.");
        }
        if (externalProviderEnabled && LOCAL_PROVIDER.equals(provider)) {
            throw new IllegalArgumentException(
                    "ASSISTANT_EXTERNAL_PROVIDER_ENABLED=true exige um provedor externo explícito"
                            + " diferente de LOCAL_DETERMINISTIC.");
        }
    }
}
