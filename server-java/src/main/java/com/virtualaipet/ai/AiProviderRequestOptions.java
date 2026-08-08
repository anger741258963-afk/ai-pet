package com.virtualaipet.ai;

public record AiProviderRequestOptions(AiTaskType taskType, int maxOutputTokens, boolean thinkingEnabled) { }
