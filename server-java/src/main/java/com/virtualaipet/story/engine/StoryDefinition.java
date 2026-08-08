package com.virtualaipet.story.engine;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDateTime;

/** Immutable published definition. Runtime code only receives this controlled view. */
public record StoryDefinition(
    long id,
    String storyCode,
    int version,
    String storyName,
    StoryDefinitionStatus status,
    String handlerKey,
    JsonNode triggerConfig,
    JsonNode phaseConfig,
    JsonNode adviceConfig,
    JsonNode decisionConfig,
    JsonNode resultConfig,
    JsonNode messageConfig,
    JsonNode diaryConfig,
    JsonNode factQaConfig,
    JsonNode displayConfig,
    String checksum,
    LocalDateTime publishedAt
) { }
