package com.virtualaipet.story.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class StoryEffectExecutorTest {
    @Test void callsOnlyWhitelistedEffects() throws Exception {
        int[] calls = {0};
        StoryEffectExecutor.EffectPort port = new NoopPort() { @Override public void completeEvent(JsonNode node) { calls[0]++; } };
        new StoryEffectExecutor().execute(new ObjectMapper().readTree("{\"effects\":[{\"effect\":\"COMPLETE_EVENT\"}]}"), port);
        assertEquals(1, calls[0]);
    }
    @Test void rejectsUnknownEffectAtRuntimeToo() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> new StoryEffectExecutor().execute(new ObjectMapper().readTree("{\"effects\":[{\"effect\":\"SQL\"}]}"), new NoopPort()));
    }
    private static class NoopPort implements StoryEffectExecutor.EffectPort {
        public void updatePetState(JsonNode n) {} public void updatePetLocation(JsonNode n) {} public void upsertNpcRelation(JsonNode n) {}
        public void appendFact(JsonNode n) {} public void createPetAdvice(JsonNode n) {} public void expirePetAdvice(JsonNode n) {}
        public void createPetExperience(JsonNode n) {} public void createActiveMessage(JsonNode n) {} public void createDiary(JsonNode n) {}
        public void completeEvent(JsonNode n) {}
    }
}
