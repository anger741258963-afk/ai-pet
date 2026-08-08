package com.virtualaipet.story.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class StoryDecisionEvaluatorTest {
    private final ObjectMapper json = new ObjectMapper();
    private final XiaolingRelationHandler d02 = new XiaolingRelationHandler(json);
    private final XiaolingDepartureRuleHandler d03 = new XiaolingDepartureRuleHandler();
    private final StoryDecisionEvaluator evaluator = new StoryDecisionEvaluator(json, new StoryCustomHandlerRegistry(List.of(d02, d03)));

    @Test void d02KeepDistanceCannotRescueHome() throws Exception {
        String result = evaluator.decide(definition(GenericStoryEngine.D02, "XIAOLING_RELATION"),
            new StoryDecisionContext(GenericStoryEngine.D02, "KEEP_DISTANCE", "{\"ATTACHMENT\":90}", 80, 50, Map.of()));
        assertNotEquals("RESCUE_HOME", result);
    }

    @Test void d03NearHomeRequiresThresholdAndNonDistanceD02() throws Exception {
        assertEquals("STAY_NEAR_LAKE_HOUSE", evaluator.decide(definition(GenericStoryEngine.D03, "XIAOLING_DEPARTURE_RULE"),
            new StoryDecisionContext(GenericStoryEngine.D03, "OFFER_NEARBY_HOME", "{}", 50, 50,
                Map.of("relationship", 30, "d02Result", "RESCUE_HOME", "canLeave", true))));
        assertEquals("RETURN_TO_FOREST", evaluator.decide(definition(GenericStoryEngine.D03, "XIAOLING_DEPARTURE_RULE"),
            new StoryDecisionContext(GenericStoryEngine.D03, "OFFER_NEARBY_HOME", "{}", 50, 50,
                Map.of("relationship", 30, "d02Result", "OBSERVE_FROM_DISTANCE", "canLeave", true))));
    }

    @Test void d04ThreeAdviceResultsAreDeterministic() throws Exception {
        StoryDefinition definition = definition(GenericStoryEngine.D04, null);
        assertEquals("FOLLOW_TRACE_CAREFULLY", decide(definition, "FOLLOW_THE_TRACE"));
        assertEquals("DOCUMENT_WITHOUT_TOUCHING", decide(definition, "OBSERVE_AND_MARK"));
        assertEquals("PRESERVE_SITE_AND_RETURN", decide(definition, "LEAVE_UNTOUCHED"));
    }

    private String decide(StoryDefinition definition, String advice) {
        return evaluator.decide(definition, new StoryDecisionContext(definition.storyCode(), advice, "{}", 50, 50, Map.of()));
    }
    private StoryDefinition definition(String code, String handler) throws Exception {
        return new StoryDefinition(1,code,1,"test",StoryDefinitionStatus.PUBLISHED,handler,json.readTree("{}"),
            json.readTree("{\"phases\":[{\"code\":\"A\"},{\"code\":\"COMPLETED\"}]}"),json.readTree("{}"),json.readTree("{}"),
            json.readTree("{}"),json.readTree("{}"),json.readTree("{}"),json.readTree("{}"),json.readTree("{}"),"x",null);
    }
}
