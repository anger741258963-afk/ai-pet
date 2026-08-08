package com.virtualaipet.story.engine;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Validates a deliberately small, data-only story DSL before it is publishable. */
@Component
public class StoryDefinitionValidator {
    private static final Set<String> OPERATORS = Set.of("EQ", "NE", "GT", "GTE", "LT", "LTE", "IN", "NOT_IN", "EXISTS", "NOT_EXISTS", "AND", "OR", "NOT");
    private static final Set<String> EFFECTS = Set.of("UPDATE_PET_STATE", "UPDATE_PET_LOCATION", "UPSERT_NPC_RELATION", "APPEND_FACT", "CREATE_PET_ADVICE", "EXPIRE_PET_ADVICE", "CREATE_PET_EXPERIENCE", "CREATE_ACTIVE_MESSAGE", "CREATE_DIARY", "COMPLETE_EVENT");
    private static final Pattern TEMPLATE_KEY = Pattern.compile("\\{\\{([A-Za-z0-9_.]+)}}");
    private final StoryCustomHandlerRegistry handlers;

    public StoryDefinitionValidator(StoryCustomHandlerRegistry handlers) { this.handlers = handlers; }

    public void validate(StoryDefinition definition) {
        require(definition.storyCode(), "storyCode is required");
        require(definition.storyName(), "storyName is required");
        if (definition.version() < 1) throw invalid("version must be positive");
        if (!handlers.contains(definition.handlerKey())) throw invalid("unknown handlerKey: " + definition.handlerKey());
        Set<String> phases = validatePhases(definition.phaseConfig());
        validateAdvice(definition.adviceConfig());
        validateOperators(definition.triggerConfig());
        validateOperators(definition.decisionConfig());
        validateOperators(definition.resultConfig());
        validateEffects(definition.resultConfig());
        validateTemplates(definition.messageConfig(), phases);
        validateTemplates(definition.diaryConfig(), phases);
        validateTemplates(definition.factQaConfig(), phases);
    }

    private Set<String> validatePhases(JsonNode config) {
        JsonNode values = config.path("phases");
        if (!values.isArray() || values.isEmpty()) throw invalid("phaseConfig.phases is required");
        Set<String> phases = new HashSet<>();
        boolean complete = false;
        for (JsonNode phase : values) {
            String code = phase.path("code").asText();
            require(code, "phase code is required");
            if (!phases.add(code)) throw invalid("duplicate phase: " + code);
            complete |= "COMPLETED".equals(code);
        }
        if (!complete) throw invalid("a COMPLETED phase is required");
        return phases;
    }

    private void validateAdvice(JsonNode config) {
        if (config == null || config.isMissingNode() || config.isNull()) return;
        Set<String> values = new HashSet<>();
        for (JsonNode advice : config.path("advice")) {
            String code = advice.path("code").asText();
            require(code, "advice code is required");
            if (!values.add(code)) throw invalid("duplicate advice: " + code);
        }
    }

    private void validateOperators(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) return;
        if (node.isObject()) {
            if (node.has("operator") && !OPERATORS.contains(node.path("operator").asText()))
                throw invalid("unknown operator: " + node.path("operator").asText());
            node.elements().forEachRemaining(this::validateOperators);
        } else if (node.isArray()) node.elements().forEachRemaining(this::validateOperators);
    }

    private void validateEffects(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) return;
        if (node.isObject()) {
            if (node.has("effect") && !EFFECTS.contains(node.path("effect").asText()))
                throw invalid("illegal effect: " + node.path("effect").asText());
            node.elements().forEachRemaining(this::validateEffects);
        } else if (node.isArray()) node.elements().forEachRemaining(this::validateEffects);
    }

    private void validateTemplates(JsonNode config, Set<String> phases) {
        scanText(config, phases);
    }

    private void scanText(JsonNode node, Set<String> phases) {
        if (node == null || node.isMissingNode() || node.isNull()) return;
        if (node.isTextual()) {
            Matcher matcher = TEMPLATE_KEY.matcher(node.asText());
            while (matcher.find()) {
                String key = matcher.group(1);
                if (!(key.startsWith("fact.") || key.startsWith("result.") || key.equals("petName") || key.equals("phase")))
                    throw invalid("template references unknown field: " + key);
            }
        } else if (node.isObject() || node.isArray()) node.elements().forEachRemaining(child -> scanText(child, phases));
    }

    private void require(String value, String message) { if (value == null || value.isBlank()) throw invalid(message); }
    private IllegalArgumentException invalid(String message) { return new IllegalArgumentException("Invalid story definition: " + message); }
}
