package com.virtualaipet.safety;

import java.util.Set;

public interface ExternalSafetyProvider {
    ProviderVerdict review(String normalizedText, SafetyDirection direction);
    boolean available();

    record ProviderVerdict(SafetyDecision decision, Set<SafetyCategory> categories,
                           String reasonCode, boolean available) {
        public static ProviderVerdict unavailable() {
            return new ProviderVerdict(SafetyDecision.SAFE_RESPONSE, Set.of(), "PROVIDER_UNAVAILABLE", false);
        }
    }
}
