package com.virtualaipet.chat;

import java.util.List;
import java.util.Map;

public record GroundedReplyContext(
    String userMessage,
    ChatIntent detectedIntent,
    String petName,
    String species,
    String personality,
    String relationshipStage,
    String location,
    String activity,
    int mood,
    String lifeState,
    String currentEvent,
    Map<String, String> groundedFacts,
    List<String> groundedFactIds,
    boolean exactAnswerRequired,
    StoryActionResult actionResult,
    List<String> relevantMemories,
    List<String> recentMessages,
    List<String> factsThatMustNotChange,
    List<String> unknownFacts
) {
    public GroundedReplyContext {
        groundedFacts = groundedFacts == null ? Map.of() : Map.copyOf(groundedFacts);
        groundedFactIds = groundedFactIds == null ? List.of() : List.copyOf(groundedFactIds);
        relevantMemories = relevantMemories == null ? List.of() : List.copyOf(relevantMemories);
        recentMessages = recentMessages == null ? List.of() : List.copyOf(recentMessages);
        factsThatMustNotChange = factsThatMustNotChange == null ? List.of() : List.copyOf(factsThatMustNotChange);
        unknownFacts = unknownFacts == null ? List.of() : List.copyOf(unknownFacts);
    }
}
