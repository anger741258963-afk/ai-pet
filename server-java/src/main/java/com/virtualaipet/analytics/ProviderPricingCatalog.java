package com.virtualaipet.analytics;

import java.util.Locale;
import org.springframework.stereotype.Component;

/** Empty by default: no production price is inferred from a model name. */
@Component
public final class ProviderPricingCatalog {
    private final AnalyticsProperties properties;
    public ProviderPricingCatalog(AnalyticsProperties properties) { this.properties = properties; }
    public ProviderCostCalculator.Price find(String provider, String model) {
        return properties.pricing().stream()
            .filter(p -> equal(p.provider(), provider) && equal(p.model(), model)).findFirst()
            .map(p -> new ProviderCostCalculator.Price(p.provider(), p.model(), p.inputPricePerMillion(),
                p.cachedInputPricePerMillion(), p.outputPricePerMillion(), p.reasoningPricePerMillion(),
                p.currency() == null ? "USD" : p.currency(), p.pricingVersion()))
            .orElse(null);
    }
    private boolean equal(String left, String right) { return left != null && right != null && left.equalsIgnoreCase(right); }
}
