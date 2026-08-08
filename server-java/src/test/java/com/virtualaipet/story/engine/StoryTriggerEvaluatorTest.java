package com.virtualaipet.story.engine;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.junit.jupiter.api.Test;

class StoryTriggerEvaluatorTest {
    private final ObjectMapper json = new ObjectMapper();
    private final StoryTriggerEvaluator evaluator = new StoryTriggerEvaluator();

    @Test void evaluatesNestedControlledDsl() throws Exception {
        var rule = json.readTree("{\"operator\":\"AND\",\"rules\":[{\"operator\":\"EQ\",\"field\":\"state.currentStatus\",\"value\":\"HOME_IDLE\"},{\"operator\":\"GTE\",\"field\":\"relation\",\"value\":30}]}");
        assertTrue(evaluator.evaluate(rule, Map.of("state.currentStatus", "HOME_IDLE", "relation", 30)));
        assertFalse(evaluator.evaluate(rule, Map.of("state.currentStatus", "OUTING", "relation", 30)));
    }

    @Test void supportsExistsAndNot() throws Exception {
        assertTrue(evaluator.evaluate(json.readTree("{\"operator\":\"NOT\",\"rule\":{\"operator\":\"EXISTS\",\"field\":\"missing\"}}"), Map.of()));
    }
}
