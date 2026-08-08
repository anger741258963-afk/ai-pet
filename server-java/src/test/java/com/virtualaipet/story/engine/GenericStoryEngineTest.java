package com.virtualaipet.story.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class GenericStoryEngineTest {
    private final ObjectMapper json = new ObjectMapper();

    @Test void testDefinitionRunsWithoutDedicatedStoryService() throws Exception {
        StoryDefinitionLoader loader = Mockito.mock(StoryDefinitionLoader.class);
        StoryDefinition definition = new StoryDefinition(1,"TEST_GENERIC_STORY_V1",1,"Test",StoryDefinitionStatus.PUBLISHED,null,
            json.readTree("{}"),json.readTree("{\"phases\":[{\"code\":\"OBSERVATION\"},{\"code\":\"AWAITING_ADVICE\"},{\"code\":\"ACTION\"},{\"code\":\"COMPLETED\"}]}"),
            json.readTree("{\"advice\":[{\"code\":\"ONE\",\"keywords\":[\"一\"]},{\"code\":\"TWO\",\"keywords\":[\"二\"]},{\"code\":\"THREE\",\"keywords\":[\"三\"]}]}"),
            json.readTree("{\"defaultResult\":\"ONE\"}"),json.readTree("{}"),json.readTree("{}"),json.readTree("{}"),json.readTree("{}"),json.readTree("{}"),"checksum",null);
        when(loader.latestPublished("TEST_GENERIC_STORY_V1")).thenReturn(Optional.of(definition));
        GenericStoryEngine engine = new GenericStoryEngine(loader, json);
        assertTrue(engine.definitionForNewInstance("TEST_GENERIC_STORY_V1").isPresent());
        assertEquals("OBSERVATION", engine.initialPhase(definition));
        assertEquals("AWAITING_ADVICE", engine.nextPhase(definition, "OBSERVATION"));
        assertEquals("ACTION", engine.nextPhase(definition, "AWAITING_ADVICE"));
        assertEquals("COMPLETED", engine.nextPhase(definition, "ACTION"));
        assertEquals("ONE", engine.classifyAdvice(definition, "我选一").orElseThrow());
        assertFalse(engine.classifyAdvice(definition, "无关文本").isPresent());
        assertEquals("ONE", engine.resultFor(definition, "THREE"));
        assertTrue(engine.bindInstanceJson(definition, "OBSERVATION").contains("GENERIC"));
    }
}
