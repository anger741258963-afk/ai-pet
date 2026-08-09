package com.virtualaipet.config;

import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Fails production startup before serving traffic when a release-only safety invariant is missing. */
@Component
@Profile("production")
@Order(Ordered.HIGHEST_PRECEDENCE)
public final class ProductionStartupValidator implements ApplicationRunner {
    private final Settings settings;

    @Autowired
    public ProductionStartupValidator(
        @Value("${virtual-pet.auth.secret:}") String authSecret,
        @Value("${virtual-pet.ai.mode:template}") String aiMode,
        @Value("${virtual-pet.ai.api-key:}") String aiApiKey,
        @Value("${virtual-pet.dev-clock.enabled:false}") boolean devClockEnabled,
        @Value("${virtual-pet.dev-auth.enabled:false}") boolean devAuthEnabled,
        @Value("${virtual-pet.mock-password-auth.enabled:false}") boolean mockPasswordAuthEnabled,
        @Value("${virtual-pet.push.enabled:false}") boolean pushEnabled,
        @Value("${virtual-pet.push.dispatcher-enabled:false}") boolean pushDispatcherEnabled,
        @Value("${virtual-pet.push.provider:LOGGING}") String pushProvider,
        @Value("${virtual-pet.push.schema-bootstrap-enabled:false}") boolean pushSchemaBootstrapEnabled,
        @Value("${virtual-pet.analytics.schema-bootstrap-enabled:false}") boolean analyticsSchemaBootstrapEnabled,
        @Value("${server.error.include-message:never}") String errorIncludeMessage,
        @Value("${virtual-pet.cors.allowed-origins:}") String corsAllowedOrigins
    ) {
        this(new Settings(authSecret, aiMode, aiApiKey, devClockEnabled, devAuthEnabled,
            mockPasswordAuthEnabled, pushEnabled, pushDispatcherEnabled, pushProvider,
            pushSchemaBootstrapEnabled, analyticsSchemaBootstrapEnabled, errorIncludeMessage,
            corsAllowedOrigins));
    }

    ProductionStartupValidator(Settings settings) {
        this.settings = settings;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<String> violations = violations(settings);
        if (!violations.isEmpty()) {
            throw new IllegalStateException("Production configuration rejected: " + String.join("; ", violations));
        }
    }

    static List<String> violations(Settings value) {
        List<String> violations = new ArrayList<>();
        if (value.authSecret() == null || value.authSecret().length() < 32) {
            violations.add("VIRTUAL_PET_AUTH_SECRET must contain at least 32 characters");
        }
        if (value.devClockEnabled() || value.devAuthEnabled() || value.mockPasswordAuthEnabled()) {
            violations.add("development authentication and clock controls must be disabled");
        }
        if (value.pushSchemaBootstrapEnabled() || value.analyticsSchemaBootstrapEnabled()) {
            violations.add("runtime schema bootstrap must be disabled");
        }
        if (!"never".equalsIgnoreCase(value.errorIncludeMessage())) {
            violations.add("server.error.include-message must be never");
        }
        if ("provider".equalsIgnoreCase(value.aiMode())
            && (value.aiApiKey() == null || value.aiApiKey().isBlank())) {
            violations.add("Provider mode requires VIRTUAL_PET_AI_API_KEY");
        }
        if ((value.pushEnabled() || value.pushDispatcherEnabled())
            && "LOGGING".equalsIgnoreCase(value.pushProvider())) {
            violations.add("LOGGING push provider cannot deliver production notifications");
        }
        if (CorsConfig.allowedOrigins(value.corsAllowedOrigins()).contains("*")) {
            violations.add("wildcard CORS is not allowed in production");
        }
        return List.copyOf(violations);
    }

    record Settings(
        String authSecret,
        String aiMode,
        String aiApiKey,
        boolean devClockEnabled,
        boolean devAuthEnabled,
        boolean mockPasswordAuthEnabled,
        boolean pushEnabled,
        boolean pushDispatcherEnabled,
        String pushProvider,
        boolean pushSchemaBootstrapEnabled,
        boolean analyticsSchemaBootstrapEnabled,
        String errorIncludeMessage,
        String corsAllowedOrigins
    ) { }
}
