package com.virtualaipet.analytics;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class ProviderCostCalculatorTest {
    private final ProviderCostCalculator.Price price = new ProviderCostCalculator.Price("TEST", "test-model",
        new BigDecimal("2.50"), new BigDecimal("1.25"), new BigDecimal("10.00"), new BigDecimal("20.00"), "USD", "test-v1");

    @Test void calculatesInputAndOutputInIntegerMicros() {
        assertThat(ProviderCostCalculator.costMicros(new ProviderCostCalculator.Usage(1_000_000, 200_000, 0, 0), price)).isEqualTo(4_500_000L);
    }
    @Test void includesCachedAndReasoningTokens() {
        assertThat(ProviderCostCalculator.costMicros(new ProviderCostCalculator.Usage(0, 0, 1_000_000, 100_000), price)).isEqualTo(3_250_000L);
    }
    @Test void roundsOnlyTheFinalMicrosValue() {
        ProviderCostCalculator.Price tiny = new ProviderCostCalculator.Price("TEST", "tiny", new BigDecimal("0.5"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, "USD", "test");
        assertThat(ProviderCostCalculator.costMicros(new ProviderCostCalculator.Usage(1, 0, 0, 0), tiny)).isEqualTo(1L);
    }
    @Test void unknownPriceIsNotZero() {
        assertThat(ProviderCostCalculator.costMicros(new ProviderCostCalculator.Usage(10, 10, 0, 0), null)).isNull();
    }
}
