package com.fitmanager.assistant;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Registra o enhancer NoOp custo zero quando nenhum provedor externo é configurado (IA-01). */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AssistantProperties.class)
public class AssistantConfig {

    @Bean
    @ConditionalOnMissingBean(AssistantSummaryEnhancer.class)
    public AssistantSummaryEnhancer assistantSummaryEnhancer() {
        return new NoOpAssistantSummaryEnhancer();
    }
}
