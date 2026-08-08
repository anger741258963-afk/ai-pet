package com.virtualaipet.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.virtualaipet.time.AppClock;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

class DevClockControllerProfileTest {
    @Test
    void prodProfileDoesNotExposeDevClockController() {
        try (AnnotationConfigApplicationContext context = context("prod", true)) {
            assertThat(context.getBeansOfType(DevClockController.class)).isEmpty();
        }
    }

    @Test
    void localProfileCanExposeDevClockControllerWhenExplicitlyEnabled() {
        try (AnnotationConfigApplicationContext context = context("local", true)) {
            assertThat(context.getBeansOfType(DevClockController.class)).hasSize(1);
        }
    }

    @Test
    void localProfileDoesNotExposeDevClockControllerByDefault() {
        try (AnnotationConfigApplicationContext context = context("local", false)) {
            assertThat(context.getBeansOfType(DevClockController.class)).isEmpty();
        }
    }

    private AnnotationConfigApplicationContext context(String profile, boolean enabled) {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.getEnvironment().setActiveProfiles(profile);
        TestPropertyValues.of("virtual-pet.dev-clock.enabled=" + enabled).applyTo(context);
        context.register(AppClock.class, DevClockController.class);
        context.refresh();
        return context;
    }
}
