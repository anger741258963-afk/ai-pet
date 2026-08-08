package com.virtualaipet.memory;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** Small, explicit classifier for P0 user-event feedback. It does not infer success. */
@Component
public class UserEventFeedbackExtractor {
    public Optional<Feedback> extract(String eventType, String message, LocalDate today) {
        String text = message == null ? "" : message.trim();
        if (!"JOB_INTERVIEW".equals(eventType)) return Optional.empty();
        boolean contextualResult = contains(text, "还没开始", "结果还不知道", "还不知道结果", "结果不知道");
        if (!referencesInterview(text) && !contextualResult) return Optional.empty();
        if (contains(text, "改到下周")) return Optional.of(new Feedback(UserEventOutcome.POSTPONED, nextWeekday(text, today)));
        if (contains(text, "取消")) return Optional.of(new Feedback(UserEventOutcome.CANCELLED, null));
        if (contains(text, "拿到 offer", "拿到offer", "通过了", "面试通过")) {
            return Optional.of(new Feedback(UserEventOutcome.SUCCEEDED, null));
        }
        if (contains(text, "没过", "失败", "没通过")) return Optional.of(new Feedback(UserEventOutcome.FAILED, null));
        if (contains(text, "还没开始")) return Optional.of(new Feedback(UserEventOutcome.PENDING_RESULT, null));
        if (contains(text, "结果还不知道", "还不知道结果", "结果不知道")) {
            return Optional.of(new Feedback(UserEventOutcome.PENDING_RESULT, null));
        }
        if (contains(text, "感觉还不错", "感觉不错", "面试结束", "面试完了", "面试完")) {
            return Optional.of(new Feedback(UserEventOutcome.COMPLETED_POSITIVE, null));
        }
        return Optional.empty();
    }

    private boolean referencesInterview(String text) {
        return contains(text, "面试", "offer");
    }

    private LocalDate nextWeekday(String text, LocalDate today) {
        DayOfWeek weekday = weekday(text);
        if (weekday == null) return null;
        return today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(1)
            .with(TemporalAdjusters.nextOrSame(weekday));
    }

    private DayOfWeek weekday(String text) {
        if (contains(text, "周一", "星期一")) return DayOfWeek.MONDAY;
        if (contains(text, "周二", "星期二")) return DayOfWeek.TUESDAY;
        if (contains(text, "周三", "星期三")) return DayOfWeek.WEDNESDAY;
        if (contains(text, "周四", "星期四")) return DayOfWeek.THURSDAY;
        if (contains(text, "周五", "星期五")) return DayOfWeek.FRIDAY;
        if (contains(text, "周六", "星期六")) return DayOfWeek.SATURDAY;
        if (contains(text, "周日", "周天", "星期日", "星期天")) return DayOfWeek.SUNDAY;
        return null;
    }

    private boolean contains(String value, String... terms) {
        String lower = value.toLowerCase();
        for (String term : terms) if (lower.contains(term.toLowerCase())) return true;
        return false;
    }

    public record Feedback(UserEventOutcome outcome, LocalDate postponedDate) {}
}
