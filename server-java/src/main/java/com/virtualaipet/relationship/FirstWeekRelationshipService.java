package com.virtualaipet.relationship;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.virtualaipet.analytics.AnalyticsEventService;
import com.virtualaipet.analytics.AnalyticsEventType;
import com.virtualaipet.api.ApiException;
import com.virtualaipet.memory.OpenTopicService;
import com.virtualaipet.time.AppClock;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Small orchestration layer for first-week relationship moments. It never owns
 * parallel facts: every moment points to a persisted memory, chat, event or
 * shared-memory row and is delivered at most once.
 */
@Service
public class FirstWeekRelationshipService {
    public static final String FUTURE_PLAN_FOLLOW_UP = "FIRST_FUTURE_PLAN_FOLLOW_UP";
    public static final String STORYLET = "FIRST_STORYLET";
    public static final String STORYLET_CONTINUATION = "FIRST_STORYLET_CONTINUATION";
    public static final String WEEK_RECAP = "FIRST_WEEK_RECAP";
    private static final String WELCOME = "FIRST_WEEK_WELCOME";
    private static final List<Storylet> STORYLETS = List.of(
        new Storylet("FW_LEAF_AT_DOOR", "门边的大叶子", "今天门边落了一片比我脸还大的叶子。我绕着它看了好一会儿。", "LAKE_HOUSE"),
        new Storylet("FW_DRAGONFLY_BY_LAKE", "湖边的蜻蜓", "湖边停过一只很亮的蜻蜓，它飞走前在水面上画了一小圈。", "LAKE_HOUSE"),
        new Storylet("FW_FOREST_AFTER_RAIN", "雨后的树林", "雨后的树林闻起来和平时不一样。我只在边上听了一会儿雨水从叶尖落下。", "MIST_FOREST")
    );

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final AnalyticsEventService analytics;
    private final AppClock clock;

    public FirstWeekRelationshipService(JdbcTemplate jdbc, ObjectMapper json, AnalyticsEventService analytics, AppClock clock) {
        this.jdbc = jdbc;
        this.json = json;
        this.analytics = analytics;
        this.clock = clock;
    }

    /** DAY_0 is adoption's business date; no second companion-day definition exists. */
    public int relationshipDay(long petId, LocalDate today) {
        LocalDate adopted = jdbc.query("SELECT birth_time FROM pet WHERE id=?", (rs, row) -> {
            Timestamp value = rs.getTimestamp(1);
            return value == null ? null : value.toLocalDateTime().toLocalDate();
        }, petId).stream().findFirst().orElse(null);
        return adopted == null ? 0 : Math.max(0, (int) ChronoUnit.DAYS.between(adopted, today));
    }

    /** Records the existing, eligible OPEN_TOPIC follow-up without creating a second message. */
    @Transactional
    public void recordFuturePlanFollowUp(PetContext pet, OpenTopicService.FollowUp followUp, LocalDateTime now) {
        int day = relationshipDay(pet.petId(), now.toLocalDate());
        if (day < 1 || day > 2 || exists(pet.petId(), FUTURE_PLAN_FOLLOW_UP)) return;
        Long messageId = jdbc.query("SELECT id FROM pet_chat_message WHERE pet_id=? AND request_id=?",
            (rs, row) -> rs.getLong(1), pet.petId(), "USER_FOLLOW_UP:" + followUp.memoryId() + ":1")
            .stream().findFirst().orElse(null);
        // The OpenTopic row is the fact. Do not mark a payoff delivered unless its
        // existing persisted chat message is present as well.
        if (messageId == null) return;
        if (!claim(pet, FUTURE_PLAN_FOLLOW_UP, "OPEN_TOPIC", followUp.memoryId(), day, now)) return;
        markDelivered(pet, FUTURE_PLAN_FOLLOW_UP, messageId, null, now);
    }

    /** Creates at most one low-volume in-app moment when higher-priority story work is absent. */
    @Transactional
    public Optional<DeliveredMoment> maybeDeliver(PetContext pet, LocalDateTime now, boolean blockedByPriority) {
        int day = relationshipDay(pet.petId(), now.toLocalDate());
        if (day > 7 || blockedByPriority || !quietMomentWindow(now) || highValueMomentAlreadyToday(pet.petId(), now)) {
            return Optional.empty();
        }
        if (day >= 7) return recap(pet, day, now);
        if (day >= 3) {
            Optional<DeliveredMoment> continuation = storyletContinuation(pet, day, now);
            if (continuation.isPresent()) return continuation;
        }
        if (day >= 2) {
            Optional<DeliveredMoment> storylet = storylet(pet, day, now);
            if (storylet.isPresent()) return storylet;
        }
        if (day == 0) return welcome(pet, day, now);
        return Optional.empty();
    }

    @Transactional
    public void markSharedMemoryOpened(long petId, long memoryId) {
        LocalDateTime now = clock.now(zoneForPet(petId));
        MomentRow moment = jdbc.query("""
            SELECT id,moment_type,relationship_day FROM relationship_moment
            WHERE pet_id=? AND shared_memory_id=? AND moment_type=? AND delivered_at IS NOT NULL
            FOR UPDATE
            """, (rs, row) -> new MomentRow(rs.getLong(1), rs.getString(2), rs.getInt(3)),
            petId, memoryId, WEEK_RECAP).stream().findFirst().orElse(null);
        if (moment == null) return;
        jdbc.update("UPDATE relationship_moment SET status='OPENED',updated_at=? WHERE id=? AND status<>'OPENED'", now, moment.id());
        analytics.recordAfterCommit(command(AnalyticsEventType.FIRST_WEEK_RECAP_OPENED, petId, moment.type(),
            moment.relationshipDay(), "SHARED_MEMORY", true, "IN_APP"));
        analytics.recordAfterCommit(command(AnalyticsEventType.RELATIONSHIP_MOMENT_OPENED, petId, moment.type(),
            moment.relationshipDay(), "SHARED_MEMORY", true, "IN_APP"));
    }

    private Optional<DeliveredMoment> welcome(PetContext pet, int day, LocalDateTime now) {
        if (!claim(pet, WELCOME, "ADOPTION", null, day, now)) return Optional.empty();
        String user = jdbc.query("SELECT nickname FROM `user` WHERE id=?", (rs, row) -> rs.getString(1), pet.userId())
            .stream().findFirst().orElse(null);
        String greeting = welcomeText(pet, user);
        long messageId = message(pet.petId(), "FIRST_WEEK:WELCOME", greeting, metadata(WELCOME, "CHAT_MESSAGE", null), now);
        markDelivered(pet, WELCOME, messageId, null, now);
        return Optional.of(new DeliveredMoment(messageId, WELCOME, greeting, null, now, "CHAT_MESSAGE"));
    }

    private Optional<DeliveredMoment> storylet(PetContext pet, int day, LocalDateTime now) {
        if (exists(pet.petId(), STORYLET) || !claim(pet, STORYLET, "STORYLET_EVENT", null, day, now)) return Optional.empty();
        Storylet selected = STORYLETS.get(Math.floorMod((int) pet.petId() + day, STORYLETS.size()));
        Long definitionId = jdbc.query("SELECT id FROM event_definition WHERE event_id=? AND enabled=1 ORDER BY version DESC LIMIT 1",
            (rs, row) -> rs.getLong(1), selected.eventId()).stream().findFirst().orElse(null);
        if (definitionId == null) {
            failClaim(pet.petId(), STORYLET, now);
            return Optional.empty();
        }
        long eventId = eventRecord(pet, definitionId, selected, now);
        long sharedMemoryId = sharedMemory(pet.petId(), selected, eventId, now);
        jdbc.update("UPDATE relationship_moment SET source_id=?,updated_at=? WHERE pet_id=? AND moment_type=?",
            eventId, now, pet.petId(), STORYLET);
        String content = storyletText(pet, selected);
        long messageId = message(pet.petId(), "FIRST_WEEK:STORYLET:" + eventId, content,
            metadata(STORYLET, "SHARED_MEMORY", sharedMemoryId), now);
        markDelivered(pet, STORYLET, messageId, sharedMemoryId, now);
        return Optional.of(new DeliveredMoment(messageId, STORYLET, content, sharedMemoryId, now, "SHARED_MEMORY"));
    }

    private Optional<DeliveredMoment> storyletContinuation(PetContext pet, int day, LocalDateTime now) {
        if (exists(pet.petId(), STORYLET_CONTINUATION)) return Optional.empty();
        StoryletSource source = jdbc.query("""
            SELECT r.id,r.event_id,CAST(r.structured_result_json AS CHAR),m.id memory_id,m.occurred_at
            FROM pet_event_record r JOIN shared_memory m ON m.pet_id=r.pet_id
              AND m.source_type='FIRST_WEEK_STORYLET' AND m.source_id=r.id
            WHERE r.pet_id=? AND r.event_id LIKE 'FW_%' AND r.status='COMPLETED'
            ORDER BY r.completed_at DESC,r.id DESC LIMIT 1
            """, (rs, row) -> new StoryletSource(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getLong(4),
                rs.getTimestamp(5).toLocalDateTime()), pet.petId()).stream().findFirst().orElse(null);
        if (source == null || source.occurredAt().toLocalDate().isEqual(now.toLocalDate())) return Optional.empty();
        if (!claim(pet, STORYLET_CONTINUATION, "STORYLET_EVENT", source.eventId(), day, now)) return Optional.empty();
        String title = text(source.resultJson(), "title", "那件小事");
        String content = "昨天的“" + title + "”今天已经安静下来了。我还记得第一次发现它时的样子。";
        long messageId = message(pet.petId(), "FIRST_WEEK:STORYLET_CONTINUATION:" + source.eventId(), content,
            metadata(STORYLET_CONTINUATION, "SHARED_MEMORY", source.memoryId()), now);
        markDelivered(pet, STORYLET_CONTINUATION, messageId, source.memoryId(), now);
        return Optional.of(new DeliveredMoment(messageId, STORYLET_CONTINUATION, content, source.memoryId(), now, "SHARED_MEMORY"));
    }

    private Optional<DeliveredMoment> recap(PetContext pet, int day, LocalDateTime now) {
        if (exists(pet.petId(), WEEK_RECAP) || !claim(pet, WEEK_RECAP, "FIRST_WEEK_FACTS", null, day, now)) return Optional.empty();
        List<String> facts = recapFacts(pet.petId());
        if (facts.size() < 2) {
            failClaim(pet.petId(), WEEK_RECAP, now);
            return Optional.empty();
        }
        List<String> chosen = facts.stream().limit(5).toList();
        String content = recapText(pet, chosen);
        long memoryId = recapMemory(pet.petId(), chosen, content, now);
        long messageId = message(pet.petId(), "FIRST_WEEK:RECAP", "我把我们认识的第一周收进了一段共同回忆。", metadata(WEEK_RECAP, "SHARED_MEMORY", memoryId), now);
        markDelivered(pet, WEEK_RECAP, messageId, memoryId, now);
        analytics.recordAfterCommit(command(AnalyticsEventType.FIRST_WEEK_RECAP_CREATED, pet.petId(), WEEK_RECAP, day,
            "FIRST_WEEK_FACTS", true, "IN_APP"));
        return Optional.of(new DeliveredMoment(messageId, WEEK_RECAP, "我把我们认识的第一周收进了一段共同回忆。", memoryId, now, "SHARED_MEMORY"));
    }

    private List<String> recapFacts(long petId) {
        List<String> facts = new ArrayList<>();
        if (count("SELECT COUNT(*) FROM pet_chat_message WHERE pet_id=? AND role='USER'", petId) > 0) facts.add("你第一次来和我说话");
        String care = jdbc.query("SELECT action_type FROM pet_care_interaction WHERE pet_id=? ORDER BY occurred_at ASC,id ASC LIMIT 1",
            (rs, row) -> rs.getString(1), petId).stream().findFirst().orElse(null);
        if (care != null) facts.add(switch (care) {
            case "FEED" -> "你第一次认真给我准备了吃的";
            case "PLAY" -> "你第一次陪我玩了一会儿";
            case "KEEP_COMPANY" -> "你第一次安静陪在我身边";
            default -> "你第一次轻轻摸了摸我";
        });
        String event = jdbc.query("""
            SELECT COALESCE(JSON_UNQUOTE(JSON_EXTRACT(d.definition_json,'$.title')),r.event_id)
            FROM pet_event_record r JOIN event_definition d ON d.id=r.event_definition_id
            WHERE r.pet_id=? AND r.status='COMPLETED' AND d.event_type='MAIN_STORY'
            ORDER BY r.completed_at ASC,r.id ASC LIMIT 1
            """, (rs, row) -> rs.getString(1), petId).stream().findFirst().orElse(null);
        if (event != null) facts.add("你陪我经历了“" + event + "”");
        if (count("SELECT COUNT(*) FROM relationship_moment WHERE pet_id=? AND moment_type=? AND delivered_at IS NOT NULL", petId, FUTURE_PLAN_FOLLOW_UP) > 0) {
            facts.add("你说过的重要安排，我后来也记得问了结果");
        }
        String storylet = jdbc.query("SELECT title FROM shared_memory WHERE pet_id=? AND generation_reason='FIRST_WEEK_STORYLET' ORDER BY id ASC LIMIT 1",
            (rs, row) -> rs.getString(1), petId).stream().findFirst().orElse(null);
        if (storylet != null) facts.add("我把“" + storylet + "”留在了我们共同的记忆里");
        return facts.stream().distinct().toList();
    }

    private boolean claim(PetContext pet, String type, String sourceType, Long sourceId, int day, LocalDateTime now) {
        try {
            return jdbc.update("""
                INSERT INTO relationship_moment(pet_id,moment_type,source_type,source_id,relationship_day,eligible_at,status,channel)
                VALUES (?,?,?,?,?,?,'PENDING','IN_APP')
                """, pet.petId(), type, sourceType, sourceId, day, now) == 1;
        } catch (DuplicateKeyException ignored) {
            return false;
        }
    }

    private void markDelivered(PetContext pet, String type, Long messageId, Long memoryId, LocalDateTime now) {
        int day = relationshipDay(pet.petId(), now.toLocalDate());
        jdbc.update("UPDATE relationship_moment SET status='DELIVERED',delivered_at=?,message_id=?,shared_memory_id=?,updated_at=? WHERE pet_id=? AND moment_type=?",
            now, messageId, memoryId, now, pet.petId(), type);
        String sourceType = jdbc.query("SELECT source_type FROM relationship_moment WHERE pet_id=? AND moment_type=?",
            (rs, row) -> rs.getString(1), pet.petId(), type).stream().findFirst().orElse("UNKNOWN");
        analytics.recordAfterCommit(command(AnalyticsEventType.RELATIONSHIP_MOMENT_CREATED, pet.petId(), type, day, sourceType, true, "IN_APP"));
        analytics.recordAfterCommit(command(AnalyticsEventType.RELATIONSHIP_MOMENT_DELIVERED, pet.petId(), type, day, sourceType, true, "IN_APP"));
        if (FUTURE_PLAN_FOLLOW_UP.equals(type)) {
            analytics.recordAfterCommit(command(AnalyticsEventType.MEMORY_PAYOFF_DELIVERED, pet.petId(), type, day, sourceType, true, "IN_APP"));
        }
    }

    private boolean exists(long petId, String type) {
        return count("SELECT COUNT(*) FROM relationship_moment WHERE pet_id=? AND moment_type=?", petId, type) > 0;
    }

    private boolean highValueMomentAlreadyToday(long petId, LocalDateTime now) {
        LocalDateTime start = now.toLocalDate().atStartOfDay();
        return count("SELECT COUNT(*) FROM relationship_moment WHERE pet_id=? AND delivered_at>=?", petId, start) > 0
            || count("SELECT COUNT(*) FROM pet_chat_message WHERE pet_id=? AND message_type='PROACTIVE' AND related_event_record_id IS NOT NULL AND created_at>=?", petId, start) > 0;
    }

    private boolean quietMomentWindow(LocalDateTime now) { return now.getHour() >= 8 && now.getHour() < 22; }

    private long eventRecord(PetContext pet, long definitionId, Storylet storylet, LocalDateTime now) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO pet_event_record(pet_id,event_definition_id,event_id,event_version,chapter_id,chapter_cycle,status,
                    trigger_time,completed_at,structured_result_json,ai_generation_status,idempotency_key)
                VALUES (?,?,?,1,'FIRST_WEEK',?,'COMPLETED',?,?,CAST(? AS JSON),'FALLBACK',?)
                """, Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, pet.petId()); statement.setLong(2, definitionId); statement.setString(3, storylet.eventId());
            statement.setInt(4, 1); statement.setTimestamp(5, Timestamp.valueOf(now)); statement.setTimestamp(6, Timestamp.valueOf(now));
            statement.setString(7, toJson(Map.of("storyCode", storylet.eventId(), "phase", "COMPLETED", "title", storylet.title(),
                "result", storylet.text(), "location", storylet.location(), "completedAt", now.toString())));
            statement.setString(8, "FIRST_WEEK_STORYLET:" + pet.petId());
            return statement;
        }, keys);
        Number value = keys.getKey();
        if (value != null) return value.longValue();
        return jdbc.query("SELECT id FROM pet_event_record WHERE pet_id=? AND idempotency_key=?", (rs, row) -> rs.getLong(1),
            pet.petId(), "FIRST_WEEK_STORYLET:" + pet.petId()).getFirst();
    }

    private long sharedMemory(long petId, Storylet storylet, long eventId, LocalDateTime now) {
        String key = "FIRST_WEEK_STORYLET:" + eventId;
        jdbc.update("""
            INSERT IGNORE INTO shared_memory(pet_id,memory_type,generation_reason,source_type,source_id,memory_key,title,content,
                emotion,snapshot_json,importance_level,occurred_at)
            VALUES (?,'COMPANION','FIRST_WEEK_STORYLET','FIRST_WEEK_STORYLET',?,?,?,?,'WARM',CAST(? AS JSON),65,?)
            """, petId, eventId, key, storylet.title(), storylet.text(),
            toJson(Map.of("eventRecordId", eventId, "storyletType", storylet.eventId(), "title", storylet.title(), "result", storylet.text())), now);
        return jdbc.query("SELECT id FROM shared_memory WHERE pet_id=? AND memory_key=?", (rs, row) -> rs.getLong(1), petId, key).getFirst();
    }

    private long recapMemory(long petId, List<String> facts, String content, LocalDateTime now) {
        String key = "FIRST_WEEK_RECAP";
        jdbc.update("""
            INSERT IGNORE INTO shared_memory(pet_id,memory_type,generation_reason,source_type,source_id,memory_key,title,content,
                emotion,snapshot_json,importance_level,occurred_at)
            VALUES (?,'COMPANION','FIRST_WEEK_RECAP','FIRST_WEEK',NULL,?,'我们认识的第一周',?,'WARM',CAST(? AS JSON),95,?)
            """, petId, key, content, toJson(Map.of("moments", facts, "generatedFrom", "PERSISTED_FACTS")), now);
        return jdbc.query("SELECT id FROM shared_memory WHERE pet_id=? AND memory_key=?", (rs, row) -> rs.getLong(1), petId, key).getFirst();
    }

    private long message(long petId, String requestId, String content, String metadata, LocalDateTime now) {
        Long session = jdbc.query("SELECT id FROM pet_chat_session WHERE pet_id=? AND ended_at IS NULL ORDER BY id DESC LIMIT 1",
            (rs, row) -> rs.getLong(1), petId).stream().findFirst().orElse(null);
        if (session == null) {
            String sessionNo = "FIRST_WEEK_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
            jdbc.update("INSERT INTO pet_chat_session(pet_id,session_no) VALUES (?,?)", petId, sessionNo);
            session = jdbc.queryForObject("SELECT id FROM pet_chat_session WHERE session_no=?", Long.class, sessionNo);
        }
        jdbc.update("""
            INSERT INTO pet_chat_message(session_id,pet_id,request_id,role,content,message_type,structured_metadata_json,model_name,created_at)
            VALUES (?,?,?,'PET',?,'PROACTIVE',CAST(? AS JSON),'template',?)
            """, session, petId, requestId, content, metadata, now);
        jdbc.update("UPDATE pet_chat_session SET message_count=message_count+1 WHERE id=?", session);
        return jdbc.query("SELECT id FROM pet_chat_message WHERE pet_id=? AND request_id=?", (rs, row) -> rs.getLong(1), petId, requestId).getFirst();
    }

    private String welcomeText(PetContext pet, String user) {
        String addressed = user == null || user.isBlank() ? "" : user.trim() + "，";
        boolean cat = "CAT".equals(pet.species());
        boolean clingy = pet.personalityJson() != null && pet.personalityJson().contains("82");
        if (cat) return addressed + "我是" + pet.name() + "。以后我会慢慢把这里发生的小事告诉你。你最近有什么值得期待的事，也可以在想说的时候告诉我。";
        return addressed + "我是" + pet.name() + (clingy ? "！很高兴终于见到你。" : "，很高兴认识你。") + "以后我会把自己的小发现也告诉你；你最近期待什么时，也可以和我说。";
    }

    private String storyletText(PetContext pet, Storylet storylet) {
        return "CAT".equals(pet.species())
            ? "我刚刚注意到“" + storylet.title() + "”。" + storylet.text()
            : "我想和你分享一件小事：" + storylet.text();
    }

    private String recapText(PetContext pet, List<String> facts) {
        return "我们认识的第一周里，" + String.join("；", facts) + "。这些事都被我好好放在记忆里了。";
    }

    private String metadata(String type, String navigationType, Long memoryId) {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("source", type); value.put("navigationType", navigationType);
        if (memoryId != null) value.put("memoryId", memoryId);
        return toJson(value);
    }

    private void failClaim(long petId, String type, LocalDateTime now) {
        jdbc.update("UPDATE relationship_moment SET status='SKIPPED',updated_at=? WHERE pet_id=? AND moment_type=?", now, petId, type);
    }

    private int count(String sql, Object... values) {
        Integer value = jdbc.queryForObject(sql, Integer.class, values);
        return value == null ? 0 : value;
    }

    private ZoneId zoneForPet(long petId) {
        String timezone = jdbc.query("SELECT u.timezone FROM pet p JOIN `user` u ON u.id=p.user_id WHERE p.id=?",
            (rs, row) -> rs.getString(1), petId).stream().findFirst().orElse("Asia/Shanghai");
        try { return ZoneId.of(timezone); }
        catch (Exception ignored) { return ZoneId.of("Asia/Shanghai"); }
    }

    private String text(String raw, String field, String fallback) {
        try { String value = json.readTree(raw == null ? "{}" : raw).path(field).asText(""); return value.isBlank() ? fallback : value; }
        catch (Exception ignored) { return fallback; }
    }

    private String toJson(Object value) {
        try { return json.writeValueAsString(value); }
        catch (JsonProcessingException exception) { throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "关系时刻无法保存"); }
    }

    private AnalyticsEventService.AnalyticsEventCommand command(AnalyticsEventType type, long petId, String momentType,
                                                                 int day, String sourceType, boolean success, String channel) {
        Long userId = jdbc.query("SELECT user_id FROM pet WHERE id=?", (rs, row) -> rs.getLong(1), petId).stream().findFirst().orElse(null);
        String species = jdbc.query("SELECT species FROM pet WHERE id=?", (rs, row) -> rs.getString(1), petId).stream().findFirst().orElse("UNKNOWN");
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("species", species); values.put("relationship_day", day); values.put("source_type", sourceType); values.put("channel", channel);
        if (type != AnalyticsEventType.FIRST_WEEK_RECAP_CREATED && type != AnalyticsEventType.FIRST_WEEK_RECAP_OPENED) values.put("moment_type", momentType);
        if (type == AnalyticsEventType.RELATIONSHIP_MOMENT_DELIVERED || type == AnalyticsEventType.MEMORY_PAYOFF_DELIVERED || type == AnalyticsEventType.FIRST_WEEK_RECAP_CREATED) values.put("success", success);
        return new AnalyticsEventService.AnalyticsEventCommand(type, AnalyticsEventService.deterministicId(type, petId + ":" + momentType),
            userId, petId, null, null, null, null, values);
    }

    public record PetContext(long userId, long petId, String species, String name, String personalityJson, ZoneId zone) {}
    public record DeliveredMoment(long messageId, String type, String content, Long sharedMemoryId, LocalDateTime createdAt, String navigationType) {}
    private record Storylet(String eventId, String title, String text, String location) {}
    private record StoryletSource(long eventId, String eventCode, String resultJson, long memoryId, LocalDateTime occurredAt) {}
    private record MomentRow(long id, String type, int relationshipDay) {}
}
