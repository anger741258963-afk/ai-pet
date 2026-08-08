package com.virtualaipet.safety;

import java.util.Set;

public record SafetyResult(
    SafetyDecision decision,
    Set<SafetyCategory> categories,
    String reasonCode,
    String normalizedText,
    String userMessage,
    String feedbackToken,
    boolean providerChecked
) {
    public static SafetyResult allow(String text) {
        return new SafetyResult(SafetyDecision.ALLOW, Set.of(), "LOCAL_SAFE", text, null, null, false);
    }

    public boolean canContinue() {
        return decision.canContinue();
    }
}
