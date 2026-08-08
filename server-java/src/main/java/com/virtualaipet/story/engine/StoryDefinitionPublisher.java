package com.virtualaipet.story.engine;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;

@Service
public class StoryDefinitionPublisher {
    private final ObjectMapper json;
    private final StoryDefinitionRepository repository;
    private final StoryDefinitionValidator validator;
    private final StoryDefinitionLoader loader;

    public StoryDefinitionPublisher(ObjectMapper json, StoryDefinitionRepository repository, StoryDefinitionValidator validator,
                                    StoryDefinitionLoader loader) {
        this.json = json; this.repository = repository; this.validator = validator; this.loader = loader;
    }

    public StoryDefinition publish(JsonNode source) {
        StoryDefinition definition = read(source, StoryDefinitionStatus.PUBLISHED, LocalDateTime.now());
        validator.validate(definition);
        var existing = repository.any(definition.storyCode(), definition.version());
        if (existing.isPresent()) {
            if (!existing.get().checksum().equals(definition.checksum()))
                throw new IllegalArgumentException("Published version already exists with a different checksum: " + definition.storyCode() + " v" + definition.version());
            return existing.get();
        }
        repository.insert(definition);
        loader.refresh();
        return definition;
    }

    public StoryDefinition validate(JsonNode source) {
        StoryDefinition definition = read(source, StoryDefinitionStatus.DRAFT, null);
        validator.validate(definition);
        return definition;
    }

    public StoryDefinition read(JsonNode source, StoryDefinitionStatus status, LocalDateTime publishedAt) {
        String raw = canonical(source);
        return new StoryDefinition(0, source.path("storyCode").asText(), source.path("version").asInt(),
            source.path("storyName").asText(), status, nullable(source, "handlerKey"), object(source, "triggerConfig"),
            object(source, "phaseConfig"), object(source, "adviceConfig"), object(source, "decisionConfig"),
            object(source, "resultConfig"), object(source, "messageConfig"), object(source, "diaryConfig"),
            object(source, "factQaConfig"), object(source, "displayConfig"), checksum(raw), publishedAt);
    }

    private JsonNode object(JsonNode source, String name) { return source.has(name) ? source.path(name) : json.createObjectNode(); }
    private String nullable(JsonNode source, String name) { String value = source.path(name).asText(); return value.isBlank() ? null : value; }
    private String canonical(JsonNode source) { try { return json.writeValueAsString(source); } catch (Exception e) { throw new IllegalArgumentException("Cannot serialize definition", e); } }
    private String checksum(String content) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8));
            StringBuilder output = new StringBuilder();
            for (byte value : digest) output.append(String.format("%02x", value));
            return output.toString();
        } catch (Exception exception) { throw new IllegalStateException("SHA-256 unavailable", exception); }
    }
}
