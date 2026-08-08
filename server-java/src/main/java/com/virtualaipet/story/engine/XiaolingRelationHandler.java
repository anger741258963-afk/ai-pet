package com.virtualaipet.story.engine;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** D02's pure result legality rule; it owns no repository, transaction, message or memory code. */
@Component
public class XiaolingRelationHandler implements StoryCustomHandler {
    private final ObjectMapper json;

    public XiaolingRelationHandler(ObjectMapper json) { this.json = json; }

    @Override public String handlerKey() { return "XIAOLING_RELATION"; }

    @Override public Optional<String> decide(StoryDecisionContext context) {
        String advice = context.advice();
        int attachment = trait(context.personalityJson(), "ATTACHMENT");
        int caution = trait(context.personalityJson(), "CAUTION");
        int courage = trait(context.personalityJson(), "COURAGE");
        if ("KEEP_DISTANCE".equals(advice)) {
            return Optional.of(attachment >= 75 && context.energy() >= 55 ? "HELP_AT_FOREST" : "OBSERVE_FROM_DISTANCE");
        }
        if ("HELP_ON_SITE".equals(advice)) return Optional.of("HELP_AT_FOREST");
        if ("TAKE_HOME".equals(advice)) {
            return Optional.of(context.energy() < 25 || caution >= 75 ? "HELP_AT_FOREST" : "RESCUE_HOME");
        }
        if (context.energy() < 30 || caution >= 75) return Optional.of("OBSERVE_FROM_DISTANCE");
        return Optional.of(attachment >= 60 && courage >= 55 ? "RESCUE_HOME" : "HELP_AT_FOREST");
    }

    private int trait(String source, String name) {
        try { return json.readTree(source == null ? "{}" : source).path(name).asInt(50); }
        catch (Exception ignored) { return 50; }
    }
}
