package com.virtualaipet.story.engine;

/** Immutable caller and pet facts used by the deterministic story runtime. */
public record StoryExecutionContext(
    long userId,
    long petId,
    String petNo,
    String species,
    String petName,
    int chapterCycle,
    String personalityJson,
    int energy,
    int mood,
    String location,
    String action,
    String status,
    String timezone
) { }
