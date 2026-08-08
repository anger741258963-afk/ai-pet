package com.virtualaipet.conversation;

import static com.virtualaipet.conversation.ConversationModels.*;

import com.virtualaipet.chat.ChatIntent;
import com.virtualaipet.chat.ChatIntentDetector;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

/** Low-cost deterministic understanding. Provider expression never grants capabilities. */
@Service
public class ConversationUnderstandingService {
    private static final Pattern RENAME = Pattern.compile("(?:(?:把你|给你)?改名(?:叫|为)?|以后你就叫|从现在起叫)[：: ]*([\\p{L}\\p{N}_·]{1,20})");
    private final ChatIntentDetector intents;

    public ConversationUnderstandingService(ChatIntentDetector intents) { this.intents = intents; }

    public Understanding understand(String raw, List<String> recentConversation) {
        String text = normalize(raw);
        ChatIntent intent = intents.detect(text);
        ActionRequest action = action(text);
        UserNeed need = need(text, intent, action);
        EmotionSignal emotion = emotion(text);
        ResponseStrategy strategy = strategy(text, need, action);
        boolean clarify = action.actionType() != ActionType.NONE && missingRequiredInformation(action);
        return new Understanding(intent, need, emotion, clarify ? ResponseStrategy.CLARIFY : strategy, action, clarify);
    }

    public ConversationFocus focus(List<String> recentConversation, String raw) {
        String text = normalize(raw);
        String prior = recentConversation == null || recentConversation.isEmpty() ? "" : recentConversation.getLast();
        String topic = contains(text, "然后呢", "那怎么办", "为什么", "就这个", "算了") ? compact(prior) : compact(text);
        String entity = contains(text, "它", "你") ? "CURRENT_PET" : contains(text, "这个", "那件事") ? "CURRENT_TOPIC" : "";
        ActionType current = action(text).actionType();
        return new ConversationFocus(topic, entity, contains(text, "然后呢", "为什么") ? prior : "", current);
    }

    public ActionRequest action(String raw) {
        String text = normalize(raw);
        Map<String, String> params = new LinkedHashMap<>();
        if (contains(text, "给我妈打电话", "帮我打电话", "给我打电话", "拨电话")) return request(ActionType.PHONE_CALL, params, text);
        if (contains(text, "看到我穿什么", "看见我穿", "能看到我吗", "打开摄像头", "看见我吗")) return request(ActionType.CAMERA_VIEW, params, text);
        if (contains(text, "控制手机", "控制智能家居", "打开空调", "控制设备")) return request(ActionType.DEVICE_CONTROL, params, text);
        if (contains(text, "帮我买", "替我购买", "买东西")) return request(ActionType.PURCHASE, params, text);
        if (contains(text, "联网搜", "上网搜索", "帮我搜索网页", "能联网", "可以联网", "查一下网上")) return request(ActionType.INTERNET_SEARCH, params, text);
        if (contains(text, "提醒我", "叫我起床", "喊我起床", "设闹钟", "定时叫醒", "会提醒")) return request(ActionType.REMINDER_CREATE, params, text);
        if (contains(text, "回家吧", "回来吧", "快回来", "别逛了", "回来陪我", "你回来")) return request(ActionType.PET_RECALL, params, text);
        if (contains(text, "出去玩", "出去转转", "出门玩", "去外面看看")) return request(ActionType.NORMAL_OUTING_START, params, text);
        Matcher rename = RENAME.matcher(text);
        if (rename.find()) { params.put("name", rename.group(1)); return request(ActionType.PET_RENAME, params, text); }
        if (contains(text, "改名", "换个名字")) return request(ActionType.PET_RENAME, params, text);
        if (correction(text)) {
            String[] pair = correctionPair(text);
            if (pair != null) { params.put("oldValue", pair[0]); params.put("newValue", pair[1]); }
            return request(ActionType.MEMORY_UPDATE, params, text);
        }
        if (contains(text, "忘掉", "忘记我", "不要再记", "删掉记忆", "别记这个", "别记这件")) {
            params.put("query", strip(text, "忘掉", "忘记", "不要再记", "删掉记忆", "别记", "这个", "这件事"));
            return request(ActionType.MEMORY_FORGET, params, text);
        }
        if (contains(text, "记住", "记下来", "别忘了")) {
            params.put("content", strip(text, "请", "帮我", "记住", "记下来", "别忘了"));
            return request(ActionType.MEMORY_CREATE, params, text);
        }
        if (contains(text, "喂它", "喂你", "吃点东西", "给你吃")) return request(ActionType.CARE_FEED, params, text);
        if (contains(text, "摸摸你", "摸摸头", "摸你")) { params.put("region", "HEAD"); return request(ActionType.CARE_TOUCH, params, text); }
        if (contains(text, "陪你玩", "一起玩")) return request(ActionType.CARE_PLAY, params, text);
        if (intents.detect(text) == ChatIntent.EVENT_ADVICE) return request(ActionType.EVENT_SUGGEST, params, text);
        if (intents.detect(text) == ChatIntent.CURRENT_LOCATION) return request(ActionType.GET_CURRENT_LOCATION, params, text);
        if (intents.detect(text) == ChatIntent.CURRENT_EVENT) return request(ActionType.GET_EVENT_STATUS, params, text);
        if (List.of(ChatIntent.CURRENT_ACTIVITY, ChatIntent.CURRENT_MOOD, ChatIntent.RETURN_TIMING, ChatIntent.ACTION_TIMING)
            .contains(intents.detect(text))) return request(ActionType.GET_CURRENT_STATE, params, text);
        return ActionRequest.none(text);
    }

    private UserNeed need(String text, ChatIntent intent, ActionRequest action) {
        if (action.actionType() != ActionType.NONE) {
            if (List.of(ActionType.GET_CURRENT_LOCATION, ActionType.GET_CURRENT_STATE, ActionType.GET_EVENT_STATUS).contains(action.actionType())) return UserNeed.PET_WORLD_QUERY;
            if (isUnsupported(action.actionType()) && (contains(text, "能", "可以", "会不会")
                || contains(text, "会") && contains(text, "吗", "？", "?"))) return UserNeed.META_CAPABILITY_QUERY;
            if (List.of(ActionType.MEMORY_CREATE, ActionType.MEMORY_FORGET, ActionType.MEMORY_UPDATE).contains(action.actionType())) return UserNeed.MEMORY_COMMAND;
            if (action.actionType() == ActionType.EVENT_SUGGEST) return UserNeed.EVENT_DECISION;
            return UserNeed.ACTION_REQUEST;
        }
        if (contains(text, "怎么办", "给我建议", "你觉得我该", "有什么办法")) return UserNeed.ADVICE;
        if (contains(text, "一起想想", "帮我想想", "有什么点子", "脑暴")) return UserNeed.BRAINSTORM;
        if (contains(text, "被老板骂", "又被骂", "烦死了", "气死了", "真受不了")) return UserNeed.VENTING;
        if (contains(text, "不想说了", "不想聊这个", "别问了", "没事", "算了")) return UserNeed.COMPANIONSHIP;
        if (contains(text, "今天真累", "累坏了", "疲惫", "有点困", "心情不好", "有点焦虑", "今天很累")) return UserNeed.EMOTIONAL_SUPPORT;
        if (contains(text, "孤独", "孤单", "没人陪")) return UserNeed.EMOTIONAL_SUPPORT;
        if (intent == ChatIntent.USER_EMOTIONAL_SUPPORT) return UserNeed.EMOTIONAL_SUPPORT;
        if (text.endsWith("？") || text.endsWith("?") || contains(text, "是什么", "为什么", "记得什么")) return UserNeed.FACT_QUESTION;
        if (text.length() <= 4) return UserNeed.COMPANIONSHIP;
        return UserNeed.CASUAL_CHAT;
    }

    private EmotionSignal emotion(String text) {
        if (contains(text, "焦虑", "紧张", "害怕", "担心")) return EmotionSignal.ANXIOUS;
        if (contains(text, "生气", "烦死", "被骂", "气死", "受不了")) return EmotionSignal.FRUSTRATED;
        if (contains(text, "孤独", "孤单", "没人陪")) return EmotionSignal.LONELY;
        if (contains(text, "激动", "太期待", "兴奋")) return EmotionSignal.EXCITED;
        if (contains(text, "开心", "高兴", "通过了", "成功了", "哈哈")) return EmotionSignal.POSITIVE;
        if (contains(text, "难过", "累", "不开心", "低落")) return EmotionSignal.LOW;
        return text.isBlank() ? EmotionSignal.UNKNOWN : EmotionSignal.NEUTRAL;
    }

    private ResponseStrategy strategy(String text, UserNeed need, ActionRequest action) {
        if (action.actionType() != ActionType.NONE) return isUnsupported(action.actionType()) ? ResponseStrategy.STATE_LIMITATION : ResponseStrategy.EXECUTE_ACTION;
        if (contains(text, "不想说了", "不想聊这个", "别问了", "别一直给我建议", "没事", "算了")) return ResponseStrategy.LISTEN;
        return switch (need) {
            case FACT_QUESTION, PET_WORLD_QUERY -> ResponseStrategy.ANSWER_FACT;
            case EMOTIONAL_SUPPORT -> ResponseStrategy.EMPATHIZE;
            case VENTING -> ResponseStrategy.LISTEN;
            case ADVICE, BRAINSTORM -> ResponseStrategy.ADVISE;
            case MEMORY_COMMAND -> ResponseStrategy.FOLLOW_UP_MEMORY;
            case EVENT_DECISION -> ResponseStrategy.CONTINUE_EVENT;
            default -> contains(text, "哈哈", "太好了", "成功") ? ResponseStrategy.CELEBRATE : ResponseStrategy.CASUAL_COMPANION;
        };
    }

    private boolean missingRequiredInformation(ActionRequest request) {
        return request.actionType() == ActionType.PET_RENAME && blank(request.parameters().get("name"))
            || request.actionType() == ActionType.MEMORY_CREATE && blank(request.parameters().get("content"))
            || request.actionType() == ActionType.MEMORY_FORGET && blank(request.parameters().get("query"))
            || request.actionType() == ActionType.MEMORY_UPDATE && !request.parameters().containsKey("newValue");
    }

    private ActionRequest request(ActionType type, Map<String, String> params, String source) {
        return new ActionRequest(type, params, 0.96, source);
    }
    private boolean correction(String value) { return contains(value, "不是周", "不是星期", "你记错了", "我说的是", "不对，是"); }
    private String[] correctionPair(String value) {
        Matcher matcher = Pattern.compile("不是(周[一二三四五六日天]|星期[一二三四五六日天]).*?是(周[一二三四五六日天]|星期[一二三四五六日天])").matcher(value);
        return matcher.find() ? new String[]{matcher.group(1), matcher.group(2)} : null;
    }
    private boolean isUnsupported(ActionType type) { return type.ordinal() >= ActionType.REMINDER_CREATE.ordinal(); }
    private String strip(String value, String... terms) { String result=value; for(String term:terms)result=result.replace(term,""); return result.replaceAll("[，。！？,.!?]","").trim(); }
    private String compact(String value) { if (value == null) return ""; String result=value.replaceAll("\\s+"," ").trim(); return result.length()<=80?result:result.substring(0,80); }
    private String normalize(String value) { return value == null ? "" : value.trim().toLowerCase(Locale.ROOT); }
    private boolean blank(String value) { return value == null || value.isBlank(); }
    private boolean contains(String value, String... terms) { for(String term:terms)if(value.contains(term))return true;return false; }
}
