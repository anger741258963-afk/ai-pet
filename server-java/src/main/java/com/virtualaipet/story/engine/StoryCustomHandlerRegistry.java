package com.virtualaipet.story.engine;

import java.util.Collection;
import java.util.Map;
import java.util.function.Function;
import org.springframework.stereotype.Component;

@Component
public class StoryCustomHandlerRegistry {
    private final Map<String, StoryCustomHandler> handlers;

    public StoryCustomHandlerRegistry(Collection<StoryCustomHandler> handlers) {
        this.handlers = handlers.stream().collect(java.util.stream.Collectors.toUnmodifiableMap(
            StoryCustomHandler::handlerKey, Function.identity(), (left, right) -> {
                throw new IllegalStateException("Duplicate story custom handler: " + left.handlerKey());
            }));
    }

    public boolean contains(String key) { return key == null || key.isBlank() || handlers.containsKey(key); }

    public StoryCustomHandler require(String key) {
        StoryCustomHandler handler = handlers.get(key);
        if (handler == null) throw new IllegalArgumentException("Unknown story custom handler: " + key);
        return handler;
    }
}
