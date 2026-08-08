package com.virtualaipet.story.engine;

import java.util.Collection;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class LegacyStoryAdapterRegistry {
    private final Map<String, LegacyStoryAdapter> adapters;

    public LegacyStoryAdapterRegistry(Collection<LegacyStoryAdapter> adapters) {
        this.adapters = adapters.stream().collect(Collectors.toUnmodifiableMap(LegacyStoryAdapter::storyCode,
            Function.identity(), (left, right) -> { throw new IllegalStateException("Duplicate Legacy adapter: " + left.storyCode()); }));
    }

    public LegacyStoryAdapter require(String storyCode) {
        LegacyStoryAdapter adapter = adapters.get(storyCode);
        if (adapter == null) throw new IllegalStateException("No Legacy adapter for " + storyCode);
        return adapter;
    }
}
