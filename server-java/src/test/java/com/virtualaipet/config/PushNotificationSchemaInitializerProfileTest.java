package com.virtualaipet.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

class PushNotificationSchemaInitializerProfileTest {
    @Test
    void prodNeverRegistersPushSchemaInitializer() {
        try (AnnotationConfigApplicationContext context = context("prod", true)) {
            assertThat(context.getBeansOfType(PushNotificationSchemaInitializer.class)).isEmpty();
        }
    }

    @Test
    void localCanRegisterBootstrapWhenExplicitlyEnabled() {
        try (AnnotationConfigApplicationContext context = context("local", true)) {
            assertThat(context.getBeansOfType(PushNotificationSchemaInitializer.class)).hasSize(1);
        }
    }

    @Test
    void localDoesNotRegisterBootstrapWhenDisabled() {
        try (AnnotationConfigApplicationContext context = context("local", false)) {
            assertThat(context.getBeansOfType(PushNotificationSchemaInitializer.class)).isEmpty();
        }
    }

    private AnnotationConfigApplicationContext context(String profile, boolean enabled) {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.getEnvironment().setActiveProfiles(profile);
        TestPropertyValues.of("virtual-pet.push.schema-bootstrap-enabled=" + enabled).applyTo(context);
        context.registerBean(JdbcTemplate.class, () -> mock(JdbcTemplate.class));
        context.register(PushNotificationSchemaInitializer.class);
        context.refresh();
        return context;
    }
}
