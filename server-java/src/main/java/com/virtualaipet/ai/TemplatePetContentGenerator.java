package com.virtualaipet.ai;

import com.virtualaipet.ai.AiModels.DiaryGenerationContext;
import com.virtualaipet.ai.AiModels.EventNarrationContext;
import com.virtualaipet.ai.AiModels.GenerationResult;
import com.virtualaipet.ai.AiModels.PetReplyContext;

final class TemplatePetContentGenerator implements PetContentGenerator {
    @Override
    public GenerationResult generateEventNarration(EventNarrationContext context) {
        return GenerationResult.fallback(context.fallback(), "AI provider is not configured");
    }

    @Override
    public GenerationResult generateDiary(DiaryGenerationContext context) {
        return GenerationResult.fallback(context.fallback(), "AI provider is not configured");
    }

    @Override
    public GenerationResult generateReply(PetReplyContext context) {
        return GenerationResult.fallback(context.fallback(), "AI provider is not configured");
    }
}
