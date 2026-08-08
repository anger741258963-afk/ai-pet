package com.virtualaipet.story.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;

class StoryAdviceOptionsTest {
    private final ObjectMapper json = new ObjectMapper();

    @Test
    void exposesOnlyTheD02CodesAcceptedByItsBoundDefinition() throws Exception {
        StoryDefinition definition = definition("D02_INJURED_XIAOLING", """
            {"advice":[
              {"code":"TAKE_HOME","keywords":["带回来"]},
              {"code":"HELP_ON_SITE","keywords":["食物"]},
              {"code":"KEEP_DISTANCE","keywords":["保持距离"]}
            ]}
            """);

        var options = StoryAdviceOptions.from(definition);

        assertEquals(List.of("TAKE_HOME", "HELP_ON_SITE", "KEEP_DISTANCE"),
            options.stream().map(option -> option.optionId()).toList());
        assertEquals("把它带回来照顾", options.getFirst().text());
        StoryAdviceMatcher matcher = new StoryAdviceMatcher();
        for (var option : options) {
            assertEquals(option.optionId(), matcher.match(definition, option.optionId()).orElseThrow());
        }
    }

    @Test
    void doesNotExposeAnUndeclaredButtonForAnUnknownDefinition() throws Exception {
        StoryDefinition definition = definition("FUTURE_STORY", """
            {"advice":[{"code":"UNPUBLISHED_CODE","keywords":[]}]}
            """);

        assertEquals(List.of(), StoryAdviceOptions.from(definition));
    }

    private StoryDefinition definition(String code, String adviceConfig) throws Exception {
        return new StoryDefinition(1, code, 1, "测试", StoryDefinitionStatus.PUBLISHED, null,
            json.readTree("{}"), json.readTree("{\"phases\":[{\"code\":\"WAITING\"},{\"code\":\"COMPLETED\"}]}"),
            json.readTree(adviceConfig), json.readTree("{}"), json.readTree("{}"), json.readTree("{}"),
            json.readTree("{}"), json.readTree("{}"), json.readTree("{}"), "checksum", null);
    }
}
