package com.fitmanager.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;
import org.mockito.Mockito;

@Tag("unit")
class NotificationEmailPropertiesTest {

    private final ApplicationContextRunner contextRunner =
            new ApplicationContextRunner().withUserConfiguration(TestPropsConfig.class);

    @Configuration
    @EnableConfigurationProperties(NotificationEmailProperties.class)
    static class TestPropsConfig {
        @Bean
        JavaMailSender javaMailSender() {
            return Mockito.mock(JavaMailSender.class);
        }
    }

    @Test
    void bindsRelaxedPropertiesAndTogglesSmtpSenderAndSchedulerConditionally() {
        contextRunner
                .withUserConfiguration(SmtpEmailSender.class, NotificationEmailScheduler.class)
                .withBean(
                        NotificationEmailDispatcher.class,
                        () -> Mockito.mock(NotificationEmailDispatcher.class))
                .withPropertyValues("fitmanager.notifications.email.enabled=false")
                .run(
                        ctx -> {
                            assertThat(ctx).hasNotFailed();
                            assertThat(ctx.getBean(NotificationEmailProperties.class).enabled())
                                    .isFalse();
                            assertThat(ctx).doesNotHaveBean(SmtpEmailSender.class);
                            assertThat(ctx).doesNotHaveBean(NotificationEmailScheduler.class);
                        });

        contextRunner
                .withUserConfiguration(SmtpEmailSender.class, NotificationEmailScheduler.class)
                .withBean(
                        NotificationEmailDispatcher.class,
                        () -> Mockito.mock(NotificationEmailDispatcher.class))
                .withPropertyValues(
                        "fitmanager.notifications.email.enabled=true",
                        "fitmanager.notifications.email.from-address=no-reply@fitmanager.local",
                        "fitmanager.notifications.email.public-app-url=https://app.fitmanager.local/")
                .run(
                        ctx -> {
                            assertThat(ctx).hasNotFailed();
                            NotificationEmailProperties props =
                                    ctx.getBean(NotificationEmailProperties.class);
                            assertThat(props.enabled()).isTrue();
                            assertThat(props.publicAppUrl())
                                    .isEqualTo("https://app.fitmanager.local");
                            assertThat(ctx).hasSingleBean(SmtpEmailSender.class);
                            assertThat(ctx).hasSingleBean(NotificationEmailScheduler.class);
                        });
    }

    @Test
    void defaultsToDisabledAndNormalizesValidValues() {
        NotificationEmailProperties disabled = NotificationEmailProperties.disabled();
        assertThat(disabled.enabled()).isFalse();
        assertThat(disabled.fromName()).isEqualTo("FitManager");
        assertThat(disabled.batchSize()).isEqualTo(20);
        assertThat(disabled.maxAttempts()).isEqualTo(5);

        NotificationEmailProperties enabled =
                new NotificationEmailProperties(
                        true,
                        "no-reply@fitmanager.local",
                        "FitManager App",
                        "https://app.fitmanager.local///",
                        10,
                        3,
                        Duration.ofSeconds(30),
                        Duration.ofMinutes(10),
                        5_000L,
                        Duration.ofMinutes(2));
        assertThat(enabled.enabled()).isTrue();
        assertThat(enabled.publicAppUrl()).isEqualTo("https://app.fitmanager.local");
    }

    @Test
    void failsClosedWhenEnabledWithoutValidFromAddressOrInvalidBounds() {
        assertThatThrownBy(
                        () ->
                                new NotificationEmailProperties(
                                        true, null, null, null, null, null, null, null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () ->
                                new NotificationEmailProperties(
                                        true,
                                        "foo,bar@baz.com",
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () ->
                                new NotificationEmailProperties(
                                        false,
                                        "bad-email",
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () ->
                                new NotificationEmailProperties(
                                        false,
                                        null,
                                        "Fit\r\nManager",
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () ->
                                new NotificationEmailProperties(
                                        false,
                                        null,
                                        null,
                                        "https://app.fitmanager.local:99999",
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () ->
                                new NotificationEmailProperties(
                                        false,
                                        null,
                                        null,
                                        "https://app.fitmanager.local:",
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () ->
                                new NotificationEmailProperties(
                                        false,
                                        null,
                                        null,
                                        "https://user:pass@app.fitmanager.local",
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () ->
                                new NotificationEmailProperties(
                                        false,
                                        null,
                                        null,
                                        "https://app.fitmanager.local?x=1",
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () ->
                                new NotificationEmailProperties(
                                        false,
                                        null,
                                        null,
                                        null,
                                        101,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () ->
                                new NotificationEmailProperties(
                                        false,
                                        null,
                                        null,
                                        null,
                                        null,
                                        11,
                                        null,
                                        null,
                                        null,
                                        null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () ->
                                new NotificationEmailProperties(
                                        false,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        999L,
                                        null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () ->
                                new NotificationEmailProperties(
                                        false,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        Duration.ofMinutes(5),
                                        Duration.ofMinutes(1),
                                        null,
                                        null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
