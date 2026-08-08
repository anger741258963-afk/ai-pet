package com.virtualaipet.story.engine;

import java.util.Map;
import org.springframework.stereotype.Component;

/** Renders only built-in deterministic templates; no Provider is involved. */
@Component
public class StoryMessageRenderer {
    public String render(String template, Map<String, ?> values) {
        String result = template == null ? "" : template;
        for (var entry : values.entrySet()) {
            result = result.replace("{{" + entry.getKey() + "}}", String.valueOf(entry.getValue()));
        }
        return result;
    }
}
