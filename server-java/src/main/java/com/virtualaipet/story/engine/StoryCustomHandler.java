package com.virtualaipet.story.engine;

import java.util.Optional;

/** Extension point for the few rules that cannot be expressed by the controlled DSL. */
public interface StoryCustomHandler {
    String handlerKey();

    /** Pure decision hook. Handlers receive facts only and cannot persist side effects. */
    default Optional<String> decide(StoryDecisionContext context) { return Optional.empty(); }
}
