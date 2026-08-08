package com.virtualaipet.story;

import static com.virtualaipet.api.ApiModels.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.virtualaipet.api.UiFactText;
import com.virtualaipet.memory.MemoryCandidate;
import com.virtualaipet.memory.MemoryStatus;
import com.virtualaipet.memory.MemoryType;
import com.virtualaipet.memory.PetMemoryService;
import com.virtualaipet.story.engine.GenericStoryEngine;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.annotation.Transactional;

/** D04 is a deterministic evidence investigation. It never attributes the thread to an NPC. */
@Service
public class BlueThreadInvestigationStoryService {
    public static final String EVENT_ID = "D04_BLUE_THREAD_INVESTIGATION";
    private static final String OBSERVATION = "CLUE_OBSERVATION";
    private static final String AWAITING = "AWAITING_INVESTIGATION_DECISION";
    private static final String ACTION = "INVESTIGATION_ACTION";
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final PetMemoryService memories;
    private final GenericStoryEngine generic;
    private final int storyDurationSeconds;

    @Autowired
    public BlueThreadInvestigationStoryService(JdbcTemplate jdbc, ObjectMapper json, PetMemoryService memories, GenericStoryEngine generic,
                                               @Value("${virtual-pet.outing.story-duration-seconds:120}") int storyDurationSeconds) {
        this.jdbc = jdbc;
        this.json = json;
        this.memories = memories;
        this.generic = generic;
        this.storyDurationSeconds = Math.max(60, Math.min(180, storyDurationSeconds));
    }
    BlueThreadInvestigationStoryService(JdbcTemplate jdbc, ObjectMapper json, PetMemoryService memories) { this(jdbc, json, memories, null, 120); }

    @Transactional
    public void triggerOrAdvance(XiaolingStoryService.PetContext pet, LocalDateTime now) {
        Event event = event(pet.id(), true);
        if (event == null) {
            String state = state(pet.id());
            if (!("HOME_IDLE".equals(state) || "HOME_IDLE_AFTER_EVENT".equals(state)) || !eligible(pet.id(), now)) return;
            Long definition = jdbc.query("SELECT id FROM event_definition WHERE event_id=? ORDER BY version DESC LIMIT 1",
                (rs, n) -> rs.getLong(1), EVENT_ID).stream().findFirst().orElse(null);
            if (definition == null) return;
            try {
                String binding = generic == null ? "{\"storyCode\":\"D04_BLUE_THREAD_INVESTIGATION\",\"phase\":\"CLUE_OBSERVATION\",\"isFinal\":false}" : generic.definitionForNewInstance(EVENT_ID).map(value -> generic.bindInstanceJson(value, OBSERVATION)).orElse("{\"storyCode\":\"D04_BLUE_THREAD_INVESTIGATION\",\"phase\":\"CLUE_OBSERVATION\",\"isFinal\":false}");
                jdbc.update("INSERT INTO pet_event_record (pet_id,event_definition_id,event_id,event_version,chapter_id,chapter_cycle,status,trigger_time,structured_result_json,ai_generation_status,idempotency_key) VALUES (?,?,?,1,'CHAPTER_01',?,'EXECUTING',?,CAST(? AS JSON),'FALLBACK',?)",
                    pet.id(), definition, EVENT_ID, pet.chapterCycle(), now, binding, pet.petNo() + ":" + pet.chapterCycle() + ":" + EVENT_ID);
            } catch (DuplicateKeyException ignored) {
                return;
            }
            jdbc.update("UPDATE pet_state SET current_status='HOME_IDLE',current_location='LAKE_HOUSE',current_action='OBSERVE',state_started_at=?,state_expected_end_at=? WHERE pet_id=?", now, now.plusSeconds(storyDurationSeconds), pet.id());
            proactive(pet.id(), id(pet.id()), "D04_CLUE_OBSERVED", "我又注意到林边有淡蓝色细线，在光线斜着照过来时会微微反光。我想先认真看一会儿。", now);
            return;
        }
        assertLegacy(event.id());
        if (!"EXECUTING".equals(event.status()) || event.expectedEndAt() == null || event.expectedEndAt().isAfter(now)) return;
        if (ACTION.equals(event.phase())) {
            finish(pet.id(), event, now);
            return;
        }
        if (!OBSERVATION.equals(event.phase())) return;
        if (jdbc.update("UPDATE pet_event_record SET status='WAITING_USER_CHOICE',choice_deadline_at=?,structured_result_json=JSON_SET(structured_result_json,'$.phase',?) WHERE id=? AND status='EXECUTING'", now.plusHours(4), AWAITING, event.id()) == 1) {
            jdbc.update("UPDATE pet_state SET current_status='HOME_IDLE',current_location='LAKE_HOUSE',current_action='IDLE',state_started_at=?,state_expected_end_at=? WHERE pet_id=?", now, now.plusHours(4), pet.id());
            proactive(pet.id(), event.id(), "D04_ASK_INVESTIGATION", "你觉得我该顺着线索继续看、只记录现场，还是先不打扰它？", now);
        }
    }

    public PendingDecisionView pending(long petId) {
        Event event = event(petId, false);
        if (event != null) assertLegacy(event.id());
        if (event == null || !"WAITING_USER_CHOICE".equals(event.status()) || !AWAITING.equals(event.phase())) return null;
        return new PendingDecisionView(event.id(), EVENT_ID, "BLUE_THREAD_INVESTIGATION_DECISION", "林边的淡蓝细线再次出现了。你觉得我该怎么调查？", event.deadline(), List.of(
            new QuickReplyView("FOLLOW_THE_TRACE", "顺着细线继续找"),
            new QuickReplyView("OBSERVE_AND_MARK", "不触碰，只记录"),
            new QuickReplyView("LEAVE_UNTOUCHED", "先不打扰现场"),
            new QuickReplyView("FOLLOW_YOUR_JUDGMENT", "让你自己判断")));
    }

    public boolean isPendingAdvice(long petId, String message) {
        Event event = event(petId, false);
        if (event != null) assertLegacy(event.id());
        return event != null && "WAITING_USER_CHOICE".equals(event.status()) && AWAITING.equals(event.phase()) && classifyAdvice(message) != null;
    }

    public DisplayStateView displayState(long petId) {
        Event event = event(petId, false);
        if (event != null) assertLegacy(event.id());
        if (event == null || "COMPLETED".equals(event.phase())) return null;
        return switch (event.phase()) {
            case OBSERVATION -> new DisplayStateView("注意到了林边的淡蓝线索", "它在湖边小屋附近观察细线的反光。", "一会儿后回来");
            case AWAITING -> new DisplayStateView("正在等你的调查建议", "它想知道该怎样面对来源不明的线索。", "等你的建议");
            case ACTION -> new DisplayStateView("正在调查林边的线索", "它在林边谨慎记录可以确认的证据。", "一会儿后回来");
            default -> null;
        };
    }

    @Transactional
    public AdviceResult advise(XiaolingStoryService.PetContext pet, long sourceMessageId, String message, LocalDateTime now) {
        Event event = event(pet.id(), true);
        if (event != null) assertLegacy(event.id());
        String advice = classifyAdvice(message);
        if (event == null || advice == null || !"WAITING_USER_CHOICE".equals(event.status()) || !AWAITING.equals(event.phase())) return null;
        String decision = decide(advice, pet.personality());
        memories.upsertMemoryCandidate(pet.id(), new MemoryCandidate(MemoryType.PET_ADVICE, "BLUE_THREAD_ADVICE",
            Map.of("adviceType", advice, "sourceText", message, "text", UiFactText.adviceMemory(advice, message)), 1, MemoryStatus.ACTIVE, 80, "CURIOUS", now, null,
            "PET_ADVICE:" + EVENT_ID + ":" + event.id(), sourceMessageId, event.id(), List.of(EVENT_ID)));
        jdbc.update("UPDATE pet_event_record SET status='EXECUTING',user_choice=?,pet_decision=?,structured_result_json=JSON_SET(structured_result_json,'$.phase',?,'$.userAdvice',?,'$.petDecision',?) WHERE id=? AND status='WAITING_USER_CHOICE'", advice, decision, ACTION, advice, decision, event.id());
        jdbc.update("UPDATE pet_state SET current_status='OUTING',current_location='FOREST_EDGE',current_action='WALK',state_started_at=?,state_expected_end_at=? WHERE pet_id=?", now, now.plusSeconds(storyDurationSeconds), pet.id());
        proactive(pet.id(), event.id(), "D04_INVESTIGATION_STARTED", "我会把好奇心放在安全后面，只记录我真正看到的东西。", now);
        return new AdviceResult(event.id(), "我会认真调查，但不会把猜测当成答案。等我回来告诉你确认到的事。 ");
    }

    public Optional<XiaolingStoryService.FactReply> factReply(long petId, String message) {
        String text = message == null ? "" : message;
        if (!factQuestion(text)) return Optional.empty();
        Event event = event(petId, false);
        if (event != null) assertLegacy(event.id());
        if (event == null) return Optional.empty();
        if (!"COMPLETED".equals(event.phase())) return Optional.of(new XiaolingStoryService.FactReply(event.id(), "我还在调查这段线索，等回家后只把确认到的事实告诉你。"));
        JsonNode facts = result(event.id());
        boolean physical = facts.path("physicalFiberConfirmed").asBoolean(false);
        boolean reflective = facts.path("reflectiveUnderLight").asBoolean(false);
        boolean footprints = facts.path("smallFootprintsObserved").asBoolean(false);
        String nesting = facts.path("possibleNestingMaterial").asText("UNKNOWN");
        String finalResult = facts.path("finalResult").asText("");
        if (text.contains("实体") || text.contains("是什么")) return Optional.of(new XiaolingStoryService.FactReply(event.id(), physical ? "我确认那是能看到的细纤维材料；它的来源仍然未知。" : "我没有近距离确认它是不是实体材料，只能说当时看起来像细线。"));
        if (text.contains("发蓝") || text.contains("蓝光") || text.contains("D01")) return Optional.of(new XiaolingStoryService.FactReply(event.id(), reflective ? "它会在特定光线和角度下反射淡蓝色，但这只能解释一部分视觉现象，D01 的蓝光来源还没有解释清楚。" : "我没有确认它会发光，D01 的蓝光来源仍然未知。"));
        if (text.contains("尽头")) return Optional.of(new XiaolingStoryService.FactReply(event.id(), "我没有找到线索的尽头，也没有把未知的方向当成答案。"));
        if (text.contains("碰") || text.contains("移动")) return Optional.of(new XiaolingStoryService.FactReply(event.id(), "我没有触碰或移动那些细线，只记录了当时能确认的位置和现象。"));
        if (text.contains("脚印")) return Optional.of(new XiaolingStoryService.FactReply(event.id(), footprints ? "附近能看到零散的小脚印，但不能据此确认是谁留下的。" : "这次我没有确认到可以作为证据的小脚印。"));
        if (text.contains("鸟巢") || text.contains("筑巢")) return Optional.of(new XiaolingStoryService.FactReply(event.id(), "TRUE".equals(nesting) ? "附近有类似旧筑巢材料的东西，但不能确认是谁的巢。" : "我没有确认那里是鸟巢。"));
        if (text.contains("小翎") || text.contains("魔法")) return Optional.of(new XiaolingStoryService.FactReply(event.id(), "没有证据说明细线来自小翎，也没有证据说明这是魔法。"));
        if (text.contains("还在那里")) return Optional.of(new XiaolingStoryService.FactReply(event.id(), "我离开时没有移动现场；现在是否仍在原处，我不能保证。"));
        if (text.contains("以后") || text.contains("继续调查")) return Optional.of(new XiaolingStoryService.FactReply(event.id(), "我会保留这份好奇，但不会替未来的事情作承诺。"));
        return Optional.of(new XiaolingStoryService.FactReply(event.id(), "这次的结果是" + finalResult + "，能确认的证据和仍未知的来源都已经记下来了。"));
    }

    public String classifyAdvice(String value) {
        String text = value == null ? "" : value.trim();
        if ((text.contains("不要") || text.contains("别")) && (text.contains("顺着") || text.contains("继续追") || text.contains("继续找"))) return "LEAVE_UNTOUCHED";
        if (text.contains("别动") || text.contains("不打扰") || text.contains("保持原样")) return "LEAVE_UNTOUCHED";
        if (text.contains("拍") || text.contains("记录") || text.contains("只在旁边") || text.contains("别碰")) return "OBSERVE_AND_MARK";
        if (text.contains("顺着") || text.contains("沿着") || text.contains("继续追") || text.contains("继续找")) return "FOLLOW_THE_TRACE";
        if (text.contains("自己决定") || text.contains("按你的判断") || text.contains("相信你")) return "FOLLOW_YOUR_JUDGMENT";
        return null;
    }

    public String decide(String advice, String personality) {
        if ("FOLLOW_THE_TRACE".equals(advice)) return "FOLLOW_TRACE_CAREFULLY";
        if ("OBSERVE_AND_MARK".equals(advice)) return "DOCUMENT_WITHOUT_TOUCHING";
        if ("LEAVE_UNTOUCHED".equals(advice)) return "PRESERVE_SITE_AND_RETURN";
        int curiosity = trait(personality, "CURIOSITY");
        int courage = trait(personality, "COURAGE");
        int caution = trait(personality, "CAUTION");
        if (curiosity >= 60 && courage >= 55) return "FOLLOW_TRACE_CAREFULLY";
        if (caution >= 60) return "PRESERVE_SITE_AND_RETURN";
        return "DOCUMENT_WITHOUT_TOUCHING";
    }

    private void finish(long petId, Event event, LocalDateTime now) {
        DecisionRow selected = jdbc.query("SELECT user_choice,pet_decision FROM pet_event_record WHERE id=? FOR UPDATE", (rs, n) -> new DecisionRow(rs.getString(1), rs.getString(2)), event.id()).getFirst();
        JsonNode d3 = latestD3(petId);
        Map<String, Object> evidence = evidence(selected.advice(), selected.decision(), d3, now);
        int changed = jdbc.update("UPDATE pet_event_record SET status='COMPLETED',completed_at=?,structured_result_json=JSON_MERGE_PATCH(COALESCE(structured_result_json,JSON_OBJECT()),CAST(? AS JSON)) WHERE id=? AND status='EXECUTING'", now, write(evidence), event.id());
        if (changed != 1) return;
        memories.upsertMemoryCandidate(petId, new MemoryCandidate(MemoryType.PET_EXPERIENCE, EVENT_ID, Map.of("text", "我把林边淡蓝细线的证据记下来了。", "finalResult", evidence.get("finalResult")), 1, MemoryStatus.ACTIVE, 85, "CURIOUS", now, null, "PET_EXPERIENCE:" + EVENT_ID + ":" + event.id(), null, event.id(), List.of(EVENT_ID)));
        jdbc.update("UPDATE pet_memory SET memory_status='EXPIRED',valid_until=? WHERE pet_id=? AND related_event_record_id=? AND memory_type='PET_ADVICE' AND memory_status='ACTIVE'", now, petId, event.id());
        jdbc.update("UPDATE pet_state SET current_status='HOME_IDLE_AFTER_EVENT',current_location='LAKE_HOUSE',current_action='IDLE',state_started_at=?,state_expected_end_at=NULL WHERE pet_id=?", now, petId);
        proactive(petId, event.id(), "D04_COMPLETED", "我回来了。我把能确认的证据记下了，也把还不知道的部分留在原处。", now);
    }

    private Map<String, Object> evidence(String advice, String decision, JsonNode d3, LocalDateTime now) {
        boolean follow = "FOLLOW_TRACE_CAREFULLY".equals(decision);
        boolean document = "DOCUMENT_WITHOUT_TOUCHING".equals(decision);
        String result = follow ? "FOUND_FIBER_CLUSTER" : document ? "DOCUMENTED_CLUE_SITE" : "LEFT_SITE_UNDISTURBED";
        return Map.ofEntries(
            Map.entry("storyCode", "D04_BLUE_THREAD_INVESTIGATION"), Map.entry("phase", "COMPLETED"),
            Map.entry("userAdvice", advice), Map.entry("petDecision", decision), Map.entry("finalResult", result),
            Map.entry("clueLocation", follow ? "FOREST_EDGE_BRANCH_CLUSTER" : "FOREST_EDGE"),
            Map.entry("physicalFiberConfirmed", follow || document), Map.entry("reflectiveUnderLight", true),
            Map.entry("smallFootprintsObserved", follow), Map.entry("possibleNestingMaterial", follow ? "TRUE" : "UNKNOWN"),
            Map.entry("clueMoved", false), Map.entry("source", "UNKNOWN"), Map.entry("linkedToD01BlueLight", "UNKNOWN"), Map.entry("linkedToXiaoling", "UNKNOWN"),
            Map.entry("xiaolingStatusSnapshot", d3.path("xiaolingStatus").asText("UNKNOWN")), Map.entry("xiaolingLocationSnapshot", d3.path("xiaolingLocation").asText("UNKNOWN")),
            Map.entry("xiaolingRelationshipSnapshot", relation(d3)), Map.entry("relationshipDelta", 0), Map.entry("completedAt", now.toString()));
    }

    private boolean eligible(long petId, LocalDateTime now) {
        JsonNode d3 = latestD3(petId);
        if (!"COMPLETED".equals(d3.path("phase").asText()) || !(d3.path("blueClueObserved").asBoolean(false) || "PALE_BLUE_THREAD".equals(d3.path("blueClueType").asText()))) return false;
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM pet_event_record WHERE pet_id=? AND event_id='D03_XIAOLING_DEPARTURE' AND status='COMPLETED' AND completed_at<?", Integer.class, petId, now.toLocalDate().minusDays(1).atStartOfDay());
        Integer active = jdbc.queryForObject("SELECT COUNT(*) FROM pet_event_record WHERE pet_id=? AND event_id<>? AND status IN ('PENDING','WAITING_USER_CHOICE','EXECUTING')", Integer.class, petId, EVENT_ID);
        return count != null && count > 0 && active != null && active == 0;
    }

    private JsonNode latestD3(long petId) { String raw = jdbc.query("SELECT CAST(structured_result_json AS CHAR) FROM pet_event_record WHERE pet_id=? AND event_id='D03_XIAOLING_DEPARTURE' AND status='COMPLETED' ORDER BY id DESC LIMIT 1", (rs, n) -> rs.getString(1), petId).stream().findFirst().orElse("{}"); try { return json.readTree(raw); } catch (Exception ignored) { return json.createObjectNode(); } }
    private int relation(JsonNode d3) { return d3.path("currentRelationshipValue").asInt(d3.path("previousRelationshipValue").asInt(0)); }
    private int trait(String personality, String key) { try { return json.readTree(personality == null ? "{}" : personality).path(key).asInt(50); } catch (Exception ignored) { return 50; } }
    private boolean factQuestion(String text) { return text.contains("淡蓝") || text.contains("实体") || text.contains("发蓝") || text.contains("尽头") || text.contains("碰") || text.contains("移动") || text.contains("脚印") || text.contains("鸟巢") || text.contains("筑巢") || text.contains("小翎") || text.contains("魔法") || text.contains("D01") || text.contains("还在那里") || text.contains("继续调查"); }
    private JsonNode result(long eventId) { try { return json.readTree(jdbc.queryForObject("SELECT CAST(structured_result_json AS CHAR) FROM pet_event_record WHERE id=?", String.class, eventId)); } catch (Exception ignored) { return json.createObjectNode(); } }
    private String state(long petId) { return jdbc.query("SELECT current_status FROM pet_state WHERE pet_id=? FOR UPDATE", (rs, n) -> rs.getString(1), petId).stream().findFirst().orElse(""); }
    private Event event(long petId, boolean lock) { return jdbc.query("SELECT r.id,r.status,r.choice_deadline_at,s.state_expected_end_at,CAST(r.structured_result_json AS CHAR) result_json FROM pet_event_record r JOIN pet_state s ON s.pet_id=r.pet_id WHERE r.pet_id=? AND r.event_id=? ORDER BY r.id DESC LIMIT 1" + (lock ? " FOR UPDATE" : ""), (rs, n) -> new Event(rs.getLong("id"), rs.getString("status"), rs.getTimestamp("choice_deadline_at") == null ? null : rs.getTimestamp("choice_deadline_at").toLocalDateTime(), rs.getTimestamp("state_expected_end_at") == null ? null : rs.getTimestamp("state_expected_end_at").toLocalDateTime(), phase(rs.getString("result_json"))), petId, EVENT_ID).stream().findFirst().orElse(null); }
    private String phase(String raw) { try { return json.readTree(raw == null ? "{}" : raw).path("phase").asText(); } catch (Exception ignored) { return ""; } }
    private void assertLegacy(long eventId) { String raw=jdbc.queryForObject("SELECT CAST(structured_result_json AS CHAR) FROM pet_event_record WHERE id=?",String.class,eventId); try{JsonNode root=json.readTree(raw==null?"{}":raw);if("GENERIC".equals(root.path("engineType").asText())||root.path("definitionVersion").asInt(0)>0)throw new IllegalStateException("Legacy D04 service rejected Generic instance "+eventId);}catch(IllegalStateException exception){throw exception;}catch(Exception ignored){} }
    private long id(long petId) { return jdbc.queryForObject("SELECT id FROM pet_event_record WHERE pet_id=? AND event_id=? ORDER BY id DESC LIMIT 1", Long.class, petId, EVENT_ID); }
    private String write(Map<String, Object> value) { try { return json.writeValueAsString(value); } catch (Exception exception) { throw new IllegalStateException(exception); } }
    private void proactive(long petId, long eventId, String type, String content, LocalDateTime now) { String request = type + ":" + eventId; String safeContent = generic == null ? content : generic.safeProactiveContent(petId, request, content); String source = "D04_COMPLETED".equals(type) ? "EVENT_RETURN" : type; Long session = jdbc.query("SELECT id FROM pet_chat_session WHERE pet_id=? AND ended_at IS NULL ORDER BY id DESC LIMIT 1", (rs, n) -> rs.getLong(1), petId).stream().findFirst().orElse(null); if (session == null) { String no = "D04_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16); jdbc.update("INSERT INTO pet_chat_session(pet_id,session_no) VALUES (?,?)", petId, no); session = jdbc.queryForObject("SELECT id FROM pet_chat_session WHERE session_no=?", Long.class, no); } try { jdbc.update("INSERT INTO pet_chat_message(session_id,pet_id,request_id,related_event_record_id,role,content,message_type,structured_metadata_json,model_name,created_at) VALUES (?,?,?,?,'PET',?,'PROACTIVE',JSON_OBJECT('source',?,'eventId',?),'template',?)", session, petId, request, eventId, safeContent, source, EVENT_ID, now); jdbc.update("UPDATE pet_chat_session SET message_count=message_count+1 WHERE id=?", session); } catch (DuplicateKeyException ignored) { } }
    private record Event(long id, String status, LocalDateTime deadline, LocalDateTime expectedEndAt, String phase) { }
    private record DecisionRow(String advice, String decision) { }
    public record AdviceResult(long eventRecordId, String reply) { }
}
