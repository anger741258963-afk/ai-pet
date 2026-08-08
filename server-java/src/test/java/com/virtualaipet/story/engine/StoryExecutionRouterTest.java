package com.virtualaipet.story.engine;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class StoryExecutionRouterTest {
    private final ObjectMapper json = new ObjectMapper();

    @Test void routesVersionBoundInstanceAsGenericEvenWhenEngineTypeIsMissing() {
        StoryExecutionRouter router = router();
        assertTrue(router.isGenericInstance(GenericStoryEngine.D04, "{\"storyCode\":\"D04_BLUE_THREAD_INVESTIGATION\",\"definitionVersion\":1}"));
        assertFalse(router.mayUseLegacy(GenericStoryEngine.D04, "{\"definitionVersion\":1}"));
    }

    @Test void onlyFullyUnboundInstanceMayUseLegacy() {
        StoryExecutionRouter router = router();
        assertTrue(router.mayUseLegacy(GenericStoryEngine.D02, "{\"phase\":\"HELP_ACTION\"}"));
        assertFalse(router.mayUseLegacy(GenericStoryEngine.D02, "{\"engineType\":\"GENERIC\",\"definitionVersion\":1}"));
    }

    @Test void newMigratedInstanceRequiresPublishedDefinition() {
        GenericStoryEngine engine = Mockito.mock(GenericStoryEngine.class);
        when(engine.definitionForNewInstance(GenericStoryEngine.D01)).thenReturn(Optional.empty());
        StoryExecutionRouter router = new StoryExecutionRouter(engine, json, GenericStoryEngine.D01, true);
        assertFalse(router.shouldCreateGeneric(GenericStoryEngine.D01));
    }

    private StoryExecutionRouter router() { return new StoryExecutionRouter(Mockito.mock(GenericStoryEngine.class), json,
        String.join(",", GenericStoryEngine.D01, GenericStoryEngine.D02, GenericStoryEngine.D03, GenericStoryEngine.D04), true); }
}
