package com.virtualaipet.story.engine;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

@Service
public class StoryDefinitionLoader {
    private final StoryDefinitionRepository repository;
    private final StoryDefinitionValidator validator;
    private final Map<String, StoryDefinition> latest = new ConcurrentHashMap<>();

    public StoryDefinitionLoader(StoryDefinitionRepository repository, StoryDefinitionValidator validator) {
        this.repository = repository;
        this.validator = validator;
    }

    public Optional<StoryDefinition> latestPublished(String storyCode) {
        return Optional.ofNullable(latest.computeIfAbsent(storyCode, this::loadLatest));
    }

    public Optional<StoryDefinition> published(String storyCode, int version) {
        return repository.published(storyCode, version).map(this::validated);
    }

    public void refresh() { latest.clear(); }

    private StoryDefinition loadLatest(String code) {
        return repository.latestPublished(code).map(this::validated).orElse(null);
    }
    private StoryDefinition validated(StoryDefinition definition) { validator.validate(definition); return definition; }
}
