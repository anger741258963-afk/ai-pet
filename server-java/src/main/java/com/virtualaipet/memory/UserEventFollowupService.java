package com.virtualaipet.memory;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.virtualaipet.api.ApiException;
import com.virtualaipet.conversation.ConversationModels.SpeechAct;
import com.virtualaipet.conversation.ConversationUnderstandingService;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Resolves explicitly reported user events and makes their shared outcome recallable. */
@Service
public class UserEventFollowupService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final PetMemoryService memoryService;
    private final UserEventFeedbackExtractor extractor;
    private final ConversationUnderstandingService understanding;

    public UserEventFollowupService(JdbcTemplate jdbc, ObjectMapper json, PetMemoryService memoryService,
                                    UserEventFeedbackExtractor extractor,
                                    ConversationUnderstandingService understanding) {
        this.jdbc = jdbc;
        this.json = json;
        this.memoryService = memoryService;
        this.extractor = extractor;
        this.understanding = understanding;
    }

    @Transactional
    public Optional<FollowupResult> handleFeedback(long petId, long sourceMessageId, String message,
                                                    LocalDateTime now) {
        SpeechAct speechAct = understanding.speechAct(message);
        if (speechAct != SpeechAct.STATEMENT && speechAct != SpeechAct.CORRECTION) return Optional.empty();
        for (UpcomingEvent event : activeUpcomingEventsForUpdate(petId)) {
            Optional<UserEventFeedbackExtractor.Feedback> detected = extractor.extract(event.subject(), message, now.toLocalDate());
            if (detected.isEmpty() || !inReasonableWindow(event.eventDate(), now.toLocalDate())) continue;
            UserEventFeedbackExtractor.Feedback feedback = detected.get();
            if (feedback.outcome() == UserEventOutcome.POSTPONED) {
                if (feedback.postponedDate() == null) return Optional.of(new FollowupResult(
                    "我知道你要改期了，不过新的具体日期我还没记清。等你确定了再告诉我吧。", false, null));
                postpone(event, feedback.postponedDate(), now);
                return Optional.of(new FollowupResult("好，我把面试改到" + chineseDate(feedback.postponedDate()) + "了。到那天我再为你加油。", false, null));
            }
            if (feedback.outcome() == UserEventOutcome.PENDING_RESULT && contains(message, "还没开始")) {
                return Optional.of(new FollowupResult("原来还没开始，那我先陪你把心放稳一点，等结束了再告诉我。", false, null));
            }
            resolve(event, feedback.outcome(), sourceMessageId, message, now);
            return Optional.of(new FollowupResult(replyText(feedback.outcome()), true, event.id()));
        }
        return Optional.empty();
    }

    public Optional<String> recall(long petId, String message) {
        if (!contains(message, "面试") || !contains(message, "记得", "结果", "之前", "那次")) return Optional.empty();
        return jdbc.query("""
            SELECT CAST(structured_content AS CHAR) content
            FROM pet_memory
            WHERE pet_id = ? AND memory_type = 'SHARED_IMPORTANT_EVENT' AND memory_status = 'ACTIVE'
              AND subject = 'JOB_INTERVIEW'
            ORDER BY created_at DESC LIMIT 1
            """, (rs, rowNum) -> recallText(rs.getString("content")), petId).stream().findFirst();
    }

    private List<UpcomingEvent> activeUpcomingEventsForUpdate(long petId) {
        return jdbc.query("""
            SELECT id, pet_id, subject, CAST(structured_content AS CHAR) content, valid_from, valid_until
            FROM pet_memory
            WHERE pet_id = ? AND memory_type = 'USER_UPCOMING_EVENT' AND memory_status = 'ACTIVE'
              AND COALESCE(JSON_UNQUOTE(JSON_EXTRACT(structured_content, '$.eventStatus')), 'UPCOMING') = 'UPCOMING'
            ORDER BY importance DESC, created_at DESC LIMIT 6 FOR UPDATE
            """, this::mapUpcomingEvent, petId);
    }

    private void resolve(UpcomingEvent event, UserEventOutcome outcome, long sourceMessageId, String sourceText,
                         LocalDateTime now) {
        ObjectNode content = readObject(event.content());
        content.put("eventStatus", outcome == UserEventOutcome.CANCELLED ? "CANCELLED" : "COMPLETED");
        content.put("outcome", outcome.name());
        content.put("resultEmotion", resultEmotion(outcome));
        content.put("resolvedAt", now.toString());
        content.put("resultSourceMessageId", sourceMessageId);
        jdbc.update("""
            UPDATE pet_memory
            SET structured_content = CAST(? AS JSON), memory_status = 'EXPIRED', valid_until = ?, updated_at = NOW(3)
            WHERE id = ? AND memory_status = 'ACTIVE'
            """, toJson(content), now, event.id());

        LocalDate eventDate = event.eventDate();
        boolean confirmedSuccess = outcome == UserEventOutcome.SUCCEEDED;
        Map<String, Object> shared = Map.of(
            "eventType", event.subject(), "eventDate", eventDate.toString(), "outcome", outcome.name(),
            "confirmedSuccess", confirmedSuccess, "summary", summary(outcome), "emotion", resultEmotion(outcome),
            "sourceMessageId", sourceMessageId, "sourceText", sourceText);
        memoryService.upsertMemoryCandidate(event.petId(), new MemoryCandidate(MemoryType.SHARED_IMPORTANT_EVENT,
            event.subject(), shared, 1.0, MemoryStatus.ACTIVE, 88, resultEmotion(outcome), now, null,
            "SHARED_IMPORTANT_EVENT:" + event.subject() + ":" + eventDate, sourceMessageId, null,
            List.of("USER_EVENT_RESULT", event.subject(), outcome.name())));
    }

    private void postpone(UpcomingEvent event, LocalDate newDate, LocalDateTime now) {
        ObjectNode content = readObject(event.content());
        content.put("eventStatus", "UPCOMING");
        content.put("eventDate", newDate.toString());
        content.put("postponedFrom", event.eventDate().toString());
        content.put("postponedAt", now.toString());
        jdbc.update("""
            UPDATE pet_memory
            SET structured_content = CAST(? AS JSON), valid_from = ?, valid_until = ?,
                last_recalled_at = NULL, recall_count = 0, updated_at = NOW(3)
            WHERE id = ? AND memory_status = 'ACTIVE'
            """, toJson(content), newDate.atStartOfDay(), newDate.plusDays(1).atTime(LocalTime.MAX), event.id());
    }

    private String recallText(String rawContent) {
        JsonNode content = readObject(rawContent);
        UserEventOutcome outcome = UserEventOutcome.valueOf(content.path("outcome").asText("UNKNOWN"));
        return switch (outcome) {
            case COMPLETED_POSITIVE -> "记得。你说那次面试过程感觉还不错，但当时还没有告诉我最终结果。";
            case SUCCEEDED -> "记得，你后来告诉我拿到 offer 了。";
            case FAILED -> "记得。那次面试没有得到想要的结果，我也记得你当时很不容易。";
            case CANCELLED -> "记得。那次面试后来取消了。";
            case PENDING_RESULT -> "记得。你说面试已经结束，但当时还在等最终结果。";
            default -> "记得那次面试，不过你还没有告诉我更多确定的结果。";
        };
    }

    private String replyText(UserEventOutcome outcome) {
        return switch (outcome) {
            case COMPLETED_POSITIVE -> "听起来过程比你预想得顺利一些。你之前那么紧张，现在可以先松一口气了。";
            case SUCCEEDED -> "真的通过了？我就知道你认真准备的那些时间不会白费！";
            case FAILED -> "没通过一定很难受。不过这次的结果不代表你不够好，我可以先陪你待一会儿。";
            case CANCELLED -> "原来取消了。你之前准备了那么久却没有真正开始，多少会有点失落吧。";
            case PENDING_RESULT -> "原来还要等结果。那我们先不替结果下结论，等有消息了你再告诉我。";
            default -> "我把你刚才说的事听见了。";
        };
    }

    private String summary(UserEventOutcome outcome) {
        return switch (outcome) {
            case COMPLETED_POSITIVE -> "主人完成了面试，觉得过程还不错。";
            case SUCCEEDED -> "主人完成面试并确认拿到 offer。";
            case FAILED -> "主人完成面试，但结果没有通过。";
            case CANCELLED -> "主人的面试后来取消了。";
            case PENDING_RESULT -> "主人完成了面试，正在等待最终结果。";
            default -> "主人更新了面试进展。";
        };
    }

    private String resultEmotion(UserEventOutcome outcome) {
        return switch (outcome) {
            case COMPLETED_POSITIVE, SUCCEEDED -> "RELIEVED";
            case FAILED, CANCELLED -> "SAD";
            case PENDING_RESULT -> "STEADY";
            default -> "CALM";
        };
    }

    private boolean inReasonableWindow(LocalDate eventDate, LocalDate today) {
        long distance = Math.abs(ChronoUnit.DAYS.between(eventDate, today));
        return distance <= 30;
    }

    private UpcomingEvent mapUpcomingEvent(ResultSet rs, int rowNum) throws SQLException {
        String content = rs.getString("content");
        JsonNode node = readObject(content);
        LocalDate date = LocalDate.parse(node.path("eventDate").asText());
        return new UpcomingEvent(rs.getLong("id"), rs.getLong("pet_id"), rs.getString("subject"), content, date);
    }

    private ObjectNode readObject(String value) {
        try {
            return (ObjectNode) json.readTree(value);
        } catch (Exception exception) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "用户事件记忆无法解析");
        }
    }

    private String toJson(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "用户事件记忆无法保存");
        }
    }

    private boolean contains(String value, String... terms) {
        String lower = value == null ? "" : value.toLowerCase();
        for (String term : terms) if (lower.contains(term.toLowerCase())) return true;
        return false;
    }

    private String chineseDate(LocalDate date) {
        return date.getMonthValue() + "月" + date.getDayOfMonth() + "日";
    }

    public record FollowupResult(String reply, boolean resolved, Long memoryId) {}
    private record UpcomingEvent(long id, long petId, String subject, String content, LocalDate eventDate) {}
}
