package com.virtualaipet.memory;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.virtualaipet.api.ApiException;
import com.virtualaipet.api.UiFactText;
import com.virtualaipet.analytics.AnalyticsEventService;
import com.virtualaipet.analytics.AnalyticsEventType;
import com.virtualaipet.relationship.FirstWeekRelationshipService;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Rules-owned shared memory store. AI may phrase a snapshot but never chooses eligibility. */
@Service
public class SharedMemoryService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final AnalyticsEventService analytics;
    private final FirstWeekRelationshipService firstWeek;

    @org.springframework.beans.factory.annotation.Autowired
    public SharedMemoryService(JdbcTemplate jdbc, ObjectMapper json, AnalyticsEventService analytics,
                               FirstWeekRelationshipService firstWeek) {
        this.jdbc = jdbc;
        this.json = json;
        this.analytics = analytics;
        this.firstWeek = firstWeek;
    }
    public SharedMemoryService(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
        this.analytics = null;
        this.firstWeek = null;
    }

    /** One completed story event has one stable key and can therefore create at most one memory. */
    public void recordCompletedEvent(long eventRecordId, LocalDateTime occurredAt) {
        Event event = jdbc.query("""
            SELECT r.id,r.pet_id,r.event_id,r.user_choice,r.pet_decision,CAST(r.structured_result_json AS CHAR) result_json,
                   p.current_location,p.current_action,p.mood,CAST(p.personality_json AS CHAR) personality
            FROM pet_event_record r JOIN pet_state p ON p.pet_id=r.pet_id
            WHERE r.id=? AND r.status='COMPLETED'
            """, this::mapEvent, eventRecordId).stream().findFirst().orElse(null);
        if (event == null) return;
        JsonNode result = parse(event.resultJson());
        String eventTitle = textOr(UiFactText.eventTitle(event.eventCode()), "一次重要经历");
        String advice = UiFactText.decision(event.userChoice());
        String decision = UiFactText.decision(event.petDecision());
        String outcome = UiFactText.resultText(event.eventCode(), event.petDecision(), result);
        String title = title(event.eventCode(), eventTitle);
        String content = content(event.eventCode(), eventTitle, advice, decision, outcome);
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("eventRecordId", event.id());
        snapshot.put("eventCode", event.eventCode());
        snapshot.put("locationAtTime", event.location());
        snapshot.put("activityAtTime", event.activity());
        snapshot.put("moodAtTime", event.mood());
        snapshot.put("relationshipStageAtTime", relationshipStage(event.personality()));
        put(snapshot, "userAdvice", advice);
        put(snapshot, "petDecision", decision);
        put(snapshot, "resultFacts", outcome);
        snapshot.put("result", result);
        String key = "STORY_EVENT:" + event.id() + ":EVENT_MEMORY";
        int inserted = jdbc.update("""
            INSERT IGNORE INTO shared_memory
              (pet_id,memory_type,generation_reason,source_type,source_id,memory_key,title,content,emotion,snapshot_json,importance_level,occurred_at)
            VALUES (?,?,?,?,?,?,?,?,?,CAST(? AS JSON),?,?)
            """, event.petId(), "EVENT", event.userChoice() == null || event.userChoice().isBlank()
                ? "IMPORTANT_EVENT_COMPLETED" : "USER_ADVICE_CHANGED_RESULT", "STORY_EVENT", event.id(), key,
            title, content, emotion(event.eventCode()), toJson(snapshot), 85, occurredAt);
        if (inserted == 1) recordCreated(event.petId(), event.id(), "EVENT", key);
    }

    /**
     * A memory command points at the preceding user message, never at the command
     * itself. The preceding message id is the stable deduplication identity, so a
     * repeated request cannot create another shared memory.
     */
    public ExplicitRequestResult recordExplicitRequest(long petId, long requestMessageId, String message, LocalDateTime occurredAt) {
        ExplicitRequestPlan plan = planExplicitRequest(petId, requestMessageId, message, occurredAt);
        return applyExplicitRequest(plan, occurredAt);
    }

    /** Resolves the explicit target without persisting it before reply acceptance. */
    public ExplicitRequestPlan planExplicitRequest(long petId, long requestMessageId, String message, LocalDateTime occurredAt) {
        if (!explicitRequest(message)) return ExplicitRequestPlan.notRequestedPlan();
        ContextMessage source = jdbc.query("""
            SELECT id,content FROM pet_chat_message
            WHERE pet_id=? AND id<? AND role='USER' AND content IS NOT NULL AND TRIM(content)<>''
              AND created_at>=?
            ORDER BY id DESC LIMIT 1
            """, (rs, row) -> new ContextMessage(rs.getLong("id"), rs.getString("content")), petId, requestMessageId,
            occurredAt.minusMinutes(15))
            .stream().findFirst().orElse(null);
        if (source == null || explicitRequest(source.content())) return ExplicitRequestPlan.contextRequiredPlan();
        String excerpt = preview(source.content(), 96);
        return new ExplicitRequestPlan(true, false, petId, source.id(), requestMessageId, excerpt);
    }

    /** Persists a pre-resolved target in the caller's finalize transaction. */
    public ExplicitRequestResult applyExplicitRequest(ExplicitRequestPlan plan, LocalDateTime occurredAt) {
        if (plan == null || !plan.requested()) return ExplicitRequestResult.notRequestedResult();
        if (plan.contextRequired()) return ExplicitRequestResult.contextRequiredResult();
        String excerpt = plan.excerpt();
        Map<String, Object> snapshot = Map.of("sourceMessageId", plan.sourceMessageId(), "requestMessageId", plan.requestMessageId(),
            "sourceText", excerpt, "occurredAt", occurredAt.toString());
        int inserted = jdbc.update("""
            INSERT IGNORE INTO shared_memory
              (pet_id,memory_type,generation_reason,source_type,source_id,memory_key,title,content,emotion,snapshot_json,importance_level,occurred_at)
            VALUES (?,'COMPANION','EXPLICIT_USER_REQUEST','CHAT_MESSAGE',?,?,'你想让我记住的今天',?,'WARM',CAST(? AS JSON),70,?)
            """, plan.petId(), plan.sourceMessageId(), "CHAT_MESSAGE:" + plan.sourceMessageId() + ":COMPANION",
            "你希望我把这件事记住：\n\n“" + excerpt + "”\n\n我会把这份托付留在共同回忆里，等以后再和你一起回看。", toJson(snapshot), occurredAt);
        if (inserted == 1) recordCreated(plan.petId(), null, "COMPANION", "CHAT_MESSAGE:" + plan.sourceMessageId() + ":COMPANION");
        return ExplicitRequestResult.recordedResult();
    }

    private void recordCreated(long petId, Long eventRecordId, String type, String memoryKey) {
        if (analytics == null) return;
        Long userId = jdbc.query("SELECT user_id FROM pet WHERE id=?", (rs, row) -> rs.getLong(1), petId).stream().findFirst().orElse(null);
        Long memoryId = jdbc.query("SELECT id FROM shared_memory WHERE pet_id=? AND memory_key=?", (rs, row) -> rs.getLong(1), petId, memoryKey).stream().findFirst().orElse(null);
        if (memoryId == null) return;
        analytics.recordAfterCommit(new AnalyticsEventService.AnalyticsEventCommand(AnalyticsEventType.SHARED_MEMORY_CREATED,
            AnalyticsEventService.deterministicId(AnalyticsEventType.SHARED_MEMORY_CREATED, String.valueOf(memoryId)), userId, petId, null,
            null, eventRecordId, memoryId, Map.of("shared_memory_id", memoryId, "event_record_id", eventRecordId == null ? 0 : eventRecordId, "memory_type", type)));
    }

    /** Makes a newly-created compatibility diary visible in the Memory API immediately. */
    public void ensureLegacyDiary(long diaryId) {
        jdbc.update("""
            INSERT IGNORE INTO shared_memory
              (pet_id,memory_type,generation_reason,source_type,source_id,memory_key,title,content,emotion,snapshot_json,importance_level,occurred_at,is_read,read_at,created_at,updated_at)
            SELECT d.pet_id,
              CASE WHEN JSON_LENGTH(JSON_EXTRACT(d.related_event_ids,'$.sourceReferences.eventRecordIds')) > 0 THEN 'EVENT' ELSE 'COMPANION' END,
              'LEGACY_DIARY_MIGRATION','LEGACY_DIARY',d.id,CONCAT('LEGACY_DIARY:',d.id),COALESCE(d.title,'共同回忆'),d.content,d.emotion,d.related_event_ids,50,
              COALESCE(d.created_at,CAST(d.biz_date AS DATETIME)),d.is_read,d.read_at,d.created_at,d.updated_at
            FROM pet_diary d WHERE d.id=?
            """, diaryId);
    }

    public List<MemorySummary> list(String petNo, int requestedLimit, Long beforeId, String type, boolean favoritesOnly) {
        Pet pet = pet(petNo);
        int limit = Math.max(1, Math.min(50, requestedLimit));
        StringBuilder sql = new StringBuilder("SELECT m.id,m.memory_type,m.generation_reason,m.title,m.content,m.emotion,m.occurred_at,m.is_read,m.read_at,")
            .append("EXISTS(SELECT 1 FROM shared_memory_favorite f WHERE f.pet_id=m.pet_id AND f.memory_id=m.id) favorite ")
            .append("FROM shared_memory m WHERE m.pet_id=?");
        List<Object> args = new ArrayList<>(List.of(pet.id()));
        if (favoritesOnly) sql.append(" AND EXISTS(SELECT 1 FROM shared_memory_favorite f WHERE f.pet_id=m.pet_id AND f.memory_id=m.id)");
        if (type != null && !type.isBlank() && !"ALL".equalsIgnoreCase(type)) { sql.append(" AND m.memory_type=?"); args.add(type.toUpperCase(Locale.ROOT)); }
        if (beforeId != null) { sql.append(" AND m.id<?"); args.add(beforeId); }
        sql.append(" ORDER BY m.occurred_at DESC,m.id DESC LIMIT ?"); args.add(limit);
        return jdbc.query(sql.toString(), this::mapSummary, args.toArray());
    }

    public MemoryDetail get(String petNo, long memoryId) {
        Pet pet = pet(petNo);
        MemoryRow row = jdbc.query("""
            SELECT m.id,m.memory_type,m.generation_reason,m.title,m.content,m.emotion,m.snapshot_json,m.occurred_at,m.is_read,m.read_at,
                   EXISTS(SELECT 1 FROM shared_memory_favorite f WHERE f.pet_id=m.pet_id AND f.memory_id=m.id) favorite
            FROM shared_memory m WHERE m.pet_id=? AND m.id=?
            """, this::mapRow, pet.id(), memoryId).stream().findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "这段回忆暂时无法打开。"));
        jdbc.update("UPDATE shared_memory SET is_read=1,read_at=COALESCE(read_at,NOW(3)) WHERE id=? AND is_read=0", row.id());
        if (firstWeek != null) firstWeek.markSharedMemoryOpened(pet.id(), row.id());
        return detail(row.withRead());
    }

    public FavoriteResult setFavorite(String petNo, long memoryId, boolean favorite) {
        Pet pet = pet(petNo);
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM shared_memory WHERE id=? AND pet_id=?", Integer.class, memoryId, pet.id());
        if (exists == null || exists != 1) throw new ApiException(HttpStatus.NOT_FOUND, "这段回忆暂时无法打开。");
        if (favorite) jdbc.update("INSERT IGNORE INTO shared_memory_favorite(pet_id,memory_id) VALUES (?,?)", pet.id(), memoryId);
        else jdbc.update("DELETE FROM shared_memory_favorite WHERE pet_id=? AND memory_id=?", pet.id(), memoryId);
        return new FavoriteResult(memoryId, favorite);
    }

    /** Returns only a few structured, attributable snippets for the reply orchestrator. */
    public List<String> retrieve(long petId, String query, int limit) {
        List<String> terms = terms(query);
        String sql = "SELECT id,title,content,occurred_at,CAST(snapshot_json AS CHAR) snapshot FROM shared_memory WHERE pet_id=? ORDER BY importance_level DESC,occurred_at DESC,id DESC LIMIT 24";
        return jdbc.query(sql, (rs, n) -> new Recall(rs.getLong("id"), rs.getString("title"), rs.getString("content"),
                rs.getTimestamp("occurred_at").toLocalDateTime(), rs.getString("snapshot")), petId).stream()
            .filter(value -> terms.isEmpty() || terms.stream().anyMatch(term -> (value.title() + value.content() + value.snapshot()).contains(term)))
            .limit(Math.max(1, Math.min(4, limit)))
            .map(value -> "共同回忆#" + value.id() + "《" + value.title() + "》(" + value.occurredAt().toLocalDate() + ")：" + preview(value.content(), 100))
            .toList();
    }

    private MemoryDetail detail(MemoryRow row) {
        JsonNode snapshot = parse(row.snapshot());
        JsonNode result = snapshot.path("result");
        String eventCode = snapshot.path("eventCode").asText(null);
        String userAdvice = text(snapshot, "userAdvice");
        String petDecision = text(snapshot, "petDecision");
        String outcome = UiFactText.resultText(eventCode, text(snapshot, "petDecision"), result);
        List<MemoryEvent> events = eventCode == null || eventCode.isBlank() ? List.of() : List.of(new MemoryEvent(
            UiFactText.eventTitle(eventCode), UiFactText.decision(userAdvice), UiFactText.decision(petDecision),
            UiFactText.visibleText(outcome == null ? text(snapshot, "resultFacts") : outcome, null),
            UiFactText.location(text(snapshot, "locationAtTime")), clues(result)));
        return new MemoryDetail(row.id(), row.occurredAt().toLocalDate(), row.type(), row.reason(),
            UiFactText.visibleText(row.title(), "共同回忆"), eventCode == null ? UiFactText.visibleText(row.content(), "这段回忆暂时没有文字记录。") : content(eventCode, UiFactText.eventTitle(eventCode), UiFactText.decision(userAdvice), UiFactText.decision(petDecision), outcome),
            row.emotion(), row.occurredAt(), true, row.readAt(), row.favorite(), events, List.of());
    }

    private MemorySummary mapSummary(ResultSet rs, int n) throws SQLException { Timestamp occurred=rs.getTimestamp("occurred_at"), read=rs.getTimestamp("read_at"); return new MemorySummary(rs.getLong("id"), occurred.toLocalDateTime().toLocalDate(), rs.getString("memory_type"),rs.getString("generation_reason"),UiFactText.visibleText(rs.getString("title"), "共同回忆"),preview(UiFactText.visibleText(rs.getString("content"), "这段回忆暂时没有文字记录。"),72),rs.getString("emotion"),occurred.toLocalDateTime(),rs.getBoolean("is_read"),read==null?null:read.toLocalDateTime(),rs.getBoolean("favorite")); }
    private MemoryRow mapRow(ResultSet rs, int n) throws SQLException { Timestamp occurred=rs.getTimestamp("occurred_at"),read=rs.getTimestamp("read_at");return new MemoryRow(rs.getLong("id"),rs.getString("memory_type"),rs.getString("generation_reason"),rs.getString("title"),rs.getString("content"),rs.getString("emotion"),rs.getString("snapshot_json"),occurred.toLocalDateTime(),rs.getBoolean("is_read"),read==null?null:read.toLocalDateTime(),rs.getBoolean("favorite")); }
    private Event mapEvent(ResultSet rs, int n) throws SQLException {return new Event(rs.getLong("id"),rs.getLong("pet_id"),rs.getString("event_id"),rs.getString("user_choice"),rs.getString("pet_decision"),rs.getString("result_json"),rs.getString("current_location"),rs.getString("current_action"),rs.getInt("mood"),rs.getString("personality"));}
    private Pet pet(String petNo) { return jdbc.query("SELECT id FROM pet WHERE pet_no=? AND status=1",(rs,n)->new Pet(rs.getLong(1)),petNo).stream().findFirst().orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"宠物不存在")); }
    private String title(String code,String fallback){return switch(code){case "D01_FOREST_BLUE_LIGHT"->"门外的蓝色微光";case "D02_INJURED_XIAOLING"->"树林边缘的小翎";case "D03_XIAOLING_DEPARTURE"->"小翎的选择";case "D04_BLUE_THREAD_INVESTIGATION"->"林边的淡蓝线索";default->fallback;};}
    private String emotion(String code){return switch(code){case "D02_INJURED_XIAOLING","D03_XIAOLING_DEPARTURE"->"CARING";case "D04_BLUE_THREAD_INVESTIGATION"->"THOUGHTFUL";default->"CURIOUS";};}
    private String content(String code,String title,String advice,String decision,String outcome){
        if ("D01_FOREST_BLUE_LIGHT".equals(code) && decision != null) {
            String direction = advice == null ? "我决定继续向前" : "听了你的建议，我决定继续向前";
            return "那晚，门外又亮起了一小片淡蓝色的光。" + direction + "，但没有贸然追过去，而是先" + decision + "。" + (outcome == null ? "确认周围安全后，我回到了家。" : outcome);
        }
        List<String> parts=new ArrayList<>();parts.add("《"+title+"》告一段落了。");if(advice!=null)parts.add("你当时的建议是“"+advice+"”。");if(decision!=null)parts.add("我最后选择了"+decision+"。");if(outcome!=null)parts.add(outcome);return String.join("",parts);
    }
    private List<String> clues(JsonNode result){List<String> values=new ArrayList<>();for(JsonNode node:result.path("facts")){String code=node.isTextual()?node.asText():node.path("factCode").asText();if(!List.of("FOUND_SMALL_FOOTPRINTS","SAW_FAINT_BLUE_LIGHT","FOUND_BLUE_FEATHER","HEARD_WING_SOUND").contains(code))continue;String value=UiFactText.fact(code);if(value!=null)values.add(value);}return values.stream().distinct().toList();}
    private JsonNode parse(String raw){try{return raw==null||raw.isBlank()?json.createObjectNode():json.readTree(raw);}catch(Exception ignored){return json.createObjectNode();}}
    private String toJson(Object value){try{return json.writeValueAsString(value);}catch(JsonProcessingException e){throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR,"共同回忆快照无法保存");}}
    private String text(JsonNode node,String key){String value=node.path(key).asText(null);return value==null||value.isBlank()?null:value;}
    private void put(Map<String,Object> target,String key,String value){if(value!=null&&!value.isBlank())target.put(key,value);}
    private String textOr(String value,String fallback){return value==null||value.isBlank()?fallback:value;}
    private String relationshipStage(String personality){return personality==null||personality.isBlank()?"NEW_COMPANION":"FAMILIAR_COMPANION";}
    private String preview(String value,int max){String normalized=value==null?"":value.replaceAll("\\s+"," ").trim();return normalized.length()<=max?normalized:normalized.substring(0,max)+"…";}
    private boolean explicitRequest(String value){if(value==null)return false;String normalized=value.replaceAll("\\s+","");return normalized.contains("把这件事记下来")||normalized.contains("记住今天")||normalized.contains("写下来")||normalized.contains("别忘了这件事")||normalized.contains("以后别忘了");}
    private List<String> terms(String query){
        if(query==null)return List.of();
        List<String> values=new ArrayList<>(java.util.Arrays.stream(query.replaceAll("[，。？！、,.!?]"," ").split("\\s+"))
            .map(String::trim).filter(v->v.length()>=2).filter(v->!List.of("我们","最近","还记得","什么","怎么样").contains(v)).toList());
        for(String candidate:List.of("蓝光","蓝色微光","小脚印","脚印","树林","小翎","别走太远","淡蓝细线","羽毛")) if(query.contains(candidate)) values.add(candidate);
        return values.stream().distinct().toList();
    }

    public record MemorySummary(long id, LocalDate occurredDate, String type, String reason, String title, String preview, String emotion, LocalDateTime occurredAt, boolean read, LocalDateTime readAt, boolean favorite) {}
    public record MemoryDetail(long id, LocalDate occurredDate, String type, String reason, String title, String content, String emotion, LocalDateTime occurredAt, boolean read, LocalDateTime readAt, boolean favorite, List<MemoryEvent> events, List<String> sharedMoments) {}
    public record MemoryEvent(String title,String userAdvice,String petDecision,String resultText,String location,List<String> newFacts) {}
    public record FavoriteResult(long memoryId,boolean favorite) {}
    public record ExplicitRequestResult(boolean requested, boolean contextRequired, boolean recorded, String reply) {
        public static ExplicitRequestResult notRequestedResult() { return new ExplicitRequestResult(false, false, false, null); }
        static ExplicitRequestResult contextRequiredResult() { return new ExplicitRequestResult(true, true, false, "你想让我记下刚才哪件事？"); }
        static ExplicitRequestResult recordedResult() { return new ExplicitRequestResult(true, false, true, "我把这件事记下来了。"); }
    }
    public record ExplicitRequestPlan(boolean requested, boolean contextRequired, long petId,
                                      long sourceMessageId, long requestMessageId, String excerpt) {
        static ExplicitRequestPlan notRequestedPlan() { return new ExplicitRequestPlan(false, false, 0, 0, 0, null); }
        static ExplicitRequestPlan contextRequiredPlan() { return new ExplicitRequestPlan(true, true, 0, 0, 0, null); }
    }
    private record Pet(long id) {}
    private record ContextMessage(long id, String content) {}
    private record Event(long id,long petId,String eventCode,String userChoice,String petDecision,String resultJson,String location,String activity,int mood,String personality) {}
    private record MemoryRow(long id,String type,String reason,String title,String content,String emotion,String snapshot,LocalDateTime occurredAt,boolean read,LocalDateTime readAt,boolean favorite){MemoryRow withRead(){return new MemoryRow(id,type,reason,title,content,emotion,snapshot,occurredAt,true,readAt,favorite);}}
    private record Recall(long id,String title,String content,LocalDateTime occurredAt,String snapshot) {}
}
