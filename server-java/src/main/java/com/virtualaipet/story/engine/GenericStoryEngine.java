package com.virtualaipet.story.engine;

import static com.virtualaipet.api.ApiModels.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.virtualaipet.api.ApiException;
import com.virtualaipet.api.UiFactText;
import com.virtualaipet.memory.MemoryCandidate;
import com.virtualaipet.memory.MemoryStatus;
import com.virtualaipet.memory.MemoryType;
import com.virtualaipet.memory.PetMemoryService;
import com.virtualaipet.memory.SharedMemoryService;
import com.virtualaipet.notification.PushNotificationService;
import com.virtualaipet.analytics.AnalyticsEventService;
import com.virtualaipet.analytics.AnalyticsEventType;
import com.virtualaipet.safety.ChatSafetyService;
import com.virtualaipet.safety.SafetyDirection;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;

/**
 * Version-bound deterministic story runtime. It owns the Generic lifecycle and persists only
 * whitelisted domain effects; it never calls a legacy StoryService or an AI Provider.
 */
@Service
public class GenericStoryEngine {
    public static final String D01 = "D01_FOREST_BLUE_LIGHT";
    public static final String D02 = "D02_INJURED_XIAOLING";
    public static final String D03 = "D03_XIAOLING_DEPARTURE";
    public static final String D04 = "D04_BLUE_THREAD_INVESTIGATION";

    private final StoryDefinitionLoader definitions;
    private final ObjectMapper json;
    private final JdbcTemplate jdbc;
    private final PetMemoryService memories;
    private final StoryAdviceMatcher adviceMatcher;
    private final StoryDecisionEvaluator decisions;
    private final StoryPhaseExecutor phases;
    private final StoryEffectExecutor effects;
    private final int d02DiscoveryMinutes;
    private final int d02HelpMinutes;
    private final int storyDurationSeconds;
    private final ChatSafetyService safety;
    private final SharedMemoryService sharedMemories;
    private final PushNotificationService pushNotifications;
    private final AnalyticsEventService analytics;

    @Autowired
    public GenericStoryEngine(StoryDefinitionLoader definitions, ObjectMapper json, JdbcTemplate jdbc,
                              PetMemoryService memories, StoryAdviceMatcher adviceMatcher,
                              StoryDecisionEvaluator decisions, StoryPhaseExecutor phases,
                              StoryEffectExecutor effects,
                              @Value("${virtual-pet.d02.discovery-duration-minutes:60}") int d02DiscoveryMinutes,
                              @Value("${virtual-pet.d02.help-duration-minutes:60}") int d02HelpMinutes,
                              @Value("${virtual-pet.outing.story-duration-seconds:120}") int storyDurationSeconds,
                              ChatSafetyService safety, SharedMemoryService sharedMemories,
                              PushNotificationService pushNotifications, AnalyticsEventService analytics) {
        this.definitions = definitions;
        this.json = json;
        this.jdbc = jdbc;
        this.memories = memories;
        this.adviceMatcher = adviceMatcher;
        this.decisions = decisions;
        this.phases = phases;
        this.effects = effects;
        this.d02DiscoveryMinutes = Math.max(1, d02DiscoveryMinutes);
        this.d02HelpMinutes = Math.max(1, d02HelpMinutes);
        this.storyDurationSeconds = Math.max(60, Math.min(180, storyDurationSeconds));
        this.safety = safety;
        this.sharedMemories = sharedMemories;
        this.pushNotifications = pushNotifications;
        this.analytics = analytics;
    }

    /** Pure-rule constructor retained for focused unit tests. */
    GenericStoryEngine(StoryDefinitionLoader definitions, ObjectMapper json) {
        this(definitions, json, null, null, new StoryAdviceMatcher(), null, new StoryPhaseExecutor(),
            new StoryEffectExecutor(), 60, 60, 120, null, null, null, null);
    }

    public Optional<StoryDefinition> definitionForNewInstance(String storyCode) {
        return definitions.latestPublished(storyCode);
    }

    public Optional<String> classifyAdvice(StoryDefinition definition, String input) {
        return adviceMatcher.match(definition, input);
    }

    public String initialPhase(StoryDefinition definition) { return phases.initial(definition); }
    public String nextPhase(StoryDefinition definition, String phase) { return phases.next(definition, phase); }

    public String resultFor(StoryDefinition definition, String adviceCode) {
        JsonNode matching = definition.decisionConfig().path("byAdvice").path(adviceCode);
        if (matching.isTextual()) return matching.asText();
        return definition.decisionConfig().path("defaultResult").asText(adviceCode);
    }

    public String bindInstanceJson(StoryDefinition definition, String phase) {
        return write(Map.of("storyCode", definition.storyCode(), "definitionVersion", definition.version(),
            "engineType", "GENERIC", "phase", phase, "isFinal", false));
    }

    /** Locks pet_state first, then the active event, and advances or creates exactly one story. */
    public void triggerOrAdvance(StoryExecutionContext context, LocalDateTime now) {
        requireRuntime();
        assertOwned(context);
        State state = lockState(context.petId());
        if (state == null) return;
        Event event = activeEvent(context.petId(), true);
        if (event == null) {
            createNextAvailable(context, state, now);
            return;
        }
        requireGeneric(event);
        if (!"EXECUTING".equals(event.status()) || !phases.due(state.expectedEndAt(), now)) return;
        switch (event.storyCode()) {
            case D01 -> { if ("OUTING".equals(event.phase())) settleD01(context, event, now); }
            case D02 -> {
                if ("DISCOVERY_OUTING".equals(event.phase())) awaitD02(context, event, now);
                else if ("HELP_ACTION".equals(event.phase())) settleD02(context, event, now);
            }
            case D03 -> {
                if ("RECOVERY_OBSERVATION".equals(event.phase())) awaitD03(context, event, now);
                else if ("DEPARTURE_ACTION".equals(event.phase())) settleD03(context, event, now);
            }
            case D04 -> {
                if ("CLUE_OBSERVATION".equals(event.phase())) awaitD04(context, event, now);
                else if ("INVESTIGATION_ACTION".equals(event.phase())) settleD04(context, event, now);
            }
            default -> throw new IllegalStateException("Unsupported Generic story instance: " + event.storyCode());
        }
    }

    public AdviceResult applyAdvice(StoryExecutionContext context, long sourceMessageId, String input, LocalDateTime now) {
        requireRuntime();
        assertOwned(context);
        lockState(context.petId());
        Event event = activeEvent(context.petId(), true);
        if (event == null || !"WAITING_USER_CHOICE".equals(event.status())) return null;
        requireGeneric(event);
        StoryDefinition definition = boundDefinition(event);
        String advice = adviceMatcher.match(definition, input).orElse(null);
        if (advice == null) return null;
        Map<String, Object> decisionFacts = new LinkedHashMap<>();
        if (D03.equals(event.storyCode())) {
            Relation relation = relation(context.petId(), true);
            decisionFacts.put("relationship", relation == null ? 0 : relation.level());
            decisionFacts.put("d02Result", latestDecision(context.petId(), D02));
            decisionFacts.put("canLeave", true);
        }
        String decision = decisions.decide(definition, new StoryDecisionContext(event.storyCode(), advice,
            context.personalityJson(), context.energy(), context.mood(), decisionFacts));
        if (D02.equals(event.storyCode()) && "KEEP_DISTANCE".equals(advice) && "RESCUE_HOME".equals(decision)) {
            throw new IllegalStateException("KEEP_DISTANCE cannot produce RESCUE_HOME");
        }
        if (D03.equals(event.storyCode()) && "OBSERVE_FROM_DISTANCE".equals(advice)
            && "STAY_NEAR_LAKE_HOUSE".equals(decision)) {
            throw new IllegalStateException("OBSERVE_FROM_DISTANCE cannot force STAY_NEAR_LAKE_HOUSE");
        }
        createAdvice(context.petId(), event, sourceMessageId, input, advice, now);
        String actionPhase = switch (event.storyCode()) {
            case D01 -> "OUTING";
            case D02 -> "HELP_ACTION";
            case D03 -> "DEPARTURE_ACTION";
            case D04 -> "INVESTIGATION_ACTION";
            default -> throw new IllegalStateException("No action phase: " + event.storyCode());
        };
        if (D01.equals(event.storyCode()) && "STAY_HOME".equals(decision)) {
            Map<String, Object> patch = Map.of("phase", "COMPLETED", "isFinal", true,
                "userAdvice", advice, "petDecision", decision, "finalResult", "STAYED_HOME");
            jdbc.update("UPDATE pet_event_record SET status='SKIPPED',choice_time=?,user_choice=?,pet_decision=?,matched_branch=?,structured_result_json=JSON_MERGE_PATCH(structured_result_json,CAST(? AS JSON)),completed_at=? WHERE id=? AND status='WAITING_USER_CHOICE'",
                now, advice, decision, decision, write(patch), now, event.id());
            expireAdvice(context.petId(), event.id(), now);
            updateState(context.petId(), "HOME_IDLE", "LAKE_HOUSE", "IDLE", now, null, 0, 0);
            return new AdviceResult(event.id(), event.storyCode(), advice, decision,
                "好，我今天先留在小屋，把好奇心留到以后。", "HOME_IDLE", "IDLE");
        }
        int changed = jdbc.update("UPDATE pet_event_record SET status='EXECUTING',choice_time=?,user_choice=?,pet_decision=?,matched_branch=?,structured_result_json=JSON_MERGE_PATCH(structured_result_json,CAST(? AS JSON)) WHERE id=? AND status='WAITING_USER_CHOICE'",
            now, advice, decision, decision, write(Map.of("phase", actionPhase, "userAdvice", advice,
                "petDecision", decision, "isFinal", false)), event.id());
        if (changed != 1) return null;
        LocalDateTime due = D02.equals(event.storyCode())
            ? now.plusMinutes(d02HelpMinutes) : now.plusSeconds(storyDurationSeconds);
        String location = D01.equals(event.storyCode()) ? "MIST_FOREST" : D02.equals(event.storyCode())
            ? "MIST_FOREST_EDGE" : "FOREST_EDGE";
        updateState(context.petId(), "OUTING", location, "WALK", now, due, 0, 0);
        if (D03.equals(event.storyCode())) proactive(context.petId(), event, "D03_ACTION_STARTED",
            "我会按自己的判断陪着小翎，也尊重它最后的选择。", "D03_ACTION_STARTED", now);
        if (D04.equals(event.storyCode())) proactive(context.petId(), event, "D04_INVESTIGATION_STARTED",
            "我会把好奇心放在安全后面，只记录我真正看到的东西。", "D04_INVESTIGATION_STARTED", now);
        return adviceReply(event, advice, decision);
    }

    public boolean isPendingAdvice(long petId, String message) {
        Event event = activeEvent(petId, false);
        if (event == null || !"WAITING_USER_CHOICE".equals(event.status()) || !event.generic()) return false;
        return adviceMatcher.match(boundDefinition(event), message).isPresent();
    }

    /** Returns only the choices accepted by the exact, version-bound event instance. */
    public List<EventOption> actionableOptions(long petId, long eventRecordId) {
        requireRuntime();
        Event event = eventById(petId, eventRecordId, false);
        if (event == null || !event.generic() || !"WAITING_USER_CHOICE".equals(event.status())
            || event.userChoice() != null) return List.of();
        return StoryAdviceOptions.from(boundDefinition(event));
    }

    public PendingDecisionView pendingDecision(long petId, String species) {
        Event event = activeEvent(petId, false);
        if (event == null || !event.generic() || !"WAITING_USER_CHOICE".equals(event.status())) return null;
        List<QuickReplyView> quickReplies = StoryAdviceOptions.from(boundDefinition(event)).stream()
            .map(option -> new QuickReplyView(option.optionId(), option.text())).toList();
        return switch (event.storyCode()) {
            case D01 -> new PendingDecisionView(event.id(), D01, "OUTING_PROPOSAL",
                "DOG".equals(species) ? "我想去树林附近看看！你觉得我该怎么做？" : "我想去树林附近看看，你觉得呢？",
                event.deadline(), quickReplies);
            case D02 -> new PendingDecisionView(event.id(), D02, "XIAOLING_HELP_DECISION",
                "我发现了一只翅膀看起来受伤的小鸟。你觉得我应该怎么办？", event.deadline(),
                quickReplies);
            case D03 -> new PendingDecisionView(event.id(), D03, "XIAOLING_DEPARTURE_DECISION",
                "小翎最近总望向树林。你觉得我该怎么陪它？", event.deadline(),
                quickReplies);
            case D04 -> new PendingDecisionView(event.id(), D04, "BLUE_THREAD_INVESTIGATION_DECISION",
                "林边的淡蓝细线再次出现了。你觉得我该怎么调查？", event.deadline(),
                quickReplies);
            default -> null;
        };
    }

    public DisplayStateView displayState(long petId) {
        Event event = activeEvent(petId, false);
        if (event == null || !event.generic()) return null;
        return switch (event.phase()) {
            case "AWAITING_OUTING_ADVICE" -> new DisplayStateView("正在考虑要不要外出", "它在想要不要去薄雾树林附近看看。", "等你的建议");
            case "OUTING" -> new DisplayStateView("正在外出", "它正在薄雾树林附近散步。", "一会儿后回来");
            case "DISCOVERY_OUTING" -> new DisplayStateView("正在外出", "它去调查昨天留下的小脚印了。", "一会儿后回来");
            case "AWAITING_HELP_DECISION" -> new DisplayStateView("正在等你的建议", "它发现了一只受伤的小鸟。", "等你的建议");
            case "HELP_ACTION" -> new DisplayStateView("正在外出", "它正在按照商量好的办法帮助小翎。", "一会儿后回来");
            case "RECOVERY_OBSERVATION" -> new DisplayStateView("正在观察小翎", "它在湖边小屋附近安静观察小翎。", "一会儿后回来");
            case "AWAITING_DEPARTURE_DECISION" -> new DisplayStateView("正在等你的建议", "小翎开始频繁望向树林。", "等你的建议");
            case "DEPARTURE_ACTION" -> new DisplayStateView("正在陪小翎做选择", "它正在陪小翎做出自己的选择。", "一会儿后回来");
            case "CLUE_OBSERVATION" -> new DisplayStateView("注意到了林边的淡蓝线索", "它在湖边小屋附近观察细线的反光。", "一会儿后回来");
            case "AWAITING_INVESTIGATION_DECISION" -> new DisplayStateView("正在等你的调查建议", "它想知道该怎样面对来源不明的线索。", "等你的建议");
            case "INVESTIGATION_ACTION" -> new DisplayStateView("正在调查林边的线索", "它在林边谨慎记录可以确认的证据。", "一会儿后回来");
            default -> null;
        };
    }

    public Optional<FactReply> factReply(long petId, String message) {
        requireRuntime();
        return StoryFactQueryService.reply(jdbc, json, petId, message);
    }

    public Optional<StoryInstance> getCurrentStory(long petId) {
        Event event = activeEvent(petId, false);
        return event == null ? Optional.empty() : Optional.of(instance(event));
    }

    public Optional<StoryInstance> getStoryResult(long petId, long eventRecordId) {
        Event event = eventById(petId, eventRecordId, false);
        return event == null ? Optional.empty() : Optional.of(instance(event));
    }

    public ReturnMessage latestEventReturn(long petId) {
        return jdbc.query("""
            SELECT m.id,m.content,m.related_event_record_id,r.result_read_at
            FROM pet_chat_message m
            JOIN pet_event_record r ON r.id=m.related_event_record_id
            WHERE m.pet_id=? AND m.role='PET' AND m.message_type='PROACTIVE'
              AND JSON_UNQUOTE(JSON_EXTRACT(m.structured_metadata_json,'$.source'))='EVENT_RETURN'
            ORDER BY m.id DESC LIMIT 1
            """, (rs, n) -> new ReturnMessage(rs.getLong(1), rs.getString(2), rs.getLong(3),
                rs.getTimestamp(4) == null ? null : rs.getTimestamp(4).toLocalDateTime()), petId)
            .stream().findFirst().orElse(null);
    }

    public boolean closeReturnedHome(long petId, LocalDateTime now) {
        return jdbc.update("UPDATE pet_state SET current_status='HOME_IDLE',state_started_at=?,last_advance_time=?,version=version+1 WHERE pet_id=? AND current_status='HOME_IDLE_AFTER_EVENT' AND state_started_at<?",
            now, now, petId, now) == 1;
    }

    private void createNextAvailable(StoryExecutionContext context, State state, LocalDateTime now) {
        if (!home(state.status())) return;
        if (!exists(context.petId(), D01)) { create(context, definition(D01), "AWAITING_OUTING_ADVICE", "WAITING_USER_CHOICE", now, now.plusMinutes(30)); return; }
        if (!exists(context.petId(), D02) && d02Eligible(context.petId(), now)) { create(context, definition(D02), "DISCOVERY_OUTING", "EXECUTING", now, now.plusMinutes(d02DiscoveryMinutes)); return; }
        if (!exists(context.petId(), D03) && d03Eligible(context.petId(), now)) { create(context, definition(D03), "RECOVERY_OBSERVATION", "EXECUTING", now, now.plusSeconds(storyDurationSeconds)); return; }
        if (!exists(context.petId(), D04) && d04Eligible(context.petId(), now)) { create(context, definition(D04), "CLUE_OBSERVATION", "EXECUTING", now, now.plusSeconds(storyDurationSeconds)); }
    }

    private void create(StoryExecutionContext context, StoryDefinition definition, String phase, String status,
                        LocalDateTime now, LocalDateTime expectedEndAt) {
        Long eventDefinitionId = jdbc.query("SELECT id FROM event_definition WHERE event_id=? AND enabled=1 ORDER BY version DESC LIMIT 1",
            (rs, n) -> rs.getLong(1), definition.storyCode()).stream().findFirst().orElse(null);
        if (eventDefinitionId == null) throw new ApiException(HttpStatus.CONFLICT, "事件定义尚未配置：" + definition.storyCode());
        String key = context.petNo() + ":" + context.chapterCycle() + ":" + definition.storyCode();
        try {
            jdbc.update("INSERT INTO pet_event_record(pet_id,event_definition_id,event_id,event_version,chapter_id,chapter_cycle,status,trigger_time,choice_deadline_at,structured_result_json,ai_generation_status,idempotency_key) VALUES (?,?,?,1,'CHAPTER_01',?,?,?,?,CAST(? AS JSON),'FALLBACK',?)",
                context.petId(), eventDefinitionId, definition.storyCode(), context.chapterCycle(), status, now,
                "WAITING_USER_CHOICE".equals(status) ? expectedEndAt : null, bindInstanceJson(definition, phase), key);
        } catch (DuplicateKeyException ignored) { return; }
        Event event = eventByKey(key);
        if (D01.equals(definition.storyCode())) updateState(context.petId(), "PREPARING_OUTING", "LAKE_HOUSE", "IDLE", now, expectedEndAt, 0, 0);
        if (D02.equals(definition.storyCode())) {
            updateState(context.petId(), "OUTING", "MIST_FOREST_EDGE", "WALK", now, expectedEndAt, 0, 0);
            proactive(context.petId(), event, "D02_DISCOVERY_DEPARTURE", "DOG".equals(context.species())
                ? "我还是很在意昨天那道蓝光和小脚印！我再去看看，很快就回来告诉你。"
                : "我还在想着昨天那些小脚印。我想自己再去看一眼，晚点回来告诉你。", "D02_DISCOVERY_DEPARTURE", now);
        }
        if (D03.equals(definition.storyCode())) {
            updateState(context.petId(), "HOME_IDLE", "LAKE_HOUSE", "OBSERVE", now, expectedEndAt, 0, 0);
            proactive(context.petId(), event, "D03_OBSERVATION_READY", "我注意到小翎最近总会望向树林。我想先安静观察一会儿。", "D03_OBSERVATION_READY", now);
        }
        if (D04.equals(definition.storyCode())) {
            updateState(context.petId(), "HOME_IDLE", "LAKE_HOUSE", "OBSERVE", now, expectedEndAt, 0, 0);
            proactive(context.petId(), event, "D04_CLUE_OBSERVED", "我又注意到林边有淡蓝色细线，在光线斜着照过来时会微微反光。我想先认真看一会儿。", "D04_CLUE_OBSERVED", now);
        }
    }

    private void awaitD02(StoryExecutionContext context, Event event, LocalDateTime now) {
        Map<String, Object> patch = new LinkedHashMap<>();
        patch.put("phase", "AWAITING_HELP_DECISION"); patch.put("isFinal", false);
        patch.put("location", "MIST_FOREST_EDGE"); patch.put("npc", Map.of("npcId", "XIAO_LING", "displayName", "小翎", "npcType", "BIRD"));
        patch.put("facts", List.of("DISCOVERED_XIAOLING", "XIAOLING_WING_INJURED", "XIAOLING_AFRAID", "XIAOLING_AT_FOREST_EDGE"));
        if (jdbc.update("UPDATE pet_event_record SET status='WAITING_USER_CHOICE',choice_deadline_at=?,structured_result_json=JSON_MERGE_PATCH(structured_result_json,CAST(? AS JSON)) WHERE id=? AND status='EXECUTING'",
            now.plusHours(4), write(patch), event.id()) != 1) return;
        updateState(context.petId(), "PREPARING_OUTING", "LAKE_HOUSE", "IDLE", now, now.plusHours(4), 0, 0);
        proactive(context.petId(), event, "D02_DISCOVERY_RETURN", "DOG".equals(context.species())
            ? "我回来了！我在小脚印附近发现了一只小鸟。它一边翅膀看起来受伤了，也很怕我靠近。你觉得我应该怎么办？"
            : "我回来了。\n\n我在小脚印附近发现了一只小鸟。它的一边翅膀看起来受伤了，也很怕我靠近。\n\n我暂时没有碰它。你觉得我接下来应该怎么办？", "D02_DISCOVERY_RETURN", now);
    }

    private void awaitD03(StoryExecutionContext context, Event event, LocalDateTime now) {
        if (!advanceToWaiting(event, "AWAITING_DEPARTURE_DECISION", now)) return;
        updateState(context.petId(), "HOME_IDLE", "LAKE_HOUSE", "IDLE", now, now.plusHours(4), 0, 0);
        proactive(context.petId(), event, "D03_ASK_USER", "小翎好像在考虑回树林。你觉得我该怎么陪它？", "D03_ASK_USER", now);
    }

    private void awaitD04(StoryExecutionContext context, Event event, LocalDateTime now) {
        if (!advanceToWaiting(event, "AWAITING_INVESTIGATION_DECISION", now)) return;
        updateState(context.petId(), "HOME_IDLE", "LAKE_HOUSE", "IDLE", now, now.plusHours(4), 0, 0);
        proactive(context.petId(), event, "D04_ASK_INVESTIGATION", "你觉得我该顺着线索继续看、只记录现场，还是先不打扰它？", "D04_ASK_INVESTIGATION", now);
    }

    private boolean advanceToWaiting(Event event, String phase, LocalDateTime now) {
        return jdbc.update("UPDATE pet_event_record SET status='WAITING_USER_CHOICE',choice_deadline_at=?,structured_result_json=JSON_MERGE_PATCH(structured_result_json,CAST(? AS JSON)) WHERE id=? AND status='EXECUTING'",
            now.plusHours(4), write(Map.of("phase", phase, "isFinal", false)), event.id()) == 1;
    }

    private void settleD01(StoryExecutionContext context, Event event, LocalDateTime now) {
        String decision = event.decision();
        boolean careful = "CAREFUL_OBSERVE".equals(decision);
        if (!careful && !"DEEP_EXPLORE".equals(decision)) throw new ApiException(HttpStatus.CONFLICT, "外出事件缺少有效决定");
        List<Map<String, String>> facts = careful ? List.of(fact("VISITED_FOREST_EDGE", "LOCATION_VISIT", "MIST_FOREST_EDGE"),
            fact("FOUND_SMALL_FOOTPRINTS", "DISCOVERY", "SMALL_FOOTPRINTS"), fact("SAW_FAINT_BLUE_LIGHT", "CLUE", "FAINT_BLUE_LIGHT"),
            fact("RETURNED_SAFELY", "OUTCOME", "SAFE_RETURN")) : List.of(fact("VISITED_FOREST_INNER_PATH", "LOCATION_VISIT", "MIST_FOREST_INNER_PATH"),
            fact("FOUND_BLUE_FEATHER", "DISCOVERY", "BLUE_FEATHER"), fact("HEARD_WING_SOUND", "CLUE", "UNKNOWN_WING_SOUND"), fact("RETURNED_TIRED", "OUTCOME", "TIRED_RETURN"));
        List<Map<String, Object>> items = careful ? List.of() : List.of(Map.of("itemId", "BLUE_FEATHER", "quantity", 1));
        List<String> clues = careful ? List.of("FAINT_BLUE_LIGHT", "SMALL_FOOTPRINTS") : List.of("UNKNOWN_WING_SOUND");
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("storyCode", D01); result.put("phase", "COMPLETED"); result.put("engineType", "GENERIC");
        result.put("definitionVersion", event.version()); result.put("isFinal", true); result.put("decision", decision);
        result.put("petDecision", decision); result.put("finalResult", decision); result.put("location", careful ? "MIST_FOREST_EDGE" : "MIST_FOREST_INNER_PATH");
        result.put("facts", facts); result.put("itemsGranted", items); result.put("npcInteractions", List.of()); result.put("unresolvedClues", clues);
        if (!completeEvent(event, result, now)) return;
        if (!careful) jdbc.update("INSERT INTO pet_inventory(pet_id,item_id,quantity,source_event_record_id,metadata_json) VALUES (?,'BLUE_FEATHER',1,?,JSON_OBJECT('sourceEvent',?)) ON DUPLICATE KEY UPDATE quantity=CASE WHEN source_event_record_id=VALUES(source_event_record_id) THEN quantity ELSE quantity+1 END,source_event_record_id=VALUES(source_event_record_id)", context.petId(), event.id(), D01);
        remember(context.petId(), event, MemoryType.PET_EXPERIENCE, D01, result, 80, "CURIOUS", "PET_EXPERIENCE:" + D01 + ":" + event.id(), now);
        for (String clue : clues) remember(context.petId(), event, MemoryType.UNRESOLVED_CLUE, clue,
            Map.of("eventId", D01, "factCode", clue, "location", result.get("location")), 70, "CURIOUS", "UNRESOLVED_CLUE:" + clue, now);
        expireAdvice(context.petId(), event.id(), now);
        updateState(context.petId(), "HOME_IDLE_AFTER_EVENT", "LAKE_HOUSE", "IDLE", now, null, careful ? -8 : -16, careful ? 4 : 7);
        String text = careful ? "我回来了。我只在树林边上看了看，那里有一些很小的脚印，还有一道很淡的蓝光。你让我别走太远，所以我没有继续往里面走。"
            : ("DOG".equals(context.species()) ? "我回来了！我在树林里面发现了一根蓝色羽毛，还听见了像翅膀一样的声音。" : "我回来了。我在树林里面发现了一根蓝色羽毛，还听见了像翅膀一样的声音。");
        proactive(context.petId(), event, "EVENT_RETURN", text, "EVENT_RETURN", now);
    }

    private void settleD02(StoryExecutionContext context, Event event, LocalDateTime now) {
        String decision = event.decision();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("storyCode", D02); result.put("phase", "COMPLETED"); result.put("engineType", "GENERIC");
        result.put("definitionVersion", event.version()); result.put("isFinal", true); result.put("decision", decision); result.put("finalResult", decision);
        if ("RESCUE_HOME".equals(decision)) {
            result.put("facts", List.of("DISCOVERED_XIAOLING", "XIAOLING_WING_INJURED", "XIAOLING_ACCEPTED_HELP", "XIAOLING_BROUGHT_HOME", "XIAOLING_RESTING_AT_HOME"));
            result.put("npcStatus", "RECOVERING_AT_HOME"); result.put("npcLocation", "LAKE_HOUSE"); result.put("relationshipDelta", 30);
        } else if ("HELP_AT_FOREST".equals(decision)) {
            result.put("facts", List.of("DISCOVERED_XIAOLING", "XIAOLING_WING_INJURED", "LEFT_FOOD_AND_WATER", "WATCHED_FROM_NEARBY", "XIAOLING_LESS_AFRAID"));
            result.put("npcStatus", "HELPING_AT_FOREST"); result.put("npcLocation", "MIST_FOREST_EDGE"); result.put("relationshipDelta", 15);
        } else {
            result.put("facts", List.of("DISCOVERED_XIAOLING", "XIAOLING_WING_INJURED", "OBSERVED_FROM_DISTANCE", "DID_NOT_TOUCH_XIAOLING", "XIAOLING_STILL_AT_FOREST"));
            result.put("npcStatus", "DISCOVERED_INJURED"); result.put("npcLocation", "MIST_FOREST_EDGE"); result.put("relationshipDelta", 3);
        }
        result.put("itemsGranted", List.of());
        if (!completeEvent(event, result, now)) return;
        int level = (Integer) result.get("relationshipDelta");
        Map<String, Object> relationMemory = Map.of("displayName", "小翎", "currentStatus", result.get("npcStatus"),
            "currentLocation", result.get("npcLocation"), "knownFacts", result.get("facts"), "sourceEventRecordId", event.id());
        jdbc.update("INSERT INTO npc_relation(pet_id,npc_id,relationship_level,relationship_status,relationship_memory_json,last_interaction_time) VALUES (?,'XIAO_LING',?,'ACQUAINTANCE',CAST(? AS JSON),?) ON DUPLICATE KEY UPDATE relationship_level=GREATEST(relationship_level,VALUES(relationship_level)),relationship_status=VALUES(relationship_status),relationship_memory_json=VALUES(relationship_memory_json),last_interaction_time=VALUES(last_interaction_time)",
            context.petId(), level, write(relationMemory), now);
        remember(context.petId(), event, MemoryType.PET_EXPERIENCE, D02, result, 88, "CARING", "PET_EXPERIENCE:" + D02 + ":" + event.id(), now);
        remember(context.petId(), event, MemoryType.NPC_RELATION, "XIAO_LING", Map.of("displayName", "小翎", "status", result.get("npcStatus"),
            "location", result.get("npcLocation"), "facts", result.get("facts"), "text", "我认识了一只叫小翎的小鸟。"), 80, "CARING", "NPC_RELATION:XIAO_LING", now);
        expireAdvice(context.petId(), event.id(), now);
        updateState(context.petId(), "HOME_IDLE_AFTER_EVENT", "LAKE_HOUSE", "IDLE", now, null, -8, 5);
        proactive(context.petId(), event, "D02_FINAL_RETURN", d02Return(decision), "EVENT_RETURN", now);
    }

    private void settleD03(StoryExecutionContext context, Event event, LocalDateTime now) {
        Relation relation = relation(context.petId(), true);
        int before = relation == null ? 0 : relation.level();
        String resultCode = event.decision();
        int delta = "STAY_NEAR_LAKE_HOUSE".equals(resultCode) ? 18 : "RETURN_TO_FOREST".equals(resultCode) ? 12 : 4;
        int after = before + delta;
        String status = "STAY_NEAR_LAKE_HOUSE".equals(resultCode) ? "STAYING_NEAR_HOME" : "RETURN_TO_FOREST".equals(resultCode) ? "RETURNED_TO_FOREST" : "CONTINUING_RECOVERY";
        String location = "STAY_NEAR_LAKE_HOUSE".equals(resultCode) ? "LAKE_HOUSE_OUTSIDE" : "RETURN_TO_FOREST".equals(resultCode) ? "FOREST_EDGE" : previousLocation(relation);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("storyCode", D03); result.put("phase", "COMPLETED"); result.put("engineType", "GENERIC"); result.put("definitionVersion", event.version());
        result.put("isFinal", true); result.put("userAdvice", event.userChoice()); result.put("petDecision", resultCode); result.put("xiaolingChoice", resultCode); result.put("finalResult", resultCode);
        result.put("previousRelationshipValue", before); result.put("relationshipDelta", delta); result.put("currentRelationshipValue", after);
        result.put("xiaolingStatus", status); result.put("xiaolingLocation", location); result.put("blueClueObserved", true); result.put("blueClueType", "PALE_BLUE_THREAD"); result.put("completedAt", now.toString());
        if (!completeEvent(event, result, now)) return;
        jdbc.update("UPDATE npc_relation SET relationship_level=?,relationship_status='ACQUAINTANCE',relationship_memory_json=JSON_SET(COALESCE(relationship_memory_json,JSON_OBJECT()),'$.currentStatus',?,'$.currentLocation',?),last_interaction_time=? WHERE pet_id=? AND npc_id='XIAO_LING'",
            after, status, location, now, context.petId());
        remember(context.petId(), event, MemoryType.PET_EXPERIENCE, D03, Map.of("text", "小翎做出了自己的选择。", "finalResult", resultCode), 85, "CARING", "PET_EXPERIENCE:" + D03 + ":" + event.id(), now);
        expireAdvice(context.petId(), event.id(), now);
        updateState(context.petId(), "HOME_IDLE_AFTER_EVENT", "LAKE_HOUSE", "IDLE", now, null, 0, 0);
        proactive(context.petId(), event, "D03_COMPLETED", "小翎做出了自己的选择。我会记得这段陪伴，也尊重它自己的节奏。", "EVENT_RETURN", now);
    }

    private void settleD04(StoryExecutionContext context, Event event, LocalDateTime now) {
        JsonNode d3 = latestResult(context.petId(), D03);
        boolean follow = "FOLLOW_TRACE_CAREFULLY".equals(event.decision());
        boolean document = "DOCUMENT_WITHOUT_TOUCHING".equals(event.decision());
        String finalResult = follow ? "FOUND_FIBER_CLUSTER" : document ? "DOCUMENTED_CLUE_SITE" : "LEFT_SITE_UNDISTURBED";
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("storyCode", D04); result.put("phase", "COMPLETED"); result.put("engineType", "GENERIC"); result.put("definitionVersion", event.version()); result.put("isFinal", true);
        result.put("userAdvice", event.userChoice()); result.put("petDecision", event.decision()); result.put("finalResult", finalResult);
        result.put("clueLocation", follow ? "FOREST_EDGE_BRANCH_CLUSTER" : "FOREST_EDGE"); result.put("physicalFiberConfirmed", follow || document);
        result.put("reflectiveUnderLight", true); result.put("smallFootprintsObserved", follow); result.put("possibleNestingMaterial", follow ? "TRUE" : "UNKNOWN");
        result.put("clueMoved", false); result.put("source", "UNKNOWN"); result.put("linkedToD01BlueLight", "UNKNOWN"); result.put("linkedToXiaoling", "UNKNOWN");
        result.put("xiaolingStatusSnapshot", d3.path("xiaolingStatus").asText("UNKNOWN")); result.put("xiaolingLocationSnapshot", d3.path("xiaolingLocation").asText("UNKNOWN"));
        result.put("xiaolingRelationshipSnapshot", d3.path("currentRelationshipValue").asInt(d3.path("previousRelationshipValue").asInt(0)));
        result.put("relationshipDelta", 0); result.put("completedAt", now.toString());
        if (!completeEvent(event, result, now)) return;
        remember(context.petId(), event, MemoryType.PET_EXPERIENCE, D04, Map.of("text", "我把林边淡蓝细线的证据记下来了。", "finalResult", finalResult), 85, "CURIOUS", "PET_EXPERIENCE:" + D04 + ":" + event.id(), now);
        expireAdvice(context.petId(), event.id(), now);
        updateState(context.petId(), "HOME_IDLE_AFTER_EVENT", "LAKE_HOUSE", "IDLE", now, null, 0, 0);
        proactive(context.petId(), event, "D04_COMPLETED", "我回来了。我把能确认的证据记下了，也把还不知道的部分留在原处。", "EVENT_RETURN", now);
    }

    private boolean completeEvent(Event event, Map<String, Object> result, LocalDateTime now) {
        int changed = jdbc.update("UPDATE pet_event_record SET status='COMPLETED',completed_at=?,structured_result_json=CAST(? AS JSON),ai_generation_status='FALLBACK' WHERE id=? AND status='EXECUTING'",
            now, write(result), event.id());
        if (changed != 1) return false;
        recordEventCompleted(event);
        StoryDefinition definition = boundDefinition(event);
        effects.execute(definition.resultConfig(), new SettlementEffectPort(event, now));
        return true;
    }

    private void createAdvice(long petId, Event event, long sourceMessageId, String source, String advice, LocalDateTime now) {
        memories.upsertMemoryCandidate(petId, new MemoryCandidate(MemoryType.PET_ADVICE, "STORY_ADVICE",
            Map.of("eventId", event.storyCode(), "adviceType", advice, "sourceText", source,
                "text", UiFactText.adviceMemory(advice, source)),
            1.0, MemoryStatus.ACTIVE, 82, "CARING", now, null, "PET_ADVICE:" + event.storyCode() + ":" + event.id(),
            sourceMessageId > 0 ? sourceMessageId : null, event.id(), List.of(event.storyCode(), "ADVICE")));
        if (analytics != null) {
            Long userId = jdbc.query("SELECT user_id FROM pet WHERE id=?", (rs, row) -> rs.getLong(1), petId).stream().findFirst().orElse(null);
            analytics.recordAfterCommit(new AnalyticsEventService.AnalyticsEventCommand(AnalyticsEventType.EVENT_ADVICE_SUBMITTED,
                AnalyticsEventService.deterministicId(AnalyticsEventType.EVENT_ADVICE_SUBMITTED, String.valueOf(event.id())), userId, petId,
                String.valueOf(sourceMessageId), null, event.id(), null,
                Map.of("event_record_id", event.id(), "event_type", event.storyCode(), "advice_type", advice)));
        }
    }

    private void remember(long petId, Event event, MemoryType type, String subject, Map<String, ?> content,
                          int importance, String emotion, String dedup, LocalDateTime now) {
        Map<String, Object> stored = new LinkedHashMap<>();
        content.forEach(stored::put);
        memories.upsertMemoryCandidate(petId, new MemoryCandidate(type, subject, stored, 1.0, MemoryStatus.ACTIVE,
            importance, emotion, now, null, dedup, null, event.id(), List.of(event.storyCode())));
    }

    private void expireAdvice(long petId, long eventId, LocalDateTime now) {
        jdbc.update("UPDATE pet_memory SET memory_status='EXPIRED',valid_until=?,updated_at=NOW(3) WHERE pet_id=? AND related_event_record_id=? AND memory_type='PET_ADVICE' AND memory_status='ACTIVE'", now, petId, eventId);
    }

    private AdviceResult adviceReply(Event event, String advice, String decision) {
        return switch (event.storyCode()) {
            case D01 -> new AdviceResult(event.id(), D01, advice, decision,
                "CAREFUL_OBSERVE".equals(decision) ? "好，我去树林边缘看看，不会走太远。" : "我会往树林里多看一眼，也会记得回家的方向。", "OUTING", "WALK");
            case D02 -> new AdviceResult(event.id(), D02, advice, decision,
                "RESCUE_HOME".equals(decision) ? "我会先慢慢靠近，不吓到它。如果它愿意，我就把它带回来休息。" : "HELP_AT_FOREST".equals(decision) ? "我先给它留一点食物和水，在旁边陪它一会儿。我不会强行碰它。" : "好，我先不靠近，在远一点的地方确认它暂时安全。", "OUTING", "WALK");
            case D03 -> new AdviceResult(event.id(), D03, advice, decision, "我会尊重小翎的节奏，也会把我们的选择好好陪到最后。", "OUTING", "WALK");
            case D04 -> new AdviceResult(event.id(), D04, advice, decision, "我会认真调查，但不会把猜测当成答案。等我回来告诉你确认到的事。", "OUTING", "WALK");
            default -> null;
        };
    }

    private void proactive(long petId, Event event, String requestType, String content, String source, LocalDateTime now) {
        String reviewedContent = content;
        if (safety != null) {
            Long userId = jdbc.query("SELECT user_id FROM pet WHERE id=?", (rs, n) -> rs.getLong(1), petId)
                .stream().findFirst().orElse(null);
            var verdict = safety.reviewTrustedOutput(userId, petId, requestType + ":" + event.id(), content, SafetyDirection.PROACTIVE);
            reviewedContent = verdict.canContinue() ? verdict.normalizedText() : "我有件事想换一种更安全的方式再告诉你。";
        }
        final String persistedContent = reviewedContent;
        String requestId = "EVENT_RETURN".equals(requestType) ? "EVENT_RETURN:" + event.id() : requestType + ":" + event.id();
        Long messageId;
        try {
            long session = session(petId);
            GeneratedKeyHolder keys = new GeneratedKeyHolder();
            jdbc.update(connection -> {
                PreparedStatement statement = connection.prepareStatement("INSERT INTO pet_chat_message(session_id,pet_id,request_id,related_event_record_id,role,content,message_type,structured_metadata_json,model_name,input_tokens,output_tokens,created_at) VALUES (?,?,?,?,'PET',?,'PROACTIVE',CAST(? AS JSON),'template',0,0,?)", Statement.RETURN_GENERATED_KEYS);
                statement.setLong(1, session); statement.setLong(2, petId); statement.setString(3, requestId); statement.setLong(4, event.id());
                statement.setString(5, persistedContent); statement.setString(6, write(Map.of("source", source, "eventId", event.storyCode(), "eventRecordId", event.id())));
                statement.setTimestamp(7, Timestamp.valueOf(now)); return statement;
            }, keys);
            jdbc.update("UPDATE pet_chat_session SET message_count=message_count+1 WHERE id=?", session);
            Number key = keys.getKey();
            messageId = key == null ? null : key.longValue();
        } catch (DuplicateKeyException ignored) {
            messageId = jdbc.query("SELECT id FROM pet_chat_message WHERE pet_id=? AND request_id=?",
                (rs, row) -> rs.getLong(1), petId, requestId).stream().findFirst().orElse(null);
        }
        if (messageId != null && awaitingAdviceNotification(requestType) && pushNotifications != null) {
            createAwaitingAdviceOutbox(petId, event, messageId, now);
        }
        if (messageId != null && analytics != null) {
            Owner owner = jdbc.query("SELECT p.user_id,p.name,u.timezone FROM pet p JOIN `user` u ON u.id=p.user_id WHERE p.id=?",
                (rs, row) -> new Owner(rs.getLong(1), rs.getString(2), ZoneId.of(rs.getString(3))), petId).getFirst();
            analytics.recordAfterCommit(new AnalyticsEventService.AnalyticsEventCommand(AnalyticsEventType.PROACTIVE_MESSAGE_CREATED,
                AnalyticsEventService.deterministicId(AnalyticsEventType.PROACTIVE_MESSAGE_CREATED, String.valueOf(messageId)), owner.userId(), petId, requestId,
                null, event.id(), null, Map.of("message_id", messageId, "message_type", requestType, "target_type", "EVENT", "event_record_id", event.id())));
        }
    }

    private void recordEventCompleted(Event event) {
        if (analytics == null) return;
        Owner owner = jdbc.query("SELECT p.user_id,p.name,u.timezone FROM pet_event_record r JOIN pet p ON p.id=r.pet_id JOIN `user` u ON u.id=p.user_id WHERE r.id=?",
            (rs, row) -> new Owner(rs.getLong(1), rs.getString(2), ZoneId.of(rs.getString(3))), event.id()).getFirst();
        analytics.recordAfterCommit(new AnalyticsEventService.AnalyticsEventCommand(AnalyticsEventType.EVENT_COMPLETED,
            AnalyticsEventService.deterministicId(AnalyticsEventType.EVENT_COMPLETED, String.valueOf(event.id())), owner.userId(), null, null,
            null, event.id(), null, Map.of("event_record_id", event.id(), "event_type", event.storyCode(),
                "result_type", event.decision() == null ? "RULE" : event.decision())));
    }

    private boolean awaitingAdviceNotification(String requestType) {
        return "D02_DISCOVERY_RETURN".equals(requestType)
            || "D03_ASK_USER".equals(requestType)
            || "D04_ASK_INVESTIGATION".equals(requestType);
    }

    /** The enclosing StoryExecutionRouter transaction commits the proactive message and this outbox atomically. */
    private void createAwaitingAdviceOutbox(long petId, Event event, long messageId, LocalDateTime now) {
        Owner owner = jdbc.query("""
            SELECT p.user_id,p.name,u.timezone FROM pet p JOIN `user` u ON u.id=p.user_id WHERE p.id=?
            """, (rs, row) -> new Owner(rs.getLong(1), rs.getString(2), ZoneId.of(rs.getString(3))), petId).getFirst();
        LocalDateTime scheduledUtc = LocalDateTime.ofInstant(now.atZone(owner.timezone()).toInstant(), ZoneOffset.UTC);
        LocalDateTime expireUtc = LocalDateTime.ofInstant(now.plusHours(4).atZone(owner.timezone()).toInstant(), ZoneOffset.UTC);
        String petName = owner.petName().codePointCount(0, owner.petName().length()) > 48
            ? owner.petName().substring(0, 48) : owner.petName();
        pushNotifications.createNotification(new PushNotificationService.CreatePushNotificationCommand(
            owner.userId(), messageId, "EVENT_AWAITING_ADVICE", "EVENT", "EVENT", event.id(),
            petName + "想问问你", "它遇到了一件需要你建议的事，正在等你的回应。", "/events/" + event.id(),
            "EVENT_AWAITING_ADVICE:" + event.id(), scheduledUtc, expireUtc));
    }

    /** Shared local gate for legacy deterministic messages that still serve already-bound instances. */
    public String safeProactiveContent(long petId, String requestId, String content) {
        if (safety == null) return content;
        Long userId = jdbc.query("SELECT user_id FROM pet WHERE id=?", (rs, n) -> rs.getLong(1), petId)
            .stream().findFirst().orElse(null);
        var verdict = safety.reviewTrustedOutput(userId, petId, requestId, content, SafetyDirection.PROACTIVE);
        return verdict.canContinue() ? verdict.normalizedText() : "我有件事想换一种更安全的方式再告诉你。";
    }

    private long session(long petId) {
        Long id = jdbc.query("SELECT id FROM pet_chat_session WHERE pet_id=? AND ended_at IS NULL ORDER BY started_at DESC LIMIT 1", (rs, n) -> rs.getLong(1), petId).stream().findFirst().orElse(null);
        if (id != null) return id;
        String no = "STORY_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase(Locale.ROOT);
        try { jdbc.update("INSERT INTO pet_chat_session(pet_id,session_no) VALUES (?,?)", petId, no); }
        catch (DuplicateKeyException ignored) { }
        return jdbc.query("SELECT id FROM pet_chat_session WHERE pet_id=? AND ended_at IS NULL ORDER BY started_at DESC LIMIT 1", (rs, n) -> rs.getLong(1), petId).getFirst();
    }

    private void updateState(long petId, String status, String location, String action, LocalDateTime now,
                             LocalDateTime expected, int energyDelta, int moodDelta) {
        jdbc.update("UPDATE pet_state SET current_status=?,current_location=?,current_action=?,energy=LEAST(100,GREATEST(0,energy+?)),mood=LEAST(100,GREATEST(0,mood+?)),state_started_at=?,state_expected_end_at=?,last_advance_time=?,version=version+1 WHERE pet_id=?",
            status, location, action, energyDelta, moodDelta, now, expected, now, petId);
    }

    private State lockState(long petId) {
        return jdbc.query("SELECT current_status,state_expected_end_at FROM pet_state WHERE pet_id=? FOR UPDATE",
            (rs, n) -> new State(rs.getString(1), rs.getTimestamp(2) == null ? null : rs.getTimestamp(2).toLocalDateTime()), petId).stream().findFirst().orElse(null);
    }

    private Event activeEvent(long petId, boolean lock) {
        return jdbc.query("SELECT id,event_id,status,user_choice,pet_decision,choice_deadline_at,CAST(structured_result_json AS CHAR) FROM pet_event_record WHERE pet_id=? AND event_id IN (?,?,?,?) AND status IN ('PENDING','WAITING_USER_CHOICE','EXECUTING') ORDER BY id DESC LIMIT 1" + (lock ? " FOR UPDATE" : ""),
            this::mapEvent, petId, D01, D02, D03, D04).stream().findFirst().orElse(null);
    }

    private Event eventById(long petId, long id, boolean lock) {
        return jdbc.query("SELECT id,event_id,status,user_choice,pet_decision,choice_deadline_at,CAST(structured_result_json AS CHAR) FROM pet_event_record WHERE pet_id=? AND id=?" + (lock ? " FOR UPDATE" : ""),
            this::mapEvent, petId, id).stream().findFirst().orElse(null);
    }

    private Event eventByKey(String key) {
        return jdbc.query("SELECT id,event_id,status,user_choice,pet_decision,choice_deadline_at,CAST(structured_result_json AS CHAR) FROM pet_event_record WHERE idempotency_key=?", this::mapEvent, key).getFirst();
    }

    private Event mapEvent(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
        JsonNode root = read(rs.getString(7));
        Timestamp deadline = rs.getTimestamp(6);
        return new Event(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5),
            deadline == null ? null : deadline.toLocalDateTime(), root.path("phase").asText(),
            root.path("engineType").asText(), root.path("definitionVersion").asInt(0), rs.getString(7));
    }

    private void requireGeneric(Event event) {
        if (!event.generic()) throw new IllegalStateException("GenericStoryEngine rejected non-Generic instance " + event.id());
    }

    private StoryDefinition boundDefinition(Event event) {
        requireGeneric(event);
        return definitions.published(event.storyCode(), event.version()).orElseThrow(() ->
            new IllegalStateException("Bound published story definition is unavailable: " + event.storyCode() + " v" + event.version()));
    }

    private StoryDefinition definition(String code) {
        return definitions.latestPublished(code).orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "没有可用的 PUBLISHED 剧情定义：" + code));
    }

    private boolean exists(long petId, String code) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM pet_event_record WHERE pet_id=? AND event_id=?", Integer.class, petId, code);
        return count != null && count > 0;
    }

    private boolean d02Eligible(long petId, LocalDateTime now) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM pet_event_record WHERE pet_id=? AND event_id=? AND status='COMPLETED' AND completed_at<? AND (JSON_CONTAINS(structured_result_json,'\"FAINT_BLUE_LIGHT\"','$.unresolvedClues') OR JSON_CONTAINS(structured_result_json,'\"SMALL_FOOTPRINTS\"','$.unresolvedClues') OR JSON_SEARCH(structured_result_json,'one','FOUND_SMALL_FOOTPRINTS') IS NOT NULL)", Integer.class, petId, D01, now.toLocalDate().atStartOfDay());
        return count != null && count > 0 && noOtherActive(petId, D02);
    }

    private boolean d03Eligible(long petId, LocalDateTime now) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM pet_event_record r JOIN npc_relation n ON n.pet_id=r.pet_id AND n.npc_id='XIAO_LING' WHERE r.pet_id=? AND r.event_id=? AND r.status='COMPLETED' AND r.completed_at<?", Integer.class, petId, D02, now.toLocalDate().minusDays(1).atStartOfDay());
        return count != null && count > 0 && noOtherActive(petId, D03);
    }

    private boolean d04Eligible(long petId, LocalDateTime now) {
        JsonNode d3 = latestResult(petId, D03);
        if (!"COMPLETED".equals(d3.path("phase").asText()) || !(d3.path("blueClueObserved").asBoolean(false) || "PALE_BLUE_THREAD".equals(d3.path("blueClueType").asText()))) return false;
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM pet_event_record WHERE pet_id=? AND event_id=? AND status='COMPLETED' AND completed_at<?", Integer.class, petId, D03, now.toLocalDate().minusDays(1).atStartOfDay());
        return count != null && count > 0 && noOtherActive(petId, D04);
    }

    private boolean noOtherActive(long petId, String code) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM pet_event_record WHERE pet_id=? AND event_id<>? AND status IN ('PENDING','WAITING_USER_CHOICE','EXECUTING')", Integer.class, petId, code);
        return count != null && count == 0;
    }

    private Relation relation(long petId, boolean lock) {
        return jdbc.query("SELECT relationship_level,CAST(relationship_memory_json AS CHAR) FROM npc_relation WHERE pet_id=? AND npc_id='XIAO_LING'" + (lock ? " FOR UPDATE" : ""),
            (rs, n) -> new Relation(rs.getInt(1), rs.getString(2)), petId).stream().findFirst().orElse(null);
    }

    private String previousLocation(Relation relation) {
        if (relation == null) return "FOREST_EDGE";
        String value = read(relation.memory()).path("currentLocation").asText();
        return value.isBlank() ? "FOREST_EDGE" : value;
    }

    private String latestDecision(long petId, String code) {
        return jdbc.query("SELECT pet_decision FROM pet_event_record WHERE pet_id=? AND event_id=? AND status='COMPLETED' ORDER BY id DESC LIMIT 1",
            (rs, n) -> rs.getString(1), petId, code).stream().findFirst().orElse("");
    }

    private JsonNode latestResult(long petId, String code) {
        String raw = jdbc.query("SELECT CAST(structured_result_json AS CHAR) FROM pet_event_record WHERE pet_id=? AND event_id=? AND status='COMPLETED' ORDER BY id DESC LIMIT 1",
            (rs, n) -> rs.getString(1), petId, code).stream().findFirst().orElse("{}");
        return read(raw);
    }

    private void assertOwned(StoryExecutionContext context) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM pet WHERE id=? AND user_id=? AND pet_no=? AND status=1", Integer.class,
            context.petId(), context.userId(), context.petNo());
        if (count == null || count != 1) throw new ApiException(HttpStatus.FORBIDDEN, "无权访问这只宠物");
    }

    private boolean home(String value) { return "AT_HOME".equals(value) || "HOME_IDLE".equals(value) || "HOME_IDLE_AFTER_EVENT".equals(value); }
    private Map<String, String> fact(String code, String type, String subject) { return Map.of("factCode", code, "type", type, "subject", subject); }
    private JsonNode read(String value) { try { return json.readTree(value == null ? "{}" : value); } catch (Exception ignored) { return json.createObjectNode(); } }
    private String write(Object value) { try { return json.writeValueAsString(value); } catch (Exception exception) { throw new IllegalStateException("Cannot serialize story value", exception); } }
    private void requireRuntime() { if (jdbc == null || memories == null || decisions == null) throw new IllegalStateException("Generic lifecycle is unavailable in rule-only engine"); }
    private StoryInstance instance(Event event) { return new StoryInstance(event.id(), event.storyCode(), event.status(), event.phase(), event.engineType(), event.version(), event.userChoice(), event.decision(), event.resultJson()); }

    private String d02Return(String decision) {
        if ("RESCUE_HOME".equals(decision)) return "我回来了。\n\n我慢慢靠近以后，小翎没有再躲得那么厉害。我把它带回来了，现在它正在安静休息。";
        if ("HELP_AT_FOREST".equals(decision)) return "我回来了。\n\n我给小翎留了一点食物和水，也在旁边守了一会儿。它现在还留在树林边上。";
        return "我回来了。\n\n我照你说的没有靠近，只在远一点的地方看着。小翎还留在树林边上。";
    }

    private final class SettlementEffectPort implements StoryEffectExecutor.EffectPort {
        private final Event event;
        private final LocalDateTime now;

        private SettlementEffectPort(Event event, LocalDateTime now) { this.event = event; this.now = now; }
        public void updatePetState(JsonNode ignored) { }
        public void updatePetLocation(JsonNode ignored) { }
        public void upsertNpcRelation(JsonNode ignored) { }
        public void appendFact(JsonNode ignored) { }
        public void createPetAdvice(JsonNode ignored) { }
        public void expirePetAdvice(JsonNode ignored) { }
        public void createPetExperience(JsonNode ignored) { }
        public void createActiveMessage(JsonNode ignored) { }
        public void createDiary(JsonNode ignored) {
            if (sharedMemories != null) sharedMemories.recordCompletedEvent(event.id(), now);
        }
        public void completeEvent(JsonNode ignored) { }
    }

    public record AdviceResult(long eventRecordId, String storyCode, String advice, String decision,
                               String reply, String lifeState, String suggestedAction) { }
    public record FactReply(long eventRecordId, String content, String source) { }
    public record StoryInstance(long eventRecordId, String storyCode, String status, String phase,
                                String engineType, int definitionVersion, String userChoice,
                                String petDecision, String resultJson) { }
    public record ReturnMessage(long messageId, String content, long eventRecordId,
                                LocalDateTime resultReadAt) { }
    private record State(String status, LocalDateTime expectedEndAt) { }
    private record Owner(long userId, String petName, ZoneId timezone) { }
    private record Relation(int level, String memory) { }
    private record Event(long id, String storyCode, String status, String userChoice, String decision,
                         LocalDateTime deadline, String phase, String engineType, int version, String resultJson) {
        boolean generic() { return "GENERIC".equals(engineType) && version > 0; }
    }
}
