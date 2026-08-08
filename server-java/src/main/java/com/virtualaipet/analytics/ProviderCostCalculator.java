package com.virtualaipet.analytics;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Uses decimal USD-per-million rates and rounds the final micro-currency amount HALF_UP. */
public final class ProviderCostCalculator {
    private ProviderCostCalculator() { }

    public static Long costMicros(Usage usage, Price price) {
        if (usage == null || price == null) return null;
        BigDecimal total = rate(usage.inputTokens(), price.inputPricePerMillion())
            .add(rate(usage.cachedInputTokens(), price.cachedInputPricePerMillion()))
            .add(rate(usage.outputTokens(), price.outputPricePerMillion()))
            .add(rate(usage.reasoningTokens(), price.reasoningPricePerMillion()));
        return total.setScale(0, RoundingMode.HALF_UP).longValueExact();
    }
    private static BigDecimal rate(long tokens, BigDecimal perMillion) {
        // USD/million tokens × 1,000,000 micros/USD ÷ 1,000,000 tokens cancels exactly.
        return BigDecimal.valueOf(Math.max(0, tokens)).multiply(perMillion == null ? BigDecimal.ZERO : perMillion);
    }
    public record Usage(long inputTokens, long outputTokens, long cachedInputTokens, long reasoningTokens) { }
    public record Price(String provider, String model, BigDecimal inputPricePerMillion, BigDecimal cachedInputPricePerMillion,
                        BigDecimal outputPricePerMillion, BigDecimal reasoningPricePerMillion, String currency,
                        String pricingVersion) { }
}
