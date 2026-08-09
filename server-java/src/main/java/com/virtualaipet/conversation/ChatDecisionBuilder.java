package com.virtualaipet.conversation;

import static com.virtualaipet.conversation.ConversationModels.*;

import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Creates the immutable boundary between one semantic parse and chat execution. */
@Component
public final class ChatDecisionBuilder {
    public ChatDecision build(long messageId, Understanding understood,
                              ReferenceResolver.ReferenceResolution reference,
                              Map<String, String> explicitSource, String selectedRoute,
                              Long eventRecordId, Long openTopicId, List<Long> memoryIds,
                              List<String> factIds, List<String> pendingEffects,
                              String responseMode) {
        return build(messageId, understood, reference, explicitSource, selectedRoute,
            eventRecordId, openTopicId, memoryIds, factIds, pendingEffects, responseMode, "NONE");
    }

    public ChatDecision build(long messageId, Understanding understood,
                              ReferenceResolver.ReferenceResolution reference,
                              Map<String, String> explicitSource, String selectedRoute,
                              Long eventRecordId, Long openTopicId, List<Long> memoryIds,
                              List<String> factIds, List<String> pendingEffects,
                              String responseMode, String hardFactType) {
        ActionType capability = understood.actionRequest().actionType();
        boolean mutating = List.of(ActionType.PET_RECALL, ActionType.MEMORY_CREATE,
            ActionType.MEMORY_FORGET, ActionType.MEMORY_UPDATE, ActionType.CARE_FEED,
            ActionType.CARE_TOUCH, ActionType.CARE_PLAY, ActionType.EVENT_SUGGEST,
            ActionType.NORMAL_OUTING_START, ActionType.PET_RENAME).contains(capability);
        String sideEffect = mutating && understood.actionRequest().confidence() >= 0.8
            ? "EXPLICIT_EXECUTION_REQUIRED" : "NO_SIDE_EFFECT";
        return new ChatDecision(messageId,
            new SemanticDecision(understood.intent(), understood.subject(), understood.speechAct(),
                understood.actionTarget(), understood.actionRequest().confidence()),
            reference, explicitSource, selectedRoute, capability, eventRecordId, openTopicId,
            memoryIds, hardFactType, sideEffect, factIds, pendingEffects, responseMode);
    }
}
