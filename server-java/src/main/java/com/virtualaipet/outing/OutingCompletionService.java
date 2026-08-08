package com.virtualaipet.outing;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.virtualaipet.api.ApiException;
import com.virtualaipet.memory.MemoryCandidate;
import com.virtualaipet.memory.MemoryStatus;
import com.virtualaipet.memory.MemoryType;
import com.virtualaipet.memory.PetMemoryService;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Completes an already-started D01 outing without asking an AI to create world facts. */
@Service
public class OutingCompletionService {
    private static final String D01_EVENT_ID = "D01_FOREST_BLUE_LIGHT";

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final PetMemoryService memoryService;

    public OutingCompletionService(JdbcTemplate jdbc, ObjectMapper json, PetMemoryService memoryService) {
        this.jdbc = jdbc;
        this.json = json;
        this.memoryService = memoryService;
    }

    @Transactional
    public EventCompletionResult completeDueOuting(OutingPet pet, LocalDateTime now) {
        StateRow state = lockState(pet.id());
        if (state == null || !"OUTING".equals(state.status()) || state.expectedEndAt() == null
            || state.expectedEndAt().isAfter(now)) {
            return EventCompletionResult.none();
        }

        EventRow event = lockExecutingEvent(pet.id());
        if (event == null) return EventCompletionResult.none();
        StructuredEventResult result = structuredResultFor(event.petDecision());
        String resultJson = toJson(result.asMap());

        int updated = jdbc.update("""
            UPDATE pet_event_record
            SET status = 'COMPLETED', structured_result_json = CAST(? AS JSON),
                ai_generation_status = 'FALLBACK', completed_at = ?
            WHERE id = ? AND status = 'EXECUTING'
            """, resultJson, now, event.id());
        if (updated != 1) return EventCompletionResult.none();

        applyInventory(pet.id(), event.id(), result.itemsGranted());
        writeMemories(pet.id(), event.id(), result, now);
        expireAdvice(pet.id(), event.id(), now);
        returnPetHome(pet.id(), result.decision(), now);
        ReturnMessage returnMessage = saveEventReturn(pet, event.id(), result, now);
        return new EventCompletionResult(event.id(), result, returnMessage.messageId(), returnMessage.content());
    }

    public ReturnMessage latestEventReturn(long petId) {
        return jdbc.query("""
            SELECT id, content
            FROM pet_chat_message
            WHERE pet_id = ? AND role = 'PET' AND message_type = 'PROACTIVE'
              AND JSON_UNQUOTE(JSON_EXTRACT(structured_metadata_json, '$.source')) = 'EVENT_RETURN'
            ORDER BY id DESC LIMIT 1
            """, (rs, rowNum) -> new ReturnMessage(rs.getLong("id"), rs.getString("content")), petId)
            .stream().findFirst().orElse(null);
    }

    /** The first post-return state displays the message; the next interaction closes the transient status. */
    public boolean closeReturnedHome(long petId, LocalDateTime now) {
        return jdbc.update("""
            UPDATE pet_state
            SET current_status = 'HOME_IDLE', state_started_at = ?, last_advance_time = ?, version = version + 1
            WHERE pet_id = ? AND current_status = 'HOME_IDLE_AFTER_EVENT' AND state_started_at < ?
            """, now, now, petId, now) == 1;
    }

    private StateRow lockState(long petId) {
        return jdbc.query("""
            SELECT current_status, state_expected_end_at
            FROM pet_state WHERE pet_id = ? FOR UPDATE
            """, (rs, rowNum) -> new StateRow(rs.getString("current_status"), timestamp(rs, "state_expected_end_at")), petId)
            .stream().findFirst().orElse(null);
    }

    private EventRow lockExecutingEvent(long petId) {
        return jdbc.query("""
            SELECT id, pet_decision
            FROM pet_event_record
            WHERE pet_id = ? AND event_id = ? AND status = 'EXECUTING'
            ORDER BY id DESC LIMIT 1 FOR UPDATE
            """, (rs, rowNum) -> new EventRow(rs.getLong("id"), rs.getString("pet_decision")), petId, D01_EVENT_ID)
            .stream().findFirst().orElse(null);
    }

    public StructuredEventResult structuredResultFor(String rawDecision) {
        OutingDecision decision;
        try {
            decision = OutingDecision.valueOf(rawDecision);
        } catch (Exception exception) {
            throw new ApiException(HttpStatus.CONFLICT, "外出事件缺少有效的宠物决定");
        }
        if (decision == OutingDecision.CAREFUL_OBSERVE) {
            return new StructuredEventResult(decision.name(), "MIST_FOREST_EDGE",
                List.of(
                    fact("VISITED_FOREST_EDGE", "LOCATION_VISIT", "MIST_FOREST_EDGE"),
                    fact("FOUND_SMALL_FOOTPRINTS", "DISCOVERY", "SMALL_FOOTPRINTS"),
                    fact("SAW_FAINT_BLUE_LIGHT", "CLUE", "FAINT_BLUE_LIGHT"),
                    fact("RETURNED_SAFELY", "OUTCOME", "SAFE_RETURN")),
                List.of(), List.of("FAINT_BLUE_LIGHT", "SMALL_FOOTPRINTS"));
        }
        if (decision == OutingDecision.DEEP_EXPLORE) {
            return new StructuredEventResult(decision.name(), "MIST_FOREST_INNER_PATH",
                List.of(
                    fact("VISITED_FOREST_INNER_PATH", "LOCATION_VISIT", "MIST_FOREST_INNER_PATH"),
                    fact("FOUND_BLUE_FEATHER", "DISCOVERY", "BLUE_FEATHER"),
                    fact("HEARD_WING_SOUND", "CLUE", "UNKNOWN_WING_SOUND"),
                    fact("RETURNED_TIRED", "OUTCOME", "TIRED_RETURN")),
                List.of(new GrantedItem("BLUE_FEATHER", 1)), List.of("UNKNOWN_WING_SOUND"));
        }
        throw new ApiException(HttpStatus.CONFLICT, "只有实际外出的决定可以完成外出事件");
    }

    private Map<String, String> fact(String factCode, String type, String subject) {
        return Map.of("factCode", factCode, "type", type, "subject", subject);
    }

    private void applyInventory(long petId, long eventRecordId, List<GrantedItem> items) {
        for (GrantedItem item : items) {
            jdbc.update("""
                INSERT INTO pet_inventory
                    (pet_id, item_id, quantity, source_event_record_id, metadata_json)
                VALUES (?, ?, ?, ?, JSON_OBJECT('sourceEvent', ?))
                ON DUPLICATE KEY UPDATE
                    quantity = CASE WHEN source_event_record_id = VALUES(source_event_record_id)
                                    THEN quantity ELSE quantity + VALUES(quantity) END,
                    updated_at = NOW(3)
                """, petId, item.itemId(), item.quantity(), eventRecordId, D01_EVENT_ID);
        }
    }

    private void writeMemories(long petId, long eventRecordId, StructuredEventResult result, LocalDateTime now) {
        Map<String, Object> experience = new LinkedHashMap<>();
        experience.put("eventId", D01_EVENT_ID);
        experience.put("decision", result.decision());
        experience.put("location", result.location());
        experience.put("facts", result.facts());
        experience.put("itemsGranted", result.itemsGranted());
        memoryService.upsertMemoryCandidate(petId, new MemoryCandidate(MemoryType.PET_EXPERIENCE,
            D01_EVENT_ID, experience, 1.0, MemoryStatus.ACTIVE, 80, "CURIOUS", now, null,
            "PET_EXPERIENCE:" + D01_EVENT_ID + ":" + eventRecordId, null, eventRecordId,
            List.of(D01_EVENT_ID, "OUTING")));
        for (String clue : result.unresolvedClues()) {
            memoryService.upsertMemoryCandidate(petId, new MemoryCandidate(MemoryType.UNRESOLVED_CLUE,
                clue, Map.of("eventId", D01_EVENT_ID, "factCode", clue, "location", result.location()),
                1.0, MemoryStatus.ACTIVE, 70, "CURIOUS", now, null, "UNRESOLVED_CLUE:" + clue,
                null, eventRecordId, List.of("CLUE", D01_EVENT_ID)));
        }
    }

    private void expireAdvice(long petId, long eventRecordId, LocalDateTime now) {
        jdbc.update("""
            UPDATE pet_memory
            SET memory_status = 'EXPIRED', valid_until = ?, updated_at = NOW(3)
            WHERE pet_id = ? AND related_event_record_id = ?
              AND memory_type = 'PET_ADVICE' AND memory_status = 'ACTIVE'
            """, now, petId, eventRecordId);
    }

    private void returnPetHome(long petId, String decision, LocalDateTime now) {
        int energyCost = "DEEP_EXPLORE".equals(decision) ? 16 : 8;
        int moodGain = "DEEP_EXPLORE".equals(decision) ? 7 : 4;
        jdbc.update("""
            UPDATE pet_state
            SET current_status = 'HOME_IDLE_AFTER_EVENT', current_location = 'LAKE_HOUSE', current_action = 'IDLE',
                energy = GREATEST(0, energy - ?), mood = LEAST(100, GREATEST(0, mood + ?)),
                state_started_at = ?, state_expected_end_at = NULL, last_advance_time = ?, version = version + 1
            WHERE pet_id = ?
            """, energyCost, moodGain, now, now, petId);
    }

    private ReturnMessage saveEventReturn(OutingPet pet, long eventRecordId, StructuredEventResult result,
                                           LocalDateTime now) {
        String requestId = "EVENT_RETURN:" + eventRecordId;
        String content = returnText(pet.species(), result.decision(), hasAdvice(pet.id(), eventRecordId));
        Map<String, Object> metadata = Map.of("source", "EVENT_RETURN", "eventRecordId", eventRecordId,
            "eventId", D01_EVENT_ID, "decision", result.decision());
        try {
            long messageId = saveChatMessage(openChatSession(pet.id()), pet.id(), requestId, eventRecordId,
                content, toJson(metadata), now);
            return new ReturnMessage(messageId, content);
        } catch (DuplicateKeyException ignored) {
            return jdbc.query("SELECT id, content FROM pet_chat_message WHERE pet_id = ? AND request_id = ?",
                (rs, rowNum) -> new ReturnMessage(rs.getLong("id"), rs.getString("content")), pet.id(), requestId)
                .stream().findFirst().orElseThrow(() -> ignored);
        }
    }

    private boolean hasAdvice(long petId, long eventRecordId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM pet_memory WHERE pet_id = ? AND related_event_record_id = ? AND memory_type = 'PET_ADVICE'",
            Integer.class, petId, eventRecordId);
        return count != null && count > 0;
    }

    private String returnText(String species, String decision, boolean hadAdvice) {
        if ("DEEP_EXPLORE".equals(decision)) {
            return "DOG".equals(species)
                ? "我回来了！我在树林里面发现了一根蓝色羽毛，还听见了像翅膀一样的声音。"
                : "我回来了。我在树林里面发现了一根蓝色羽毛，还听见了像翅膀一样的声音。";
        }
        String advice = hadAdvice ? "你让我别走太远，所以我没有继续往里面走。" : "我没有继续往里面走。";
        return "我回来了。我只在树林边上看了看，那里有一些很小的脚印，还有一道很淡的蓝光。" + advice;
    }

    private Long openChatSession(long petId) {
        List<Long> existing = jdbc.query("SELECT id FROM pet_chat_session WHERE pet_id = ? AND ended_at IS NULL ORDER BY started_at DESC LIMIT 1",
            (rs, rowNum) -> rs.getLong("id"), petId);
        if (!existing.isEmpty()) return existing.getFirst();
        String sessionNo = "EVENT_" + java.util.UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase();
        jdbc.update("INSERT INTO pet_chat_session (pet_id, session_no) VALUES (?, ?)", petId, sessionNo);
        return jdbc.queryForObject("SELECT id FROM pet_chat_session WHERE session_no = ?", Long.class, sessionNo);
    }

    private long saveChatMessage(long sessionId, long petId, String requestId, long eventRecordId,
                                 String content, String metadata, LocalDateTime now) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO pet_chat_message
                    (session_id, pet_id, request_id, related_event_record_id, role, content, message_type,
                     structured_metadata_json, model_name, input_tokens, output_tokens, created_at)
                VALUES (?, ?, ?, ?, 'PET', ?, 'PROACTIVE', CAST(? AS JSON), 'template', 0, 0, ?)
                """, Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, sessionId);
            statement.setLong(2, petId);
            statement.setString(3, requestId);
            statement.setLong(4, eventRecordId);
            statement.setString(5, content);
            statement.setString(6, metadata);
            statement.setTimestamp(7, Timestamp.valueOf(now));
            return statement;
        }, keyHolder);
        jdbc.update("UPDATE pet_chat_session SET message_count = message_count + 1 WHERE id = ?", sessionId);
        Number key = keyHolder.getKey();
        if (key == null) throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "回家消息写入后未返回ID");
        return key.longValue();
    }

    private String toJson(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "事件结果无法保存");
        }
    }

    private LocalDateTime timestamp(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toLocalDateTime();
    }

    public record OutingPet(long id, String species) {}
    public record ReturnMessage(long messageId, String content) {}
    public record EventCompletionResult(long eventRecordId, StructuredEventResult result, Long messageId, String message) {
        static EventCompletionResult none() { return new EventCompletionResult(0, null, null, null); }
        public boolean completed() { return result != null; }
    }
    public record GrantedItem(String itemId, int quantity) {}
    public record StructuredEventResult(String decision, String location, List<Map<String, String>> facts,
                                        List<GrantedItem> itemsGranted, List<String> unresolvedClues) {
        Map<String, Object> asMap() {
            return Map.of("eventId", D01_EVENT_ID, "decision", decision, "location", location,
                "facts", facts, "itemsGranted", itemsGranted, "npcInteractions", List.of(),
                "unresolvedClues", unresolvedClues);
        }
    }
    private record StateRow(String status, LocalDateTime expectedEndAt) {}
    private record EventRow(long id, String petDecision) {}
}
