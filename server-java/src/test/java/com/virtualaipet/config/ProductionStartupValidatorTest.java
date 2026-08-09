package com.virtualaipet.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class ProductionStartupValidatorTest {
    @Test
    void acceptsHardenedProductionConfiguration() {
        var settings = settings();

        assertThat(ProductionStartupValidator.violations(settings)).isEmpty();
    }

    @Test
    void rejectsMissingSecretDevelopmentControlsAndVerboseErrors() {
        var value = settings();
        var unsafe = new ProductionStartupValidator.Settings(
            "short", value.aiMode(), value.aiApiKey(), true, true, true,
            value.pushEnabled(), value.pushDispatcherEnabled(), value.pushProvider(),
            true, true, "always", value.corsAllowedOrigins());

        assertThat(ProductionStartupValidator.violations(unsafe))
            .containsExactly(
                "VIRTUAL_PET_AUTH_SECRET must contain at least 32 characters",
                "development authentication and clock controls must be disabled",
                "runtime schema bootstrap must be disabled",
                "server.error.include-message must be never");
    }

    @Test
    void rejectsProviderWithoutKeyAndSimulatedProductionPush() {
        var value = settings();
        var unsafe = new ProductionStartupValidator.Settings(
            value.authSecret(), "provider", "", false, false, false,
            true, true, "LOGGING", false, false, "never", "*");

        assertThat(ProductionStartupValidator.violations(unsafe))
            .containsExactly(
                "Provider mode requires VIRTUAL_PET_AI_API_KEY",
                "LOGGING push provider cannot deliver production notifications",
                "wildcard CORS is not allowed in production");
    }

    @Test
    void parsesConfiguredCorsOriginsWithoutImplicitWildcard() {
        assertThat(CorsConfig.allowedOrigins(" https://app.example,https://admin.example "))
            .containsExactly("https://app.example", "https://admin.example");
        assertThat(CorsConfig.allowedOrigins(" ")).isEqualTo(List.of());
    }

    private ProductionStartupValidator.Settings settings() {
        return new ProductionStartupValidator.Settings(
            "0123456789abcdef0123456789abcdef",
            "template",
            "",
            false,
            false,
            false,
            false,
            false,
            "LOGGING",
            false,
            false,
            "never",
            "https://app.example");
    }
}
