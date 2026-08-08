package com.virtualaipet.story.engine;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

/** Resolves deterministic decisions from definition rules or a small pure custom handler. */
@Component
public class StoryDecisionEvaluator {
    private final ObjectMapper json;
    private final StoryCustomHandlerRegistry handlers;

    public StoryDecisionEvaluator(ObjectMapper json, StoryCustomHandlerRegistry handlers) {
        this.json = json;
        this.handlers = handlers;
    }

    public String decide(StoryDefinition definition, StoryDecisionContext context) {
        if (definition.handlerKey() != null && !definition.handlerKey().isBlank()) {
            return handlers.require(definition.handlerKey()).decide(context)
                .orElseThrow(() -> new IllegalStateException("Handler did not resolve decision: " + definition.handlerKey()));
        }
        JsonNode configured = definition.decisionConfig().path("byAdvice").path(context.advice());
        if (configured.isTextual()) return configured.asText();
        return switch (definition.storyCode()) {
            case "D01_FOREST_BLUE_LIGHT" -> d01(context);
            case "D04_BLUE_THREAD_INVESTIGATION" -> d04(context);
            default -> definition.decisionConfig().path("defaultResult").asText(context.advice());
        };
    }

    private String d01(StoryDecisionContext context) {
        if ("STAY_HOME".equals(context.advice())) return "STAY_HOME";
        int caution = trait(context.personalityJson(), "CAUTION");
        int curiosity = trait(context.personalityJson(), "CURIOSITY");
        int courage = trait(context.personalityJson(), "COURAGE");
        if ("BE_CAREFUL".equals(context.advice()) || "STAY_CLOSE".equals(context.advice())) return "CAREFUL_OBSERVE";
        if (context.energy() < 30 || caution >= 75) return "CAREFUL_OBSERVE";
        return curiosity >= 60 && courage >= 55 ? "DEEP_EXPLORE" : "CAREFUL_OBSERVE";
    }

    private String d04(StoryDecisionContext context) {
        if ("FOLLOW_THE_TRACE".equals(context.advice())) return "FOLLOW_TRACE_CAREFULLY";
        if ("OBSERVE_AND_MARK".equals(context.advice())) return "DOCUMENT_WITHOUT_TOUCHING";
        if ("LEAVE_UNTOUCHED".equals(context.advice())) return "PRESERVE_SITE_AND_RETURN";
        int curiosity = trait(context.personalityJson(), "CURIOSITY");
        int courage = trait(context.personalityJson(), "COURAGE");
        int caution = trait(context.personalityJson(), "CAUTION");
        if (curiosity >= 60 && courage >= 55) return "FOLLOW_TRACE_CAREFULLY";
        if (caution >= 60) return "PRESERVE_SITE_AND_RETURN";
        return "DOCUMENT_WITHOUT_TOUCHING";
    }

    private int trait(String source, String key) {
        try { return json.readTree(source == null ? "{}" : source).path(key).asInt(50); }
        catch (Exception ignored) { return 50; }
    }
}
