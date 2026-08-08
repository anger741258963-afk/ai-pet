package com.virtualaipet.memory;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.virtualaipet.api.ApiException;
import com.virtualaipet.analytics.AnalyticsEventService;
import com.virtualaipet.analytics.AnalyticsEventType;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PetMemoryService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final AnalyticsEventService analytics;

    public PetMemoryService(JdbcTemplate jdbc, ObjectMapper json, AnalyticsEventService analytics) {
        this.jdbc = jdbc;
        this.json = json;
        this.analytics = analytics;
    }

    @Transactional
    public MemoryUpsertResult upsertMemoryCandidate(long petId, MemoryCandidate candidate) {
        if (candidate.sourceMessageId() != null && !sourceMessageBelongsToPet(petId, candidate.sourceMessageId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "来源聊天消息不属于当前宠物");
        }

        // The application is deliberately single-node. Locking the parent pet
        // serializes candidate writes for that pet even on older schemas where
        // a conditional unique index for active/candidate rows is unavailable.
        lockPetForMemoryWrite(petId);
        PetMemory existing = findCurrentByDedupForUpdate(petId, candidate.dedupKey());
        if (existing != null) {
            if (sameFact(existing.structuredContentJson(), candidate) || candidate.status() != MemoryStatus.ACTIVE
                || candidate.confidence() < existingConfidence(existing.structuredContentJson())) {
                updateExisting(existing.id(), candidate);
                return new MemoryUpsertResult(existing.id(), false, true, false);
            }
            jdbc.update("""
                UPDATE pet_memory
                SET memory_status = 'SUPERSEDED', updated_at = NOW(3)
                WHERE id = ?
                """, existing.id());
            long newId = insert(candidate, petId);
            jdbc.update("""
                UPDATE pet_memory
                SET superseded_by_id = ?, updated_at = NOW(3)
                WHERE id = ?
                """, newId, existing.id());
            return created(petId, candidate, new MemoryUpsertResult(newId, true, false, true));
        }

        try {
            return created(petId, candidate, new MemoryUpsertResult(insert(candidate, petId), true, false, false));
        } catch (DuplicateKeyException ignored) {
            PetMemory duplicate = findCurrentByDedupForUpdate(petId, candidate.dedupKey());
            if (duplicate == null) throw ignored;
            return new MemoryUpsertResult(duplicate.id(), false, true, false);
        }
    }

    private MemoryUpsertResult created(long petId, MemoryCandidate candidate, MemoryUpsertResult result) {
        Long userId = jdbc.query("SELECT user_id FROM pet WHERE id=?", (rs, row) -> rs.getLong(1), petId).stream().findFirst().orElse(null);
        analytics.recordAfterCommit(new AnalyticsEventService.AnalyticsEventCommand(AnalyticsEventType.MEMORY_CREATED,
            AnalyticsEventService.deterministicId(AnalyticsEventType.MEMORY_CREATED, String.valueOf(result.memoryId())), userId, petId,
            candidate.sourceMessageId() == null ? null : String.valueOf(candidate.sourceMessageId()), null, candidate.relatedEventRecordId(), result.memoryId(),
            Map.of("memory_id", result.memoryId(), "memory_type", candidate.memoryType().name(), "displayable", candidate.status() == MemoryStatus.ACTIVE,
                "candidate", candidate.status() == MemoryStatus.CANDIDATE, "source_type", candidate.sourceMessageId() == null ? "RULE" : "CHAT")));
        return result;
    }

    public int expireMemories(long petId, LocalDateTime now) {
        return jdbc.update("""
            UPDATE pet_memory
            SET memory_status = 'EXPIRED', updated_at = NOW(3)
            WHERE pet_id = ?
              AND memory_status IN ('ACTIVE', 'CANDIDATE')
              AND valid_until IS NOT NULL
              AND valid_until < ?
            """, petId, now);
    }

    public List<PetMemory> findDueMemories(long petId, LocalDateTime now, int limit) {
        return jdbc.query("""
            SELECT id, pet_id, memory_type, subject, CAST(structured_content AS CHAR) structured_content,
                   importance, emotion, valid_from, valid_until, last_recalled_at, recall_count, dedup_key
            FROM pet_memory
            WHERE pet_id = ?
              AND memory_status = 'ACTIVE'
              AND memory_type = 'USER_UPCOMING_EVENT'
              AND COALESCE(JSON_UNQUOTE(JSON_EXTRACT(structured_content, '$.eventStatus')), 'UPCOMING') = 'UPCOMING'
              AND (valid_from IS NULL OR valid_from <= ?)
              AND (valid_until IS NULL OR valid_until >= ?)
            ORDER BY importance DESC, valid_from ASC, created_at ASC
            LIMIT ?
            FOR UPDATE
            """, (rs, rowNum) -> new PetMemory(rs.getLong("id"), rs.getLong("pet_id"),
            MemoryType.valueOf(rs.getString("memory_type")), rs.getString("subject"),
            rs.getString("structured_content"), rs.getInt("importance"), rs.getString("emotion"),
            timestamp(rs.getTimestamp("valid_from")), timestamp(rs.getTimestamp("valid_until")),
            timestamp(rs.getTimestamp("last_recalled_at")), rs.getInt("recall_count"),
            rs.getString("dedup_key")), petId, now, now, Math.max(1, Math.min(limit, 6)));
    }

    public void markRecalled(long memoryId, LocalDateTime recalledAt) {
        jdbc.update("""
            UPDATE pet_memory
            SET recall_count = recall_count + 1,
                last_recalled_at = ?,
                updated_at = NOW(3)
            WHERE id = ?
            """, recalledAt, memoryId);
    }

    public boolean recalledOnBusinessDate(PetMemory memory, LocalDate businessDate) {
        return memory.lastRecalledAt() != null && memory.lastRecalledAt().toLocalDate().equals(businessDate);
    }

    public String eventTitle(PetMemory memory) {
        return read(memory.structuredContentJson()).path("title").asText("这件事");
    }

    public String eventEmotion(PetMemory memory) {
        return read(memory.structuredContentJson()).path("emotion").asText("");
    }

    private long insert(MemoryCandidate candidate, long petId) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        String content = toJson(withMeta(candidate.structuredContent(), candidate));
        String tags = toJson(candidate.recallTags());
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO pet_memory
                    (pet_id, memory_type, subject, structured_content, importance, emotion,
                     related_event_record_id, source_message_id, confidence, memory_status, valid_from, valid_until,
                     recall_tags, dedup_key, is_user_confirmed)
                VALUES (?, ?, ?, CAST(? AS JSON), ?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS JSON), ?, ?)
                """, Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, petId);
            statement.setString(2, candidate.memoryType().name());
            statement.setString(3, candidate.subject());
            statement.setString(4, content);
            statement.setInt(5, candidate.importance());
            statement.setString(6, candidate.emotion());
            setNullableLong(statement, 7, candidate.relatedEventRecordId());
            setNullableLong(statement, 8, candidate.sourceMessageId());
            statement.setDouble(9, candidate.confidence());
            statement.setString(10, candidate.status().name());
            setNullableTime(statement, 11, candidate.validFrom());
            setNullableTime(statement, 12, candidate.validUntil());
            statement.setString(13, tags);
            statement.setString(14, candidate.dedupKey());
            // A deterministic extractor only promotes explicit, stable facts.
            // Ambiguous content remains CANDIDATE until the user confirms it.
            statement.setBoolean(15, candidate.status() == MemoryStatus.ACTIVE);
            return statement;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "记忆写入后未返回ID");
        return key.longValue();
    }

    private void updateExisting(long memoryId, MemoryCandidate candidate) {
        jdbc.update("""
            UPDATE pet_memory
            SET source_message_id = COALESCE(?, source_message_id),
                confidence = GREATEST(confidence, ?),
                memory_status = CASE WHEN ? = 'ACTIVE' THEN 'ACTIVE' ELSE memory_status END,
                is_user_confirmed = CASE WHEN ? = 'ACTIVE' THEN 1 ELSE is_user_confirmed END,
                valid_from = COALESCE(?, valid_from),
                valid_until = COALESCE(?, valid_until),
                updated_at = NOW(3)
            WHERE id = ?
            """, candidate.sourceMessageId(), candidate.confidence(), candidate.status().name(), candidate.status().name(), candidate.validFrom(),
            candidate.validUntil(), memoryId);
    }

    private void lockPetForMemoryWrite(long petId) {
        jdbc.query("SELECT id FROM pet WHERE id=? FOR UPDATE", (rs, rowNum) -> rs.getLong(1), petId);
    }

    private PetMemory findCurrentByDedupForUpdate(long petId, String dedupKey) {
        if (dedupKey == null || dedupKey.isBlank()) return null;
        return jdbc.query("""
            SELECT id, pet_id, memory_type, subject, CAST(structured_content AS CHAR) structured_content,
                   importance, emotion, valid_from, valid_until, last_recalled_at, recall_count, dedup_key
            FROM pet_memory
            WHERE pet_id = ? AND dedup_key = ? AND memory_status IN ('ACTIVE', 'CANDIDATE')
            ORDER BY CASE memory_status WHEN 'ACTIVE' THEN 0 ELSE 1 END, id DESC
            LIMIT 1
            FOR UPDATE
            """, (rs, rowNum) -> new PetMemory(rs.getLong("id"), rs.getLong("pet_id"),
            MemoryType.valueOf(rs.getString("memory_type")), rs.getString("subject"),
            rs.getString("structured_content"), rs.getInt("importance"), rs.getString("emotion"),
            timestamp(rs.getTimestamp("valid_from")), timestamp(rs.getTimestamp("valid_until")),
            timestamp(rs.getTimestamp("last_recalled_at")), rs.getInt("recall_count"),
            rs.getString("dedup_key")), petId, dedupKey).stream().findFirst().orElse(null);
    }

    private boolean sourceMessageBelongsToPet(long petId, long sourceMessageId) {
        Long found = jdbc.query("""
            SELECT id FROM pet_chat_message WHERE id = ? AND pet_id = ?
            """, (rs, rowNum) -> rs.getLong("id"), sourceMessageId, petId).stream().findFirst().orElse(null);
        return found != null;
    }

    private boolean sameFact(String existingJson, MemoryCandidate candidate) {
        JsonNode existing = read(existingJson);
        JsonNode incoming = json.valueToTree(candidate.structuredContent());
        String existingEventType = existing.path("eventType").asText("");
        String incomingEventType = incoming.path("eventType").asText("");
        String existingEventDate = existing.path("eventDate").asText("");
        String incomingEventDate = incoming.path("eventDate").asText("");
        if (!existingEventType.isBlank() && !existingEventDate.isBlank()
            && existingEventType.equals(incomingEventType) && existingEventDate.equals(incomingEventDate)) {
            return true;
        }
        long existingTargetEvent = existing.path("targetEventRecordId").asLong(-1);
        long incomingTargetEvent = incoming.path("targetEventRecordId").asLong(-2);
        String existingAdvice = existing.path("adviceType").asText("");
        String incomingAdvice = incoming.path("adviceType").asText("");
        if (existingTargetEvent >= 0 && existingTargetEvent == incomingTargetEvent
            && !existingAdvice.isBlank() && existingAdvice.equals(incomingAdvice)) {
            return true;
        }
        return existing.path("sourceText").asText().equals(incoming.path("sourceText").asText());
    }

    private double existingConfidence(String existingJson) {
        return read(existingJson).path("confidence").asDouble(1.0);
    }

    private Map<String, Object> withMeta(Map<String, Object> content, MemoryCandidate candidate) {
        java.util.LinkedHashMap<String, Object> value = new java.util.LinkedHashMap<>(content);
        value.put("confidence", candidate.confidence());
        // `status` inside an OPEN_TOPIC is its business lifecycle; the row's
        // memory_status remains the generic persistence lifecycle.
        value.putIfAbsent("status", candidate.status().name());
        return value;
    }

    private JsonNode read(String value) {
        try {
            return json.readTree(value);
        } catch (JsonProcessingException exception) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "记忆内容无法解析");
        }
    }

    private String toJson(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "记忆内容无法保存");
        }
    }

    private LocalDateTime timestamp(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }

    private void setNullableLong(PreparedStatement statement, int index, Long value) throws java.sql.SQLException {
        if (value == null) statement.setNull(index, java.sql.Types.BIGINT);
        else statement.setLong(index, value);
    }

    private void setNullableTime(PreparedStatement statement, int index, LocalDateTime value) throws java.sql.SQLException {
        if (value == null) statement.setNull(index, java.sql.Types.TIMESTAMP);
        else statement.setTimestamp(index, Timestamp.valueOf(value));
    }
}
