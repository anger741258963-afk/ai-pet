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
    private final ReferenceResolver references;

    @org.springframework.beans.factory.annotation.Autowired
    public ConversationUnderstandingService(ChatIntentDetector intents, ReferenceResolver references) {
        this.intents = intents;
        this.references = references;
    }
    public ConversationUnderstandingService(ChatIntentDetector intents) {
        this(intents, new ReferenceResolver());
    }

    public Understanding understand(String raw, List<String> recentConversation) {
        String text = normalize(raw);
        ChatIntent intent = intents.detect(text);
        SpeechAct speechAct = speechAct(text);
        ConversationSubject subject = subject(text, recentConversation);
        ActionTarget target = actionTarget(text, subject, speechAct);
        ActionRequest action = action(text, speechAct, target);
        UserNeed need = need(text, intent, action);
        EmotionSignal emotion = emotion(text);
        ResponseStrategy strategy = strategy(text, need, action);
        boolean clarify = action.actionType() != ActionType.NONE && missingRequiredInformation(action);
        return new Understanding(intent, need, emotion, clarify ? ResponseStrategy.CLARIFY : strategy, action, clarify,
            subject, speechAct, target);
    }

    /** A short answer can become event advice only when an active event matcher already accepted it. */
    public Understanding understandEventAdvice(String raw, List<String> recentConversation,
                                                boolean pendingEventMatcherAccepted) {
        Understanding base = understand(raw, recentConversation);
        String text = normalize(raw).replaceAll("[。！？!?]", "");
        boolean ellipticalReply = text.matches("(?:可以去|去看看|别去|不要去|别过去|不要过去|留下吧|今天先别去|小心点)");
        if (!pendingEventMatcherAccepted || !ellipticalReply
            || base.subject() != ConversationSubject.UNKNOWN
            || base.actionTarget() != ActionTarget.UNKNOWN
            || base.speechAct() != SpeechAct.STATEMENT
            || base.intent() != ChatIntent.EVENT_ADVICE) return base;
        ActionRequest request = new ActionRequest(ActionType.EVENT_SUGGEST, Map.of(), 0.94, text);
        return new Understanding(base.intent(), UserNeed.EVENT_DECISION, base.emotion(),
            ResponseStrategy.EXECUTE_ACTION, request, false, ConversationSubject.PET,
            SpeechAct.CONFIRMATION, ActionTarget.ACTIVE_EVENT);
    }

    public ConversationFocus focus(List<String> recentConversation, String raw) {
        return focus(recentConversation, raw, java.time.LocalDateTime.now());
    }

    public ConversationFocus focus(List<String> recentConversation, String raw, java.time.LocalDateTime updatedAt) {
        String text = normalize(raw);
        String prior = recentConversation == null || recentConversation.isEmpty() ? "" : recentConversation.getLast();
        ConversationSubject subject = subject(text, recentConversation);
        boolean continuation = subject == ConversationSubject.UNKNOWN
            && contains(text, "然后呢", "那怎么办", "为什么", "就这个", "有点紧张", "有点担心");
        boolean clear = contains(text, "算了", "不说这个", "不想聊这个");
        PriorFocus inherited = continuation ? priorUserFocus(recentConversation) : null;
        if (inherited != null) subject = inherited.subject();
        String topic = clear ? "" : inherited != null ? inherited.topic()
            : continuation ? compact(prior) : topic(text, subject);
        String entity = switch (subject) {
            case USER -> "CURRENT_USER";
            case PET -> "CURRENT_PET";
            case SHARED -> "SHARED_CONTEXT";
            case EVENT_NPC -> "EVENT_NPC";
            default -> contains(text, "它", "他", "她") ? "RECENT_ENTITY" : "";
        };
        ActionType current = action(text, speechAct(text), actionTarget(text, subject, speechAct(text))).actionType();
        boolean shifted = !continuation && !clear && (subject != ConversationSubject.UNKNOWN || !topic.isBlank());
        return new ConversationFocus(topic, entity, continuation ? prior : "", current, subject,
            shifted ? "CURRENT_USER_STATEMENT" : "RECENT_CONVERSATION", updatedAt, shifted ? 0.96 : 0.62, shifted);
    }

    private PriorFocus priorUserFocus(List<String> recentConversation) {
        if (recentConversation == null) return null;
        for (int index = recentConversation.size() - 1; index >= 0; index--) {
            String entry = recentConversation.get(index);
            if (entry == null || !entry.regionMatches(true, 0, "USER:", 0, 5)) continue;
            String content = entry.substring(5).trim();
            ConversationSubject priorSubject = subject(content, List.of());
            if (priorSubject == ConversationSubject.UNKNOWN) continue;
            String priorTopic = topic(content, priorSubject);
            if (!priorTopic.isBlank()) return new PriorFocus(priorTopic, priorSubject);
        }
        return null;
    }

    private record PriorFocus(String topic, ConversationSubject subject) {}

    public ConversationSubject subject(String raw) {
        return subject(raw, List.of());
    }

    public ConversationSubject subject(String raw, List<String> previousMessages) {
        String text = normalize(raw);
        if (contains(text, "我们", "咱们", "和你", "跟你", "一起", "共同")
            && contains(text, "森林", "树林", "发生", "经历", "上次", "回忆", "一起")) return ConversationSubject.SHARED;
        if (contains(text, "我们", "咱们")) return ConversationSubject.SHARED;
        if (contains(text, "我", "本人", "自己")) return ConversationSubject.USER;
        if (contains(text, "医院", "门诊", "看病", "公司", "下班", "考试", "面试", "旅行", "家人", "朋友")) {
            return ConversationSubject.USER;
        }
        if (contains(text, "小翎", "小鸟", "狐狸")) return ConversationSubject.EVENT_NPC;
        if (contains(text, "你", "小灰", "宠物")) return ConversationSubject.PET;
        return references.resolvePronoun(text, previousMessages);
    }

    private String topic(String text, ConversationSubject subject) {
        if (subject == ConversationSubject.USER) {
            if (contains(text, "医院", "门诊", "看病")) return "USER_HOSPITAL_VISIT";
            if (contains(text, "下班", "公司", "工作")) return "USER_WORK";
            if (contains(text, "考试", "考完")) return "USER_EXAM";
            if (contains(text, "面试", "offer")) return "USER_INTERVIEW";
            if (contains(text, "旅行", "旅游")) return "USER_TRAVEL";
            return "USER_LIFE_UPDATE";
        }
        if (subject == ConversationSubject.EVENT_NPC) return "EVENT_NPC_UPDATE";
        if (subject == ConversationSubject.PET) return "PET_STATUS";
        if (subject == ConversationSubject.SHARED) return "SHARED_EPISODE";
        return compact(text);
    }

    public ActionRequest action(String raw) {
        String text = normalize(raw);
        SpeechAct act = speechAct(text);
        return action(text, act, actionTarget(text, subject(text), act));
    }

    private ActionRequest action(String raw, SpeechAct speechAct, ActionTarget target) {
        String text = normalize(raw);
        Map<String, String> params = new LinkedHashMap<>();
        if (contains(text, "给我妈打电话", "帮我打电话", "给我打电话", "拨电话")) return request(ActionType.PHONE_CALL, params, text);
        if (contains(text, "看到我穿什么", "看见我穿", "能看到我吗", "打开摄像头", "看见我吗")) return request(ActionType.CAMERA_VIEW, params, text);
        if (contains(text, "控制手机", "控制智能家居", "打开空调", "控制设备")) return request(ActionType.DEVICE_CONTROL, params, text);
        if (contains(text, "帮我买", "替我购买", "买东西")) return request(ActionType.PURCHASE, params, text);
        if (contains(text, "联网搜", "上网搜索", "帮我搜索网页", "能联网", "可以联网", "查一下网上")) return request(ActionType.INTERNET_SEARCH, params, text);
        if (contains(text, "提醒我", "叫我起床", "喊我起床", "设闹钟", "定时叫醒", "会提醒")) return request(ActionType.REMINDER_CREATE, params, text);
        if (isMutatingSpeech(speechAct) && target == ActionTarget.PET
            && contains(text, "回家吧", "回来吧", "快回来", "别逛了", "回来陪我", "你能回来", "叫回来", "你回来", "回家")) return request(ActionType.PET_RECALL, params, text);
        if (isMutatingSpeech(speechAct) && target == ActionTarget.PET
            && contains(text, "出去玩", "出去转转", "出门玩", "去外面看看")) return request(ActionType.NORMAL_OUTING_START, params, text);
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
        if (intents.detect(text) == ChatIntent.EVENT_ADVICE && isMutatingSpeech(speechAct)
            && (target == ActionTarget.PET || target == ActionTarget.ACTIVE_EVENT)) return request(ActionType.EVENT_SUGGEST, params, text);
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
    public SpeechAct speechAct(String raw) {
        String text = normalize(raw);
        if (correction(text)) return SpeechAct.CORRECTION;
        if (contains(text, "确认设置", "确认性别", "取消性别")
            && (text.endsWith("吗") || text.endsWith("？") || text.endsWith("?") || contains(text, "是不是"))) {
            return SpeechAct.QUESTION;
        }
        if (contains(text, "确认设置", "就这样设置", "确认")) return SpeechAct.CONFIRMATION;
        if (contains(text, "能帮我", "可以帮我", "能不能", "可不可以", "你能回来", "你回来好不好", "你可以去", "那你别去", "你留下吧", "你去看看")) return SpeechAct.REQUEST;
        if (contains(text, "别去", "不要去", "别过去", "不要过去", "别走太远", "不要走太远")) return SpeechAct.COMMAND;
        if (contains(text, "不想聊", "别再问", "不要再问", "别问了", "不要", "别去", "别过去")) return SpeechAct.REJECTION;
        if (text.endsWith("吗") || text.endsWith("？") || text.endsWith("?")
            || contains(text, "你是谁", "你叫什么")
            || contains(text, "什么时候", "是不是", "有没有", "回来没有", "回家没有", "还没", "能否")) return SpeechAct.QUESTION;
        if (text.equals("回家") || contains(text, "你回来", "叫回来", "回来吧", "回来陪我", "回家吧", "快回来", "别逛了", "出去玩", "出去转转", "出门玩", "去外面看看", "给你", "喂你", "摸摸", "陪你玩", "记住", "忘掉", "改名", "别走太远")) return SpeechAct.COMMAND;
        if (text.isBlank()) return SpeechAct.UNKNOWN;
        return SpeechAct.STATEMENT;
    }

    public ActionTarget actionTarget(String raw, ConversationSubject subject, SpeechAct speechAct) {
        String text = normalize(raw);
        boolean pronounTarget = contains(text, "它", "他", "她", "这个", "那个");
        if (pronounTarget && subject == ConversationSubject.UNKNOWN) return ActionTarget.UNKNOWN;
        if (pronounTarget && subject == ConversationSubject.EVENT_NPC) return ActionTarget.EVENT_NPC;
        if (subject != ConversationSubject.USER && isMutatingSpeech(speechAct)
            && intents.detect(text) == ChatIntent.EVENT_ADVICE) {
            return ActionTarget.ACTIVE_EVENT;
        }
        if (isMutatingSpeech(speechAct)
            && contains(text, "你能回来", "叫回来", "回来吧", "回来陪我", "回家吧", "快回来", "别逛了", "出去玩", "出去转转", "出门玩", "去外面看看")) {
            return ActionTarget.PET;
        }
        if (subject == ConversationSubject.USER) return ActionTarget.USER;
        if (contains(text, "你", "小灰", "宠物", "回来吧", "回家吧", "快回来", "别逛了", "出去玩", "喂", "摸摸")) {
            return contains(text, "可以去", "别去", "不要去", "别过去", "不要过去", "别走太远", "留下吧", "去看看")
                ? ActionTarget.ACTIVE_EVENT : ActionTarget.PET;
        }
        if (contains(text, "小翎", "小鸟", "狐狸")) return ActionTarget.EVENT_NPC;
        if (contains(text, "它", "他", "她", "这个", "那个")) return ActionTarget.UNKNOWN;
        if (speechAct == SpeechAct.COMMAND && contains(text, "回来", "回家", "出去")) return ActionTarget.PET;
        return ActionTarget.UNKNOWN;
    }
    private boolean isMutatingSpeech(SpeechAct speechAct) {
        return speechAct == SpeechAct.COMMAND || speechAct == SpeechAct.REQUEST
            || speechAct == SpeechAct.CONFIRMATION || speechAct == SpeechAct.CORRECTION;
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
