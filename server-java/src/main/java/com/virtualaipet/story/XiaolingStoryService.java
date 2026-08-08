package com.virtualaipet.story;

import static com.virtualaipet.api.ApiModels.*;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.virtualaipet.api.ApiException;
import com.virtualaipet.memory.MemoryCandidate;
import com.virtualaipet.memory.MemoryStatus;
import com.virtualaipet.memory.MemoryType;
import com.virtualaipet.memory.PetMemoryService;
import com.virtualaipet.story.engine.GenericStoryEngine;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Deterministic, text-only D02 story state machine. No provider is consulted here. */
@Service
public class XiaolingStoryService {
    public static final String EVENT_ID = "D02_INJURED_XIAOLING";
    private static final String D01_EVENT_ID = "D01_FOREST_BLUE_LIGHT";
    private static final String DISCOVERY = "DISCOVERY_OUTING";
    private static final String AWAITING = "AWAITING_HELP_DECISION";
    private static final String HELP = "HELP_ACTION";
    private static final String COMPLETED = "COMPLETED";

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final PetMemoryService memories;
    private final int discoveryMinutes;
    private final int helpMinutes;
    private final GenericStoryEngine generic;

    @Autowired
    public XiaolingStoryService(JdbcTemplate jdbc, ObjectMapper json, PetMemoryService memories,
                                @Value("${virtual-pet.d02.discovery-duration-minutes:60}") int discoveryMinutes,
                                @Value("${virtual-pet.d02.help-duration-minutes:60}") int helpMinutes,
                                GenericStoryEngine generic) {
        this.jdbc = jdbc;
        this.json = json;
        this.memories = memories;
        this.discoveryMinutes = Math.max(1, discoveryMinutes);
        this.helpMinutes = Math.max(1, helpMinutes);
        this.generic = generic;
    }

    /** Test/legacy constructor retained while callers migrate to the generic binding dependency. */
    XiaolingStoryService(JdbcTemplate jdbc, ObjectMapper json, PetMemoryService memories, int discoveryMinutes, int helpMinutes) {
        this(jdbc, json, memories, discoveryMinutes, helpMinutes, null);
    }

    /** Runs from state, chat and advance entry points. It is safe to call repeatedly. */
    @Transactional
    public void triggerOrAdvance(PetContext pet, LocalDateTime now) {
        State state = lockState(pet.id());
        if (state == null) return;
        StoryEvent event = lockEvent(pet.id());
        if (event == null) {
            if ("HOME_IDLE".equals(state.status()) && d01AllowsTrigger(pet.id(), now) && !hasUnfinishedMainEvent(pet.id())) {
                createDiscovery(pet, now);
            }
            return;
        }
        assertLegacy(event);
        String phase = phase(event.resultJson());
        if (!"EXECUTING".equals(event.status()) || state.expectedEndAt() == null || state.expectedEndAt().isAfter(now)) return;
        if (DISCOVERY.equals(phase)) finishDiscovery(pet, event, now);
        if (HELP.equals(phase)) finishHelp(pet, event, now);
    }

    @Transactional
    public AdviceResult applyAdvice(PetContext pet, long sourceMessageId, String message, LocalDateTime now) {
        StoryEvent event = lockEvent(pet.id());
        if (event != null) assertLegacy(event);
        if (event == null || !"WAITING_USER_CHOICE".equals(event.status()) || !AWAITING.equals(phase(event.resultJson()))) return null;
        Advice advice = classifyAdvice(message);
        if (advice == null) return null;

        memories.upsertMemoryCandidate(pet.id(), new MemoryCandidate(MemoryType.PET_ADVICE,
            "XIAOLING_HELP_ADVICE", Map.of("eventId", EVENT_ID, "adviceType", advice.name(),
                "sourceText", message, "text", "你建议我" + advice.label()), 1.0, MemoryStatus.ACTIVE,
            82, "CARING", now, null, "PET_ADVICE:" + EVENT_ID + ":" + event.id(), sourceMessageId,
            event.id(), List.of(EVENT_ID, "XIAOLING", "ADVICE")));

        Decision decision = decide(pet, advice);
        Map<String, Object> result = discoveryFacts();
        result.put("phase", HELP);
        result.put("isFinal", false);
        result.put("userAdvice", advice.name());
        result.put("petDecision", decision.name());
        jdbc.update("""
            UPDATE pet_event_record SET status='EXECUTING', choice_time=?, user_choice=?, pet_decision=?,
                matched_branch=?, structured_result_json=JSON_MERGE_PATCH(COALESCE(structured_result_json,JSON_OBJECT()),CAST(? AS JSON)), ai_generation_status='FALLBACK'
            WHERE id=? AND status='WAITING_USER_CHOICE'
            """, now, advice.name(), decision.name(), decision.name(), toJson(result), event.id());
        jdbc.update("""
            UPDATE pet_state SET current_status='OUTING', current_location='MIST_FOREST_EDGE', current_action='WALK',
                state_started_at=?, state_expected_end_at=?, last_advance_time=?, version=version+1 WHERE pet_id=?
            """, now, now.plusMinutes(helpMinutes), now, pet.id());
        return new AdviceResult(event.id(), decision, advice, decisionReply(pet.species(), decision));
    }

    public PendingDecisionView pendingDecision(long petId, String species) {
        StoryEvent event = currentEvent(petId);
        if (event != null) assertLegacy(event);
        if (event == null || !"WAITING_USER_CHOICE".equals(event.status()) || !AWAITING.equals(phase(event.resultJson()))) return null;
        return new PendingDecisionView(event.id(), EVENT_ID, "XIAOLING_HELP_DECISION",
            "我发现了一只翅膀看起来受伤的小鸟。你觉得我应该怎么办？", event.deadlineAt(), List.of(
                new QuickReplyView("TAKE_HOME", "把它带回来照顾"),
                new QuickReplyView("HELP_ON_SITE", "先留些食物，在旁边守着"),
                new QuickReplyView("KEEP_DISTANCE", "先别碰它，保持距离")));
    }

    public boolean isPendingAdvice(long petId, String message) {
        StoryEvent event = currentEvent(petId);
        if (event != null) assertLegacy(event);
        return event != null && "WAITING_USER_CHOICE".equals(event.status()) && AWAITING.equals(phase(event.resultJson()))
            && classifyAdvice(message) != null;
    }

    public DisplayStateView displayState(long petId) {
        StoryEvent event = currentEvent(petId);
        if (event != null) assertLegacy(event);
        if (event == null) return null;
        String phase = phase(event.resultJson());
        if (DISCOVERY.equals(phase) && "EXECUTING".equals(event.status()))
            return new DisplayStateView("正在外出", "它去调查昨天留下的小脚印了。", "一会儿后回来");
        if (AWAITING.equals(phase) && "WAITING_USER_CHOICE".equals(event.status()))
            return new DisplayStateView("正在等你的建议", "它发现了一只受伤的小鸟。", "等你的建议");
        if (HELP.equals(phase) && "EXECUTING".equals(event.status()))
            return new DisplayStateView("正在外出", "它正在按照商量好的办法帮助小翎。", "一会儿后回来");
        return null;
    }

    /** Answers D02 questions from stored facts, including the two non-final phases. */
    public Optional<FactReply> factReply(long petId, String rawMessage) {
        String message = lower(rawMessage);
        if (!mentionsXiaoling(message)) return Optional.empty();
        StoryEvent event = currentEvent(petId);
        if (event != null) assertLegacy(event);
        if (event == null) return Optional.of(new FactReply(null, "我现在还不认识叫小翎的小鸟。"));
        String phase = phase(event.resultJson());
        if (DISCOVERY.equals(phase)) return Optional.of(new FactReply(event.id(), "我还在找，现在还不能确定。等我回去再告诉你。"));
        if (HELP.equals(phase)) return Optional.of(new FactReply(event.id(), "我正在按我们商量的办法做，等我回来再告诉你最后怎么样了。"));
        if (AWAITING.equals(phase)) return Optional.of(new FactReply(event.id(), waitingReply(message)));
        return Optional.of(new FactReply(event.id(), completedReply(event, message)));
    }

    private boolean d01AllowsTrigger(long petId, LocalDateTime now) {
        return jdbc.query("""
            SELECT completed_at, CAST(structured_result_json AS CHAR) result_json FROM pet_event_record
            WHERE pet_id=? AND event_id=? AND status='COMPLETED' AND completed_at<?
            ORDER BY completed_at DESC LIMIT 1 FOR UPDATE
            """, (rs, rowNum) -> hasD01Clue(rs.getString("result_json")), petId, D01_EVENT_ID,
            now.toLocalDate().atStartOfDay()).stream().findFirst().orElse(false);
    }

    private boolean hasD01Clue(String value) {
        try {
            JsonNode root = json.readTree(value);
            for (JsonNode clue : root.path("unresolvedClues")) if (clue.asText().matches("FAINT_BLUE_LIGHT|SMALL_FOOTPRINTS|UNKNOWN_WING_SOUND")) return true;
            for (JsonNode fact : root.path("facts")) if (fact.path("factCode").asText().matches("SAW_FAINT_BLUE_LIGHT|FOUND_SMALL_FOOTPRINTS|HEARD_WING_SOUND")) return true;
        } catch (Exception ignored) { }
        return false;
    }

    private void createDiscovery(PetContext pet, LocalDateTime now) {
        Long definitionId = jdbc.query("SELECT id FROM event_definition WHERE event_id=? AND enabled=1 ORDER BY version DESC LIMIT 1",
            (rs, rowNum) -> rs.getLong(1), EVENT_ID).stream().findFirst().orElse(null);
        if (definitionId == null) throw new ApiException(HttpStatus.CONFLICT, "D02 事件定义尚未配置");
        String key = pet.petNo() + ":" + pet.chapterCycle() + ":" + EVENT_ID;
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("phase", DISCOVERY); result.put("isFinal", false); result.put("location", "MIST_FOREST_EDGE");
        if (generic != null) generic.definitionForNewInstance(EVENT_ID).ifPresent(definition -> {
            result.put("storyCode", definition.storyCode());
            result.put("definitionVersion", definition.version());
            result.put("engineType", "GENERIC");
        });
        try {
            jdbc.update("""
                INSERT INTO pet_event_record (pet_id,event_definition_id,event_id,event_version,chapter_id,chapter_cycle,
                    status,trigger_time,structured_result_json,ai_generation_status,idempotency_key)
                VALUES (?,?,?,1,'CHAPTER_01',?,'EXECUTING',?,CAST(? AS JSON),'FALLBACK',?)
                """, pet.id(), definitionId, EVENT_ID, pet.chapterCycle(), now, toJson(result), key);
        } catch (DuplicateKeyException ignored) { return; }
        long eventId = jdbc.queryForObject("SELECT id FROM pet_event_record WHERE idempotency_key=?", Long.class, key);
        jdbc.update("""
            UPDATE pet_state SET current_status='OUTING',current_location='MIST_FOREST_EDGE',current_action='WALK',
                state_started_at=?,state_expected_end_at=?,last_advance_time=?,version=version+1 WHERE pet_id=?
            """, now, now.plusMinutes(discoveryMinutes), now, pet.id());
        saveProactive(pet.id(), eventId, "D02_DISCOVERY_DEPARTURE:" + eventId,
            "DOG".equals(pet.species()) ? "我还是很在意昨天那道蓝光和小脚印！我再去看看，很快就回来告诉你。"
                : "我还在想着昨天那些小脚印。我想自己再去看一眼，晚点回来告诉你。", "D02_DISCOVERY_DEPARTURE", now);
    }

    private void finishDiscovery(PetContext pet, StoryEvent event, LocalDateTime now) {
        Map<String, Object> result = discoveryFacts();
        result.put("phase", AWAITING); result.put("isFinal", false);
        jdbc.update("""
            UPDATE pet_event_record SET status='WAITING_USER_CHOICE', choice_deadline_at=?, structured_result_json=JSON_MERGE_PATCH(COALESCE(structured_result_json,JSON_OBJECT()),CAST(? AS JSON))
            WHERE id=? AND status='EXECUTING'
            """, now.plusHours(4), toJson(result), event.id());
        jdbc.update("""
            UPDATE pet_state SET current_status='PREPARING_OUTING',current_location='LAKE_HOUSE',current_action='IDLE',
                state_started_at=?,state_expected_end_at=?,last_advance_time=?,version=version+1 WHERE pet_id=?
            """, now, now.plusHours(4), now, pet.id());
        saveProactive(pet.id(), event.id(), "D02_DISCOVERY_RETURN:" + event.id(), discoveryReturnText(pet.species()), "D02_DISCOVERY_RETURN", now);
    }

    private void finishHelp(PetContext pet, StoryEvent event, LocalDateTime now) {
        Decision decision = Decision.valueOf(event.petDecision());
        Map<String, Object> result = finalFacts(decision);
        int updated = jdbc.update("""
            UPDATE pet_event_record SET status='COMPLETED', structured_result_json=JSON_MERGE_PATCH(COALESCE(structured_result_json,JSON_OBJECT()),CAST(? AS JSON)),
                ai_generation_status='FALLBACK', completed_at=? WHERE id=? AND status='EXECUTING'
            """, toJson(result), now, event.id());
        if (updated != 1) return;
        updateRelation(pet.id(), event.id(), result, decision, now);
        writeMemories(pet.id(), event.id(), result, now);
        jdbc.update("""
            UPDATE pet_memory SET memory_status='EXPIRED',valid_until=?,updated_at=NOW(3)
            WHERE pet_id=? AND related_event_record_id=? AND memory_type='PET_ADVICE' AND memory_status='ACTIVE'
            """, now, pet.id(), event.id());
        jdbc.update("""
            UPDATE pet_state SET current_status='HOME_IDLE_AFTER_EVENT',current_location='LAKE_HOUSE',current_action='IDLE',
                energy=GREATEST(0,energy-8),mood=LEAST(100,mood+5),state_started_at=?,state_expected_end_at=NULL,
                last_advance_time=?,version=version+1 WHERE pet_id=?
            """, now, now, pet.id());
        saveProactive(pet.id(), event.id(), "D02_FINAL_RETURN:" + event.id(), finalReturnText(pet.species(), decision), "EVENT_RETURN", now);
    }

    private Map<String, Object> discoveryFacts() {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("npc", Map.of("npcId", "XIAO_LING", "displayName", "小翎", "npcType", "BIRD"));
        root.put("facts", List.of("DISCOVERED_XIAOLING", "XIAOLING_WING_INJURED", "XIAOLING_AFRAID", "XIAOLING_AT_FOREST_EDGE"));
        root.put("location", "MIST_FOREST_EDGE");
        return root;
    }

    private Map<String, Object> finalFacts(Decision decision) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("phase", COMPLETED); result.put("isFinal", true); result.put("decision", decision.name());
        if (decision == Decision.RESCUE_HOME) {
            result.put("facts", List.of("DISCOVERED_XIAOLING", "XIAOLING_WING_INJURED", "XIAOLING_ACCEPTED_HELP", "XIAOLING_BROUGHT_HOME", "XIAOLING_RESTING_AT_HOME"));
            result.put("npcStatus", "RECOVERING_AT_HOME"); result.put("npcLocation", "LAKE_HOUSE"); result.put("relationshipDelta", 30);
        } else if (decision == Decision.HELP_AT_FOREST) {
            result.put("facts", List.of("DISCOVERED_XIAOLING", "XIAOLING_WING_INJURED", "LEFT_FOOD_AND_WATER", "WATCHED_FROM_NEARBY", "XIAOLING_LESS_AFRAID"));
            result.put("npcStatus", "HELPING_AT_FOREST"); result.put("npcLocation", "MIST_FOREST_EDGE"); result.put("relationshipDelta", 15);
        } else {
            result.put("facts", List.of("DISCOVERED_XIAOLING", "XIAOLING_WING_INJURED", "OBSERVED_FROM_DISTANCE", "DID_NOT_TOUCH_XIAOLING", "XIAOLING_STILL_AT_FOREST"));
            result.put("npcStatus", "DISCOVERED_INJURED"); result.put("npcLocation", "MIST_FOREST_EDGE"); result.put("relationshipDelta", 3);
        }
        result.put("itemsGranted", List.of());
        return result;
    }

    public Decision determineDecision(PetContext pet, Advice advice) {
        if (advice == Advice.KEEP_DISTANCE) return personality(pet.personality(), "ATTACHMENT") >= 75 && pet.energy() >= 55
            ? Decision.HELP_AT_FOREST : Decision.OBSERVE_FROM_DISTANCE;
        if (advice == Advice.HELP_ON_SITE) return Decision.HELP_AT_FOREST;
        if (advice == Advice.TAKE_HOME) return pet.energy() < 25 || personality(pet.personality(), "CAUTION") >= 75 ? Decision.HELP_AT_FOREST : Decision.RESCUE_HOME;
        if (pet.energy() < 30 || personality(pet.personality(), "CAUTION") >= 75) return Decision.OBSERVE_FROM_DISTANCE;
        if (personality(pet.personality(), "ATTACHMENT") >= 60 && personality(pet.personality(), "COURAGE") >= 55) return Decision.RESCUE_HOME;
        return Decision.HELP_AT_FOREST;
    }

    private Decision decide(PetContext pet, Advice advice) { return determineDecision(pet, advice); }

    private int personality(String source, String key) {
        try { return json.readTree(source).path(key).asInt(50); } catch (Exception ignored) { return 50; }
    }

    private void updateRelation(long petId, long eventId, Map<String, Object> result, Decision decision, LocalDateTime now) {
        int level = (Integer) result.get("relationshipDelta");
        Map<String, Object> memory = Map.of("displayName", "小翎", "currentStatus", result.get("npcStatus"),
            "currentLocation", result.get("npcLocation"), "knownFacts", result.get("facts"), "sourceEventRecordId", eventId);
        jdbc.update("""
            INSERT INTO npc_relation (pet_id,npc_id,relationship_level,relationship_status,relationship_memory_json,last_interaction_time)
            VALUES (?,'XIAO_LING',?,'ACQUAINTANCE',CAST(? AS JSON),?)
            ON DUPLICATE KEY UPDATE relationship_level=GREATEST(relationship_level,VALUES(relationship_level)),
                relationship_status=VALUES(relationship_status),relationship_memory_json=VALUES(relationship_memory_json),
                last_interaction_time=VALUES(last_interaction_time)
            """, petId, level, toJson(memory), now);
    }

    private void writeMemories(long petId, long eventId, Map<String, Object> result, LocalDateTime now) {
        memories.upsertMemoryCandidate(petId, new MemoryCandidate(MemoryType.PET_EXPERIENCE, EVENT_ID,
            result, 1.0, MemoryStatus.ACTIVE, 88, "CARING", now, null,
            "PET_EXPERIENCE:" + EVENT_ID + ":" + eventId, null, eventId, List.of(EVENT_ID, "XIAO_LING")));
        memories.upsertMemoryCandidate(petId, new MemoryCandidate(MemoryType.NPC_RELATION, "XIAO_LING",
            Map.of("displayName", "小翎", "status", result.get("npcStatus"), "location", result.get("npcLocation"),
                "facts", result.get("facts"), "text", "我认识了一只叫小翎的小鸟。"), 1.0, MemoryStatus.ACTIVE, 80,
            "CARING", now, null, "NPC_RELATION:XIAO_LING", null, eventId, List.of("NPC", "XIAO_LING")));
    }

    private String waitingReply(String message) {
        if (contains(message, "严重", "好了吗", "治愈")) return "我只知道它的一边翅膀看起来受伤了，不能替它下医学结论。";
        if (contains(message, "在哪", "哪里")) return "它现在在薄雾树林边缘，缩在草丛旁边。";
        if (contains(message, "碰", "接触")) return "我暂时没有碰它，它很害怕陌生接近。";
        return "我发现它是一只叫小翎的小鸟，翅膀看起来受伤了，也很害怕。我还在等我们商量下一步。";
    }

    private String completedReply(StoryEvent event, String message) {
        JsonNode root = read(event.resultJson());
        String decision = root.path("decision").asText(event.petDecision());
        if (contains(message, "明天", "还会去")) return "我还没有决定，等明天再看看。";
        if (contains(message, "好了吗", "治愈", "康复", "严重")) return "我不知道它之后会恢复得怎么样；我只知道它现在还需要安静休息，不能说已经完全好了。";
        if ("RESCUE_HOME".equals(decision)) {
            if (contains(message, "哪里", "在哪")) return "小翎现在在湖边小屋，正在安静休息。";
            if (contains(message, "带回来")) return "嗯，我慢慢靠近后把它带回了湖边小屋。";
            if (contains(message, "怕")) return "它还是有点怕，不过愿意让我待在旁边。";
            return "小翎被带回湖边小屋休息了。我会慢慢陪着它，但不会把它说成已经好了。";
        }
        if ("HELP_AT_FOREST".equals(decision)) {
            if (contains(message, "带回来")) return "没有，我没有把小翎带回家；它还在树林边缘。";
            if (contains(message, "吃", "水", "食物")) return "我给它留了一点食物和水，也在旁边守了一会儿。";
            return "小翎还在薄雾树林边缘。我留了食物和水，它看起来没有刚开始那么害怕。";
        }
        if (contains(message, "碰", "接触")) return "没有，我照我们商量的保持距离，没有碰小翎。";
        return "我没有靠近小翎，它还留在薄雾树林边缘，之后会怎么样暂时没有答案。";
    }

    private void saveProactive(long petId, long eventId, String requestId, String content, String source, LocalDateTime now) {
        String safeContent = generic == null ? content : generic.safeProactiveContent(petId, requestId, content);
        try {
            long session = session(petId);
            KeyHolder keys = new GeneratedKeyHolder();
            jdbc.update(connection -> {
                PreparedStatement statement = connection.prepareStatement("""
                    INSERT INTO pet_chat_message (session_id,pet_id,request_id,related_event_record_id,role,content,message_type,
                        structured_metadata_json,model_name,input_tokens,output_tokens,created_at)
                    VALUES (?,?,?,?, 'PET',?,'PROACTIVE',CAST(? AS JSON),'template',0,0,?)
                    """, Statement.RETURN_GENERATED_KEYS);
                statement.setLong(1, session); statement.setLong(2, petId); statement.setString(3, requestId);
                statement.setLong(4, eventId); statement.setString(5, safeContent);
                statement.setString(6, toJson(Map.of("source", source, "eventId", EVENT_ID, "eventRecordId", eventId)));
                statement.setTimestamp(7, Timestamp.valueOf(now)); return statement;
            }, keys);
            jdbc.update("UPDATE pet_chat_session SET message_count=message_count+1 WHERE id=?", session);
        } catch (DuplicateKeyException ignored) { }
    }

    private StoryEvent lockEvent(long petId) { return event(petId, true); }
    private StoryEvent currentEvent(long petId) { return event(petId, false); }
    private StoryEvent event(long petId, boolean lock) {
        return jdbc.query("""
            SELECT id,status,pet_decision,choice_deadline_at,CAST(structured_result_json AS CHAR) result_json
            FROM pet_event_record WHERE pet_id=? AND event_id=? ORDER BY id DESC LIMIT 1
            """ + (lock ? " FOR UPDATE" : ""), (rs, n) -> new StoryEvent(rs.getLong("id"), rs.getString("status"),
                rs.getString("pet_decision"), timestamp(rs, "choice_deadline_at"), rs.getString("result_json")), petId, EVENT_ID)
            .stream().findFirst().orElse(null);
    }
    private State lockState(long petId) { return jdbc.query("SELECT current_status,state_expected_end_at FROM pet_state WHERE pet_id=? FOR UPDATE",
        (rs,n)->new State(rs.getString(1), timestamp(rs,"state_expected_end_at")),petId).stream().findFirst().orElse(null); }
    private boolean hasUnfinishedMainEvent(long petId) { Integer count=jdbc.queryForObject("SELECT COUNT(*) FROM pet_event_record r JOIN event_definition d ON d.id=r.event_definition_id WHERE r.pet_id=? AND d.event_type='MAIN_STORY' AND r.status IN ('PENDING','WAITING_USER_CHOICE','EXECUTING')",Integer.class,petId); return count != null && count > 0; }
    private long session(long petId) { Long existing=jdbc.query("SELECT id FROM pet_chat_session WHERE pet_id=? AND ended_at IS NULL ORDER BY started_at DESC LIMIT 1",(rs,n)->rs.getLong(1),petId).stream().findFirst().orElse(null); if(existing!=null)return existing; String no="STORY_"+UUID.randomUUID().toString().replace("-","").substring(0,16).toUpperCase(Locale.ROOT); jdbc.update("INSERT INTO pet_chat_session(pet_id,session_no) VALUES (?,?)",petId,no); return jdbc.queryForObject("SELECT id FROM pet_chat_session WHERE session_no=?",Long.class,no); }
    private String discoveryReturnText(String species) { return "DOG".equals(species) ? "我回来了！我在小脚印附近发现了一只小鸟。它一边翅膀看起来受伤了，缩在草丛旁边，也很怕我靠近。我暂时没有碰它。你觉得我接下来应该怎么办？" : "我回来了。\n\n我在小脚印附近发现了一只小鸟。它的一边翅膀看起来受伤了，缩在草丛旁边，也很怕我靠近。\n\n我暂时没有碰它。你觉得我接下来应该怎么办？"; }
    private String decisionReply(String species, Decision decision) { if(decision==Decision.RESCUE_HOME)return "我会先慢慢靠近，不吓到它。如果它愿意，我就把它带回来休息。"; if(decision==Decision.HELP_AT_FOREST)return "我先给它留一点食物和水，在旁边陪它一会儿。我不会强行碰它。"; return "好，我先不靠近。我会在远一点的地方看着，确认它暂时安全。"; }
    private String finalReturnText(String species, Decision decision) { if(decision==Decision.RESCUE_HOME)return "我回来了。\n\n我慢慢靠近以后，小翎没有再躲得那么厉害。我把它带回来了，现在它正在安静休息。\n\n它还是有点怕，但至少愿意让我待在旁边。"; if(decision==Decision.HELP_AT_FOREST)return "我回来了。\n\n我给小翎留了一点食物和水，也在旁边守了一会儿。它没有让我靠得太近，不过后来好像没那么害怕了。\n\n它现在还留在树林边上。"; return "我回来了。\n\n我照你说的没有靠近，只在远一点的地方看着。小翎还留在树林边上，我暂时不知道它之后会怎么样。"; }
    public Advice classifyAdvice(String raw) { String text=lower(raw); if(contains(text,"带回来","带回家","带回","照顾","休息"))return Advice.TAKE_HOME; if(contains(text,"留点吃","食物","水","旁边守","帮它一下"))return Advice.HELP_ON_SITE; if(contains(text,"别碰","保持距离","离远","不要吓","别介入"))return Advice.KEEP_DISTANCE; if(contains(text,"自己决定","看你怎么想","你觉得合适"))return Advice.FOLLOW_YOUR_JUDGMENT; return null; }
    private boolean mentionsXiaoling(String text) { return contains(text,"小翎","小鸟","它伤","翅膀","带回来","碰它","给它吃","给它水"); }
    private boolean contains(String value,String... terms){for(String term:terms)if(value.contains(term))return true;return false;}
    private String lower(String raw){return raw==null?"":raw.toLowerCase(Locale.ROOT);}
    private String phase(String value){return read(value).path("phase").asText("");}
    private void assertLegacy(StoryEvent event) {
        JsonNode root = read(event.resultJson());
        if ("GENERIC".equals(root.path("engineType").asText()) || root.path("definitionVersion").asInt(0) > 0) {
            throw new IllegalStateException("Legacy D02 service rejected Generic instance " + event.id());
        }
    }
    private JsonNode read(String value){try{return json.readTree(value==null?"{}":value);}catch(Exception ignored){return json.createObjectNode();}}
    private String toJson(Object value){try{return json.writeValueAsString(value);}catch(JsonProcessingException e){throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR,"D02 事实无法保存");}}
    private LocalDateTime timestamp(ResultSet rs,String column) throws java.sql.SQLException { Timestamp value=rs.getTimestamp(column);return value==null?null:value.toLocalDateTime(); }

    public record PetContext(long id, String petNo, String species, int chapterCycle, String personality, int energy, int mood) {}
    public record AdviceResult(long eventRecordId, Decision decision, Advice advice, String reply) {}
    public record FactReply(Long eventRecordId, String content) {}
    public enum Advice { TAKE_HOME("带回来照顾"), HELP_ON_SITE("原地谨慎帮助"), KEEP_DISTANCE("保持距离"), FOLLOW_YOUR_JUDGMENT("自己决定"); private final String label; Advice(String label){this.label=label;} public String label(){return label;} }
    public enum Decision { RESCUE_HOME, HELP_AT_FOREST, OBSERVE_FROM_DISTANCE }
    private record StoryEvent(long id,String status,String petDecision,LocalDateTime deadlineAt,String resultJson) {}
    private record State(String status,LocalDateTime expectedEndAt) {}
}
