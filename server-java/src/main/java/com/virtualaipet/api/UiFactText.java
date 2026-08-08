package com.virtualaipet.api;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Converts persisted world facts into presentation copy without inventing new facts. */
public final class UiFactText {
    private static final Pattern INTERNAL_CODE = Pattern.compile("\\b[A-Z][A-Z0-9_]{2,}\\b");
    private UiFactText() {}

    public static String eventStage(String status) {
        return switch (value(status)) {
            case "PENDING" -> "等待开始";
            case "WAITING_USER_CHOICE" -> "等待你的建议";
            case "EXECUTING" -> "宠物正在行动";
            case "COMPLETED" -> "这段经历已完成";
            case "SKIPPED" -> "这段经历已跳过";
            default -> "状态由服务端持续记录";
        };
    }

    public static String eventTitle(String eventId) {
        return switch (value(eventId)) {
            case "D01_FOREST_BLUE_LIGHT" -> "门外的蓝色微光";
            case "D02_INJURED_XIAOLING" -> "受伤的小翎";
            case "D03_XIAOLING_DEPARTURE" -> "小翎要走了";
            case "D04_BLUE_THREAD_INVESTIGATION" -> "林边的淡蓝线索";
            case "D05_MISUNDERSTANDING" -> "没有说出口的话";
            case "D06_WIND_CHIME_LAKE" -> "风铃湖的薄雾";
            case "D07_SAFE_RETURN" -> "回到灯火里";
            default -> "今天的经历";
        };
    }

    public static String location(String code) {
        return switch (value(code)) {
            case "LAKE_HOUSE" -> "湖边小屋";
            case "LAKE_HOUSE_OUTSIDE" -> "湖边小屋外";
            case "MIST_FOREST", "FOREST" -> "薄雾树林";
            case "MIST_FOREST_EDGE", "FOREST_EDGE" -> "薄雾树林边缘";
            case "MIST_FOREST_INNER_PATH" -> "薄雾树林深处的小路";
            case "FOREST_EDGE_BRANCH_CLUSTER" -> "林边枝叶聚集处";
            case "WIND_CHIME_LAKE" -> "风铃湖";
            case "OLD_MARKET" -> "旧集市";
            case "UNKNOWN", "" -> null;
            default -> null;
        };
    }

    public static String decision(String code) {
        return switch (value(code)) {
            case "ENCOURAGE" -> "跟着好奇心向前";
            case "ACCOMPANY_TO_FOREST" -> "陪小翎回到树林";
            case "OFFER_NEARBY_HOME" -> "让小翎留在小屋附近";
            case "WAIT_MORE" -> "再观察一段时间";
            case "FOLLOW_YOUR_JUDGMENT" -> "按自己的判断决定";
            case "FOLLOW_THE_TRACE" -> "顺着线索继续寻找";
            case "OBSERVE_AND_MARK" -> "在旁边观察并记录";
            case "LEAVE_UNTOUCHED" -> "不打扰现场，保持原样";
            case "BE_CAREFUL", "CAREFUL_OBSERVE" -> "小心地靠近观察";
            case "STAY_CLOSE", "STAY_HOME" -> "先留在小屋附近";
            case "DEEP_EXPLORE" -> "继续向树林深处探索";
            case "RESCUE_HOME" -> "把小翎带回小屋照顾";
            case "HELP_AT_FOREST" -> "留在林边帮助小翎";
            case "OBSERVE_FROM_DISTANCE" -> "保持距离继续观察";
            case "STAY_NEAR_LAKE_HOUSE" -> "留在湖边小屋附近";
            case "RETURN_TO_FOREST" -> "回到树林生活";
            case "CONTINUE_RECOVERY" -> "继续安心恢复";
            case "FOLLOW_TRACE_CAREFULLY" -> "小心跟随线索";
            case "DOCUMENT_WITHOUT_TOUCHING" -> "不触碰并记录现场";
            case "PRESERVE_SITE_AND_RETURN" -> "保留现场后返回";
            case "FOUND_FIBER_CLUSTER" -> "找到一处淡蓝细线聚集点";
            case "DOCUMENTED_CLUE_SITE" -> "记录了线索现场";
            case "LEFT_SITE_UNDISTURBED" -> "没有扰动现场";
            case "" -> null;
            default -> null;
        };
    }

    /**
     * Database codes are intentionally useful to rules, but must never become
     * product copy.  This is the single presentation boundary for memories
     * which are backed by those codes.
     */
    public static String memoryText(String memoryType, String subject, Map<String, Object> content) {
        return memoryTextOrNull(memoryType, subject, content).orElse("");
    }

    /**
     * Presentation boundary for the remembered-things product. An internal
     * row without a truthful natural-language rendering stays out of the
     * user-facing list instead of looking like a real memory.
     */
    public static Optional<String> memoryTextOrNull(String memoryType, String subject, Map<String, Object> content) {
        String userEdited = text(content, "displayText");
        if (userEdited != null && !userEdited.isBlank()) {
            return safeNaturalText(userEdited);
        }
        String type = value(memoryType);
        String code = text(content, "adviceType");
        if ("PET_ADVICE".equals(type) && code != null) return Optional.of(adviceMemory(code, text(content, "sourceText")));
        if ("USER_FACT".equals(type)) return safeNaturalText(userFact(subject, text(content, "value"), text(content, "summary")));
        if ("USER_CURRENT_STATE".equals(type)) return currentState(subject, text(content, "sourceText"), text(content, "summary"));
        if ("USER_PREFERENCE".equals(type)) {
            String preference = text(content, "preference");
            if ("GENERAL".equals(value(preference))) return generalPreference(text(content, "sourceText"));
            return safeNaturalText(userPreference(preference, text(content, "value"), text(content, "summary")));
        }
        if ("INTERACTION_HABIT".equals(type)) return safeNaturalText(first(content, "summary", "text"));
        if ("PET_PREFERENCE".equals(type)) return safeNaturalText(first(content, "summary", "text"));
        if ("SHARED_IMPORTANT_EVENT".equals(type)) return sharedImportantEvent(subject, content);
        if ("RELATIONSHIP".equals(type) || "RELATIONSHIP_MEMORY".equals(type) || "PROMISE".equals(type)) {
            return safeNaturalText(first(content, "summary", "text", "sourceText"));
        }
        return Optional.empty();
    }

    private static Optional<String> sharedImportantEvent(String subject, Map<String, Object> content) {
        if ("ADOPTION".equals(value(subject))) {
            String name = text(content, "petName");
            if (name == null || name.isBlank()) name = adoptionName(text(content, "text"));
            return name == null || name.isBlank()
                ? Optional.empty()
                : Optional.of("你为我取了名字“" + name.trim() + "”。");
        }
        return safeNaturalText(first(content, "summary", "text", "sourceText"));
    }

    private static String adoptionName(String raw) {
        if (raw == null) return null;
        Matcher matcher = Pattern.compile("(?:主人|你)为我取了名字[：:]?\\s*([^。！!？?]+)").matcher(raw.trim());
        return matcher.find() ? matcher.group(1).trim() : null;
    }

    private static Optional<String> currentState(String subject, String sourceText, String fallback) {
        return switch (value(subject)) {
            case "TIRED" -> Optional.of("你最近有些累，我会记得让你慢一点。");
            case "NERVOUS" -> Optional.of("你最近有些紧张，我会陪你慢慢把心放稳。");
            default -> safeNaturalText(sourceText == null ? fallback : sourceText);
        };
    }

    private static Optional<String> generalPreference(String sourceText) {
        if (sourceText == null || sourceText.isBlank()) return Optional.empty();
        String source = sourceText.trim();
        if (source.contains("不喜欢我")) return Optional.of("你曾问过我是不是不喜欢你。");
        if (source.contains("喜欢")) return Optional.of("你提到过自己的一点喜好。");
        return Optional.empty();
    }

    private static Optional<String> safeNaturalText(String raw) {
        if (raw == null || raw.isBlank()) return Optional.empty();
        String visible = visibleText(raw, "").trim();
        if (visible.isBlank() || INTERNAL_CODE.matcher(visible).find()) return Optional.empty();
        return Optional.of(visible);
    }

    public static String adviceMemory(String code, String sourceText) {
        return switch (value(code)) {
            case "ENCOURAGE" -> "你曾鼓励我继续试试看。";
            case "ACCOMPANY_TO_FOREST", "RETURN_TO_FOREST" -> "你曾建议我陪小翎回到树林。";
            case "OFFER_NEARBY_HOME", "STAY_NEAR_LAKE_HOUSE" -> "你曾建议我让小翎留在小屋附近。";
            case "WAIT_MORE", "CONTINUE_RECOVERY" -> "你曾建议我再耐心观察一会儿。";
            case "FOLLOW_THE_TRACE", "FOLLOW_TRACE_CAREFULLY" -> "你曾建议我小心跟着线索看看。";
            case "OBSERVE_AND_MARK", "DOCUMENT_WITHOUT_TOUCHING" -> "你曾建议我只观察并记录现场。";
            case "LEAVE_UNTOUCHED", "PRESERVE_SITE_AND_RETURN" -> "你曾提醒我不要打扰现场。";
            case "FOLLOW_YOUR_JUDGMENT" -> "你曾把决定交给我自己判断。";
            case "TAKE_HOME", "RESCUE_HOME" -> "你决定把我带回家。";
            case "KEEP" -> "你决定让我留在身边。";
            case "LEAVE" -> "你决定先保持距离。";
            default -> sourceText == null || sourceText.isBlank()
                ? "你曾认真给过我建议。"
                : "你曾对我说：\"" + sourceText.trim() + "\"。";
        };
    }

    public static String userFact(String subject, String factValue, String fallback) {
        return switch (value(subject)) {
            case "OCCUPATION" -> "你是一名程序员。";
            case "PROJECT_ADVERTISING" -> "你最近在做广告项目。";
            case "ROUTINE_FRIDAY_BUSY" -> "你通常每周五比较忙。";
            case "ROUTINE_SLEEP_23" -> "你一般晚上十一点睡觉。";
            case "UNCERTAIN_PLAN" -> "你提过一个还在考虑的计划。";
            default -> visibleText(factValue == null ? fallback : factValue, "它记住了关于你的一件事。");
        };
    }

    public static String userPreference(String preference, String choice, String fallback) {
        String subject = switch (value(preference)) {
            case "WEATHER_RAIN" -> "雨天";
            case "HOT_COFFEE" -> "热咖啡";
            case "CILANTRO" -> "香菜";
            default -> null;
        };
        if (subject == null) return visibleText(fallback, "它记住了你的一点偏好。");
        return "DISLIKE".equals(value(choice)) ? "你不太喜欢" + subject + "。" : "你喜欢" + subject + "。";
    }

    /** Sanitizes historical copy written before the presentation contract existed. */
    public static String visibleText(String raw, String fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        String trimmed = raw.trim();
        if (trimmed.matches("你建议我[：:]?\\s*[A-Z_]+")) {
            String code = trimmed.substring(Math.max(trimmed.lastIndexOf('：'), trimmed.lastIndexOf(':')) + 1).trim();
            if (code.equals(trimmed)) code = trimmed.replaceFirst("^你建议我", "").trim();
            return adviceMemory(code, null);
        }
        if ("用户程序员".equals(trimmed)) return "你是一名程序员。";
        Matcher matcher = INTERNAL_CODE.matcher(trimmed);
        StringBuffer output = new StringBuffer();
        while (matcher.find()) {
            String replacement = knownCodeText(matcher.group());
            matcher.appendReplacement(output, Matcher.quoteReplacement(replacement == null ? matcher.group() : replacement));
        }
        matcher.appendTail(output);
        return output.toString().replace("主人提到过：", "你提到过：");
    }

    private static String knownCodeText(String code) {
        String decision = decision(code);
        if (decision != null) return decision;
        String fact = fact(code);
        if (fact != null) return fact;
        String location = location(code);
        if (location != null) return location;
        String status = npcStatus(code);
        if (status != null) return status;
        String outcome = outcome(code);
        if (outcome != null) return outcome;
        return switch (code) {
            case "PET_ADVICE" -> "你的建议";
            case "USER_PROFILE" -> "关于你的资料";
            case "USER_FACT" -> "关于你的一件事";
            case "PET_EXPERIENCE" -> "一段共同经历";
            case "INTERACTION_HABIT" -> "它形成的互动习惯";
            case "USER_PREFERENCE" -> "你的一点偏好";
            default -> null;
        };
    }

    private static String first(Map<String, Object> content, String... keys) {
        for (String key : keys) {
            String value = text(content, key);
            if (value != null) return value;
        }
        return null;
    }

    private static String text(Map<String, Object> content, String key) {
        if (content == null) return null;
        Object value = content.get(key);
        return value == null ? null : String.valueOf(value);
    }

    public static String npcStatus(String code) {
        return switch (value(code)) {
            case "RECOVERING_AT_HOME" -> "正在湖边小屋休息恢复";
            case "HELPING_AT_FOREST" -> "留在林边接受帮助";
            case "DISCOVERED_INJURED" -> "被发现时翅膀受伤";
            case "STAYING_NEAR_HOME" -> "选择留在小屋附近";
            case "RETURNED_TO_FOREST" -> "已经回到树林";
            case "CONTINUING_RECOVERY" -> "正在继续恢复";
            case "UNKNOWN", "" -> null;
            default -> null;
        };
    }

    public static String outcome(String code) {
        return switch (value(code)) {
            case "SUCCEEDED", "SUCCESS" -> "事情有了好结果";
            case "FAILED", "FAILURE" -> "结果没有达到预期";
            case "PENDING" -> "结果还未确定";
            case "" -> null;
            default -> null;
        };
    }

    public static String resultText(String eventId, String decision, JsonNode result) {
        String explicit = text(result, "resultText");
        if (explicit != null) return explicit;
        String finalResult = text(result, "finalResult");
        return switch (value(eventId)) {
            case "D01_FOREST_BLUE_LIGHT" -> "CAREFUL_OBSERVE".equals(decision)
                ? "我平安到了薄雾树林边缘，看见了小脚印和一道淡蓝微光，随后回到了家。"
                : "DEEP_EXPLORE".equals(decision)
                    ? "我从薄雾树林深处平安回来，并带回了一根蓝色羽毛。" : null;
            case "D02_INJURED_XIAOLING" -> switch (value(decision)) {
                case "RESCUE_HOME" -> "小翎被带回湖边小屋安静休息。";
                case "HELP_AT_FOREST" -> "它在林边留下食物和水，并陪小翎慢慢放松。";
                case "OBSERVE_FROM_DISTANCE" -> "它没有触碰小翎，保持距离确认了小翎的情况。";
                default -> null;
            };
            case "D03_XIAOLING_DEPARTURE" -> decision(decision) == null ? null : "小翎做出了自己的选择，宠物尊重了它的节奏。";
            case "D04_BLUE_THREAD_INVESTIGATION" -> decision(finalResult == null ? decision : finalResult) == null
                ? null : "它记录了能确认的淡蓝线索，并把未知部分保留在原处。";
            default -> null;
        };
    }

    public static List<String> confirmedFacts(JsonNode result) {
        if (result == null || result.isMissingNode() || result.isNull()) return List.of();
        Set<String> values = new LinkedHashSet<>();
        JsonNode facts = result.path("facts");
        if (facts.isArray()) {
            for (JsonNode node : facts) {
                String code = node.isTextual() ? node.asText() : node.path("factCode").asText();
                String label = fact(code);
                if (label != null) values.add(label);
            }
        }
        if (result.path("blueClueObserved").asBoolean(false)) values.add("观察到淡蓝色线索");
        if (result.path("physicalFiberConfirmed").asBoolean(false)) values.add("确认淡蓝细线是可观察的实体");
        if (result.path("reflectiveUnderLight").asBoolean(false)) values.add("淡蓝细线在光下会反光");
        if (result.path("smallFootprintsObserved").asBoolean(false)) values.add("现场观察到小脚印");
        if (result.has("clueMoved") && !result.path("clueMoved").asBoolean(true)) values.add("线索保持在原处");
        return new ArrayList<>(values);
    }

    public static String fact(String code) {
        return switch (value(code)) {
            case "VISITED_FOREST_EDGE" -> "到过薄雾树林边缘";
            case "VISITED_FOREST_INNER_PATH" -> "走过薄雾树林深处的小路";
            case "FOUND_SMALL_FOOTPRINTS" -> "发现了小脚印";
            case "SAW_FAINT_BLUE_LIGHT" -> "看见一道淡蓝微光";
            case "RETURNED_SAFELY" -> "已经平安返回";
            case "FOUND_BLUE_FEATHER" -> "发现了一根蓝色羽毛";
            case "HEARD_WING_SOUND" -> "听见像翅膀扇动的声音";
            case "RETURNED_TIRED" -> "回来时有些疲惫";
            case "DISCOVERED_XIAOLING" -> "认识了叫小翎的小鸟";
            case "XIAOLING_WING_INJURED" -> "确认小翎的一边翅膀看起来受伤";
            case "XIAOLING_ACCEPTED_HELP" -> "小翎愿意接受帮助";
            case "XIAOLING_BROUGHT_HOME" -> "小翎被带回湖边小屋";
            case "XIAOLING_RESTING_AT_HOME" -> "小翎正在小屋安静休息";
            case "LEFT_FOOD_AND_WATER" -> "在林边留下了食物和水";
            case "WATCHED_FROM_NEARBY" -> "在附近安静陪伴";
            case "XIAOLING_LESS_AFRAID" -> "小翎没有之前那么害怕";
            case "OBSERVED_FROM_DISTANCE" -> "保持距离进行了观察";
            case "DID_NOT_TOUCH_XIAOLING" -> "没有触碰受伤的小翎";
            case "XIAOLING_STILL_AT_FOREST" -> "小翎仍留在树林边缘";
            default -> null;
        };
    }

    private static String text(JsonNode node, String field) {
        if (node == null) return null;
        String value = node.path(field).asText(null);
        return value == null || value.isBlank() ? null : value;
    }

    private static String value(String value) {
        return value == null ? "" : value.trim();
    }
}
