package com.virtualaipet.service;

import com.virtualaipet.memory.MemoryCandidate;
import com.virtualaipet.memory.MemoryStatus;
import com.virtualaipet.memory.MemoryType;
import com.virtualaipet.outing.OutingAdviceType;
import com.virtualaipet.api.UiFactText;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public final class ChatMemoryExtractor {
    private static final Pattern EXPLICIT_DATE =
        Pattern.compile("(20\\d{2})年(\\d{1,2})月(\\d{1,2})日");

    public List<MemoryCandidate> extract(String message, ZoneId zoneId, LocalDateTime now, Long sourceMessageId) {
        String text = message == null ? "" : message.trim();
        if (text.isBlank()) return List.of();
        if (sensitive(text)) return List.of();

        List<MemoryCandidate> candidates = new ArrayList<>();
        addUpcomingEvent(candidates, text, now, sourceMessageId);
        addCurrentState(candidates, text, now, sourceMessageId);
        addPreference(candidates, text, sourceMessageId);
        addGoal(candidates, text, now, sourceMessageId);
        addStableFact(candidates, text, now, sourceMessageId);
        addUncertainCandidate(candidates, text, now, sourceMessageId);
        return candidates;
    }

    public Optional<MemoryCandidate> extractOutingAdvice(String message, LocalDateTime now, Long sourceMessageId,
                                                         long eventRecordId, String eventId,
                                                         LocalDateTime validUntil) {
        String text = message == null ? "" : message.trim();
        if (text.isBlank()) return Optional.empty();
        OutingAdviceType adviceType = outingAdviceType(text);
        if (adviceType == OutingAdviceType.UNKNOWN) return Optional.empty();

        Map<String, Object> content = baseContent(text);
        content.put("targetEventRecordId", eventRecordId);
        content.put("targetEventId", eventId);
        content.put("adviceType", adviceType.name());
        content.put("strength", adviceType == OutingAdviceType.FOLLOW_YOUR_JUDGMENT ? 0.72 : 0.9);
        return Optional.of(new MemoryCandidate(MemoryType.PET_ADVICE, "FOREST_OUTING_ADVICE", content,
            0.96, MemoryStatus.ACTIVE, 75, "STEADY", now, validUntil,
            "PET_ADVICE:" + eventId + ":" + eventRecordId, sourceMessageId, eventRecordId,
            List.of("CHAT", "PET_ADVICE", eventId, adviceType.name())));
    }

    public List<MemoryCandidate> extract(String message) {
        return extract(message, ZoneId.of("Asia/Shanghai"),
            LocalDateTime.of(2026, 7, 11, 10, 0), null);
    }

    private void addUpcomingEvent(List<MemoryCandidate> candidates, String text, LocalDateTime now, Long sourceMessageId) {
        EventKind kind = eventKind(text);
        if (kind == null) return;
        LocalDate eventDate = parseDate(text, now.toLocalDate());
        if (eventDate == null) return;

        boolean uncertain = uncertain(text);
        Map<String, Object> content = baseContent(text);
        content.put("eventType", kind.eventType());
        content.put("title", kind.title());
        content.put("eventDate", eventDate.toString());
        content.put("eventStatus", "UPCOMING");
        if (nervous(text)) content.put("emotion", "NERVOUS");
        candidates.add(new MemoryCandidate(MemoryType.USER_UPCOMING_EVENT, kind.eventType(), content,
            uncertain ? 0.55 : 0.95, uncertain ? MemoryStatus.CANDIDATE : MemoryStatus.ACTIVE,
            kind.importance(), nervous(text) ? "NERVOUS" : "CALM",
            eventDate.atStartOfDay(), eventDate.plusDays(1).atTime(LocalTime.MAX),
            "USER_UPCOMING_EVENT:" + kind.eventType() + ":" + eventDate, sourceMessageId,
            null,
            List.of("CHAT", "USER_UPCOMING_EVENT", kind.eventType())));

        // An upcoming event and a future conversation are not the same fact.
        // Keep the latter as a bounded OPEN_TOPIC so its lifecycle can be
        // independently followed up, dismissed, or expired.
        Map<String, Object> topic = new LinkedHashMap<>(content);
        LocalDateTime followUpStart = eventDate.atTime(18, 0);
        LocalDateTime followUpEnd = eventDate.plusDays(2).atTime(21, 0);
        topic.put("topicType", kind.eventType());
        topic.put("topicKey", "USER_EVENT:" + kind.eventType() + ":" + eventDate);
        topic.put("summary", "你提到过" + kind.title() + "，等你愿意时可以告诉我结果。");
        topic.put("dueAt", eventDate.toString());
        topic.put("followUpWindowStart", followUpStart.toString());
        topic.put("followUpWindowEnd", followUpEnd.toString());
        topic.put("status", "PENDING");
        topic.put("followUpCount", 0);
        topic.put("delayCount", 0);
        candidates.add(new MemoryCandidate(MemoryType.OPEN_TOPIC, kind.eventType(), topic,
            0.9, MemoryStatus.ACTIVE, kind.importance(), "CALM", now, followUpEnd,
            "OPEN_TOPIC:" + kind.eventType() + ":" + eventDate, sourceMessageId, null,
            List.of("CHAT", "OPEN_TOPIC", kind.eventType())));
    }

    private void addCurrentState(List<MemoryCandidate> candidates, String text, LocalDateTime now, Long sourceMessageId) {
        if (!containsAny(text, "最近很累", "今天心情不好", "很累", "压力", "焦虑", "难过", "紧张")) return;
        Map<String, Object> content = baseContent(text);
        String subject = containsAny(text, "累", "压力") ? "TIRED" : "NERVOUS";
        content.put("state", subject);
        int days = containsAny(text, "今天", "现在") ? 2 : containsAny(text, "这两天") ? 3 : containsAny(text, "最近") ? 14 : 2;
        content.put("factSubtype", "CURRENT_STATE");
        candidates.add(new MemoryCandidate(MemoryType.USER_CURRENT_STATE, subject, content,
            0.86, MemoryStatus.ACTIVE, 64, subject.equals("TIRED") ? "TIRED" : "NERVOUS",
            now, now.plusDays(days), "USER_CURRENT_STATE:" + subject, sourceMessageId,
            null,
            List.of("CHAT", "USER_CURRENT_STATE", subject)));
    }

    private void addPreference(List<MemoryCandidate> candidates, String text, Long sourceMessageId) {
        if (interactionBoundary(text)) {
            Map<String, Object> content = baseContent(text);
            String value = containsAny(text, "建议") ? "LESS_ADVICE" : "NO_PERSISTENT_QUESTIONING";
            content.put("factSubtype", "INTERACTION_BOUNDARY");
            content.put("preference", "INTERACTION_BOUNDARY");
            content.put("value", value);
            content.put("summary", "你希望我少追问、尊重你不想继续谈的话题。");
            candidates.add(new MemoryCandidate(MemoryType.USER_PREFERENCE, "INTERACTION_BOUNDARY", content,
                0.95, MemoryStatus.ACTIVE, 78, "CALM", null, null,
                "USER_PREFERENCE:INTERACTION_BOUNDARY", sourceMessageId, null,
                List.of("CHAT", "USER_BOUNDARY", "INTERACTION_PREFERENCE")));
            return;
        }
        if (!containsAny(text, "喜欢", "不喜欢", "讨厌", "最爱", "以后都不喝咖啡", "再也不喝咖啡")) return;
        String subject = containsAny(text, "下雨", "雨") ? "WEATHER_RAIN" : containsAny(text, "热咖啡") ? "HOT_COFFEE"
            : containsAny(text, "香菜") ? "CILANTRO" : "GENERAL";
        Map<String, Object> content = baseContent(text);
        String value = containsAny(text, "不喜欢", "不吃", "讨厌", "以后都不喝", "再也不喝") ? "DISLIKE" : "LIKE";
        content.put("factSubtype", "PREFERENCE");
        content.put("preference", subject);
        content.put("value", value);
        content.put("summary", UiFactText.userPreference(subject, value, null));
        candidates.add(new MemoryCandidate(MemoryType.USER_PREFERENCE, subject, content,
            uncertain(text) ? 0.55 : 0.88, uncertain(text) ? MemoryStatus.CANDIDATE : MemoryStatus.ACTIVE,
            58, "CALM", null, null, "USER_PREFERENCE:" + subject, sourceMessageId,
            null,
            List.of("CHAT", "USER_PREFERENCE", subject)));
    }

    private void addStableFact(List<MemoryCandidate> candidates, String text, LocalDateTime now, Long sourceMessageId) {
        String subject = null;
        String value = null;
        String subtype = "FACT";
        if (containsAny(text, "我是程序员", "一名程序员")) { subject = "OCCUPATION"; value = "程序员"; }
        else if (containsAny(text, "广告项目")) { subject = "PROJECT_ADVERTISING"; value = "在做广告项目"; }
        else if (containsAny(text, "每周五") && containsAny(text, "忙")) { subject = "ROUTINE_FRIDAY_BUSY"; value = "每周五很忙"; subtype = "ROUTINE"; }
        else if (containsAny(text, "晚上十一点睡")) { subject = "ROUTINE_SLEEP_23"; value = "一般晚上十一点睡觉"; subtype = "ROUTINE"; }
        if (subject == null) return;
        Map<String, Object> content = baseContent(text);
        content.put("factSubtype", subtype);
        content.put("value", value);
        content.put("summary", UiFactText.userFact(subject, value, null));
        candidates.add(new MemoryCandidate(MemoryType.USER_FACT, subject, content, 0.95, MemoryStatus.ACTIVE,
            60, "CALM", now, null, "USER_FACT:" + subject, sourceMessageId, null,
            List.of("CHAT", "USER_FACT", subtype)));
    }

    private void addGoal(List<MemoryCandidate> candidates, String text, LocalDateTime now, Long sourceMessageId) {
        if (!containsAny(text, "我的目标是", "我想完成", "我希望")
            || !containsAny(text, "完成", "做完", "上线", "通过")) return;
        Map<String, Object> content = baseContent(text);
        content.put("factSubtype", "GOAL");
        content.put("value", text);
        content.put("summary", "你的目标是：" + text.replaceFirst("^(我的目标是|我想|我希望)", ""));
        candidates.add(new MemoryCandidate(MemoryType.USER_FACT, "USER_GOAL", content,
            uncertain(text) ? 0.6 : 0.9, uncertain(text) ? MemoryStatus.CANDIDATE : MemoryStatus.ACTIVE,
            72, "HOPEFUL", now, null, "USER_GOAL:CURRENT", sourceMessageId, null,
            List.of("CHAT", "USER_GOAL", "GOAL")));
    }

    private void addUncertainCandidate(List<MemoryCandidate> candidates, String text, LocalDateTime now, Long sourceMessageId) {
        if (!uncertain(text) || candidates.stream().anyMatch(candidate -> candidate.status() == MemoryStatus.CANDIDATE)) {
            return;
        }
        Map<String, Object> content = baseContent(text);
        content.put("state", "UNCERTAIN_PLAN");
        candidates.add(new MemoryCandidate(MemoryType.USER_FACT, "UNCERTAIN_PLAN", content,
            0.45, MemoryStatus.CANDIDATE, 45, "CALM", now, now.plusDays(7),
            "USER_FACT:UNCERTAIN_PLAN", sourceMessageId,
            null,
            List.of("CHAT", "CANDIDATE")));
    }

    private LocalDate parseDate(String text, LocalDate today) {
        Matcher matcher = EXPLICIT_DATE.matcher(text);
        if (matcher.find()) {
            return LocalDate.of(Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)),
                Integer.parseInt(matcher.group(3)));
        }
        if (text.contains("明天")) return today.plusDays(1);
        if (text.contains("后天")) return today.plusDays(2);
        if (text.contains("今天")) return today;
        DayOfWeek nextWeekday = nextWeekday(text);
        if (nextWeekday != null && text.contains("下周")) {
            return today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(1)
                .with(TemporalAdjusters.nextOrSame(nextWeekday));
        }
        if (nextWeekday != null) return today.with(TemporalAdjusters.nextOrSame(nextWeekday));
        return null;
    }

    private DayOfWeek nextWeekday(String text) {
        if (text.contains("周一") || text.contains("星期一")) return DayOfWeek.MONDAY;
        if (text.contains("周二") || text.contains("星期二")) return DayOfWeek.TUESDAY;
        if (text.contains("周三") || text.contains("星期三")) return DayOfWeek.WEDNESDAY;
        if (text.contains("周四") || text.contains("星期四")) return DayOfWeek.THURSDAY;
        if (text.contains("周五") || text.contains("星期五")) return DayOfWeek.FRIDAY;
        if (text.contains("周六") || text.contains("星期六")) return DayOfWeek.SATURDAY;
        if (text.contains("周日") || text.contains("周天") || text.contains("星期日") || text.contains("星期天")) {
            return DayOfWeek.SUNDAY;
        }
        return null;
    }

    private EventKind eventKind(String text) {
        if (text.contains("医院") || text.contains("门诊") || text.contains("看病")) return new EventKind("HOSPITAL_VISIT", "去医院", 86);
        if (text.contains("面试")) return new EventKind("JOB_INTERVIEW", "面试", 85);
        if (text.contains("考试")) return new EventKind("EXAM", "考试", 80);
        if (text.contains("答辩")) return new EventKind("DEFENSE", "答辩", 82);
        if (text.contains("旅行") || text.contains("旅游")) return new EventKind("TRAVEL", "旅行", 76);
        if (text.contains("上班") || text.contains("工作")) return new EventKind("WORK_EVENT", "工作", 74);
        return null;
    }

    private Map<String, Object> baseContent(String text) {
        Map<String, Object> content = new LinkedHashMap<>();
        content.put("sourceText", text);
        content.put("text", "主人提到过：" + text);
        return content;
    }

    private boolean uncertain(String text) {
        return containsAny(text, "可能", "也许", "考虑", "大概", "或许");
    }

    private boolean nervous(String text) {
        return containsAny(text, "紧张", "焦虑", "害怕", "担心");
    }

    private boolean interactionBoundary(String text) {
        return containsAny(text, "别一直给我建议", "不要一直给我建议", "不喜欢别人一直追问", "别总问原因", "不要追问原因");
    }

    private boolean sensitive(String text) {
        return containsAny(text, "密码", "验证码", "银行卡", "身份证", "api key", "sk-", "token", "住址", "详细地址",
            "经纬度", "定位", "病历", "诊断", "性经历", "自杀方法", "自伤方法");
    }

    private String preferenceText(String subject) {
        return switch (subject) {
            case "WEATHER_RAIN" -> "下雨";
            case "HOT_COFFEE" -> "热咖啡";
            case "CILANTRO" -> "香菜";
            default -> "这件事";
        };
    }

    private OutingAdviceType outingAdviceType(String text) {
        if (containsAny(text, "今天先别去了", "先别去了", "不要去", "别去了", "别去")) {
            return OutingAdviceType.STAY_HOME;
        }
        if (containsAny(text, "早点回来", "早点回家", "早些回来", "早些回家")) {
            return OutingAdviceType.RETURN_EARLY;
        }
        if (containsAny(text, "随你决定", "你自己决定", "听你的", "自己看着办")) {
            return OutingAdviceType.FOLLOW_YOUR_JUDGMENT;
        }
        if (containsAny(text, "可以去", "去吧", "小心", "注意安全", "别走太远", "不要走太远", "别去太远")) {
            return OutingAdviceType.EXPLORE_CAREFULLY;
        }
        return OutingAdviceType.UNKNOWN;
    }

    private boolean containsAny(String text, String... keywords) {
        String lowered = text.toLowerCase(Locale.ROOT);
        for (String keyword : keywords) {
            if (lowered.contains(keyword.toLowerCase(Locale.ROOT))) return true;
        }
        return false;
    }

    private record EventKind(String eventType, String title, int importance) {}
}
