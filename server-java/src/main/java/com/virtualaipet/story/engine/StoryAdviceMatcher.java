package com.virtualaipet.story.engine;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Locale;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** Matches advice using published keywords and a few generic negation safeguards. */
@Component
public class StoryAdviceMatcher {
    public Optional<String> match(StoryDefinition definition, String input) {
        String text = normalize(input);
        if ("D04_BLUE_THREAD_INVESTIGATION".equals(definition.storyCode())
            && negative(text) && contains(text, "顺着", "继续追", "继续找")) return Optional.of("LEAVE_UNTOUCHED");
        if ("D04_BLUE_THREAD_INVESTIGATION".equals(definition.storyCode())
            && contains(text, "拍", "记录", "标记")) return Optional.of("OBSERVE_AND_MARK");
        if ("D03_XIAOLING_DEPARTURE".equals(definition.storyCode())
            && negative(text) && contains(text, "回树林", "送它")) return Optional.of("OFFER_NEARBY_HOME");
        for (JsonNode advice : definition.adviceConfig().path("advice")) {
            if (text.equals(normalize(advice.path("code").asText()))) {
                return Optional.of(advice.path("code").asText());
            }
            for (JsonNode keyword : advice.path("keywords")) {
                if (text.contains(normalize(keyword.asText()))) return Optional.of(advice.path("code").asText());
            }
        }
        return fallback(definition.storyCode(), text);
    }

    private Optional<String> fallback(String storyCode, String text) {
        if ("D01_FOREST_BLUE_LIGHT".equals(storyCode)) {
            if (contains(text, "不要去", "别去", "别过去", "不要过去", "今天先别")) return Optional.of("STAY_HOME");
            if (contains(text, "别走太远", "不要走太远", "小心", "早点回来")) return Optional.of("BE_CAREFUL");
            if (contains(text, "可以去", "去看看", "好奇")) return Optional.of("ENCOURAGE");
            if (contains(text, "自己决定", "随你", "你决定")) return Optional.of("FOLLOW_YOUR_JUDGMENT");
        }
        if ("D02_INJURED_XIAOLING".equals(storyCode)) {
            if (contains(text, "带回来", "带回家", "带回", "照顾", "休息")) return Optional.of("TAKE_HOME");
            if (contains(text, "留点吃", "食物", "水", "旁边守", "帮它一下")) return Optional.of("HELP_ON_SITE");
            if (contains(text, "别碰", "保持距离", "离远", "不要吓", "别介入")) return Optional.of("KEEP_DISTANCE");
            if (contains(text, "自己决定", "看你怎么想", "你觉得合适")) return Optional.of("FOLLOW_YOUR_JUDGMENT");
        }
        if ("D03_XIAOLING_DEPARTURE".equals(storyCode)) {
            if (contains(text, "陪", "送它回", "走一段", "回树林")) return Optional.of("ACCOMPANY_TO_FOREST");
            if (contains(text, "附近", "留在", "小屋")) return Optional.of("OFFER_NEARBY_HOME");
            if (contains(text, "等等", "观察", "没准备好")) return Optional.of("WAIT_MORE");
            if (contains(text, "自己决定", "相信你")) return Optional.of("FOLLOW_YOUR_JUDGMENT");
        }
        if ("D04_BLUE_THREAD_INVESTIGATION".equals(storyCode)) {
            if (contains(text, "别动", "不打扰", "保持原样")) return Optional.of("LEAVE_UNTOUCHED");
            if (contains(text, "拍", "记录", "只在旁边", "别碰", "标记")) return Optional.of("OBSERVE_AND_MARK");
            if (contains(text, "顺着", "沿着", "继续追", "继续找", "追查")) return Optional.of("FOLLOW_THE_TRACE");
            if (contains(text, "自己决定", "按你的判断", "相信你")) return Optional.of("FOLLOW_YOUR_JUDGMENT");
        }
        return Optional.empty();
    }

    private String normalize(String value) { return value == null ? "" : value.trim().toLowerCase(Locale.ROOT); }
    private boolean negative(String value) { return contains(value, "不要", "别", "不准"); }
    private boolean contains(String value, String... terms) {
        for (String term : terms) if (value.contains(term)) return true;
        return false;
    }
}
