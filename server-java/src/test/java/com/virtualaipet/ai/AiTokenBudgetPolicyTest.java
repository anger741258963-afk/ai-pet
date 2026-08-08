package com.virtualaipet.ai;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AiTokenBudgetPolicyTest {
    private final AiTokenBudgetPolicy policy = new AiTokenBudgetPolicy(
        8192, 512, 1024, false, 1024, 2048, false, 1024, 2048, false,
        1024, 2048, false, 4096, 8192, true);

    @Test
    void usesIndependentTaskBudgetsAndThinkingModes() {
        assertThat(policy.initial(AiTaskType.INTENT_CLASSIFICATION).maxOutputTokens()).isEqualTo(512);
        assertThat(policy.initial(AiTaskType.CHAT_REPLY).maxOutputTokens()).isEqualTo(1024);
        assertThat(policy.initial(AiTaskType.COMPLEX_REASONING).maxOutputTokens()).isEqualTo(4096);
        assertThat(policy.initial(AiTaskType.CHAT_REPLY).thinkingEnabled()).isFalse();
        assertThat(policy.initial(AiTaskType.COMPLEX_REASONING).thinkingEnabled()).isTrue();
    }

    @Test
    void clampsConfiguredAndRetryBudgetsToTheGlobalHardLimit() {
        AiTokenBudgetPolicy unsafe = new AiTokenBudgetPolicy(
            99999, 99999, 99999, false, 99999, 99999, false, 99999, 99999, false,
            99999, 99999, false, 99999, 99999, true);
        var initial = unsafe.initial(AiTaskType.CHAT_REPLY);

        assertThat(unsafe.globalMaxOutputTokens()).isEqualTo(8192);
        assertThat(initial.maxOutputTokens()).isEqualTo(8192);
        assertThat(unsafe.afterTruncation(initial).maxOutputTokens()).isEqualTo(8192);
    }

    @Test
    void globalLimitAlsoCapsEveryTaskBudget() {
        AiTokenBudgetPolicy limited = new AiTokenBudgetPolicy(
            2048, 512, 1024, false, 4096, 8192, false, 4096, 8192, false,
            4096, 8192, false, 4096, 8192, true);

        assertThat(limited.initial(AiTaskType.CHAT_REPLY).maxOutputTokens()).isEqualTo(2048);
        assertThat(limited.afterTruncation(limited.initial(AiTaskType.CHAT_REPLY)).maxOutputTokens()).isEqualTo(2048);
    }
}
