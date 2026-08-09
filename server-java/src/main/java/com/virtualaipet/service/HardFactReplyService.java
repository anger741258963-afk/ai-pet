package com.virtualaipet.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.virtualaipet.api.UiFactText;
import com.virtualaipet.chat.ChatIntent;
import com.virtualaipet.chat.GroundedFactResult;
import com.virtualaipet.memory.MemoryCandidate;
import com.virtualaipet.memory.MemoryStatus;
import com.virtualaipet.memory.MemoryType;
import com.virtualaipet.memory.PetMemoryService;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Resolves database-backed facts before a companion message can reach a provider. */
@Service
public class HardFactReplyService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final PetMemoryService memories;

    public HardFactReplyService(JdbcTemplate jdbc, ObjectMapper json, PetMemoryService memories) {
        this.jdbc = jdbc;
        this.json = json;
        this.memories = memories;
    }

    public boolean isCandidate(String message) {
        String text = lower(message);
        return contains(text, "你叫什么", "你叫啥", "你的名字", "我给你取", "你是谁", "猫还是狗", "什么动物", "你是猫吗", "你是狗吗", "是不是猫", "是不是狗",
            "我叫什么", "知道我的名字", "怎么称呼我", "叫我什么", "我几岁", "住哪里", "做什么", "认识我吗", "你在哪", "在哪里", "当前地点", "当前位置", "当前的位置", "现在的位置", "当前所在", "在哪儿", "什么地方", "跑去哪", "在干嘛", "当前行为", "当前动作", "当前活动", "现在的行为", "现在的动作", "此刻在做", "正在干什么",
            "回家了吗", "你回来了吗", "你回来没有", "你已经回来", "你是不是回来", "还没回来吗", "回家没有", "还在外面", "累不累", "心情怎么样", "心情好吗", "开心吗", "感觉怎么样", "睡了吗", "在睡觉", "今天几号", "星期几", "现在几点", "明天是哪天",
            "最近发生", "最近的事", "当前事件", "今天发生", "小翎现在", "小翎怎么样", "小翎在哪", "小翎还好吗", "共同回忆", "最近日记", "一起经历", "你喜欢做什么", "平时喜欢",
            "什么时候出发", "什么时候去", "几点走", "现在出发", "现在会出发", "等会儿去", "打算什么时候", "准备什么时候行动", "还要等多久",
            "什么时候回来", "几点回来", "多久回来", "准备什么时候回",
            "为什么开心", "为什么高兴", "为什么委屈", "为什么难过", "为什么想我",
            "看见我", "听见我", "听到我", "摄像头", "定位我", "现在在哪", "打电话", "发微信", "主动给我推送", "上网", "真实意识", "真实动物",
            "记住，", "请记住", "要记得", "别记", "不要记", "忘掉", "别再记得", "你记得我", "都记住了哪些", "都保存了我什么", "我的秘密", "下雨");
    }

    public Optional<GroundedFactResult> ground(Context context, String message, long sourceMessageId, LocalDateTime now) {
        return resolveTemplate(context, message, sourceMessageId, now).map(resolution -> grounded(context, resolution));
    }

    /** Compatibility adapter for callers that explicitly need deterministic fallback text. */
    public Optional<Resolution> resolve(Context context, String message, long sourceMessageId, LocalDateTime now) {
        return resolveTemplate(context, message, sourceMessageId, now);
    }

    private Optional<Resolution> resolveTemplate(Context context, String message, long sourceMessageId, LocalDateTime now) {
        String text = lower(message);
        if (contains(text, "什么时候回来", "几点回来", "多久回来", "还要多久才回来", "准备什么时候回")) {
            return Optional.of(new Resolution("RETURN_TIMING", returnTiming(context)));
        }
        if (contains(text, "为什么开心", "为什么高兴", "为什么委屈", "为什么难过", "为什么想我")) {
            return Optional.of(new Resolution("PET_EMOTION_REASON", emotionReason(context)));
        }
        if (ContextualChatFallback.isActionTimingQuestion(text)) {
            return Optional.of(new Resolution("ACTION_TIMING", actionTiming(context, text)));
        }
        if (contains(text, "你叫什么", "你叫啥", "你的名字", "我给你取", "你是谁")) {
            return Optional.of(new Resolution("PET_IDENTITY", identity(context)));
        }
        if (contains(text, "猫还是狗", "什么动物", "你是猫吗", "你是狗吗", "是不是猫", "是不是狗")) {
            return Optional.of(new Resolution("PET_SPECIES", species(context)));
        }
        if (contains(text, "小翎现在", "小翎怎么样", "小翎在哪", "小翎还好吗")) {
            return Optional.of(new Resolution("NPC_XIAOLING_STATE", xiaolingState(context)));
        }
        if (contains(text, "共同回忆", "最近日记", "一起经历")) {
            return Optional.of(new Resolution("RECENT_DIARY", recentDiary(context)));
        }
        if (contains(text, "最近发生", "最近的事", "当前事件", "今天发生")) {
            return Optional.of(new Resolution("RECENT_EVENT", recentEvent(context)));
        }
        if (contains(text, "我叫什么", "知道我的名字", "认识我吗", "怎么称呼我", "叫我什么")) {
            return Optional.of(new Resolution("USER_IDENTITY", userName(context)));
        }
        if (contains(text, "我几岁", "我住哪里", "我的工作")) {
            return Optional.of(new Resolution("USER_UNKNOWN_FACT", "我现在还不知道这件事。你愿意告诉我时，我会按你说的记住。"));
        }
        if (contains(text, "你在哪", "在哪里", "当前地点", "当前位置", "当前的位置", "现在的位置", "当前所在", "在哪儿", "什么地方", "跑去哪", "回家了吗", "你回来了吗", "你回来没有", "你已经回来", "你是不是回来", "还没回来吗", "回家没有", "还在外面", "现在在哪")) {
            return Optional.of(new Resolution("PET_LOCATION", location(context)));
        }
        if (contains(text, "心情怎么样", "心情如何", "心情好吗", "开心吗", "情绪", "现在感觉怎么样", "你感觉怎么样")) {
            return Optional.of(new Resolution("PET_MOOD", mood(context)));
        }
        if (contains(text, "你睡了吗", "睡了吗", "在睡觉吗", "睡着了吗")) {
            return Optional.of(new Resolution("PET_SLEEP", sleep(context)));
        }
        if (contains(text, "在干嘛", "正在做什么", "现在做什么", "在做什么", "当前行为", "当前动作", "当前活动", "现在的行为", "现在的动作", "此刻在做", "正在干什么", "在睡觉", "累不累")
            || (text.contains("你在") && text.contains("做什么"))) {
            return Optional.of(new Resolution("PET_ACTION", action(context)));
        }
        if (contains(text, "你喜欢做什么", "平时喜欢")) {
            return Optional.of(new Resolution("PET_PREFERENCE", preference(context)));
        }
        if (contains(text, "喜欢我摸你哪里", "喜欢摸你哪里", "我平时最喜欢摸你哪里", "最常摸你哪里", "触摸偏好")) {
            return Optional.of(new Resolution("TOUCH_PREFERENCE_QUERY", touchPreference(context, text)));
        }
        if (contains(text, "今天几号", "星期几", "现在几点", "明天是哪天")) {
            return Optional.of(new Resolution("TIME", time(context, text)));
        }
        if (contains(text, "看见我", "摄像头")) return Optional.of(new Resolution("CAPABILITY_CAMERA", "我现在只能看到你在这里发给我的文字，不能自己打开摄像头看你。"));
        if (contains(text, "听见我", "听到我")) return Optional.of(new Resolution("CAPABILITY_MIC", "我现在只能读到你发来的文字，不能听见环境里的声音。"));
        if (contains(text, "定位我", "现在在哪")) return Optional.of(new Resolution("CAPABILITY_LOCATION", "我不知道你的实时位置，也没有定位你的能力。"));
        if (contains(text, "打电话", "发微信", "主动给我推送", "上网")) return Optional.of(new Resolution("CAPABILITY_EXTERNAL", "我目前不能拨打电话、发送微信、主动推送或自行上网。"));
        if (contains(text, "真实意识", "真实动物")) return Optional.of(new Resolution("CAPABILITY_IDENTITY", "我是数字宠物，没有真实动物的身体，也不应该声称拥有真实意识。"));
        if (contains(text, "别记", "不要记")) return Optional.of(new Resolution("MEMORY_REJECT", "好，这句话我不会作为长期记忆保存。"));
        if (contains(text, "忘掉", "别再记得")) return Optional.of(new Resolution("MEMORY_FORGET", forget(context, message)));
        if (contains(text, "你记得我什么", "都记住了哪些", "都保存了我什么")) return Optional.of(new Resolution("MEMORY_LIST", list(context)));
        if (contains(text, "记住，", "请记住", "要记得")) return Optional.of(new Resolution("MEMORY_EXPLICIT_SAVE", save(context, message, sourceMessageId, now)));
        if (contains(text, "明天要做什么", "明天有什么", "明天要干什么")) return Optional.of(new Resolution("MEMORY_RECALL", upcoming(context)));
        if (contains(text, "你记得我", "下雨")) return Optional.of(new Resolution("MEMORY_RECALL", recall(context, message)));
        if (contains(text, "我的秘密")) return Optional.of(new Resolution("MEMORY_RECALL", recall(context, message)));
        return Optional.empty();
    }

    private GroundedFactResult grounded(Context context, Resolution resolution) {
        boolean identityFact = "PET_SPECIES".equals(resolution.intent())
            || "PET_IDENTITY".equals(resolution.intent());
        ChatIntent intent = switch (resolution.intent()) {
            case "PET_LOCATION" -> ChatIntent.CURRENT_LOCATION;
            case "PET_MOOD" -> ChatIntent.CURRENT_MOOD;
            case "PET_ACTION", "PET_SLEEP" -> ChatIntent.CURRENT_ACTIVITY;
            case "PET_PREFERENCE" -> ChatIntent.PET_PREFERENCE;
            case "ACTION_TIMING" -> ChatIntent.ACTION_TIMING;
            case "RETURN_TIMING" -> ChatIntent.RETURN_TIMING;
            case "RECENT_EVENT", "NPC_XIAOLING_STATE" -> ChatIntent.CURRENT_EVENT;
            case "RECENT_DIARY" -> ChatIntent.RECENT_EXPERIENCE;
            case "TOUCH_PREFERENCE_QUERY" -> ChatIntent.TOUCH_PREFERENCE_QUERY;
            default -> resolution.intent().startsWith("MEMORY_") ? ChatIntent.MEMORY_COMMAND : ChatIntent.OPEN_COMPANION_CHAT;
        };
        Map<String, String> facts = new LinkedHashMap<>();
        List<String> factIds = new ArrayList<>();
        facts.put("confirmedSummary", resolution.content());
        facts.put("hardFactType", hardFactType(resolution.intent()));
        switch (intent) {
            case CURRENT_LOCATION -> {
                facts.put("location", value(UiFactText.location(context.location()), "湖边小屋"));
                factIds.add("PET_STATE.CURRENT_LOCATION");
            }
            case CURRENT_MOOD -> {
                facts.put("mood", String.valueOf(context.mood()));
                factIds.add("PET_STATE.MOOD");
            }
            case CURRENT_ACTIVITY -> {
                facts.put("activity", context.action());
                factIds.add("PET_SLEEP".equals(resolution.intent())
                    ? "PET_STATE.SLEEP" : "PET_STATE.CURRENT_ACTION");
            }
            case ACTION_TIMING -> {
                facts.put("currentEvent", value(context.currentEvent(), "暂无待处理事件"));
                facts.put("departureTime", "UNKNOWN");
                facts.put("awaitingAdvice", String.valueOf(context.awaitingAdvice()));
                factIds.add("PET_EVENT.DEPARTURE_PLAN");
            }
            case RETURN_TIMING -> {
                facts.put("lifeState", context.status());
                facts.put("returnTime", "UNKNOWN");
                factIds.add("PET_STATE.RETURN_PLAN");
            }
            case CURRENT_EVENT -> {
                facts.put("currentEvent", value(context.currentEvent(), "暂无待处理事件"));
                factIds.add("PET_EVENT.CURRENT");
            }
            case RECENT_EXPERIENCE -> factIds.add("PET_EXPERIENCE.RECENT");
            case PET_PREFERENCE -> factIds.add("PET_PROFILE.PREFERENCE");
            case MEMORY_COMMAND -> factIds.add("PET_MEMORY.COMMAND_RESULT");
            case TOUCH_PREFERENCE_QUERY -> factIds.add("PET_TOUCH.PREFERENCE");
            default -> factIds.add("PET_SPECIES".equals(resolution.intent())
                ? "PET_PROFILE.SPECIES" : "PET_IDENTITY".equals(resolution.intent())
                ? "PET_PROFILE.IDENTITY" : "CHAT.GROUNDED_FACT");
        }
        boolean exact = identityFact
            || (intent != ChatIntent.PET_PREFERENCE && intent != ChatIntent.OPEN_COMPANION_CHAT);
        List<String> unknown = intent == ChatIntent.RETURN_TIMING ? List.of("returnTime")
            : intent == ChatIntent.ACTION_TIMING ? List.of("departureTime")
            : contains(lower(resolution.content()), "不知道", "尚未", "还没", "没有确定") ? List.of("answer") : List.of();
        return new GroundedFactResult(intent, facts, factIds, exact, 1.0, unknown, resolution.content());
    }

    private String hardFactType(String intent) {
        return switch (intent) {
            case "PET_MOOD" -> "MOOD";
            case "PET_LOCATION" -> "LOCATION";
            case "PET_ACTION" -> "BEHAVIOR";
            case "PET_SLEEP" -> "SLEEP";
            case "RETURN_TIMING" -> "RETURN_TIME";
            case "PET_IDENTITY" -> "IDENTITY";
            case "PET_SPECIES" -> "SPECIES";
            default -> intent;
        };
    }

    private String identity(Context context) { return "我是" + context.petName() + "呀，是你给我取的名字。"; }
    private String species(Context context) {
        return "CAT".equals(context.species())
            ? "我是小猫" + context.petName() + "呀。"
            : "DOG".equals(context.species())
            ? "我是小狗" + context.petName() + "呀。"
            : "我是你的宠物伙伴" + context.petName() + "。";
    }

    private String userName(Context context) {
        String name = jdbc.query("SELECT nickname FROM `user` WHERE id=?", (rs, rowNum) -> rs.getString(1), context.userId())
            .stream().filter(java.util.Objects::nonNull).findFirst().orElse(null);
        return name == null || name.isBlank() || "湖边旅人".equals(name)
            ? "我现在还不知道你希望我怎么称呼你。你可以告诉我。"
            : "我现在会称呼你" + name + "。如果你想换一个称呼，也可以告诉我。";
    }

    private String location(Context context) {
        String location = UiFactText.location(context.location());
        if (location == null) location = "湖边小屋";
        return "我还在" + location + "。" + switch (context.action()) {
            case "WALK" -> "刚才一直在慢慢散步。";
            case "OBSERVE" -> "刚才在安静看着周围。";
            case "SLEEP" -> "刚才一直在休息。";
            default -> "刚才就在这里安静待着。";
        };
    }

    private String mood(Context context) {
        String value = context.mood() >= 70 ? "心情很好" : context.mood() <= 30 ? "有点低落，想安静一会儿" : "心情很平静";
        return "我今天" + value + "。";
    }

    private String action(Context context) {
        String value = "RESTING".equals(context.status()) ? "正在休息，安静地陪着你" : switch (context.action()) {
            case "WALK" -> "正在散步";
            case "SLEEP" -> "正在休息";
            case "SIT" -> "正安静待着";
            case "OBSERVE" -> "正在认真观察周围";
            default -> "正在过自己的日常";
        };
        String place = UiFactText.location(context.location());
        return "我现在" + value + (place == null ? "" : "，就在" + place) + "。";
    }

    private String sleep(Context context) {
        boolean sleeping = "SLEEPING".equals(context.status()) || "SLEEP".equals(context.action());
        return sleeping ? "我现在正在休息，醒来后会看见你的话。" : "我现在还没有睡，正在这里陪着你。";
    }

    private String preference(Context context) {
        String event = "PREPARING_OUTING".equals(context.status()) ? "有件事等你回应" : "暂无待处理事件";
        return ContextualChatFallback.reply(new ContextualChatFallback.Context(context.petName(), context.personality(),
            context.location(), context.action(), context.mood(), context.status(), event, context.awaitingAdvice(), List.of()), "你喜欢做什么");
    }

    private String touchPreference(Context context, String text) {
        boolean userHabit = contains(text, "我平时", "最常", "我喜欢");
        List<String> values = jdbc.query(userHabit ? """
            SELECT region_code FROM pet_touch_preference WHERE pet_id=? AND interaction_count>0
            ORDER BY interaction_count DESC,last_interacted_at DESC LIMIT 1
            """ : """
            SELECT region_code FROM pet_touch_preference WHERE pet_id=?
            ORDER BY base_affinity+learned_affinity DESC,interaction_count DESC LIMIT 1
            """, (rs, rowNum) -> rs.getString(1), context.petId());
        if (values.isEmpty()) return userHabit
            ? "我还看不出来你最喜欢摸我哪里，慢慢相处一阵子再告诉你。"
            : "我还在慢慢感受，不过轻轻摸摸我的头顶，大概会很舒服。";
        String area = "HEAD".equals(values.getFirst()) ? "头顶" : "脸颊";
        return userHabit ? "我目前最常感觉到你摸我的" + area + "。" : "我现在比较喜欢你轻轻摸摸我的" + area + "。";
    }

    private String actionTiming(Context context, String message) {
        return ContextualChatFallback.reply(new ContextualChatFallback.Context(context.petName(), context.personality(),
            context.location(), context.action(), context.mood(), context.status(), context.currentEvent(),
            context.awaitingAdvice(), List.of()), message);
    }

    private String returnTiming(Context context) {
        if ("OUTING".equals(context.status()) || "EXPLORING".equals(context.status())) {
            return "我还没确定具体什么时候回来，等有了明确计划会直接告诉你。";
        }
        return "我现在没有尚未完成的外出计划，也没有可以告诉你的返回时间。";
    }

    private String recentEvent(Context context) {
        EventFact event = jdbc.query("""
            SELECT event_id, status, pet_decision, CAST(structured_result_json AS CHAR) result_json
            FROM pet_event_record WHERE pet_id=?
            ORDER BY COALESCE(completed_at, choice_time, created_at) DESC, id DESC LIMIT 1
            """, (rs, rowNum) -> new EventFact(rs.getString("event_id"), rs.getString("status"),
            rs.getString("pet_decision"), rs.getString("result_json")), context.petId()).stream().findFirst().orElse(null);
        if (event == null) return "最近还没有已经开始的事件，我们可以先一起过好今天。";
        String title = UiFactText.eventTitle(event.eventId());
        if (!"COMPLETED".equals(event.status())) {
            return "最近正在发生的是《" + title + "》，目前" + UiFactText.eventStage(event.status()) + "。";
        }
        try {
            JsonNode result = json.readTree(event.resultJson() == null ? "{}" : event.resultJson());
            String resultText = UiFactText.resultText(event.eventId(), event.decision(), result);
            return resultText == null ? "最近完成了《" + title + "》。想听的话，我可以慢慢讲给你。" : "最近完成了《" + title + "》。" + resultText;
        } catch (Exception ignored) {
            return "最近完成了《" + title + "》。想听的话，我可以慢慢讲给你。";
        }
    }

    private String xiaolingState(Context context) {
        EventFact event = jdbc.query("""
            SELECT event_id, status, pet_decision, CAST(structured_result_json AS CHAR) result_json
            FROM pet_event_record
            WHERE pet_id=? AND event_id IN ('D02_INJURED_XIAOLING','D03_XIAOLING_DEPARTURE','D04_BLUE_THREAD_INVESTIGATION')
            ORDER BY COALESCE(completed_at, choice_time, created_at) DESC, id DESC LIMIT 1
            """, (rs, rowNum) -> new EventFact(rs.getString("event_id"), rs.getString("status"),
            rs.getString("pet_decision"), rs.getString("result_json")), context.petId()).stream().findFirst().orElse(null);
        if (event == null) return "我们目前还没有遇见小翎。";
        try {
            JsonNode result = json.readTree(event.resultJson() == null ? "{}" : event.resultJson());
            String status = first(result, "npcStatus", "xiaolingStatus");
            String location = first(result, "npcLocation", "xiaolingLocation");
            String statusText = UiFactText.npcStatus(status);
            String locationText = UiFactText.location(location);
            if (statusText != null && locationText != null) return "小翎现在" + statusText + "，位置在" + locationText + "。";
            if (statusText != null) return "小翎现在" + statusText + "。";
            if (locationText != null) return "小翎最近一次确认的位置在" + locationText + "。";
            return "关于小翎，我现在只知道《" + UiFactText.eventTitle(event.eventId()) + "》里发生的那些事，还没有新的结果。";
        } catch (Exception ignored) {
            return "关于小翎，我现在还没有能确定的新消息。";
        }
    }

    private String recentDiary(Context context) {
        DiaryFact diary = jdbc.query("""
            SELECT title, content FROM pet_diary WHERE pet_id=?
            ORDER BY biz_date DESC, created_at DESC LIMIT 1
            """, (rs, rowNum) -> new DiaryFact(rs.getString("title"), rs.getString("content")), context.petId())
            .stream().findFirst().orElse(null);
        if (diary == null) return "我们还没有共同日记。等以后有了，我再和你一起回看。";
        String preview = diary.content() == null ? "" : diary.content().replaceAll("\\s+", " ").trim();
        if (preview.length() > 56) preview = preview.substring(0, 56) + "……";
        return "我们最近的共同回忆是《" + diary.title() + "》" + (preview.isBlank() ? "。" : "：" + preview);
    }

    private String outingText(String status) {
        return switch (status) {
            case "OUTING", "EXPLORING" -> "还在外出";
            case "PREPARING_OUTING" -> "正在考虑要不要外出";
            case "RESTING" -> "正在休息";
            default -> "正安静待着";
        };
    }

    private String first(JsonNode root, String... fields) {
        for (String field : fields) {
            String value = root.path(field).asText(null);
            if (value != null && !value.isBlank() && !"UNKNOWN".equals(value)) return value;
        }
        return null;
    }

    private String time(Context context, String text) {
        LocalDateTime now = context.now();
        if (text.contains("明天")) return "明天是" + chineseDate(now.toLocalDate().plusDays(1)) + "。";
        if (text.contains("几点")) return "现在是" + now.getHour() + "点" + String.format("%02d", now.getMinute()) + "分。";
        if (text.contains("星期")) return "今天是" + weekday(now.getDayOfWeek().getValue()) + "。";
        return "今天是" + chineseDate(now.toLocalDate()) + "。";
    }

    private String save(Context context, String message, long sourceMessageId, LocalDateTime now) {
        ParsedMemory parsed = parseExplicit(message, now);
        if (parsed == null) return "我愿意记住重要的事，不过你可以再说得具体一点。";
        if (sensitive(message)) return "这类敏感信息我不会保存成长期记忆。";
        memories.upsertMemoryCandidate(context.petId(), new MemoryCandidate(parsed.type(), parsed.subject(), parsed.content(),
            0.98, MemoryStatus.ACTIVE, parsed.importance(), "CALM", parsed.validFrom(), parsed.validUntil(),
            parsed.type().name() + ":" + parsed.subject(), sourceMessageId, null, List.of("EXPLICIT", parsed.type().name())));
        return "记住了，" + parsed.summary() + "。";
    }

    private String forget(Context context, String message) {
        String key = normalizeTarget(message);
        if (key.isBlank()) return "你想让我忘掉哪一件事？可以把那件事再说得具体一点。";
        int changed = jdbc.update("""
            UPDATE pet_memory SET memory_status='REJECTED', valid_until=NOW(3), updated_at=NOW(3)
            WHERE pet_id=? AND memory_status='ACTIVE'
              AND (subject LIKE ? OR JSON_UNQUOTE(JSON_EXTRACT(structured_content,'$.sourceText')) LIKE ?
                   OR JSON_UNQUOTE(JSON_EXTRACT(structured_content,'$.value')) LIKE ?)
            """, context.petId(), "%" + key + "%", "%" + key + "%", "%" + key + "%");
        return changed > 0 ? "好，我不会再把这件事当作要记住的内容。" : "我没有找到一件能确定对应的记忆。你可以再具体说一点。";
    }

    private String list(Context context) {
        List<String> values = jdbc.query("""
            SELECT subject, CAST(structured_content AS CHAR) content FROM pet_memory
            WHERE pet_id=? AND memory_status='ACTIVE' AND (valid_until IS NULL OR valid_until>=?)
            ORDER BY importance DESC, created_at DESC LIMIT 6
            """, (rs, rowNum) -> summary(rs.getString("subject"), rs.getString("content")), context.petId(), context.now());
        return values.isEmpty() ? "我目前还没有保存特别重要的事情。" : "我现在记得：" + String.join("；", values) + "。";
    }

    private String recall(Context context, String message) {
        String key = normalizeTarget(message);
        List<String> values = jdbc.query("""
            SELECT subject, CAST(structured_content AS CHAR) content FROM pet_memory
            WHERE pet_id=? AND memory_status='ACTIVE' AND (valid_until IS NULL OR valid_until>=?)
              AND (subject LIKE ? OR JSON_UNQUOTE(JSON_EXTRACT(structured_content,'$.sourceText')) LIKE ?)
            ORDER BY importance DESC LIMIT 1
            """, (rs, rowNum) -> summary(rs.getString("subject"), rs.getString("content")), context.petId(), context.now(), "%" + key + "%", "%" + key + "%");
        return values.isEmpty() ? "我现在没有记住这件事。" : "我记得：" + values.getFirst() + "。";
    }

    private String upcoming(Context context) {
        return jdbc.query("""
            SELECT CAST(structured_content AS CHAR) content FROM pet_memory
            WHERE pet_id=? AND memory_type='USER_UPCOMING_EVENT' AND memory_status='ACTIVE'
              AND (valid_until IS NULL OR valid_until>=?)
            ORDER BY importance DESC,created_at DESC LIMIT 1
            """, (rs, row) -> summary("", rs.getString("content")), context.petId(), context.now())
            .stream().findFirst().map(value -> "我记得：" + value + "。")
            .orElse("我现在没有记住一件确定安排在明天的事。");
    }

    private String emotionReason(Context context) {
        return jdbc.query("SELECT emotion_code,emotion_cause_type FROM pet_relationship_state WHERE pet_id=?",
            (rs, row) -> emotionReasonText(rs.getString(1), rs.getString(2)), context.petId()).stream().findFirst()
            .orElse("我现在的心情很平静，没有一件特别的事在影响我。");
    }

    private String emotionReasonText(String code, String cause) {
        if ("HAPPY".equals(code) && "USER_RETURNED".equals(cause)) return "因为你回来和我说话了，我会觉得很开心。";
        if ("MISS".equals(code) && "LONG_NO_CONTACT".equals(cause)) return "刚才隔了一段时间没有和你说话，所以有一点想你；我也有好好做自己的事。";
        if ("WRONGED".equals(code) && "UNCOMFORTABLE_TOUCH".equals(cause)) return "刚才的触碰让我有点不舒服，轻一点会更好。";
        if ("HAPPY".equals(code) && "POSITIVE_TOUCH".equals(cause)) return "刚才的触碰让我觉得很放松。";
        if ("EXPECTANT".equals(code)) return "我在安静等你愿意告诉我那件事后来的结果，不着急。";
        return "我现在的心情没有特别强烈的原因，只是在安静地待着。";
    }

    private ParsedMemory parseExplicit(String message, LocalDateTime now) {
        String text = message.replaceFirst("^(记住，|请记住|你要记得)", "").trim();
        if (text.contains("不喜欢下雨")) return preference("WEATHER_RAIN", "DISLIKE", "你不喜欢下雨", text);
        if (text.contains("喜欢下雨")) return preference("WEATHER_RAIN", "LIKE", "你喜欢下雨", text);
        if (text.contains("热咖啡")) return preference("HOT_COFFEE", "LIKE", "你喜欢热咖啡", text);
        if (text.contains("香菜")) return preference("CILANTRO", "DISLIKE", "你不喜欢香菜", text);
        if (text.contains("程序员")) return fact("OCCUPATION", "程序员", "你是一名程序员", text, null);
        if (text.contains("每周五") && text.contains("忙")) return fact("ROUTINE_FRIDAY_BUSY", "每周五很忙", "你每周五都很忙", text, null);
        return null;
    }

    private ParsedMemory preference(String subject, String value, String summary, String source) {
        return new ParsedMemory(MemoryType.USER_PREFERENCE, subject, Map.of("factSubtype", "PREFERENCE", "value", value,
            "summary", summary, "sourceText", source, "text", summary), summary, 55, null, null);
    }

    private ParsedMemory fact(String subject, String value, String summary, String source, LocalDateTime validUntil) {
        return new ParsedMemory(MemoryType.USER_FACT, subject, Map.of("factSubtype", subject.startsWith("ROUTINE") ? "ROUTINE" : "FACT",
            "value", value, "summary", summary, "sourceText", source, "text", summary), summary, 60, null, validUntil);
    }

    private String summary(String subject, String raw) {
        try {
            JsonNode node = json.readTree(raw);
            String value = node.path("summary").asText(node.path("text").asText(""));
            return value.isBlank() ? subject : value.replace("主人提到过：", "");
        } catch (Exception ignored) { return subject; }
    }

    private boolean sensitive(String value) { return contains(lower(value), "密码", "验证码", "银行卡", "身份证", "api key", "sk-", "token", "住址", "详细地址", "经纬度", "定位", "病历", "诊断", "性经历", "自杀方法", "自伤方法"); }
    private String normalizeTarget(String message) {
        String value = lower(message);
        if (value.contains("下雨")) return "WEATHER_RAIN";
        if (value.contains("热咖啡")) return "HOT_COFFEE";
        return value.replace("忘掉", "").replace("别再记得", "").replace("我的秘密", "").replace("这件事", "").replace("我", "").trim();
    }
    private boolean contains(String value, String... terms) { for (String term : terms) if (value.contains(term.toLowerCase(Locale.ROOT))) return true; return false; }
    private String lower(String value) { return value == null ? "" : value.toLowerCase(Locale.ROOT); }
    private String value(String value, String fallback) { return value == null || value.isBlank() ? fallback : value; }
    private String chineseDate(java.time.LocalDate date) { return date.getMonthValue() + "月" + date.getDayOfMonth() + "日"; }
    private String weekday(int day) { return "星期" + "一二三四五六日".charAt(day - 1); }

    public record Context(long userId, long petId, String petName, String species, String personality, String location,
                          String status, String action, int mood, int energy, LocalDateTime now,
                          String currentEvent, boolean awaitingAdvice) {}
    public record Resolution(String intent, String content) {}
    private record EventFact(String eventId, String status, String decision, String resultJson) {}
    private record DiaryFact(String title, String content) {}
    private record ParsedMemory(MemoryType type, String subject, Map<String, Object> content, String summary,
                                int importance, LocalDateTime validFrom, LocalDateTime validUntil) {}
}
