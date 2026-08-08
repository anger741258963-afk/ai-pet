package com.virtualaipet.story.engine;

import org.springframework.stereotype.Component;

/** Supplies the published diary identity to the shared DailyDiaryService. */
@Component
public class StoryDiaryRenderer {
    public String title(StoryDefinition definition) {
        return definition.diaryConfig().path("title").asText(definition.storyName());
    }
}
