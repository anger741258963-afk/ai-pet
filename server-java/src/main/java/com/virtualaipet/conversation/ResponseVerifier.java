package com.virtualaipet.conversation;

import static com.virtualaipet.conversation.ConversationModels.*;

import com.virtualaipet.analytics.AnalyticsEventService;
import com.virtualaipet.analytics.AnalyticsEventType;
import com.virtualaipet.chat.ChatIntent;
import com.virtualaipet.chat.GroundedReplyContext;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** Cheap final guard: language cannot promote an unavailable or failed action into a fact. */
@Component
public class ResponseVerifier {
    private final AnalyticsEventService analytics;
    private final CompanionResponseStylePolicy style = new CompanionResponseStylePolicy();

    public ResponseVerifier() { this.analytics = null; }
    @Autowired public ResponseVerifier(AnalyticsEventService analytics) { this.analytics = analytics; }

    public VerificationResult verify(GroundedReplyContext context, String response) {
        String value = response == null ? "" : response.trim();
        VerificationResult result = check(context, value);
        if (!result.accepted() && analytics != null) {
            analytics.recordAfterCommit(new AnalyticsEventService.AnalyticsEventCommand(
                AnalyticsEventType.RESPONSE_VERIFICATION_FAILED,
                AnalyticsEventService.deterministicId(AnalyticsEventType.RESPONSE_VERIFICATION_FAILED,
                    UUID.randomUUID().toString()), null, null, null, null, null, null,
                Map.of("reason_code", result.reasonCode(), "intent", context.detectedIntent().name())));
        }
        return result;
    }

    private VerificationResult check(GroundedReplyContext context, String value) {
        if (value.isBlank()) return VerificationResult.fail("EMPTY_REPLY", "我听见了。先让我陪你待一会儿。");
        if (contains(value, "已经设置好闹钟", "已经设好闹钟", "提醒已经设置", "到时我会叫醒你")) {
            return VerificationResult.fail("UNSUPPORTED_REMINDER_CLAIM", "我现在不能创建真实闹钟或定时通知，你可以先用手机闹钟。");
        }
        if (contains(value, "已经打过电话", "已经替你打", "电话已经拨", "已经控制了你的", "已经帮你买", "我看到你穿")) {
            return VerificationResult.fail("UNSUPPORTED_CAPABILITY_CLAIM", "这件事我现在不能真的替你完成。");
        }
        if (actionLanguage(context.userMessage()) && completionClaim(value) && context.actionResult() == null
            && context.groundedFactIds().stream().noneMatch(id -> id.contains("ACTION") || id.contains("PROFILE"))) {
            return VerificationResult.fail("ACTION_SUCCESS_WITHOUT_RESULT", "这件事还没有真实执行完成，我不会把它说成成功。");
        }
        if (contains(value, "我记得", "你之前说过", "我还记得") && context.relevantMemories().isEmpty()
            && !context.groundedFacts().containsKey("confirmedSummary")) {
            return VerificationResult.fail("MEMORY_REFERENCE_WITHOUT_SOURCE", "我现在没有可靠记下这件事，所以不想凭空猜。");
        }
        String trueLocation = visibleLocation(context.location());
        if (context.detectedIntent() == ChatIntent.CURRENT_LOCATION && trueLocation != null
            && !value.contains(trueLocation)) {
            return VerificationResult.fail("CURRENT_REALITY_CONFLICT", "我现在在" + trueLocation + "。");
        }
        if (!context.unknownFacts().isEmpty() && contains(value, "准时", "确定会在")
            && value.matches(".*(?:\\d{1,2}[:点时]\\d{0,2}|明天|后天).*")) {
            return VerificationResult.fail("UNKNOWN_TIME_FABRICATED", "具体时间还没有可靠确定，我不想随便猜。");
        }
        if ("USER".equals(context.groundedFacts().get("conversationSubject"))
            && "true".equals(context.groundedFacts().get("topicShift"))
            && contains(value, "我去了森林", "我去树林", "小脚印", "淡蓝光", "蓝色微光")
            && !contains(context.userMessage(), "森林", "树林", "小脚印", "蓝光", "小翎")) {
            return VerificationResult.fail("SUBJECT_CONTEXT_CONFLICT", "你回来啦。今天那边还顺利吗？");
        }
        if ("USER".equals(context.groundedFacts().get("conversationSubject"))
            && "true".equals(context.groundedFacts().get("topicShift"))
            && containsPetExperienceClaim(value)
            && context.groundedFactIds().stream().noneMatch(id -> id.startsWith("STORY_FACT.") || id.startsWith("PET_EVENT."))) {
            return VerificationResult.fail("PET_EXPERIENCE_NOT_ALLOWED_FOR_USER_TURN", "我在听你说。今天发生的事，你愿意的话可以慢慢告诉我。");
        }
        var styleResult = style.validate(context, value);
        if (!styleResult.accepted()) {
            return VerificationResult.fail(styleResult.reasonCode(), "我听见了。先陪你安静待一会。 ".trim());
        }
        return VerificationResult.pass();
    }

    private boolean containsPetExperienceClaim(String value) {
        return value.matches("(?s).*(?:我去了|我刚从.+回来|我看见了?|我发现了?|我遇到了?|我在外面).*");
    }

    private boolean actionLanguage(String value) {
        return contains(value, "帮我", "记住", "忘掉", "删掉", "回来", "回家", "出去玩", "改名", "喂", "摸摸", "提醒我");
    }
    private boolean completionClaim(String value) {
        return contains(value, "已经", "完成了", "设置好了", "记住了", "删掉了", "忘掉了", "回到家了", "回来了", "改好了");
    }
    private String visibleLocation(String value) {
        return switch (value == null ? "" : value) {
            case "LAKE_HOUSE" -> "湖边小屋";
            case "NEIGHBORHOOD" -> "小屋附近";
            case "MIST_FOREST", "FOREST" -> "薄雾树林";
            default -> value == null || value.isBlank() || "UNKNOWN".equals(value) ? null : value;
        };
    }
    private boolean contains(String value, String... terms) { if (value == null) return false; for (String term : terms) if (value.contains(term)) return true; return false; }
}
