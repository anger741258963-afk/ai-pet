package com.virtualaipet.story.engine;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/** Stateless phase navigation and due-time checks. */
@Component
public class StoryPhaseExecutor {
    public String initial(StoryDefinition definition) {
        return definition.phaseConfig().path("phases").path(0).path("code").asText();
    }

    public String next(StoryDefinition definition, String phase) {
        List<String> phases = new ArrayList<>();
        definition.phaseConfig().path("phases").forEach(node -> phases.add(node.path("code").asText()));
        int index = phases.indexOf(phase);
        return index < 0 || index + 1 >= phases.size() ? phase : phases.get(index + 1);
    }

    public boolean due(LocalDateTime expectedEndAt, LocalDateTime now) {
        return expectedEndAt != null && !expectedEndAt.isAfter(now);
    }
}
