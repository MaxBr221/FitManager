package com.fitmanager.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

@Tag("unit")
class ReminderPropertiesTest {

    private final ApplicationContextRunner contextRunner =
            new ApplicationContextRunner().withUserConfiguration(TestPropsConfig.class);

    @Configuration
    @EnableConfigurationProperties(ReminderProperties.class)
    static class TestPropsConfig {}

    @Test
    void defaultsToDisabledAndValidatesBounds() {
        ReminderProperties disabled = ReminderProperties.disabled();
        assertThat(disabled.enabled()).isFalse();
        assertThat(disabled.batchSize()).isEqualTo(ReminderProperties.DEFAULT_BATCH_SIZE);
        assertThat(disabled.pollIntervalMs()).isEqualTo(ReminderProperties.DEFAULT_POLL_INTERVAL_MS);

        assertThatThrownBy(() -> new ReminderProperties(false, 0, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ReminderProperties(false, 101, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ReminderProperties(false, null, 999L))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void bindsRelaxedPropertiesAndTogglesReminderSchedulerConditionally() {
        contextRunner
                .withUserConfiguration(ReminderScheduler.class)
                .withBean(
                        ReminderDispatcher.class,
                        () -> Mockito.mock(ReminderDispatcher.class))
                .withPropertyValues("fitmanager.reminders.enabled=false")
                .run(
                        ctx -> {
                            assertThat(ctx).hasNotFailed();
                            assertThat(ctx.getBean(ReminderProperties.class).enabled()).isFalse();
                            assertThat(ctx).doesNotHaveBean(ReminderScheduler.class);
                        });

        contextRunner
                .withUserConfiguration(ReminderScheduler.class)
                .withBean(
                        ReminderDispatcher.class,
                        () -> Mockito.mock(ReminderDispatcher.class))
                .withPropertyValues(
                        "fitmanager.reminders.enabled=true",
                        "fitmanager.reminders.batch-size=15",
                        "fitmanager.reminders.poll-interval-ms=5000")
                .run(
                        ctx -> {
                            assertThat(ctx).hasNotFailed();
                            ReminderProperties props = ctx.getBean(ReminderProperties.class);
                            assertThat(props.enabled()).isTrue();
                            assertThat(props.batchSize()).isEqualTo(15);
                            assertThat(props.pollIntervalMs()).isEqualTo(5000L);
                            assertThat(ctx).hasSingleBean(ReminderScheduler.class);
                        });
    }
}
