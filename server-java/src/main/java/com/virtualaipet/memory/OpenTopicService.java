package com.virtualaipet.memory;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.virtualaipet.api.ApiException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lifecycle for a small, deterministic subset of future user topics. The
 * source of truth remains the existing pet_memory row; no parallel reminder
 * store is created.
 */
@Service
public class OpenTopicService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public OpenTopicService(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    /** Closes or postpones a due topic after a real user message is persisted. */
    @Transactional
    public Optional<UserReply> handleUserMessage(long petId, long sourceMessageId, String message, LocalDateTime now) {
        return handleUserMessage(petId, sourceMessageId, message, now, null, false);
    }

    /** A topic only consumes generic outcome words when the caller explicitly identifies it. */
    @Transactional
    public Optional<UserReply> handleUserMessage(long petId, long sourceMessageId, String message, LocalDateTime now,
                                                 Long requestedTopicId, boolean explicitContext) {
        String text = message == null ? "" : message.trim();
        if (text.isBlank()) return Optional.empty();
        List<Topic> topics = activeTopicsForUpdate(petId);
        if (requestedTopicId != null) {
            topics = topics.stream().filter(topic -> topic.id() == requestedTopicId).toList();
            if (topics.isEmpty()) throw new ApiException(HttpStatus.NOT_FOUND, "待跟进话题不存在或不属于当前宠物");
        } else if (!explicitContext && topics.size() != 1) {
            return Optional.empty();
        }
        for (Topic topic : topics) {
            if (!matches(topic, text, explicitContext || requestedTopicId != null)) continue;
            ObjectNode value = read(topic.content());
            if (contains(text, "不想聊", "别再问", "不要再问", "别问了")) {
                close(topic, value, "DISMISSED", now, sourceMessageId, true);
                return Optional.of(new UserReply("好，我不会再追问这件事了。", "DISMISSED"));
            }
            if (contains(text, "还没有结果", "还没结果", "还在等", "没有消息")) {
                postponeOnce(topic, value, now, sourceMessageId);
                return Optional.of(new UserReply("好，那我先不急着问。等你有消息、愿意说的时候再告诉我。", "DELAYED"));
            }
            if (contains(text, "结束了", "结束", "通过", "没过", "没有通过", "感觉还不错", "结果", "完成了")) {
                close(topic, value, "ANSWERED", now, sourceMessageId, true);
                return Optional.of(new UserReply("听起来过程还不错。你之前认真准备了那么久，现在可以先松一口气了。", "ANSWERED"));
            }
        }
        return Optional.empty();
    }

    /** Creates at most one in-app follow-up for a due topic. */
    @Transactional
    public Optional<FollowUp> createDueFollowUp(long petId, String petName, LocalDateTime now, boolean blockedByEvent) {
        expire(petId, now);
        if (blockedByEvent || now.getHour() < 8 || now.getHour() >= 22) return Optional.empty();
        for (Topic topic : activeTopicsForUpdate(petId)) {
            ObjectNode value = read(topic.content());
            String status = value.path("status").asText("PENDING");
            if (!"PENDING".equals(status) && !"READY".equals(status)) continue;
            LocalDateTime start = date(value, "followUpWindowStart");
            LocalDateTime end = date(value, "followUpWindowEnd");
            if (start == null || end == null || now.isBefore(start) || now.isAfter(end)) continue;
            int sequence = value.path("followUpCount").asInt(0) + 1;
            String requestId = "USER_FOLLOW_UP:" + topic.id() + ":" + sequence;
            Long existing = jdbc.query("SELECT id FROM pet_chat_message WHERE pet_id=? AND request_id=?",
                (rs, row) -> rs.getLong(1), petId, requestId).stream().findFirst().orElse(null);
            if (existing != null) {
                markFollowed(topic, value, now, sequence);
                continue;
            }
            String content = followUpText(value, petName);
            try {
                long sessionId = openSession(petId);
                jdbc.update("""
                    INSERT INTO pet_chat_message(session_id,pet_id,request_id,role,content,message_type,
                        structured_metadata_json,model_name,created_at)
                    VALUES (?,?,?,'PET',?,'PROACTIVE',JSON_OBJECT('source','USER_FOLLOW_UP',
                        'navigationType','CHAT_MESSAGE','memoryId',?),'template',?)
                    """, sessionId, petId, requestId, content, topic.id(), now);
                jdbc.update("UPDATE pet_chat_session SET message_count=message_count+1 WHERE id=?", sessionId);
                markFollowed(topic, value, now, sequence);
                return Optional.of(new FollowUp(topic.id(), content, now, "USER_FOLLOW_UP"));
            } catch (DuplicateKeyException ignored) {
                markFollowed(topic, value, now, sequence);
            }
        }
        return Optional.empty();
    }

    public List<String> context(long petId) {
        return jdbc.query("""
            SELECT CAST(structured_content AS CHAR) content FROM pet_memory
            WHERE pet_id=? AND memory_type='OPEN_TOPIC' AND memory_status='ACTIVE'
            ORDER BY importance DESC,updated_at DESC LIMIT 1
            """, (rs, row) -> {
                ObjectNode value = read(rs.getString(1));
                String status = value.path("status").asText("PENDING");
                return ("PENDING".equals(status) || "FOLLOWED_UP".equals(status))
                    ? value.path("summary").asText("") : "";
            }, petId).stream().filter(value -> !value.isBlank()).toList();
    }

    private void postponeOnce(Topic topic, ObjectNode value, LocalDateTime now, long sourceMessageId) {
        int delays = value.path("delayCount").asInt(0);
        if (delays >= 1) {
            close(topic, value, "EXPIRED", now, sourceMessageId, true);
            return;
        }
        LocalDateTime start = now.plusDays(1).withHour(18).withMinute(0).withSecond(0).withNano(0);
        value.put("status", "PENDING");
        value.put("delayCount", delays + 1);
        value.put("followUpWindowStart", start.toString());
        value.put("followUpWindowEnd", start.plusDays(1).withHour(21).toString());
        value.put("lastUserReplyAt", now.toString());
        value.put("lastUserReplyMessageId", sourceMessageId);
        jdbc.update("UPDATE pet_memory SET structured_content=CAST(? AS JSON),valid_until=?,version=version+1,updated_at=NOW(3) WHERE id=? AND memory_status='ACTIVE'",
            write(value), start.plusDays(1).withHour(21), topic.id());
    }

    private void close(Topic topic, ObjectNode value, String status, LocalDateTime now, long sourceMessageId, boolean expire) {
        value.put("status", status);
        value.put("closedAt", now.toString());
        value.put("closeReason", status);
        value.put("lastUserReplyMessageId", sourceMessageId);
        jdbc.update("UPDATE pet_memory SET structured_content=CAST(? AS JSON),memory_status=?,valid_until=?,version=version+1,updated_at=NOW(3) WHERE id=? AND memory_status='ACTIVE'",
            write(value), expire ? "EXPIRED" : "ACTIVE", now, topic.id());
        if (expire) {
            jdbc.update("UPDATE pet_memory SET memory_status='EXPIRED',valid_until=?,updated_at=NOW(3) WHERE pet_id=? AND memory_type='USER_UPCOMING_EVENT' AND subject=? AND memory_status='ACTIVE'",
                now, topic.petId(), topic.subject());
        }
    }

    private void markFollowed(Topic topic, ObjectNode value, LocalDateTime now, int sequence) {
        value.put("status", "FOLLOWED_UP");
        value.put("lastFollowUpAt", now.toString());
        value.put("followUpCount", sequence);
        jdbc.update("UPDATE pet_memory SET structured_content=CAST(? AS JSON),version=version+1,updated_at=NOW(3) WHERE id=? AND memory_status='ACTIVE'",
            write(value), topic.id());
    }

    private void expire(long petId, LocalDateTime now) {
        for (Topic topic : activeTopicsForUpdate(petId)) {
            ObjectNode value = read(topic.content());
            LocalDateTime end = date(value, "followUpWindowEnd");
            if (end != null && now.isAfter(end)) close(topic, value, "EXPIRED", now, 0, true);
        }
    }

    private List<Topic> activeTopicsForUpdate(long petId) {
        return jdbc.query("""
            SELECT id,pet_id,subject,CAST(structured_content AS CHAR) content FROM pet_memory
            WHERE pet_id=? AND memory_type='OPEN_TOPIC' AND memory_status='ACTIVE'
            ORDER BY importance DESC,id DESC LIMIT 8 FOR UPDATE
            """, (rs, row) -> new Topic(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getString(4)), petId);
    }

    private boolean matches(Topic topic, String text, boolean explicitContext) {
        if (explicitContext && contains(text, "不想聊", "别再问", "不要再问", "别问了", "还没有结果", "还没结果", "还在等", "没有消息")) return true;
        String source = read(topic.content()).path("sourceText").asText("");
        return (topic.subject().contains("INTERVIEW") && contains(text, "面试"))
            || (source.contains("考试") && text.contains("考试"));
    }

    private String followUpText(ObjectNode value, String petName) {
        String title = value.path("title").asText("这件事");
        if ("面试".equals(title)) return "你昨天说今天有面试，现在结束了吗？";
        return "你之前说今天要" + title + "，现在还好吗？";
    }

    private long openSession(long petId) {
        Long active = jdbc.query("SELECT id FROM pet_chat_session WHERE pet_id=? AND ended_at IS NULL ORDER BY id DESC LIMIT 1",
            (rs, row) -> rs.getLong(1), petId).stream().findFirst().orElse(null);
        if (active != null) return active;
        String sessionNo = "CHAT_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        jdbc.update("INSERT INTO pet_chat_session(pet_id,session_no) VALUES (?,?)", petId, sessionNo);
        return jdbc.queryForObject("SELECT id FROM pet_chat_session WHERE session_no=?", Long.class, sessionNo);
    }

    private ObjectNode read(String value) {
        try { return (ObjectNode) json.readTree(value); }
        catch (Exception exception) { throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "待追问话题无法解析"); }
    }
    private String write(ObjectNode value) {
        try { return json.writeValueAsString(value); }
        catch (Exception exception) { throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "待追问话题无法保存"); }
    }
    private LocalDateTime date(JsonNode value, String field) {
        try { return LocalDateTime.parse(value.path(field).asText("")); }
        catch (Exception ignored) { return null; }
    }
    private boolean contains(String value, String... candidates) {
        for (String candidate : candidates) if (value.contains(candidate)) return true;
        return false;
    }

    public record FollowUp(long memoryId, String content, LocalDateTime createdAt, String type) {}
    public record UserReply(String content, String status) {}
    private record Topic(long id, long petId, String subject, String content) {}
}
