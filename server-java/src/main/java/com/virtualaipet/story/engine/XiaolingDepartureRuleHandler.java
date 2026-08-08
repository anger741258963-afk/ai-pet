package com.virtualaipet.story.engine;

import java.util.Optional;
import org.springframework.stereotype.Component;

/** D03's threshold and result-legality rule. It cannot issue SQL or call the Provider. */
@Component
public class XiaolingDepartureRuleHandler implements StoryCustomHandler {
    static final int NEAR_HOME_RELATION_THRESHOLD = 30;

    @Override public String handlerKey() { return "XIAOLING_DEPARTURE_RULE"; }

    @Override public Optional<String> decide(StoryDecisionContext context) {
        String advice = context.advice();
        String d02Result = String.valueOf(context.facts().getOrDefault("d02Result", ""));
        int relationship = number(context.facts().get("relationship"));
        boolean canLeave = !Boolean.FALSE.equals(context.facts().get("canLeave"));
        if (!canLeave || "WAIT_MORE".equals(advice) || "OBSERVE_FROM_DISTANCE".equals(advice)) {
            return Optional.of("CONTINUE_RECOVERY");
        }
        if ("ACCOMPANY_TO_FOREST".equals(advice) || "RETURN_TO_FOREST".equals(advice)) {
            return Optional.of("RETURN_TO_FOREST");
        }
        if (("OFFER_NEARBY_HOME".equals(advice) || "STAY_NEAR_LAKE_HOUSE".equals(advice))
            && !"OBSERVE_FROM_DISTANCE".equals(d02Result) && relationship >= NEAR_HOME_RELATION_THRESHOLD) {
            return Optional.of("STAY_NEAR_LAKE_HOUSE");
        }
        if ("OFFER_NEARBY_HOME".equals(advice) || "STAY_NEAR_LAKE_HOUSE".equals(advice)) {
            return Optional.of("RETURN_TO_FOREST");
        }
        return Optional.of(relationship >= NEAR_HOME_RELATION_THRESHOLD ? "RETURN_TO_FOREST" : "CONTINUE_RECOVERY");
    }

    private int number(Object value) {
        if (value instanceof Number number) return number.intValue();
        try { return Integer.parseInt(String.valueOf(value)); } catch (Exception ignored) { return 0; }
    }
}
