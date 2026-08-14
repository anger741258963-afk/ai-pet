package com.virtualaipet.chat;

import java.util.Locale;

/** Stable event-question identity shared by clicked suggestions and equivalent manual input. */
public final class EventQuestionSemanticKey {
    public static final String SAFETY = "EVENT_SAFETY";
    public static final String REASON = "EVENT_REASON";
    public static final String DEPARTURE_TIME = "EVENT_DEPARTURE_TIME";

    private EventQuestionSemanticKey() { }

    public static String classify(String raw) {
        String text = normalize(raw);
        if (contains(text, "安全吗", "安不安全", "是否安全", "有没有危险", "有危险吗", "会不会危险", "危险吗")) {
            return SAFETY;
        }
        if (contains(text, "什么时候出发", "何时出发", "几点出发", "什么时候去", "几点走", "准备什么时候行动")) {
            return DEPARTURE_TIME;
        }
        if ((text.contains("为什么") || text.contains("什么原因"))
            && contains(text, "去", "出发", "树林", "离开")) {
            return REASON;
        }
        return null;
    }

    private static String normalize(String raw) {
        return (raw == null ? "" : raw).trim().toLowerCase(Locale.ROOT)
            .replaceAll("[\\s，。！？、,.!?]", "");
    }

    private static boolean contains(String value, String... candidates) {
        for (String candidate : candidates) if (value.contains(candidate)) return true;
        return false;
    }
}
