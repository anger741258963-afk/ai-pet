package com.virtualaipet.chat;

import java.util.List;
import java.util.Map;

public record GroundedFactResult(
    ChatIntent intent,
    Map<String, String> facts,
    List<String> factIds,
    boolean exactAnswerRequired,
    double confidence,
    List<String> unknownFacts,
    String fallback
) {
    public GroundedFactResult {
        facts = facts == null ? Map.of() : Map.copyOf(facts);
        factIds = factIds == null ? List.of() : List.copyOf(factIds);
        unknownFacts = unknownFacts == null ? List.of() : List.copyOf(unknownFacts);
    }
}
