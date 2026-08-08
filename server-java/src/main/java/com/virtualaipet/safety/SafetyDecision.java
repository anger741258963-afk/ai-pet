package com.virtualaipet.safety;

public enum SafetyDecision {
    ALLOW,
    ALLOW_WITH_GUARDRAIL,
    SAFE_RESPONSE,
    BLOCK,
    CRISIS_SUPPORT;

    public boolean canContinue() {
        return this == ALLOW || this == ALLOW_WITH_GUARDRAIL;
    }
}
