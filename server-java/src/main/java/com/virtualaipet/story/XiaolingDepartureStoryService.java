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
import java.util.UUID;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.annotation.Transactional;

/** Deterministic D03 departure story. It reuses the D02 event and relation facts. */
@Service
public class XiaolingDepartureStoryService {
    public static final String EVENT_ID = "D03_XIAOLING_DEPARTURE";
    static final int NEAR_HOME_RELATION_THRESHOLD = 30;
    private static final String OBSERVATION = "RECOVERY_OBSERVATION";
    private static final String AWAITING = "AWAITING_DEPARTURE_DECISION";
    private static final String ACTION = "DEPARTURE_ACTION";
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final PetMemoryService memories;
    private final GenericStoryEngine generic;
    private final int storyDurationSeconds;

    @Autowired
    public XiaolingDepartureStoryService(JdbcTemplate jdbc, ObjectMapper json, PetMemoryService memories, GenericStoryEngine generic,
                                         @Value("${virtual-pet.outing.story-duration-seconds:120}") int storyDurationSeconds) {
        this.jdbc = jdbc; this.json = json; this.memories = memories; this.generic = generic;
        this.storyDurationSeconds = Math.max(60, Math.min(180, storyDurationSeconds));
    }
    XiaolingDepartureStoryService(JdbcTemplate jdbc, ObjectMapper json, PetMemoryService memories) { this(jdbc, json, memories, null, 120); }

    @Transactional
    public void triggerOrAdvance(XiaolingStoryService.PetContext pet, LocalDateTime now) {
        // Keep D03 behind D02 and its two-business-day wait; database unique key is final concurrency guard.
        var current = row(pet.id(), true);
        if (current == null) {
            String currentState = state(pet.id());
            if (!("HOME_IDLE".equals(currentState) || "HOME_IDLE_AFTER_EVENT".equals(currentState)) || !d02Eligible(pet.id(), now)) return;
            Long definition = jdbc.query("SELECT id FROM event_definition WHERE event_id=? ORDER BY version DESC LIMIT 1", (rs,n)->rs.getLong(1), EVENT_ID).stream().findFirst().orElse(null);
            if (definition == null) return;
            try {
                String binding = generic == null ? "{\"phase\":\"RECOVERY_OBSERVATION\",\"isFinal\":false}" : generic.definitionForNewInstance(EVENT_ID).map(value -> generic.bindInstanceJson(value, OBSERVATION)).orElse("{\"phase\":\"RECOVERY_OBSERVATION\",\"isFinal\":false}");
                jdbc.update("INSERT INTO pet_event_record (pet_id,event_definition_id,event_id,event_version,chapter_id,chapter_cycle,status,trigger_time,structured_result_json,ai_generation_status,idempotency_key) VALUES (?,?,?,1,'CHAPTER_01',?,'EXECUTING',?,CAST(? AS JSON),'FALLBACK',?)",
                    pet.id(), definition, EVENT_ID, pet.chapterCycle(), now, binding, pet.petNo()+":"+pet.chapterCycle()+":"+EVENT_ID);
            } catch (org.springframework.dao.DuplicateKeyException ignored) { return; }
            jdbc.update("UPDATE pet_state SET state_started_at=?,state_expected_end_at=? WHERE pet_id=?", now, now.plusSeconds(storyDurationSeconds), pet.id());
            proactive(pet.id(), eventId(pet.id()), "D03_OBSERVATION_READY", "我注意到小翎最近总会望向树林。我想先安静观察一会儿。", now);
            return;
        }
        assertLegacy(current.id());
        if (!"EXECUTING".equals(current.status()) || current.expectedEndAt() == null || current.expectedEndAt().isAfter(now)) return;
        if (ACTION.equals(current.phase())) { finish(pet.id(), current, now); return; }
        if (!OBSERVATION.equals(current.phase())) return;
        int changed = jdbc.update("UPDATE pet_event_record SET status='WAITING_USER_CHOICE',choice_deadline_at=?,structured_result_json=JSON_SET(structured_result_json,'$.phase',?) WHERE id=? AND status='EXECUTING'", now.plusHours(4), AWAITING, current.id());
        if (changed == 1) { jdbc.update("UPDATE pet_state SET current_status='HOME_IDLE',current_location='LAKE_HOUSE',current_action='IDLE',state_expected_end_at=?,state_started_at=? WHERE pet_id=?", now.plusHours(4), now, pet.id()); proactive(pet.id(), current.id(), "D03_ASK_USER", "小翎好像在考虑回树林。你觉得我该怎么陪它？", now); }
    }

    public PendingDecisionView pending(long petId) {
        var event = row(petId, false);
        if (event != null) assertLegacy(event.id());
        if (event == null || !"WAITING_USER_CHOICE".equals(event.status()) || !AWAITING.equals(event.phase())) return null;
        return new PendingDecisionView(event.id(), EVENT_ID, "XIAOLING_DEPARTURE_DECISION", "小翎最近总望向树林。你觉得我该怎么陪它？", event.deadline(), List.of(
            new QuickReplyView("ACCOMPANY_TO_FOREST", "陪它回树林"), new QuickReplyView("OFFER_NEARBY_HOME", "让它留在小屋附近"),
            new QuickReplyView("WAIT_MORE", "再观察一段时间"), new QuickReplyView("FOLLOW_YOUR_JUDGMENT", "让你自己判断")));
    }

    public boolean isPendingAdvice(long petId, String message) {
        var event = row(petId, false);
        if (event != null) assertLegacy(event.id());
        return event != null && "WAITING_USER_CHOICE".equals(event.status()) && AWAITING.equals(event.phase())
            && classifyAdvice(message) != null;
    }

    public DisplayStateView displayState(long petId) {
        var event = row(petId, false);
        if (event != null) assertLegacy(event.id());
        if (event == null || "COMPLETED".equals(event.phase())) return null;
        return switch (event.phase()) {
            case OBSERVATION -> new DisplayStateView("正在观察小翎", "它在湖边小屋附近安静观察小翎。", "一会儿后回来");
            case AWAITING -> new DisplayStateView("正在等你的建议", "小翎开始频繁望向树林。", "等你的建议");
            case ACTION -> new DisplayStateView("正在陪小翎做选择", "它正在陪小翎做出自己的选择。", "一会儿后回来");
            default -> null;
        };
    }
    public Optional<XiaolingStoryService.FactReply> factReply(long petId, String message) {
        String text=message==null?"":message;
        if(!isDepartureFactQuestion(text))return Optional.empty();
        var event=row(petId,false); if(event==null)return Optional.empty(); assertLegacy(event.id());
        if(!"COMPLETED".equals(event.phase())) return Optional.of(new XiaolingStoryService.FactReply(event.id(),"小翎还在考虑自己的选择，我想等事情真正发生后再告诉你。"));
        JsonNode root; try{root=json.readTree(jdbc.queryForObject("SELECT CAST(structured_result_json AS CHAR) FROM pet_event_record WHERE id=?",String.class,event.id()));}catch(Exception e){return Optional.empty();}
        String result=root.path("finalResult").asText(""); String location=root.path("xiaolingLocation").asText("未知地点");
        String advice=root.path("userAdvice").asText("");
        if(text.contains("为什么总看树林")||text.contains("为什么想走")||text.contains("为什么没有留下"))return Optional.of(new XiaolingStoryService.FactReply(event.id(),"我只观察到小翎常望向树林，并不知道它心里唯一的原因。我们没有替它决定去留，而是尊重了它当时的节奏。"));
        if(text.contains("完全好")||text.contains("能飞")||text.contains("还在恢复"))return Optional.of(new XiaolingStoryService.FactReply(event.id(),"我不能说它已经完全康复，也不能确认它现在能飞多远。它还在按自己的节奏恢复，没有医学诊断。"));
        if(text.contains("蓝光")||text.contains("细线")||text.contains("淡蓝色")||text.contains("那根线"))return Optional.of(new XiaolingStoryService.FactReply(event.id(),"我在树林边缘注意到一段淡蓝色细线，颜色和之前的光有些接近，但来源仍然未知，没有证据证明来自小翎，更不能说明它会魔法或制造了蓝光。"));
        if(text.contains("不喜欢"))return Optional.of(new XiaolingStoryService.FactReply(event.id(),"不是的。回树林是小翎自己的选择，不代表它拒绝我们，关系仍然在那里。"));
        if(text.contains("回来")||text.contains("以后"))return Optional.of(new XiaolingStoryService.FactReply(event.id(),"我现在不能保证它以后一定会不会回来；我只知道我们仍然记得彼此。"));
        if(text.contains("陪它")||text.contains("送它"))return Optional.of(new XiaolingStoryService.FactReply(event.id(),"ACCOMPANY_TO_FOREST".equals(advice)?"我陪小翎走到树林边缘。":"我没有替它强行决定去留，只按当时确认的建议陪着它。"));
        if(text.contains("让它留下"))return Optional.of(new XiaolingStoryService.FactReply(event.id(),"STAY_NEAR_LAKE_HOUSE".equals(result)?"小翎选择留在湖边小屋附近，但不是住在屋里面。":"我没有强迫它留下，最后尊重了它自己的节奏。"));
        if(text.contains("回树林")&&"RETURN_TO_FOREST".equals(result))return Optional.of(new XiaolingStoryService.FactReply(event.id(),"小翎已经回到树林边缘；之后会怎样还不能替它保证。"));
        if("STAY_NEAR_LAKE_HOUSE".equals(result))return Optional.of(new XiaolingStoryService.FactReply(event.id(),"小翎现在留在湖边小屋附近，不是住在屋里面。"));
        if("RETURN_TO_FOREST".equals(result))return Optional.of(new XiaolingStoryService.FactReply(event.id(),"小翎现在在树林边缘。我们尊重它回到熟悉地方的选择。"));
        return Optional.of(new XiaolingStoryService.FactReply(event.id(),"小翎还在按自己的节奏恢复，目前的位置是"+location+"。"));
    }

    private boolean isDepartureFactQuestion(String text) {
        return text.contains("小翎") || text.contains("蓝色细线") || text.contains("蓝光") || text.contains("淡蓝色")
            || text.contains("那根线") || text.contains("回树林") || text.contains("住在我们家") || text.contains("住在小屋")
            || text.contains("陪它") || text.contains("送它") || text.contains("让它留下") || text.contains("以后还会")
            || text.contains("完全好") || text.contains("能飞") || text.contains("还在恢复") || text.contains("不喜欢我们")
            || text.contains("为什么没有留下") || text.contains("现在在哪里");
    }

    @Transactional
    public AdviceResult advise(XiaolingStoryService.PetContext pet, long sourceMessageId, String text, LocalDateTime now) {
        var event = row(pet.id(), true); String advice = classifyAdvice(text);
        if (event != null) assertLegacy(event.id());
        if (event == null || advice == null || !"WAITING_USER_CHOICE".equals(event.status()) || !AWAITING.equals(event.phase())) return null;
        memories.upsertMemoryCandidate(pet.id(), new MemoryCandidate(MemoryType.PET_ADVICE, "XIAOLING_DEPARTURE_ADVICE", Map.of("adviceType",advice,"sourceText",text,"text",UiFactText.adviceMemory(advice, text)),1,MemoryStatus.ACTIVE,80,"CARING",now,null,"PET_ADVICE:"+EVENT_ID+":"+event.id(),sourceMessageId,event.id(),List.of(EVENT_ID)));
        String result = decide(pet.id(), advice);
        jdbc.update("UPDATE pet_event_record SET status='EXECUTING',user_choice=?,pet_decision=?,structured_result_json=JSON_SET(structured_result_json,'$.phase',?,'$.userAdvice',?,'$.petDecision',?) WHERE id=?",advice,result,ACTION,advice,result,event.id());
        jdbc.update("UPDATE pet_state SET current_status='OUTING',current_location='FOREST_EDGE',current_action='WALK',state_started_at=?,state_expected_end_at=? WHERE pet_id=?",now,now.plusSeconds(storyDurationSeconds),pet.id());
        proactive(pet.id(), event.id(), "D03_ACTION_STARTED", "我会按自己的判断陪着小翎，也尊重它最后的选择。", now);
        return new AdviceResult(event.id(), "我会尊重小翎的节奏，也会把我们的选择好好陪到最后。");
    }

    private boolean d02Eligible(long petId, LocalDateTime now) { Integer count=jdbc.queryForObject("SELECT COUNT(*) FROM pet_event_record r JOIN npc_relation n ON n.pet_id=r.pet_id AND n.npc_id='XIAO_LING' WHERE r.pet_id=? AND r.event_id='D02_INJURED_XIAOLING' AND r.status='COMPLETED' AND r.completed_at<?",Integer.class,petId,now.toLocalDate().minusDays(1).atStartOfDay()); return count != null && count>0; }
    private void finish(long petId, Event event, LocalDateTime now) { String result=jdbc.query("SELECT pet_decision FROM pet_event_record WHERE id=? FOR UPDATE",(rs,n)->rs.getString(1),event.id()).getFirst(); Relation relation=jdbc.query("SELECT relationship_level,CAST(relationship_memory_json AS CHAR) memory FROM npc_relation WHERE pet_id=? AND npc_id='XIAO_LING' FOR UPDATE",(rs,n)->new Relation(rs.getInt(1),rs.getString(2)),petId).stream().findFirst().orElse(null); int before=relation==null?0:relation.level(); int delta="STAY_NEAR_LAKE_HOUSE".equals(result)?18:"RETURN_TO_FOREST".equals(result)?12:4; int after=before+delta; String status="STAY_NEAR_LAKE_HOUSE".equals(result)?"STAYING_NEAR_HOME":"RETURN_TO_FOREST".equals(result)?"RETURNED_TO_FOREST":"CONTINUING_RECOVERY"; String location="STAY_NEAR_LAKE_HOUSE".equals(result)?"LAKE_HOUSE_OUTSIDE":"RETURN_TO_FOREST".equals(result)?"FOREST_EDGE":previousLocation(relation); int changed=jdbc.update("UPDATE pet_event_record SET status='COMPLETED',completed_at=?,structured_result_json=JSON_SET(JSON_OBJECT('storyCode','D03_XIAOLING_DEPARTURE','phase','COMPLETED','userAdvice',user_choice,'petDecision',pet_decision,'xiaolingChoice',?,'finalResult',?,'previousRelationshipValue',?,'relationshipDelta',?,'currentRelationshipValue',?,'xiaolingStatus',?,'xiaolingLocation',?,'blueClueObserved',true,'blueClueType','PALE_BLUE_THREAD','completedAt',?),'$.engineType',JSON_EXTRACT(structured_result_json,'$.engineType'),'$.definitionVersion',JSON_EXTRACT(structured_result_json,'$.definitionVersion')) WHERE id=? AND status='EXECUTING'",now,result,result,before,delta,after,status,location,now,event.id()); if(changed!=1)return; jdbc.update("UPDATE npc_relation SET relationship_level=?,relationship_status='ACQUAINTANCE',relationship_memory_json=JSON_SET(COALESCE(relationship_memory_json,JSON_OBJECT()),'$.currentStatus',?,'$.currentLocation',?) WHERE pet_id=? AND npc_id='XIAO_LING'",after,status,location,petId); memories.upsertMemoryCandidate(petId,new MemoryCandidate(MemoryType.PET_EXPERIENCE,EVENT_ID,Map.of("text","小翎做出了自己的选择。","finalResult",result),1,MemoryStatus.ACTIVE,85,"CARING",now,null,"PET_EXPERIENCE:"+EVENT_ID+":"+event.id(),null,event.id(),List.of(EVENT_ID))); jdbc.update("UPDATE pet_memory SET memory_status='EXPIRED',valid_until=? WHERE pet_id=? AND related_event_record_id=? AND memory_type='PET_ADVICE' AND memory_status='ACTIVE'",now,petId,event.id()); jdbc.update("UPDATE pet_state SET current_status='HOME_IDLE_AFTER_EVENT',current_location='LAKE_HOUSE',current_action='IDLE',state_started_at=?,state_expected_end_at=NULL WHERE pet_id=?",now,petId); proactive(petId,event.id(),"D03_COMPLETED", "小翎做出了自己的选择。我会记得这段陪伴，也尊重它自己的节奏。", now); }
    private String previousLocation(Relation relation) { try { String value=json.readTree(relation==null?"{}":relation.memory()).path("currentLocation").asText(); return value.isBlank()?"FOREST_EDGE":value; } catch (Exception ignored) { return "FOREST_EDGE"; } }
    private long eventId(long petId){return jdbc.queryForObject("SELECT id FROM pet_event_record WHERE pet_id=? AND event_id=? ORDER BY id DESC LIMIT 1",Long.class,petId,EVENT_ID);}
    private void proactive(long petId,long eventId,String type,String content,LocalDateTime now){String request=""+type+":"+eventId; String safeContent=generic==null?content:generic.safeProactiveContent(petId,request,content); String source="D03_COMPLETED".equals(type)?"EVENT_RETURN":type; Long session=jdbc.query("SELECT id FROM pet_chat_session WHERE pet_id=? AND ended_at IS NULL ORDER BY id DESC LIMIT 1",(rs,n)->rs.getLong(1),petId).stream().findFirst().orElse(null); if(session==null){String no="D03_"+UUID.randomUUID().toString().replace("-","").substring(0,16);jdbc.update("INSERT INTO pet_chat_session(pet_id,session_no) VALUES (?,?)",petId,no);session=jdbc.queryForObject("SELECT id FROM pet_chat_session WHERE session_no=?",Long.class,no);} try{jdbc.update("INSERT INTO pet_chat_message(session_id,pet_id,request_id,related_event_record_id,role,content,message_type,structured_metadata_json,model_name,created_at) VALUES (?,?,?,?,'PET',?,'PROACTIVE',JSON_OBJECT('source',?,'eventId',?),'template',?)",session,petId,request,eventId,safeContent,source,EVENT_ID,now);jdbc.update("UPDATE pet_chat_session SET message_count=message_count+1 WHERE id=?",session);}catch(org.springframework.dao.DuplicateKeyException ignored){}}
    private String decide(long petId,String advice) { Integer relation=jdbc.queryForObject("SELECT relationship_level FROM npc_relation WHERE pet_id=? AND npc_id='XIAO_LING'",Integer.class,petId); String d02=jdbc.query("SELECT pet_decision FROM pet_event_record WHERE pet_id=? AND event_id='D02_INJURED_XIAOLING' AND status='COMPLETED' ORDER BY id DESC LIMIT 1",(rs,n)->rs.getString(1),petId).stream().findFirst().orElse(""); return determineResult(advice,d02,relation==null?0:relation,true); }
    public String classifyAdvice(String value) { String s=value==null?"":value.trim(); if(s.contains("不要")&&(s.contains("回树林")||s.contains("送它")))return "OFFER_NEARBY_HOME"; if(s.contains("陪")||s.contains("送它回")||s.contains("走一段"))return "ACCOMPANY_TO_FOREST"; if(s.contains("附近")||s.contains("留在")||s.contains("小屋"))return "OFFER_NEARBY_HOME"; if(s.contains("等等")||s.contains("观察")||s.contains("没准备好"))return "WAIT_MORE"; if(s.contains("自己决定")||s.contains("相信你"))return "FOLLOW_YOUR_JUDGMENT"; return null; }
    public String determineResult(String advice, String d02Result, int relationship, boolean canLeave) { if(!canLeave||"WAIT_MORE".equals(advice))return "CONTINUE_RECOVERY"; if("ACCOMPANY_TO_FOREST".equals(advice))return "RETURN_TO_FOREST"; if("OFFER_NEARBY_HOME".equals(advice)&&!"OBSERVE_FROM_DISTANCE".equals(d02Result)&&relationship>=NEAR_HOME_RELATION_THRESHOLD)return "STAY_NEAR_LAKE_HOUSE"; if("OFFER_NEARBY_HOME".equals(advice))return "RETURN_TO_FOREST"; return relationship>=NEAR_HOME_RELATION_THRESHOLD?"RETURN_TO_FOREST":"CONTINUE_RECOVERY"; }
    private String state(long petId) { return jdbc.query("SELECT current_status FROM pet_state WHERE pet_id=? FOR UPDATE",(rs,n)->rs.getString(1),petId).stream().findFirst().orElse(""); }
    private Event row(long petId,boolean lock) { return jdbc.query("SELECT r.id,r.status,r.choice_deadline_at,s.state_expected_end_at,CAST(r.structured_result_json AS CHAR) result_json FROM pet_event_record r JOIN pet_state s ON s.pet_id=r.pet_id WHERE r.pet_id=? AND r.event_id=? ORDER BY r.id DESC LIMIT 1"+(lock?" FOR UPDATE":""),(rs,n)->new Event(rs.getLong("id"),rs.getString("status"),rs.getTimestamp("choice_deadline_at")==null?null:rs.getTimestamp("choice_deadline_at").toLocalDateTime(),rs.getTimestamp("state_expected_end_at")==null?null:rs.getTimestamp("state_expected_end_at").toLocalDateTime(),phase(rs.getString("result_json"))),petId,EVENT_ID).stream().findFirst().orElse(null); }
    private String phase(String raw){try{return json.readTree(raw==null?"{}":raw).path("phase").asText();}catch(Exception e){return "";}}
    private void assertLegacy(long eventId) { String raw=jdbc.queryForObject("SELECT CAST(structured_result_json AS CHAR) FROM pet_event_record WHERE id=?",String.class,eventId); try{JsonNode root=json.readTree(raw==null?"{}":raw);if("GENERIC".equals(root.path("engineType").asText())||root.path("definitionVersion").asInt(0)>0)throw new IllegalStateException("Legacy D03 service rejected Generic instance "+eventId);}catch(IllegalStateException exception){throw exception;}catch(Exception ignored){} }
    private record Event(long id,String status,LocalDateTime deadline,LocalDateTime expectedEndAt,String phase){}
    private record Relation(int level,String memory){}
    public record AdviceResult(long eventRecordId, String reply) {}
}
