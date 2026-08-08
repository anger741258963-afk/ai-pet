package com.virtualaipet.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

class AnalyticsSchemaInitializerProfileTest {
    @Test void prodNeverRegistersAnalyticsSchemaInitializer() {
        try (AnnotationConfigApplicationContext context = context("prod", true)) {
            assertThat(context.getBeansOfType(AnalyticsSchemaInitializer.class)).isEmpty();
        }
    }
    @Test void localRegistersOnlyWithExplicitBootstrapSwitch() {
        try (AnnotationConfigApplicationContext enabled = context("local", true);
             AnnotationConfigApplicationContext disabled = context("local", false)) {
            assertThat(enabled.getBeansOfType(AnalyticsSchemaInitializer.class)).hasSize(1);
            assertThat(disabled.getBeansOfType(AnalyticsSchemaInitializer.class)).isEmpty();
        }
    }
    private AnnotationConfigApplicationContext context(String profile, boolean enabled) {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.getEnvironment().setActiveProfiles(profile);
        TestPropertyValues.of("virtual-pet.analytics.schema-bootstrap-enabled=" + enabled).applyTo(context);
        context.registerBean(JdbcTemplate.class, () -> mock(JdbcTemplate.class));
        context.register(AnalyticsSchemaInitializer.class);
        context.refresh();
        return context;
    }
}
