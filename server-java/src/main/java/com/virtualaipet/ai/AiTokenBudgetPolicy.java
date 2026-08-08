package com.virtualaipet.ai;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Centralizes Provider token budgets; callers select a task type, never a raw token value. */
@Component
public final class AiTokenBudgetPolicy {
    public static final int HARD_MAX_OUTPUT_TOKENS = 8192;
    private final int globalMax;
    private final Budget intent;
    private final Budget chat;
    private final Budget memory;
    private final Budget structured;
    private final Budget complex;

    public AiTokenBudgetPolicy(
        @Value("${virtual-pet.ai.provider.global-max-output-tokens:8192}") int globalMax,
        @Value("${virtual-pet.ai.provider.intent-classifier.max-output-tokens:512}") int intentMax,
        @Value("${virtual-pet.ai.provider.intent-classifier.retry-max-output-tokens:1024}") int intentRetryMax,
        @Value("${virtual-pet.ai.provider.intent-classifier.thinking-enabled:false}") boolean intentThinking,
        @Value("${virtual-pet.ai.provider.chat-reply.max-output-tokens:1024}") int chatMax,
        @Value("${virtual-pet.ai.provider.chat-reply.retry-max-output-tokens:2048}") int chatRetryMax,
        @Value("${virtual-pet.ai.provider.chat-reply.thinking-enabled:false}") boolean chatThinking,
        @Value("${virtual-pet.ai.provider.memory-extraction.max-output-tokens:1024}") int memoryMax,
        @Value("${virtual-pet.ai.provider.memory-extraction.retry-max-output-tokens:2048}") int memoryRetryMax,
        @Value("${virtual-pet.ai.provider.memory-extraction.thinking-enabled:false}") boolean memoryThinking,
        @Value("${virtual-pet.ai.provider.structured-output.max-output-tokens:1024}") int structuredMax,
        @Value("${virtual-pet.ai.provider.structured-output.retry-max-output-tokens:2048}") int structuredRetryMax,
        @Value("${virtual-pet.ai.provider.structured-output.thinking-enabled:false}") boolean structuredThinking,
        @Value("${virtual-pet.ai.provider.complex-reasoning.max-output-tokens:4096}") int complexMax,
        @Value("${virtual-pet.ai.provider.complex-reasoning.retry-max-output-tokens:8192}") int complexRetryMax,
        @Value("${virtual-pet.ai.provider.complex-reasoning.thinking-enabled:true}") boolean complexThinking) {
        this.globalMax = bounded(globalMax);
        this.intent = budget(intentMax, intentRetryMax, intentThinking);
        this.chat = budget(chatMax, chatRetryMax, chatThinking);
        this.memory = budget(memoryMax, memoryRetryMax, memoryThinking);
        this.structured = budget(structuredMax, structuredRetryMax, structuredThinking);
        this.complex = budget(complexMax, complexRetryMax, complexThinking);
    }

    public AiProviderRequestOptions initial(AiTaskType task) {
        Budget budget = budgetFor(task);
        return new AiProviderRequestOptions(task, budget.initial(), budget.thinkingEnabled());
    }

    public AiProviderRequestOptions afterTruncation(AiProviderRequestOptions previous) {
        Budget budget = budgetFor(previous.taskType());
        int doubled = (int) Math.min((long) previous.maxOutputTokens() * 2, globalMax);
        return new AiProviderRequestOptions(previous.taskType(), Math.min(doubled, budget.retryMax()), previous.thinkingEnabled());
    }

    public int globalMaxOutputTokens() { return globalMax; }

    private Budget budgetFor(AiTaskType task) {
        return switch (task) {
            case INTENT_CLASSIFICATION -> intent;
            case CHAT_REPLY -> chat;
            case MEMORY_EXTRACTION -> memory;
            case STRUCTURED_OUTPUT -> structured;
            case COMPLEX_REASONING -> complex;
        };
    }

    private Budget budget(int initial, int retryMax, boolean thinkingEnabled) {
        int safeInitial = boundedForTask(initial);
        return new Budget(safeInitial, Math.max(safeInitial, boundedForTask(retryMax)), thinkingEnabled);
    }

    private int bounded(int value) { return Math.max(1, Math.min(value, HARD_MAX_OUTPUT_TOKENS)); }
    private int boundedForTask(int value) { return Math.max(1, Math.min(value, globalMax)); }
    private record Budget(int initial, int retryMax, boolean thinkingEnabled) { }
}
