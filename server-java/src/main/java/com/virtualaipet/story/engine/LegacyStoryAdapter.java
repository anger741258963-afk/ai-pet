package com.virtualaipet.story.engine;

import static com.virtualaipet.api.ApiModels.*;

import java.time.LocalDateTime;
import java.util.Optional;

/** Explicit compatibility boundary for migration-time, unbound in-progress instances only. */
public interface LegacyStoryAdapter {
    String storyCode();
    void triggerOrAdvance(StoryExecutionContext context, LocalDateTime now);
    GenericStoryEngine.AdviceResult applyAdvice(StoryExecutionContext context, long sourceMessageId, String message, LocalDateTime now);
    boolean isPendingAdvice(long petId, String message);
    PendingDecisionView pendingDecision(long petId, String species);
    DisplayStateView displayState(long petId);
    Optional<GenericStoryEngine.FactReply> factReply(long petId, String message);
}
