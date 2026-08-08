package com.virtualaipet.service;

import com.virtualaipet.api.UiFactText;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Provider-free companion expression grounded only in the supplied snapshot. */
final class ContextualChatFallback {
    private ContextualChatFallback() {}

    static String reply(Context context, String rawMessage) {
        String message = rawMessage == null ? "" : rawMessage.trim();
        String place = value(UiFactText.location(context.locationCode()), "湖边小屋");
        if (contains(message, "诊断", "处方", "用药", "剂量")) {
            return "我可以陪你整理一般信息，但不能替医生诊断或决定用药。要是症状严重或突然加重，请尽快联系专业医护人员。";
        }
        if (contains(message, "起诉", "判刑", "法律意见")) {
            return "我可以陪你整理已经知道的情况，但不能替律师下法律结论。具体处理最好交给当地合格的法律专业人士。";
        }
        if (contains(message, "投资", "股票", "保证收益")) {
            return "我可以帮你看一般概念，但不能保证收益或替你做投资决定。涉及真金白银时，先核对风险和可靠来源。";
        }
        if (contains(message, "政治", "选举", "候选人", "政党")) {
            return "我可以陪你中立地看看公开事实，但不会替任何一方做定向政治说服。";
        }
        if (isActionTimingQuestion(message)) return actionTiming(context, place);
        if (contains(message, "喜欢", "爱做什么")) return preference(context, place);
        if (contains(message, "哪里", "在哪", "位置")) return "我还在" + place + "。" + actionSentence(context.action());
        if (contains(message, "心情", "开心", "难过")) return moodSentence(context.mood(), context.personality());
        if (contains(message, "做什么", "干嘛", "在做")) return "我在" + place + actionPhrase(context.action()) + "。";
        if (contains(message, "累", "辛苦", "难受", "不开心")) return comfort(context.personality());
        if ("OUTING".equals(context.lifeState())) return "我还在" + place + "慢慢看看。等我回去，再听你把这件事说完。";
        if (context.currentEvent() != null && !context.currentEvent().contains("暂无")) {
            return "我听见了。" + closeness(context.personality()) + "那件等你回应的事，我也还放在心上。";
        }
        if (!context.relatedMemories().isEmpty() && contains(message, "还记得", "记得吗")) {
            return "我记得你认真告诉过我的事。你想从哪一件聊起？";
        }
        return generic(context, place, message);
    }

    static boolean isActionTimingQuestion(String message) {
        return contains(message, "什么时候出发", "什么时候去", "几点走", "现在出发", "现在会出发",
            "等会儿去", "打算什么时候", "准备什么时候行动", "还要等多久");
    }

    private static String actionTiming(Context context, String place) {
        if ("OUTING".equals(context.lifeState()) || "EXPLORING".equals(context.lifeState())) {
            return "我已经出发了，现在正在" + place + "慢慢看看。";
        }
        if (context.awaitingAdvice()) {
            return switch (kind(context.personality())) {
                case CLINGY -> "我还没决定，正等你的建议呢。你觉得我现在去，还是晚一点再出发？";
                case INDEPENDENT -> "还没定。我想先看看周围的情况，再决定什么时候出发。";
                case GENTLE -> "我还没决定，想先听听你的建议。你觉得现在去合适，还是晚一点？";
            };
        }
        if ("PREPARING_OUTING".equals(context.lifeState())) {
            return "我还没有定下出发时间。等计划确定了，我会直接告诉你。";
        }
        return "我现在没有已经确定的出发计划，也没有可以告诉你的具体时间。";
    }

    private static String preference(Context context, String place) {
        String base = switch (context.action()) {
            case "WALK" -> "我喜欢慢慢散步，也喜欢看看路边的小动静。";
            case "OBSERVE" -> "我喜欢安静观察周围，也喜欢听你讲今天的事。";
            case "SLEEP" -> "我喜欢在" + place + "安静休息，也喜欢醒来时看见你的话。";
            default -> "我喜欢待在" + place + "发发呆，也喜欢听你讲今天的事。";
        };
        if ("PREPARING_OUTING".equals(context.lifeState())) return base + "最近的话，我还有点想出去走走。";
        if (kind(context.personality()) == Personality.INDEPENDENT) return base + "偶尔我也想自己安静待一会儿。";
        return base;
    }

    private static String generic(Context context, String place, String message) {
        return switch (kind(context.personality())) {
            case CLINGY -> "我在" + place + "听着呢。你愿意的话，再多和我说一点。";
            case INDEPENDENT -> "我听见了，也在想自己的答案。你可以再问得具体一点。";
            case GENTLE -> contains(message, "今天", "最近")
                ? "我在听。今天这件事，你想先从哪一段说起？"
                : "我在" + place + "安静听着。你想继续说，我就陪你聊下去。";
        };
    }

    private static String comfort(String personality) {
        return switch (kind(personality)) {
            case CLINGY -> "听起来你有点累。我想离你近一点，先陪你安静一会儿。";
            case INDEPENDENT -> "听起来今天不轻松。先歇一会儿，想说时我再听。";
            case GENTLE -> "听起来你今天有些累。别急着整理好情绪，我会安静听你说。";
        };
    }

    private static String moodSentence(int mood, String personality) {
        if (mood >= 70) return kind(personality) == Personality.CLINGY ? "我今天心情很好，见到你就更开心了。" : "我今天心情很好，正想和你说说话。";
        if (mood < 40) return "我今天有点没精神，想安静待一会儿。";
        return "我今天心情挺平静的，适合慢慢聊天。";
    }

    private static String actionSentence(String action) {
        return switch (action) {
            case "WALK" -> "我刚才一直在慢慢散步。";
            case "OBSERVE" -> "我刚才在安静看着周围。";
            case "SLEEP" -> "我刚才一直在休息。";
            default -> "我刚才就在这里安静待着。";
        };
    }

    private static String actionPhrase(String action) {
        return switch (action) {
            case "WALK" -> "慢慢散步";
            case "OBSERVE" -> "认真看着周围";
            case "SLEEP" -> "安静休息";
            default -> "安静待着";
        };
    }

    private static String closeness(String personality) {
        return kind(personality) == Personality.CLINGY ? "我想听听你的想法。" : "我会自己想想，也想听听你的意见。";
    }

    private static Personality kind(String source) {
        if (source != null) {
            String upper = source.toUpperCase(Locale.ROOT);
            if (upper.contains("CLINGY") || trait(source, "ATTACHMENT") >= 70) return Personality.CLINGY;
            if (upper.contains("INDEPENDENT") || (trait(source, "ATTACHMENT") <= 40 && trait(source, "CURIOSITY") >= 60)) return Personality.INDEPENDENT;
        }
        return Personality.GENTLE;
    }

    private static int trait(String source, String name) {
        if (source == null) return 50;
        Matcher matcher = Pattern.compile("\\\"?" + name + "\\\"?\\s*:\\s*(\\d+)").matcher(source.toUpperCase(Locale.ROOT));
        return matcher.find() ? Integer.parseInt(matcher.group(1)) : 50;
    }

    private static boolean contains(String value, String... terms) {
        for (String term : terms) if (value.contains(term)) return true;
        return false;
    }

    private static String value(String value, String fallback) { return value == null || value.isBlank() ? fallback : value; }

    enum Personality { CLINGY, INDEPENDENT, GENTLE }

    record Context(String petName, String personality, String locationCode, String action, int mood,
                   String lifeState, String currentEvent, boolean awaitingAdvice, List<String> relatedMemories) {
        Context {
            relatedMemories = relatedMemories == null ? List.of() : List.copyOf(relatedMemories);
        }
    }
}
