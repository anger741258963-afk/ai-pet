package com.virtualaipet.story.engine;

import static com.virtualaipet.api.ApiModels.EventOption;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;

/**
 * The presentation contract for a published story advice code.
 *
 * <p>Only codes declared by {@link StoryDefinition#adviceConfig()} are returned. This keeps
 * event-detail buttons and {@link StoryAdviceMatcher} on the same set of executable choices.
 * The fallback labels keep already-published v1 definitions readable while newer definitions
 * carry their own {@code text} field.</p>
 */
final class StoryAdviceOptions {
    private StoryAdviceOptions() {}

    static List<EventOption> from(StoryDefinition definition) {
        List<EventOption> options = new ArrayList<>();
        for (JsonNode advice : definition.adviceConfig().path("advice")) {
            String code = advice.path("code").asText();
            if (code.isBlank()) continue;
            String text = advice.path("text").asText();
            if (text.isBlank()) text = legacyLabel(definition.storyCode(), code);
            // Unknown definitions must not expose a button that cannot be explained safely.
            if (!text.isBlank()) options.add(new EventOption(code, text));
        }
        return List.copyOf(options);
    }

    private static String legacyLabel(String storyCode, String code) {
        return switch (storyCode + ":" + code) {
            case "D01_FOREST_BLUE_LIGHT:ENCOURAGE" -> "跟着你的好奇心走";
            case "D01_FOREST_BLUE_LIGHT:BE_CAREFUL" -> "可以去，但要小心";
            case "D01_FOREST_BLUE_LIGHT:STAY_CLOSE" -> "先留在小屋附近";
            case "D02_INJURED_XIAOLING:TAKE_HOME" -> "把它带回来照顾";
            case "D02_INJURED_XIAOLING:HELP_ON_SITE" -> "先留些食物，在旁边守着";
            case "D02_INJURED_XIAOLING:KEEP_DISTANCE" -> "先别碰它，保持距离";
            case "D02_INJURED_XIAOLING:FOLLOW_YOUR_JUDGMENT" -> "让你自己判断";
            case "D03_XIAOLING_DEPARTURE:ACCOMPANY_TO_FOREST" -> "陪它回树林";
            case "D03_XIAOLING_DEPARTURE:OFFER_NEARBY_HOME" -> "让它留在小屋附近";
            case "D03_XIAOLING_DEPARTURE:WAIT_MORE" -> "再观察一段时间";
            case "D03_XIAOLING_DEPARTURE:FOLLOW_YOUR_JUDGMENT" -> "让你自己判断";
            case "D04_BLUE_THREAD_INVESTIGATION:FOLLOW_THE_TRACE" -> "顺着细线继续找";
            case "D04_BLUE_THREAD_INVESTIGATION:OBSERVE_AND_MARK" -> "不触碰，只记录";
            case "D04_BLUE_THREAD_INVESTIGATION:LEAVE_UNTOUCHED" -> "先不打扰现场";
            case "D04_BLUE_THREAD_INVESTIGATION:FOLLOW_YOUR_JUDGMENT" -> "让你自己判断";
            default -> "";
        };
    }
}
