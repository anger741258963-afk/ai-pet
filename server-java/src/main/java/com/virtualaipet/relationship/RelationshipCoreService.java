package com.virtualaipet.relationship;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.virtualaipet.api.ApiException;
import com.virtualaipet.api.UiFactText;
import com.virtualaipet.memory.MemoryStatus;
import com.virtualaipet.memory.MemoryType;
import com.virtualaipet.time.AppClock;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Server-authoritative F17 facts: memories, touch learning and emotional state. */
@Service
public class RelationshipCoreService {
    private static final Logger log = LoggerFactory.getLogger(RelationshipCoreService.class);
    private static final List<String> SUPPORTED_REGIONS = List.of("HEAD", "CHEEK");
    private static final ConcurrentHashMap<String, Object> TOUCH_REQUEST_LOCKS = new ConcurrentHashMap<>();
    private static final Map<String, Integer> EMOTION_PRIORITY = Map.of(
        "CALM", 0, "MISS", 1, "HAPPY", 2, "EXPECTANT", 3, "PROUD", 3,
        "RELIEVED", 3, "CURIOUS", 2, "TIRED", 4, "NERVOUS", 5, "WRONGED", 6);
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final AppClock clock;
    private final PetPreferenceInsightService preferenceInsights;

    public RelationshipCoreService(JdbcTemplate jdbc, ObjectMapper json, AppClock clock,
                                   PetPreferenceInsightService preferenceInsights) {
        this.jdbc = jdbc; this.json = json; this.clock = clock; this.preferenceInsights = preferenceInsights;
    }

    public List<MemoryView> memories(String petNo) {
        Pet pet = pet(petNo);
        expire(pet.id(), now(pet));
        return jdbc.query("""
            SELECT id,memory_type,subject,CAST(structured_content AS CHAR) content,memory_status,
                   is_user_confirmed,is_important,sensitivity_level,created_at,updated_at,version
            FROM pet_memory WHERE pet_id=? AND memory_status IN ('ACTIVE','CANDIDATE')
              AND sensitivity_level <> 'SENSITIVE'
            ORDER BY is_important DESC,is_user_confirmed DESC,importance DESC,updated_at DESC,id DESC
            """, (rs, n) -> memory(rs.getLong("id"), rs.getString("memory_type"), rs.getString("subject"),
            rs.getString("content"), rs.getString("memory_status"), rs.getBoolean("is_user_confirmed"),
            rs.getBoolean("is_important"), rs.getTimestamp("created_at").toLocalDateTime(),
            rs.getTimestamp("updated_at").toLocalDateTime(), rs.getInt("version"), pet.name()), pet.id()).stream()
            .filter(Objects::nonNull)
            .toList();
    }

    @Transactional
    public MemoryView confirm(String petNo, long memoryId) { return changeStatus(petNo, memoryId, "ACTIVE", true, null, null); }

    @Transactional
    public MemoryView update(String petNo, long memoryId, String content, Integer version) {
        if (content == null || content.trim().isBlank() || content.trim().length() > 240) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "记忆内容需要为 1 至 240 个字符");
        }
        MemoryView existing = requireMemory(pet(petNo).id(), memoryId);
        if (version != null && version != existing.version()) throw new ApiException(HttpStatus.CONFLICT, "这条记忆已更新，请重新读取后再修改");
        Map<String, Object> value = new LinkedHashMap<>(read(existing.rawContent()));
        value.put("text", content.trim()); value.put("summary", content.trim()); value.put("sourceText", content.trim()); value.put("displayText", content.trim());
        int changed = jdbc.update("UPDATE pet_memory SET structured_content=CAST(? AS JSON),memory_status='ACTIVE',is_user_confirmed=1,version=version+1,updated_at=NOW(3) WHERE id=? AND pet_id=? AND version=?",
            write(value), memoryId, pet(petNo).id(), existing.version());
        if (changed != 1) throw new ApiException(HttpStatus.CONFLICT, "这条记忆已更新，请重新读取后再修改");
        return requireMemory(pet(petNo).id(), memoryId);
    }

    @Transactional
    public void forget(String petNo, long memoryId) {
        Pet pet = pet(petNo);
        if (jdbc.update("UPDATE pet_memory SET memory_status='FORGOTTEN',valid_until=?,version=version+1,updated_at=NOW(3) WHERE id=? AND pet_id=? AND memory_status NOT IN ('FORGOTTEN','REJECTED')", now(pet), memoryId, pet.id()) == 0) {
            requireMemory(pet.id(), memoryId);
        }
    }

    @Transactional
    public MemoryView important(String petNo, long memoryId, boolean value) {
        Pet pet = pet(petNo);
        MemoryView existing = requireMemory(pet.id(), memoryId);
        if (!existing.confirmed()) throw new ApiException(HttpStatus.BAD_REQUEST, "确认记住后才能标记重要");
        jdbc.update("UPDATE pet_memory SET is_important=?,version=version+1,updated_at=NOW(3) WHERE id=? AND pet_id=?", value, memoryId, pet.id());
        return requireMemory(pet.id(), memoryId);
    }

    public TouchProfile profile(String petNo) {
        Pet pet = pet(petNo); ensureTouchRows(pet);
        return new TouchProfile(SUPPORTED_REGIONS.stream().map(region -> jdbc.query("""
            SELECT region_code,base_affinity,learned_affinity,interaction_count,habit_stage
            FROM pet_touch_preference WHERE pet_id=? AND region_code=?
            """, (rs, n) -> new TouchRegion(rs.getString(1), rs.getInt(2), rs.getInt(3), rs.getInt(2) + rs.getInt(3), rs.getInt(4), rs.getString(5)), pet.id(), region).getFirst()).toList());
    }

    @Transactional
    public TouchResult touch(String petNo, String requestId, String rawRegion, String rawGesture, Integer durationMs) {
        return touchWithRelationshipEffect(petNo, requestId, rawRegion, rawGesture, durationMs, true);
    }

    /**
     * Records the existing touch interaction and preference learning for care actions.
     * Care owns the daily relationship budget, so it can suppress only the relationship
     * mutation while retaining the single, canonical touch history.
     */
    @Transactional
    public TouchResult touchWithRelationshipEffect(String petNo, String requestId, String rawRegion,
                                                    String rawGesture, Integer durationMs,
                                                    boolean applyRelationshipEffect) {
        // Serialize mutations for one pet in this single-node application.
        // The database unique key remains the cross-request idempotency guard.
        String lockKey = petNo;
        Object lock = TOUCH_REQUEST_LOCKS.computeIfAbsent(lockKey, ignored -> new Object());
        synchronized (lock) {
            try {
                return touchLocked(petNo, requestId, rawRegion, rawGesture, durationMs, applyRelationshipEffect);
            } finally {
                TOUCH_REQUEST_LOCKS.remove(lockKey, lock);
            }
        }
    }

    private TouchResult touchLocked(String petNo, String requestId, String rawRegion, String rawGesture,
                                    Integer durationMs, boolean applyRelationshipEffect) {
        Pet pet = pet(petNo);
        String region = normalizeRegion(rawRegion);
        String gesture = normalizeGesture(rawGesture);
        if (requestId == null || requestId.isBlank()) throw new ApiException(HttpStatus.BAD_REQUEST, "触摸请求缺少 requestId");
        ensureTouchRows(pet);
        TouchResult replay = jdbc.query("SELECT accepted,reaction_code,region_code FROM pet_touch_interaction WHERE pet_id=? AND request_id=?",
            (rs, n) -> new TouchResult(rs.getBoolean(1), rs.getString(2), reactionText(rs.getString(2), pet.name()), animation(rs.getString(2)), 0, rs.getString(3)), pet.id(), requestId).stream().findFirst().orElse(null);
        if (replay != null) return replay;
        LocalDateTime now = now(pet);
        boolean cooldown = jdbc.queryForObject("SELECT COUNT(*) FROM pet_touch_interaction WHERE pet_id=? AND occurred_at>?", Integer.class, pet.id(), now.minusSeconds(1)) > 0;
        TouchRegion preference = profile(petNo).regions().stream().filter(item -> item.region().equals(region)).findFirst().orElseThrow();
        boolean accepted = !cooldown;
        String reaction = accepted ? (preference.effectiveAffinity() >= 58 ? "PLEASED" : "SENSITIVE") : "COOLDOWN";
        try {
            jdbc.update("INSERT INTO pet_touch_interaction(pet_id,request_id,region_code,gesture_code,duration_ms,accepted,reaction_code,occurred_at) VALUES (?,?,?,?,?,?,?,?)",
                pet.id(), requestId, region, gesture, Math.max(0, Math.min(durationMs == null ? 0 : durationMs, 10_000)), accepted, reaction, now);
        } catch (DuplicateKeyException ignored) {
            // Under MySQL repeatable-read a competing transaction may not yet
            // be visible in this snapshot. The unique row has already won, so
            // return the same deterministic reaction without applying any
            // further relationship mutation or recursively querying forever.
            return new TouchResult(accepted, reaction, reactionText(reaction, pet.name()), animation(reaction), 0, region);
        }
        if (accepted) {
            int learnedDelta = preference.interactionCount() > 0 && preference.interactionCount() % 6 == 0 ? 1 : 0;
            jdbc.update("UPDATE pet_touch_preference SET interaction_count=interaction_count+1,positive_interaction_count=positive_interaction_count+?,negative_interaction_count=negative_interaction_count+?,learned_affinity=LEAST(20,learned_affinity+?),last_interacted_at=?,last_positive_at=CASE WHEN ? THEN ? ELSE last_positive_at END,version=version+1 WHERE pet_id=? AND region_code=?",
                "PLEASED".equals(reaction) ? 1 : 0, "SENSITIVE".equals(reaction) ? 1 : 0, learnedDelta, now, "PLEASED".equals(reaction), now, pet.id(), region);
            advanceHabit(pet, region, now);
            int negative = jdbc.queryForObject("SELECT negative_interaction_count FROM pet_touch_preference WHERE pet_id=? AND region_code=?", Integer.class, pet.id(), region);
            if (applyRelationshipEffect) {
                if ("PLEASED".equals(reaction)) applyEmotion(pet.id(), "HAPPY", "POSITIVE_TOUCH", now, 35, 2);
                else applyEmotion(pet.id(), negative >= 2 ? "WRONGED" : "NERVOUS", "UNCOMFORTABLE_TOUCH", now, negative >= 2 ? 42 : 24, 2);
                markContact(pet.id(), now, "PLEASED".equals(reaction));
            }
        }
        return new TouchResult(accepted, reaction, reactionText(reaction, pet.name()), animation(reaction), accepted ? 1 : 0, region);
    }

    /** Called from the normal state read path: it can create only one safe, in-app emotion message each day. */
    @Transactional
    public ProactiveEmotion proactiveForState(long petId, String petName, String personality, String timezone,
                                               boolean blockedByEvent) {
        ZoneId zone = zone(timezone); LocalDateTime now = clock.now(zone); LocalDate today = now.toLocalDate();
        ensureRelationship(petId, now);
        normalizeExpiredEmotion(petId, now);
        if (blockedByEvent || now.getHour() < 8 || now.getHour() >= 22) return null;
        Relation relation = jdbc.query("SELECT familiarity,last_meaningful_contact_at,last_expressed_at,proactive_emotion_enabled FROM pet_relationship_state WHERE pet_id=? FOR UPDATE",
            (rs, n) -> new Relation(rs.getInt(1), time(rs.getTimestamp(2)), time(rs.getTimestamp(3)), rs.getBoolean(4)), petId).getFirst();
        if (!relation.enabled() || relation.familiarity() < 12 || relation.lastContact() == null || relation.lastContact().plusHours(18).isAfter(now)
            || (relation.lastExpressed() != null && relation.lastExpressed().toLocalDate().equals(today))) return null;
        String requestId = "EMOTION_MISS:" + today;
        Long existing = jdbc.query("SELECT id FROM pet_chat_message WHERE pet_id=? AND request_id=?", (rs, n) -> rs.getLong(1), petId, requestId).stream().findFirst().orElse(null);
        if (existing != null) return null;
        long session = openSession(petId);
        String content = "INDEPENDENT".equals(personalityCode(personality))
            ? "刚才有一点想起你，不过我也有好好做自己的事。你有空时，再来和我说说话吧。"
            : "刚才有一点想你，不过我也有好好待着。看到你回来，我会很开心。";
        jdbc.update("INSERT INTO pet_chat_message(session_id,pet_id,request_id,role,content,message_type,structured_metadata_json,model_name,created_at) VALUES (?,?,?,'PET',?,'PROACTIVE',JSON_OBJECT('source','EMOTION_MISS','navigationType','CHAT_MESSAGE'),'template',?)",
            session, petId, requestId, content, now);
        jdbc.update("UPDATE pet_chat_session SET message_count=message_count+1 WHERE id=?", session);
        applyEmotion(petId, "MISS", "LONG_NO_CONTACT", now, 52, 6);
        jdbc.update("UPDATE pet_relationship_state SET last_expressed_at=?,version=version+1 WHERE pet_id=?", now, petId);
        Long id = jdbc.queryForObject("SELECT id FROM pet_chat_message WHERE pet_id=? AND request_id=?", Long.class, petId, requestId);
        return new ProactiveEmotion(id, content, now, "EMOTION_MISS");
    }

    public ProactiveEmotion latestRelationshipProactive(long petId, String timezone) {
        LocalDateTime cutoff = clock.now(zone(timezone)).minusHours(48);
        return jdbc.query("""
            SELECT id,content,created_at,JSON_UNQUOTE(JSON_EXTRACT(structured_metadata_json,'$.source')) source
            FROM pet_chat_message
            WHERE pet_id=? AND message_type='PROACTIVE'
              AND JSON_UNQUOTE(JSON_EXTRACT(structured_metadata_json,'$.source')) IN ('TOUCH_HABIT_NOTICE','EMOTION_MISS')
              AND created_at>=?
              AND NOT EXISTS (SELECT 1 FROM pet_relationship_state state
                              WHERE state.pet_id=pet_chat_message.pet_id
                                AND state.last_expressed_at IS NOT NULL
                                AND state.last_expressed_at>=pet_chat_message.created_at)
            ORDER BY id DESC LIMIT 1
            """, (rs, n) -> new ProactiveEmotion(rs.getLong(1), rs.getString(2), rs.getTimestamp(3).toLocalDateTime(), rs.getString(4)), petId, cutoff)
            .stream().findFirst().orElse(null);
    }

    public List<String> context(long petId, String message) { return context(petId, message, 3); }

    /** A bounded, non-sensitive prompt slice; never return forgotten or candidate facts. */
    public List<String> context(long petId, String message, int limit) {
        if (limit <= 0) return List.of();
        String lower = message == null ? "" : message.toLowerCase(Locale.ROOT);
        List<String> memories = jdbc.query("""
            SELECT memory_type,subject,CAST(structured_content AS CHAR) content FROM pet_memory
            WHERE pet_id=? AND memory_status='ACTIVE' AND is_user_confirmed=1
              AND sensitivity_level <> 'SENSITIVE' AND (valid_until IS NULL OR valid_until>=NOW(3))
            ORDER BY is_important DESC,updated_at DESC LIMIT ?
            """, (rs, n) -> UiFactText.memoryTextOrNull(rs.getString("memory_type"), rs.getString("subject"),
                read(rs.getString("content"))).orElse(null), petId, Math.min(3, limit));
        memories = memories.stream().filter(Objects::nonNull).toList();
        if (lower.contains("摸") || lower.contains("互动")) memories = memories.stream().filter(value -> value.contains("摸") || value.contains("习惯")).toList();
        return memories.stream().limit(limit).toList();
    }

    @Transactional
    public void recordMeaningfulChat(long petId, LocalDateTime at) {
        ensureRelationship(petId, at);
        String before = stage(petId);
        jdbc.update("UPDATE pet_relationship_state SET bond=LEAST(100,bond+1),trust=LEAST(100,trust+1),familiarity=LEAST(100,familiarity+1),last_meaningful_contact_at=?,version=version+1 WHERE pet_id=?", at, petId);
        preferenceInsights.recordRelationshipStageChange(petId, before, stage(petId), at, "CHAT", null);
        String emotion = jdbc.query("SELECT emotion_code FROM pet_relationship_state WHERE pet_id=?", (rs, n) -> rs.getString(1), petId).stream().findFirst().orElse("CALM");
        if ("MISS".equals(emotion)) applyEmotion(petId, "HAPPY", "USER_RETURNED", at, 38, 2);
    }

    public String stage(long petId) {
        return jdbc.query("SELECT bond,trust,familiarity FROM pet_relationship_state WHERE pet_id=?", (rs, n) -> {
            int value = rs.getInt(1) + rs.getInt(2) + rs.getInt(3);
            return value >= 72 ? "TRUSTED_COMPANION" : value >= 24 ? "FAMILIAR_COMPANION" : "NEW_COMPANION";
        }, petId).stream().findFirst().orElse("NEW_COMPANION");
    }

    /** Small, safe prompt slice. Values are labels, never internal relationship scores. */
    public Map<String, String> promptFacts(long petId) {
        Map<String, String> result = new LinkedHashMap<>();
        jdbc.query("SELECT emotion_code,emotion_cause_type FROM pet_relationship_state WHERE pet_id=?", (rs, n) -> {
            result.put("currentEmotion", rs.getString(1));
            result.put("emotionCause", rs.getString(2));
            return 0;
        }, petId);
        jdbc.query("SELECT region_code,habit_stage FROM pet_touch_preference WHERE pet_id=? AND habit_stage<>'NEW' ORDER BY interaction_count DESC LIMIT 1", (rs, n) -> {
            result.put("touchHabit", regionText(rs.getString(1)) + " · " + rs.getString(2));
            return 0;
        }, petId);
        result.putAll(preferenceInsights.promptFacts(petId));
        return Map.copyOf(result);
    }

    private void advanceHabit(Pet pet, String region, LocalDateTime now) {
        int days = jdbc.queryForObject("SELECT COUNT(DISTINCT DATE(occurred_at)) FROM pet_touch_interaction WHERE pet_id=? AND region_code=? AND accepted=1", Integer.class, pet.id(), region);
        int count = jdbc.queryForObject("SELECT interaction_count FROM pet_touch_preference WHERE pet_id=? AND region_code=?", Integer.class, pet.id(), region);
        String stage = days >= 5 && count >= 12 ? "PREFERRED" : days >= 3 && count >= 6 ? "FAMILIAR" : days >= 2 && count >= 3 ? "NOTICED" : "NEW";
        String previous = jdbc.queryForObject("SELECT habit_stage FROM pet_touch_preference WHERE pet_id=? AND region_code=?", String.class, pet.id(), region);
        jdbc.update("UPDATE pet_touch_preference SET habit_stage=? WHERE pet_id=? AND region_code=?", stage, pet.id(), region);
        if (!"NEW".equals(stage)) {
            long memoryId = upsertHabitMemory(pet, region, stage, now);
            if (!stage.equals(previous)) createTouchHabitNotice(pet, region, stage, memoryId, now);
            if ("PREFERRED".equals(stage)) preferenceInsights.revealTouchPreference(pet.id(), region, now);
        }
    }

    private long upsertHabitMemory(Pet pet, String region, String stage, LocalDateTime now) {
        String key = "INTERACTION_HABIT:" + region;
        String text = "你慢慢形成了摸我" + regionText(region) + "的习惯。";
        int updated = jdbc.update("UPDATE pet_memory SET structured_content=JSON_SET(structured_content,'$.text',?,'$.summary',?,'$.habitStage',?),memory_status='ACTIVE',is_user_confirmed=1,updated_at=NOW(3) WHERE pet_id=? AND dedup_key=? AND memory_status='ACTIVE'", text, text, stage, pet.id(), key);
        if (updated == 0) jdbc.update("INSERT INTO pet_memory(pet_id,memory_type,subject,structured_content,importance,emotion,confidence,memory_status,valid_from,recall_tags,dedup_key,is_user_confirmed) VALUES (?,?,?,JSON_OBJECT('text',?,'summary',?,'region',?,'habitStage',?),70,'HAPPY',1,'ACTIVE',?,JSON_ARRAY('TOUCH',?),?,1)",
            pet.id(), MemoryType.INTERACTION_HABIT.name(), "TOUCH_" + region, text, text, region, stage, now, region, key);
        return jdbc.queryForObject("SELECT id FROM pet_memory WHERE pet_id=? AND dedup_key=? AND memory_status='ACTIVE'", Long.class, pet.id(), key);
    }

    private void createTouchHabitNotice(Pet pet, String region, String stage, long memoryId, LocalDateTime now) {
        ensureRelationship(pet.id(), now);
        String requestId = "TOUCH_HABIT:" + region + ":" + stage;
        String text = interactionHabitNoticeText(region, stage);
        try {
            long session = openSession(pet.id());
            jdbc.update("INSERT INTO pet_chat_message(session_id,pet_id,request_id,role,content,message_type,structured_metadata_json,model_name,created_at) VALUES (?,?,?,'PET',?,'INTERACTION_HABIT',JSON_OBJECT('source','TOUCH_HABIT_NOTICE','insightType','INTERACTION_HABIT','sourceType','PET_MEMORY','sourceId',?,'navigationType','PET_PREFERENCES'),'template',?)",
                session, pet.id(), requestId, text, memoryId, now);
            jdbc.update("UPDATE pet_chat_session SET message_count=message_count+1 WHERE id=?", session);
            jdbc.update("UPDATE pet_relationship_state SET last_expressed_at=?,version=version+1 WHERE pet_id=?", now, pet.id());
        } catch (DuplicateKeyException ignored) { }
    }

    private void ensureTouchRows(Pet pet) { for (String region : SUPPORTED_REGIONS) jdbc.update("INSERT IGNORE INTO pet_touch_preference(pet_id,region_code,base_affinity) VALUES (?,?,?)", pet.id(), region, baseAffinity(personalityCode(pet.personality()), region)); }
    static String interactionHabitNoticeText(String region, String stage) {
        return switch (stage) {
            case "NOTICED" -> "我发现你好像常常会轻轻摸摸我的" + regionText(region) + "。";
            case "FAMILIAR" -> "我已经有点习惯你摸我的" + regionText(region) + "了。";
            default -> "你最近常常摸摸我的" + regionText(region) + "，我已经慢慢习惯啦。";
        };
    }
    private void ensureRelationship(long petId, LocalDateTime now) { jdbc.update("INSERT IGNORE INTO pet_relationship_state(pet_id,last_meaningful_contact_at) VALUES (?,?)", petId, now); }
    private void markContact(long petId, LocalDateTime now, boolean positive) { ensureRelationship(petId, now); String before=stage(petId); jdbc.update("UPDATE pet_relationship_state SET familiarity=LEAST(100,familiarity+1),bond=LEAST(100,bond+?),comfort=LEAST(100,comfort+1),last_meaningful_contact_at=?,last_positive_interaction_at=CASE WHEN ? THEN ? ELSE last_positive_interaction_at END,version=version+1 WHERE pet_id=?", positive ? 2 : 0, now, positive, now, petId); preferenceInsights.recordRelationshipStageChange(petId,before,stage(petId),now,"TOUCH",null); }
    /** One centralized precedence gate prevents ordinary feedback from overwriting a stronger state. */
    private void applyEmotion(long petId, String code, String cause, LocalDateTime now, int intensity, int hours) {
        ensureRelationship(petId, now);
        Emotion current = jdbc.query("SELECT emotion_code,emotion_expires_at FROM pet_relationship_state WHERE pet_id=? FOR UPDATE",
            (rs, n) -> new Emotion(rs.getString(1), time(rs.getTimestamp(2))), petId).getFirst();
        if (current.expiresAt() != null && current.expiresAt().isAfter(now)
            && priority(current.code()) > priority(code)) return;
        jdbc.update("UPDATE pet_relationship_state SET emotion_code=?,emotion_intensity=?,emotion_cause_type=?,emotion_started_at=?,emotion_expires_at=?,version=version+1 WHERE pet_id=?",
            code, Math.max(0, Math.min(100, intensity)), cause, now, now.plusHours(hours), petId);
    }
    private void normalizeExpiredEmotion(long petId, LocalDateTime now) {
        jdbc.update("UPDATE pet_relationship_state SET emotion_code='CALM',emotion_intensity=0,emotion_cause_type='EXPIRED',emotion_started_at=?,emotion_expires_at=NULL,version=version+1 WHERE pet_id=? AND emotion_expires_at IS NOT NULL AND emotion_expires_at<?", now, petId, now);
    }
    private int priority(String code) { return EMOTION_PRIORITY.getOrDefault(code, 0); }
    private void expire(long petId, LocalDateTime now) { jdbc.update("UPDATE pet_memory SET memory_status='EXPIRED',updated_at=NOW(3) WHERE pet_id=? AND memory_status IN ('ACTIVE','CANDIDATE') AND valid_until IS NOT NULL AND valid_until<?", petId, now); }
    private MemoryView changeStatus(String petNo, long id, String status, boolean confirmed, String content, Integer version) {
        Pet pet = pet(petNo);
        requireMemory(pet.id(), id);
        jdbc.update("""
            UPDATE pet_memory SET memory_status=?,is_user_confirmed=?,version=version+1,updated_at=NOW(3)
            WHERE id=? AND pet_id=? AND NOT (memory_status=? AND is_user_confirmed=?)
            """, status, confirmed, id, pet.id(), status, confirmed);
        return requireMemory(pet.id(), id);
    }

    private MemoryView requireMemory(long petId, long id) {
        return jdbc.query("""
            SELECT id,memory_type,subject,CAST(structured_content AS CHAR) content,memory_status,is_user_confirmed,
                   is_important,created_at,updated_at,version
            FROM pet_memory
            WHERE pet_id=? AND id=? AND memory_status IN ('ACTIVE','CANDIDATE') AND sensitivity_level <> 'SENSITIVE'
            """, (rs, n) -> memory(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4),
            rs.getString(5), rs.getBoolean(6), rs.getBoolean(7), rs.getTimestamp(8).toLocalDateTime(),
            rs.getTimestamp(9).toLocalDateTime(), rs.getInt(10), null), petId, id).stream()
            .filter(Objects::nonNull)
            .findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "这条记忆暂时无法打开"));
    }

    private MemoryView memory(long id, String type, String subject, String raw, String status, boolean confirmed,
                              boolean important, LocalDateTime created, LocalDateTime updated, int version, String currentPetName) {
        Map<String, Object> value = read(raw);
        String group = group(type, status, confirmed, value);
        String display = display(type, subject, value, currentPetName);
        if (group == null || display == null) {
            if (visibleType(type) && display == null) {
                log.warn("Hiding relationship memory without natural display: memoryId={}, type={}", id, type);
            }
            return null;
        }
        return new MemoryView(id, group, display, status, confirmed, important, created, updated, version, raw);
    }

    /** Confirmation is the first classification gate; candidates never leak into factual groups. */
    private String group(String type, String status, boolean confirmed, Map<String, Object> content) {
        if ("CANDIDATE".equals(status) || !confirmed) return visibleType(type) ? "待你确认" : null;
        if ("USER_PREFERENCE".equals(type) && relationshipQuestion(content)) return "关于我们";
        return switch (type == null ? "" : type) {
            case "USER_FACT", "USER_PREFERENCE", "USER_CURRENT_STATE" -> "关于你";
            case "RELATIONSHIP", "RELATIONSHIP_MEMORY", "PET_ADVICE", "PROMISE", "SHARED_IMPORTANT_EVENT" -> "关于我们";
            case "INTERACTION_HABIT", "PET_PREFERENCE" -> "它形成的习惯";
            default -> null;
        };
    }

    private String display(String type, String subject, Map<String, Object> content, String currentPetName) {
        String rememberedName = string(content, "petName");
        if ("SHARED_IMPORTANT_EVENT".equals(type) && "ADOPTION".equals(subject)
            && rememberedName != null && currentPetName != null && !rememberedName.equals(currentPetName)) {
            return "我以前叫过“" + rememberedName + "”。";
        }
        return UiFactText.memoryTextOrNull(type, subject, content).orElse(null);
    }

    private boolean relationshipQuestion(Map<String, Object> content) {
        String source = string(content, "sourceText");
        return source != null && (source.contains("不喜欢我") || source.contains("不爱我") || source.contains("讨厌我") || source.contains("不要我"));
    }

    private String string(Map<String, Object> content, String key) {
        Object value = content.get(key);
        return value instanceof String text && !text.isBlank() ? text.trim() : null;
    }

    private boolean visibleType(String type) {
        return switch (type == null ? "" : type) {
            case "USER_FACT", "USER_PREFERENCE", "USER_CURRENT_STATE", "RELATIONSHIP", "RELATIONSHIP_MEMORY",
                "PET_ADVICE", "PROMISE", "SHARED_IMPORTANT_EVENT", "INTERACTION_HABIT", "PET_PREFERENCE" -> true;
            default -> false;
        };
    }
    private Map<String,Object> read(String raw){try{return json.readValue(raw,new com.fasterxml.jackson.core.type.TypeReference<LinkedHashMap<String,Object>>(){});}catch(Exception e){return new LinkedHashMap<>();}}
    private String write(Object value){try{return json.writeValueAsString(value);}catch(JsonProcessingException e){throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR,"记忆无法保存");}}
    private Pet pet(String no){return jdbc.query("SELECT p.id,p.user_id,p.name,CAST(s.personality_json AS CHAR) personality,u.timezone FROM pet p JOIN pet_state s ON s.pet_id=p.id JOIN `user` u ON u.id=p.user_id WHERE p.pet_no=? AND p.status=1",(rs,n)->new Pet(rs.getLong(1),rs.getLong(2),rs.getString(3),rs.getString(4),rs.getString(5)),no).stream().findFirst().orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"宠物不存在"));}
    private LocalDateTime now(Pet pet){return clock.now(zone(pet.timezone()));} private ZoneId zone(String value){try{return ZoneId.of(value);}catch(Exception e){return ZoneId.of("Asia/Shanghai");}} private LocalDateTime time(Timestamp value){return value==null?null:value.toLocalDateTime();}
    private String normalizeRegion(String value){String result=value==null?"":value.trim().toUpperCase(Locale.ROOT);if(!SUPPORTED_REGIONS.contains(result))throw new ApiException(HttpStatus.BAD_REQUEST,"当前互动场景不支持这个区域");return result;} private String normalizeGesture(String value){String result=value==null?"TAP":value.trim().toUpperCase(Locale.ROOT);if(!List.of("TAP","LONG_PRESS","STROKE").contains(result))throw new ApiException(HttpStatus.BAD_REQUEST,"不支持这个互动方式");return result;}
    private int baseAffinity(String personality,String region){return switch(personality){case "CLINGY"->"HEAD".equals(region)?72:64;case "INDEPENDENT"->"CHEEK".equals(region)?65:48;default->"HEAD".equals(region)?64:61;};} private String personalityCode(String raw){return raw!=null&&raw.contains("ATTACHMENT")&&raw.contains("70")?"CLINGY":raw!=null&&raw.contains("CURIOSITY")&&raw.contains("70")?"INDEPENDENT":"GENTLE";} private static String regionText(String value){return "HEAD".equals(value)?"头顶":"脸颊";} private String reactionText(String code,String name){return switch(code){case "PLEASED"->name+"舒服地眯起眼睛。";case "SENSITIVE"->name+"轻轻偏了偏头，想慢一点。";case "COOLDOWN"->name+"刚刚回应过啦，先让它缓一缓。";default->name+"注意到了你的触碰。";};} private String animation(String code){return "PLEASED".equals(code)?"HAPPY":"SENSITIVE".equals(code)?"WATCHING":"IDLE";}
    private long openSession(long petId){Long id=jdbc.query("SELECT id FROM pet_chat_session WHERE pet_id=? AND ended_at IS NULL ORDER BY id DESC LIMIT 1",(rs,n)->rs.getLong(1),petId).stream().findFirst().orElse(null);if(id!=null)return id;String no="CHAT_"+UUID.randomUUID().toString().replace("-","").substring(0,16);jdbc.update("INSERT INTO pet_chat_session(pet_id,session_no) VALUES (?,?)",petId,no);return jdbc.queryForObject("SELECT id FROM pet_chat_session WHERE session_no=?",Long.class,no);}
    public record MemoryView(long memoryId,String group,String content,String status,boolean confirmed,boolean important,LocalDateTime createdAt,LocalDateTime updatedAt,int version,String rawContent) {}
    public record TouchRegion(String region,int baseAffinity,int learnedAffinity,int effectiveAffinity,int interactionCount,String habitStage) {}
    public record TouchProfile(List<TouchRegion> regions) {}
    public record TouchResult(boolean accepted,String reactionCode,String reactionText,String animationState,int relationshipFeedback,String region) {}
    public record ProactiveEmotion(long messageId,String content,LocalDateTime createdAt,String type) {}
    private record Pet(long id,long userId,String name,String personality,String timezone) {} private record Relation(int familiarity,LocalDateTime lastContact,LocalDateTime lastExpressed,boolean enabled) {} private record Emotion(String code, LocalDateTime expiresAt) {}
}
