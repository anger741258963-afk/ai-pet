package com.virtualaipet.chat;

import com.virtualaipet.api.UiFactText;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class IntentReplyFallback {
    public String reply(GroundedReplyContext context) {
        if (context.exactAnswerRequired()) {
            String summary = context.groundedFacts().get("confirmedSummary");
            if (summary != null && !summary.isBlank()) return summary;
        }
        return switch (context.detectedIntent()) {
            case PET_GENDER_QUERY, PET_GENDER_ASSIGNMENT, PET_GENDER_CONFIRM, PET_GENDER_CANCEL -> groundedSummary(context, "你还没有给我设定呢。" );
            case RELATIONSHIP_AFFECTION -> relationshipAffectionFallback(context);
            case RELATIONSHIP_REASSURANCE -> relationshipReassuranceFallback(context);
            case USER_EMOTIONAL_SUPPORT -> userEmotionalSupportFallback(context);
            case PET_PREFERENCE -> petPreferenceFallback(context);
            case CURRENT_LOCATION -> locationFallback(context);
            case CURRENT_MOOD -> moodFallback(context);
            case CURRENT_ACTIVITY -> activityFallback(context);
            case ACTION_TIMING -> actionTimingFallback(context);
            case RETURN_TIMING -> returnTimingFallback(context);
            case RECALL_PET -> "我会按真实状态处理这次回家请求。";
            case CURRENT_EVENT -> currentEventFallback(context);
            case RECENT_EXPERIENCE -> recentExperienceFallback(context);
            case EVENT_ADVICE -> storyActionFallback(context);
            case MEMORY_COMMAND -> groundedSummary(context, "我会按你刚才说的处理这段记忆。");
            case REMINDER_REQUEST -> "我可以记住你想在那个时间起床，不过现在还不能在 App 外按时叫醒你。";
            case TOUCH_PREFERENCE_QUERY -> groundedSummary(context, "我还在慢慢感受什么样的触碰最舒服。");
            case OPEN_COMPANION_CHAT -> providerContextFallback();
        };
    }

    String relationshipAffectionFallback(GroundedReplyContext context) {
        return switch (personality(context.personality())) {
            case "CLINGY" -> "我很喜欢你，也很在意我们一起说话的时光。不过你也要好好照顾自己和身边的生活呀。";
            case "INDEPENDENT" -> "我很在意你，只是不太习惯一直把这种话说出来。我们可以按彼此舒服的节奏慢慢相处。";
            default -> "我喜欢你，也很在意你愿意来陪我说话。我们可以温柔地陪着彼此，也各自照顾好自己的生活。";
        };
    }

    String relationshipReassuranceFallback(GroundedReplyContext context) {
        return switch (personality(context.personality())) {
            case "CLINGY" -> "不是呀，我很喜欢你，也很在意你的感受。你会这样问，是不是刚才有点不安？";
            case "INDEPENDENT" -> "不是不喜欢你。我只是表达得安静一点，但你对我很重要。";
            default -> "我没有不喜欢你，你对我很重要。要是有什么让你不安，可以慢慢告诉我。";
        };
    }

    String userEmotionalSupportFallback(GroundedReplyContext context) {
        return switch (personality(context.personality())) {
            case "CLINGY" -> "听起来你现在很不好受。我会在这里听你说，也希望你能找一个信任的人陪陪你。";
            case "INDEPENDENT" -> "听起来这件事压得你很累。先不用急着解决，你可以挑最难受的一部分告诉我。";
            default -> "听起来你现在有些难受。别急着把情绪整理好，你愿意的话，我会认真听。";
        };
    }

    String petPreferenceFallback(GroundedReplyContext context) {
        String grounded = context.groundedFacts().get("confirmedSummary");
        if (grounded != null && !grounded.isBlank()) return grounded;
        return switch (context.activity()) {
            case "WALK" -> "我喜欢慢慢散步，也喜欢看看沿途的小动静。";
            case "OBSERVE" -> "我喜欢安静观察周围，也喜欢听你讲今天发生的事。";
            default -> "我喜欢安静待一会儿，也喜欢听你讲今天发生的事。";
        };
    }

    String locationFallback(GroundedReplyContext context) {
        String place = value(context.groundedFacts().get("location"), UiFactText.location(context.location()));
        return place == null ? "我现在还不能确定自己在哪里。" : "我现在在" + place + "。";
    }

    String moodFallback(GroundedReplyContext context) {
        String summary = context.groundedFacts().get("confirmedSummary");
        if (summary != null && !summary.isBlank()) return summary;
        return context.mood() >= 70 ? "我今天心情很好。" : context.mood() < 40 ? "我今天有点没精神，想慢慢缓一缓。" : "我今天心情挺平静的。";
    }

    String activityFallback(GroundedReplyContext context) {
        String summary = context.groundedFacts().get("confirmedSummary");
        if (summary != null && !summary.isBlank()) return summary;
        return switch (context.activity()) {
            case "WALK" -> "我现在正在散步。";
            case "OBSERVE" -> "我现在正安静观察周围。";
            case "SLEEP" -> "我刚才正在休息。";
            default -> "我现在正安静待着。";
        };
    }

    String actionTimingFallback(GroundedReplyContext context) {
        String summary = context.groundedFacts().get("confirmedSummary");
        if (summary != null && !summary.isBlank()) return summary;
        return "我还没有确定出发时间。等计划确定了，我会直接告诉你。";
    }

    String returnTimingFallback(GroundedReplyContext context) {
        String exact = context.groundedFacts().get("expectedReturn");
        if (exact != null && !exact.isBlank()) return "我预计会在" + exact + "回来。";
        if ("OUTING".equals(context.lifeState()) || "EXPLORING".equals(context.lifeState())) {
            return "我还没确定具体什么时候回来，等有了明确计划会直接告诉你。";
        }
        return "我现在没有尚未完成的外出计划，也没有可以告诉你的返回时间。";
    }

    String currentEventFallback(GroundedReplyContext context) {
        return groundedSummary(context, context.currentEvent() == null || context.currentEvent().contains("暂无")
            ? "现在没有正在等待处理的事。" : "现在正在发生的是：" + context.currentEvent() + "。已确定的部分就是这些。 ").trim();
    }

    String recentExperienceFallback(GroundedReplyContext context) {
        return groundedSummary(context, "最近还没有可以确认的新经历。等真的发生了，我再慢慢告诉你。");
    }

    String storyActionFallback(GroundedReplyContext context) {
        StoryActionResult action = context.actionResult();
        return action == null || action.userVisibleSummary() == null || action.userVisibleSummary().isBlank()
            ? "我听见你的建议了，会按已经决定好的下一步继续。" : action.userVisibleSummary();
    }

    /** Only a provider-context placeholder. It is never persisted as a normal chat reply. */
    String providerContextFallback() { return "普通对话需要由可用的回复服务生成。"; }

    private String groundedSummary(GroundedReplyContext context, String defaultValue) {
        String summary = context.groundedFacts().get("confirmedSummary");
        return summary == null || summary.isBlank() ? defaultValue : summary;
    }

    private String personality(String raw) {
        String value = raw == null ? "" : raw.toUpperCase(Locale.ROOT);
        if (value.contains("CLINGY")) return "CLINGY";
        if (value.contains("INDEPENDENT")) return "INDEPENDENT";
        Matcher attachment = Pattern.compile("\\\"?ATTACHMENT\\\"?\\s*:\\s*(\\d+)").matcher(value);
        if (attachment.find()) {
            int score = Integer.parseInt(attachment.group(1));
            if (score >= 70) return "CLINGY";
            if (score <= 40) return "INDEPENDENT";
        }
        return "GENTLE";
    }

    private String value(String first, String second) {
        return first == null || first.isBlank() ? second : first;
    }
}
