package com.virtualaipet.story.engine;

import java.util.Map;

/** Data-only input for a deterministic decision or a whitelisted custom rule. */
public record StoryDecisionContext(
    String storyCode,
    String advice,
    String personalityJson,
    int energy,
    int mood,
    Map<String, Object> facts
) { }
