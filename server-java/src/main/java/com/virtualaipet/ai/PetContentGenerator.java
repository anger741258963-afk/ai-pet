package com.virtualaipet.ai;

import com.virtualaipet.ai.AiModels.DiaryGenerationContext;
import com.virtualaipet.ai.AiModels.EventNarrationContext;
import com.virtualaipet.ai.AiModels.GenerationResult;
import com.virtualaipet.ai.AiModels.PetReplyContext;

public interface PetContentGenerator {
    GenerationResult generateEventNarration(EventNarrationContext context);

    default GenerationResult generateEventNarration(EventNarrationContext context, AiProviderRequestOptions options) {
        return generateEventNarration(context);
    }

    GenerationResult generateDiary(DiaryGenerationContext context);

    default GenerationResult generateDiary(DiaryGenerationContext context, AiProviderRequestOptions options) {
        return generateDiary(context);
    }

    GenerationResult generateReply(PetReplyContext context);

    default GenerationResult generateReply(PetReplyContext context, AiProviderRequestOptions options) {
        return generateReply(context);
    }
}
