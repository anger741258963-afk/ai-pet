package com.virtualaipet.analytics;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "virtual-pet.analytics")
public record AnalyticsProperties(boolean schemaBootstrapEnabled, boolean aggregationEnabled,
                                  String defaultTimezone, List<Pricing> pricing) {
    public AnalyticsProperties {
        defaultTimezone = defaultTimezone == null || defaultTimezone.isBlank() ? "Asia/Shanghai" : defaultTimezone;
        pricing = pricing == null ? List.of() : List.copyOf(pricing);
    }
    public record Pricing(String provider, String model, BigDecimal inputPricePerMillion,
                          BigDecimal cachedInputPricePerMillion, BigDecimal outputPricePerMillion,
                          BigDecimal reasoningPricePerMillion, String currency, String pricingVersion) { }
}
