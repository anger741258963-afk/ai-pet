package com.virtualaipet.chat;

import java.util.List;

public record StoryActionResult(
    boolean acceptedAdvice,
    String newStage,
    String newLocation,
    String newActivity,
    List<String> resultFacts,
    String userVisibleSummary
) {
    public StoryActionResult {
        resultFacts = resultFacts == null ? List.of() : List.copyOf(resultFacts);
    }
}
