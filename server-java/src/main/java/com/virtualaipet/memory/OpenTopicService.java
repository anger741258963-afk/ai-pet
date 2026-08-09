package com.virtualaipet.memory;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.virtualaipet.api.ApiException;
import com.virtualaipet.conversation.ConversationModels.SpeechAct;
import com.virtualaipet.conversation.ConversationUnderstandingService;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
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
    private final ConversationUnderstandingService understanding;

    public OpenTopicService(JdbcTemplate jdbc, ObjectMapper json,
                            ConversationUnderstandingService understanding) {
        this.jdbc = jdbc;
        this.json = json;
        this.understanding = understanding;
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
        Optional<PendingUpdate> pending = planUserMessage(petId, sourceMessageId, message, now,
            requestedTopicId, explicitContext);
        pending.ifPresent(value -> apply(value, now));
        return pending.map(value -> new UserReply(value.reply(), value.status()));
    }

    /** Computes a topic transition without changing world state. */
    public Optional<PendingUpdate> planUserMessage(long petId, long sourceMessageId, String message, LocalDateTime now,
                                                   Long requestedTopicId, boolean explicitContext) {
        String text = message == null ? "" : message.trim();
        if (text.isBlank()) return Optional.empty();
        List<Topic> topics = activeTopics(petId, false);
        if (requestedTopicId != null) {
            topics = topics.stream().filter(topic -> topic.id() == requestedTopicId).toList();
            if (topics.isEmpty()) throw new ApiException(HttpStatus.NOT_FOUND, "待跟进话题不存在或不属于当前宠物");
        } else if (!explicitContext) {
            Topic candidate = bestCandidate(topics, text, now);
            if (candidate == null) return Optional.empty();
            topics = List.of(candidate);
        }
        for (Topic topic : topics) {
            if (!matches(topic, text, explicitContext || requestedTopicId != null)) continue;
            ObjectNode value = read(topic.content());
            if (contains(text, "不想聊", "别再问", "不要再问", "别问了")) {
                return Optional.of(new PendingUpdate(topic.id(), petId, sourceMessageId, "DISMISS", "DISMISSED",
                    "好，我不会再追问这件事了。"));
            }
            if (contains(text, "还没有结果", "还没结果", "还在等", "没有消息")) {
                String action = value.path("delayCount").asInt(0) >= 1 ? "EXPIRE" : "POSTPONE";
                return Optional.of(new PendingUpdate(topic.id(), petId, sourceMessageId, action, "DELAYED",
                    "好，那我先不急着问。等你有消息、愿意说的时候再告诉我。"));
            }
            if (understanding.speechAct(text) == SpeechAct.STATEMENT
                && isCompletion(text) && matches(topic, text, explicitContext || requestedTopicId != null)) {
                return Optional.of(new PendingUpdate(topic.id(), petId, sourceMessageId, "ANSWER", "ANSWERED",
                    "听起来过程还不错。你之前认真准备了那么久，现在可以先松一口气了。"));
            }
        }
        return Optional.empty();
    }

    /** Applies a previously planned transition inside the caller's finalize transaction. */
    public void apply(PendingUpdate pending, LocalDateTime now) {
        Topic topic = activeTopics(pending.petId(), true).stream()
            .filter(value -> value.id() == pending.topicId()).findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "待跟进话题已发生变化，请重试"));
        ObjectNode value = read(topic.content());
        switch (pending.action()) {
            case "DISMISS" -> close(topic, value, "DISMISSED", now, pending.sourceMessageId(), true);
            case "POSTPONE" -> postponeOnce(topic, value, now, pending.sourceMessageId());
            case "EXPIRE" -> close(topic, value, "EXPIRED", now, pending.sourceMessageId(), true);
            case "ANSWER" -> close(topic, value, "ANSWERED", now, pending.sourceMessageId(), true);
            default -> throw new IllegalArgumentException("Unsupported open-topic action: " + pending.action());
        }
    }

    /** Creates at most one in-app follow-up for a due topic. */
    @Transactional
    public Optional<FollowUp> createDueFollowUp(long petId, String petName, LocalDateTime now, boolean blockedByEvent) {
        expire(petId, now);
        if (blockedByEvent || now.getHour() < 8 || now.getHour() >= 22) return Optional.empty();
        for (Topic topic : activeTopics(petId, true)) {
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
              AND COALESCE(JSON_UNQUOTE(JSON_EXTRACT(structured_content,'$.status')),'PENDING')
                  IN ('PENDING','FOLLOWED_UP')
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
        if (expire && "ANSWERED".equals(status)) {
            // Preserve the resolved plan for this reply only. It remains a factual
            // payoff, but is no longer an upcoming plan and naturally expires soon.
            String eventDate = read(topic.content()).path("eventDate").asText("");
            if (eventDate.isBlank()) {
                jdbc.update("UPDATE pet_memory SET structured_content=JSON_SET(COALESCE(structured_content,JSON_OBJECT()),'$.eventStatus','COMPLETED','$.completedAt',?),valid_until=?,version=version+1,updated_at=NOW(3) WHERE pet_id=? AND memory_type='USER_UPCOMING_EVENT' AND subject=? AND memory_status='ACTIVE' ORDER BY updated_at DESC,id DESC LIMIT 1",
                    now.toString(), now.plusDays(1), topic.petId(), topic.subject());
            } else {
                jdbc.update("UPDATE pet_memory SET structured_content=JSON_SET(COALESCE(structured_content,JSON_OBJECT()),'$.eventStatus','COMPLETED','$.completedAt',?),valid_until=?,version=version+1,updated_at=NOW(3) WHERE pet_id=? AND memory_type='USER_UPCOMING_EVENT' AND subject=? AND JSON_UNQUOTE(JSON_EXTRACT(structured_content,'$.eventDate'))=? AND memory_status='ACTIVE'",
                    now.toString(), now.plusDays(1), topic.petId(), topic.subject(), eventDate);
            }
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
        for (Topic topic : activeTopics(petId, true)) {
            ObjectNode value = read(topic.content());
            LocalDateTime end = date(value, "followUpWindowEnd");
            if (end != null && now.isAfter(end)) close(topic, value, "EXPIRED", now, 0, true);
        }
    }

    private List<Topic> activeTopics(long petId, boolean lock) {
        String sql = """
            SELECT id,pet_id,subject,CAST(structured_content AS CHAR) content FROM pet_memory
            WHERE pet_id=? AND memory_type='OPEN_TOPIC' AND memory_status='ACTIVE'
            ORDER BY importance DESC,id DESC LIMIT 8
            """ + (lock ? " FOR UPDATE" : "");
        return jdbc.query(sql, (rs, row) -> new Topic(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getString(4)), petId);
    }

    private boolean matches(Topic topic, String text, boolean explicitContext) {
        if (explicitContext && contains(text, "不想聊", "别再问", "不要再问", "别问了", "还没有结果", "还没结果", "还在等", "没有消息")) return true;
        return profileScore(topic, text, null) >= 6;
    }

    private Topic bestCandidate(List<Topic> topics, String text, LocalDateTime now) {
        List<ScoredTopic> scored = topics.stream()
            .map(topic -> new ScoredTopic(topic, profileScore(topic, text, now)))
            .filter(value -> value.score() >= 6).sorted(Comparator.comparingInt(ScoredTopic::score).reversed()).toList();
        if (scored.isEmpty()) return null;
        if (scored.size() > 1 && scored.get(0).score() - scored.get(1).score() < 2) return null;
        return scored.getFirst().topic();
    }

    private int profileScore(Topic topic, String text, LocalDateTime now) {
        String[] aliases = switch (topic.subject()) {
            case "HOSPITAL_VISIT" -> new String[]{"医院", "门诊", "看病"};
            case "JOB_INTERVIEW" -> new String[]{"面试"};
            case "EXAM" -> new String[]{"考试", "考完"};
            case "DEFENSE" -> new String[]{"答辩"};
            case "TRAVEL" -> new String[]{"旅行", "旅游"};
            case "WORK_EVENT" -> new String[]{"工作", "上班", "下班"};
            default -> new String[0];
        };
        int score = 0;
        for (String alias : aliases) if (text.contains(alias)) score += 8;
        if (score == 0) return 0;
        if (now != null) {
            String due = read(topic.content()).path("dueAt").asText("");
            try { if (Math.abs(ChronoUnit.DAYS.between(LocalDate.parse(due), now.toLocalDate())) <= 2) score += 2; }
            catch (Exception ignored) { }
        }
        return score;
    }

    private boolean isCompletion(String text) {
        return contains(text, "回来了", "刚回来", "出来了", "弄完了", "做完了", "考完了", "面试完了",
            "结束了", "结束", "通过", "没过", "没有通过", "感觉还不错", "结果", "完成了");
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
    public record PendingUpdate(long topicId, long petId, long sourceMessageId, String action,
                                String status, String reply) {}
    private record Topic(long id, long petId, String subject, String content) {}
    private record ScoredTopic(Topic topic, int score) {}
}
