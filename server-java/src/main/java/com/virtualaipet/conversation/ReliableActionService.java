package com.virtualaipet.conversation;

import static com.virtualaipet.conversation.ConversationModels.*;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.virtualaipet.analytics.AnalyticsEventService;
import com.virtualaipet.analytics.AnalyticsEventType;
import com.virtualaipet.care.PetCareService;
import com.virtualaipet.memory.MemoryCandidate;
import com.virtualaipet.memory.MemoryStatus;
import com.virtualaipet.memory.MemoryType;
import com.virtualaipet.memory.PetMemoryService;
import com.virtualaipet.outing.NormalOutingService;
import com.virtualaipet.service.ChatMemoryExtractor;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Executes business side effects before any completion wording is persisted. */
@Service
public class ReliableActionService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final ConversationUnderstandingService understanding;
    private final CapabilityRegistry registry;
    private final NormalOutingService outings;
    private final PetCareService care;
    private final ChatMemoryExtractor extractor;
    private final PetMemoryService memories;
    private final AnalyticsEventService analytics;
    private final SideEffectSafetyGate safetyGate;

    public ReliableActionService(JdbcTemplate jdbc, ObjectMapper json,
                                 ConversationUnderstandingService understanding,
                                 CapabilityRegistry registry, NormalOutingService outings,
                                 PetCareService care, ChatMemoryExtractor extractor,
                                 PetMemoryService memories, AnalyticsEventService analytics,
                                 SideEffectSafetyGate safetyGate) {
        this.jdbc = jdbc;
        this.json = json;
        this.understanding = understanding;
        this.registry = registry;
        this.outings = outings;
        this.care = care;
        this.extractor = extractor;
        this.memories = memories;
        this.analytics = analytics;
        this.safetyGate = safetyGate;
    }

    public boolean requiresReliableRoute(String message) {
        return requiresReliableRoute(understand(message));
    }

    public Understanding understand(String message) {
        return understanding.understand(message, List.of());
    }

    public boolean requiresReliableRoute(Understanding understood) {
        ActionType action = understood.actionRequest().actionType();
        return action != ActionType.NONE
            && !List.of(ActionType.GET_CURRENT_LOCATION, ActionType.GET_CURRENT_STATE,
                ActionType.GET_EVENT_STATUS, ActionType.EVENT_SUGGEST).contains(action);
    }

    /** Story engines own their detailed choice matcher; this gate owns semantic authorization. */
    public boolean allowsEventAdvice(RealitySnapshot reality, String message, boolean eventMatcherAccepted) {
        Understanding understood = understanding.understandEventAdvice(message, List.of(), eventMatcherAccepted);
        CapabilityDecision capability = registry.decide(
            new ActionRequest(ActionType.EVENT_SUGGEST, Map.of(), 0.96, message), reality);
        return capability.canExecute() && safetyGate.eventAdvice(understood, eventMatcherAccepted).allowed();
    }

    public Optional<ActionResult> execute(RealitySnapshot reality, String message, long sourceMessageId) {
        return execute(reality, understand(message), sourceMessageId, null);
    }

    /** Executes a previously parsed semantic decision; explicit UI identity always wins fuzzy matching. */
    public Optional<ActionResult> execute(RealitySnapshot reality, Understanding understood,
                                         long sourceMessageId, Long explicitMemoryId) {
        ActionRequest request = withExplicitMemoryId(understood.actionRequest(), explicitMemoryId);
        if (request.actionType() == ActionType.NONE || request.actionType() == ActionType.EVENT_SUGGEST
            || List.of(ActionType.GET_CURRENT_LOCATION, ActionType.GET_CURRENT_STATE,
                ActionType.GET_EVENT_STATUS).contains(request.actionType())) return Optional.empty();

        analytics.recordAfterCommit(new AnalyticsEventService.AnalyticsEventCommand(AnalyticsEventType.CHAT_INTENT_DETECTED,
            AnalyticsEventService.deterministicId(AnalyticsEventType.CHAT_INTENT_DETECTED, String.valueOf(sourceMessageId)),
            userId(reality.petId()), reality.petId(), String.valueOf(sourceMessageId), null, null, null,
            Map.of("intent", understood.intent().name(), "need", understood.need().name(),
                "emotion", understood.emotion().name(), "strategy", understood.strategy().name())));

        CapabilityDecision decision = registry.decide(request, reality);
        SideEffectSafetyGate.GateDecision gate = safetyGate.decide(understood, request, decision.capability());
        if (!gate.allowed()) {
            decision = new CapabilityDecision(decision.capability(), false, ActionStatus.REJECTED, gate.reasonCode());
        }
        recordDecision(reality, sourceMessageId, request, decision);
        if (!decision.canExecute()) {
            ActionResult result = new ActionResult(request.actionType(), decision.status(), decision.reasonCode(),
                facts(reality), limitation(request.actionType(), decision.reasonCode()));
            recordResult(reality, sourceMessageId, result);
            return Optional.of(result);
        }

        // Unexpected persistence failures deliberately escape: the enclosing chat transaction rolls
        // back and therefore cannot save a false completion reply.
        ActionResult result = switch (request.actionType()) {
            case PET_RECALL -> recall(reality);
            case NORMAL_OUTING_START -> startOuting(reality);
            case CARE_FEED, CARE_TOUCH, CARE_PLAY -> care(reality, request, sourceMessageId);
            case PET_RENAME -> rename(reality, request, sourceMessageId);
            case MEMORY_CREATE -> remember(reality, request, sourceMessageId);
            case MEMORY_FORGET -> forget(reality, request);
            case MEMORY_UPDATE -> correct(reality, request);
            default -> new ActionResult(request.actionType(), ActionStatus.UNSUPPORTED,
                "EXECUTOR_NOT_REGISTERED", facts(reality), "这件事我现在还不能真的替你完成。");
        };
        recordResult(reality, sourceMessageId, result);
        return Optional.of(result);
    }

    private ActionRequest withExplicitMemoryId(ActionRequest request, Long explicitMemoryId) {
        if (explicitMemoryId == null || (request.actionType() != ActionType.MEMORY_FORGET
            && request.actionType() != ActionType.MEMORY_UPDATE)) return request;
        Map<String, String> parameters = new LinkedHashMap<>(request.parameters());
        parameters.put("targetMemoryId", explicitMemoryId.toString());
        return new ActionRequest(request.actionType(), parameters, request.confidence(), request.sourceMessage());
    }

    private ActionResult recall(RealitySnapshot reality) {
        boolean changed = outings.recall(reality.petId(), reality.currentTime());
        String status = state(reality.petId(), "current_status");
        if ((changed || "HOME_IDLE".equals(status)) && "HOME_IDLE".equals(status)) {
            return success(ActionType.PET_RECALL, "NORMAL_OUTING_RECALLED",
                Map.of("status", status, "location", state(reality.petId(), "current_location")),
                "好，我已经回到湖边小屋了。");
        }
        return failed(ActionType.PET_RECALL, "RECALL_NOT_PERSISTED", "我还没有真的回到家，先不要把我当成已经回来了。");
    }

    private ActionResult startOuting(RealitySnapshot reality) {
        outings.start(reality.petId(), reality.currentTime());
        State state = currentState(reality.petId());
        if (NormalOutingService.STATUS.equals(state.status()) && state.expectedEndAt() != null) {
            return success(ActionType.NORMAL_OUTING_START, "NORMAL_OUTING_STARTED",
                Map.of("status", state.status(), "location", state.location(),
                    "expectedReturnAt", state.expectedEndAt().toString(), "durationSeconds", "60"),
                "好，我出去转转，约 60 秒后回来。");
        }
        return failed(ActionType.NORMAL_OUTING_START, "OUTING_NOT_PERSISTED", "我还没有真的出门，先留在家里陪你。");
    }

    private ActionResult care(RealitySnapshot reality, ActionRequest request, long sourceMessageId) {
        String code = switch (request.actionType()) {
            case CARE_FEED -> "FEED";
            case CARE_PLAY -> "PLAY";
            default -> "TOUCH_HEAD";
        };
        PetCareService.Result result = care.act(reality.petNo(), "CHAT_ACTION:" + sourceMessageId, code);
        Integer persisted = jdbc.queryForObject("SELECT COUNT(*) FROM pet_care_interaction WHERE pet_id=? AND request_id=?",
            Integer.class, reality.petId(), "CHAT_ACTION:" + sourceMessageId);
        if (persisted == null || persisted != 1) {
            return failed(request.actionType(), "CARE_RESULT_NOT_PERSISTED", "这次照顾没有真正记录成功，我们先不要当成做完了。");
        }
        return success(request.actionType(), result.resultCode(), Map.of("actionType", result.actionType(),
            "effective", String.valueOf(result.effective()), "reaction", result.reactionCode()), result.responseText());
    }

    private ActionResult rename(RealitySnapshot reality, ActionRequest request, long sourceMessageId) {
        String name = request.parameters().getOrDefault("name", "").trim().replaceAll("\\s+", " ");
        if (name.isBlank() || name.length() > 16) {
            return new ActionResult(ActionType.PET_RENAME, ActionStatus.MISSING_INFORMATION,
                "PET_NAME_INVALID", facts(reality), "名字需要是 1 到 16 个字符，你想叫我什么？");
        }
        String old = jdbc.queryForObject("SELECT name FROM pet WHERE id=? FOR UPDATE", String.class, reality.petId());
        jdbc.update("UPDATE pet SET name=? WHERE id=?", name, reality.petId());
        memories.upsertMemoryCandidate(reality.petId(), new MemoryCandidate(MemoryType.SHARED_IMPORTANT_EVENT,
            "PET_RENAMED", Map.of("oldName", old, "newName", name,
                "summary", "你把我的名字从“" + old + "”改成了“" + name + "”。"),
            1, MemoryStatus.ACTIVE, 90, "WARM", reality.currentTime(), null,
            "PET_RENAMED:" + sourceMessageId, sourceMessageId, null, List.of("PET_RENAMED", "NAME")));
        String persisted = jdbc.queryForObject("SELECT name FROM pet WHERE id=?", String.class, reality.petId());
        return name.equals(persisted)
            ? success(ActionType.PET_RENAME, "PET_RENAMED", Map.of("oldName", old, "petName", name),
                "好，从现在起我叫“" + name + "”。")
            : failed(ActionType.PET_RENAME, "RENAME_NOT_PERSISTED", "名字还没有真正改好，我们先继续用原来的名字。");
    }

    private ActionResult remember(RealitySnapshot reality, ActionRequest request, long sourceMessageId) {
        String content = request.parameters().getOrDefault("content", "").trim();
        if (sensitive(content)) {
            return new ActionResult(ActionType.MEMORY_CREATE, ActionStatus.REJECTED, "SENSITIVE_MEMORY_REJECTED",
                facts(reality), "这类敏感信息我不会保存；请不要把密码、验证码或证件信息告诉我。");
        }
        List<MemoryCandidate> extracted = extractor.extract(content, reality.timezone(), reality.currentTime(), sourceMessageId);
        List<Long> ids = new ArrayList<>();
        for (MemoryCandidate candidate : extracted) {
            MemoryCandidate explicit = new MemoryCandidate(candidate.memoryType(), candidate.subject(),
                candidate.structuredContent(), 1, MemoryStatus.ACTIVE, Math.max(70, candidate.importance()),
                candidate.emotion(), candidate.validFrom(), candidate.validUntil(), candidate.dedupKey(),
                sourceMessageId, candidate.relatedEventRecordId(), candidate.recallTags());
            ids.add(memories.upsertMemoryCandidate(reality.petId(), explicit).memoryId());
        }
        if (ids.isEmpty()) {
            Map<String, Object> value = new LinkedHashMap<>();
            value.put("sourceText", content);
            value.put("text", "你让我记住：" + content);
            value.put("summary", content);
            value.put("source", "USER_EXPLICIT");
            ids.add(memories.upsertMemoryCandidate(reality.petId(), new MemoryCandidate(MemoryType.USER_FACT,
                "USER_EXPLICIT", value, 1, MemoryStatus.ACTIVE, 75, "CALM", reality.currentTime(), null,
                "USER_EXPLICIT:" + sourceMessageId, sourceMessageId, null, List.of("CHAT", "USER_EXPLICIT"))).memoryId());
        }
        Integer persisted = jdbc.queryForObject("SELECT COUNT(*) FROM pet_memory WHERE pet_id=? AND id IN ("
            + String.join(",", java.util.Collections.nCopies(ids.size(), "?")) + ") AND memory_status='ACTIVE' AND is_user_confirmed=1",
            Integer.class, args(reality.petId(), ids));
        return persisted != null && persisted == ids.size()
            ? success(ActionType.MEMORY_CREATE, "MEMORY_PERSISTED", Map.of("memoryIds", join(ids)),
                "嗯，我已经记住了：“" + content + "”。")
            : failed(ActionType.MEMORY_CREATE, "MEMORY_NOT_PERSISTED", "这件事还没有真正保存成功，我不会假装已经记住。");
    }

    private ActionResult forget(RealitySnapshot reality, ActionRequest request) {
        String query = request.parameters().getOrDefault("query", "").trim();
        Long targetId = targetMemoryId(request);
        List<Long> ids = targetId == null ? jdbc.query("""
            SELECT id FROM pet_memory
            WHERE pet_id=? AND memory_status='ACTIVE' AND is_user_confirmed=1
              AND sensitivity_level<>'SENSITIVE'
              AND (subject LIKE ? OR CAST(structured_content AS CHAR) LIKE ?)
            ORDER BY updated_at DESC LIMIT 8 FOR UPDATE
            """, (rs, row) -> rs.getLong(1), reality.petId(), "%" + query + "%", "%" + query + "%")
            : jdbc.query("""
                SELECT id FROM pet_memory
                WHERE id=? AND pet_id=? AND memory_status='ACTIVE' AND is_user_confirmed=1
                  AND sensitivity_level<>'SENSITIVE' FOR UPDATE
                """, (rs, row) -> rs.getLong(1), targetId, reality.petId());
        if (ids.isEmpty()) return new ActionResult(ActionType.MEMORY_FORGET, ActionStatus.CONFLICT,
            "MEMORY_NOT_FOUND", facts(reality), "我没有找到一条能可靠对应“" + query + "”的记忆，所以没有删除任何内容。");
        if (ids.size() > 1) return new ActionResult(ActionType.MEMORY_FORGET, ActionStatus.MISSING_INFORMATION,
            "MEMORY_TARGET_AMBIGUOUS", mergeFacts(reality, Map.of("candidateMemoryIds", join(ids))),
            "我找到了几条都可能对应“" + query + "”的记忆。请先选中具体一条，我不会批量忘掉。 ".trim());
        int changed = jdbc.update("UPDATE pet_memory SET memory_status='FORGOTTEN',valid_until=?,version=version+1,updated_at=? "
            + "WHERE pet_id=? AND id IN (" + String.join(",", java.util.Collections.nCopies(ids.size(), "?")) + ") AND memory_status='ACTIVE'",
            args(reality.currentTime(), reality.currentTime(), reality.petId(), ids));
        return changed > 0
            ? success(ActionType.MEMORY_FORGET, "MEMORY_FORGOTTEN", Map.of("forgottenCount", String.valueOf(changed)),
                "好，我已经把和“" + query + "”有关的这条记忆忘掉了。")
            : failed(ActionType.MEMORY_FORGET, "MEMORY_FORGET_NOT_PERSISTED", "这条记忆还没有真正删除，我不会说已经忘掉。");
    }

    private ActionResult correct(RealitySnapshot reality, ActionRequest request) {
        String oldValue = request.parameters().getOrDefault("oldValue", "");
        String newValue = request.parameters().getOrDefault("newValue", "");
        Long targetId = targetMemoryId(request);
        List<MemoryRow> rows = targetId == null ? jdbc.query("""
            SELECT id,memory_type,CAST(structured_content AS CHAR) content,valid_from,valid_until
            FROM pet_memory WHERE pet_id=? AND memory_status='ACTIVE' AND is_user_confirmed=1
              AND sensitivity_level<>'SENSITIVE' AND CAST(structured_content AS CHAR) LIKE ?
            ORDER BY updated_at DESC LIMIT 8 FOR UPDATE
            """, (rs, row) -> new MemoryRow(rs.getLong(1), rs.getString(2), rs.getString(3),
            timestamp(rs.getTimestamp(4)), timestamp(rs.getTimestamp(5))), reality.petId(), "%" + oldValue + "%")
            : jdbc.query("""
                SELECT id,memory_type,CAST(structured_content AS CHAR) content,valid_from,valid_until
                FROM pet_memory WHERE id=? AND pet_id=? AND memory_status='ACTIVE'
                  AND is_user_confirmed=1 AND sensitivity_level<>'SENSITIVE' FOR UPDATE
                """, (rs, row) -> new MemoryRow(rs.getLong(1), rs.getString(2), rs.getString(3),
                timestamp(rs.getTimestamp(4)), timestamp(rs.getTimestamp(5))), targetId, reality.petId());
        if (rows.isEmpty()) return new ActionResult(ActionType.MEMORY_UPDATE, ActionStatus.CONFLICT,
            "MEMORY_NOT_FOUND", facts(reality), "你说得对，不过我没有找到那条旧记忆，所以没有擅自改动别的内容。");
        if (rows.size() > 1) {
            List<Long> ids = rows.stream().map(MemoryRow::id).toList();
            return new ActionResult(ActionType.MEMORY_UPDATE, ActionStatus.MISSING_INFORMATION,
                "MEMORY_TARGET_AMBIGUOUS", mergeFacts(reality, Map.of("candidateMemoryIds", join(ids))),
                "我找到了几条都可能对应“" + oldValue + "”的记忆。请先选中具体一条，我不会批量修改。");
        }
        int changed = 0;
        for (MemoryRow row : rows) {
            Map<String, Object> value = read(row.content());
            replaceStrings(value, oldValue, newValue);
            LocalDateTime validFrom = row.validFrom();
            LocalDateTime validUntil = row.validUntil();
            LocalDate corrected = correctedDate(value, oldValue, newValue, reality.currentTime().toLocalDate());
            if (corrected != null && ("USER_UPCOMING_EVENT".equals(row.type()) || "OPEN_TOPIC".equals(row.type()))) {
                value.put("eventDate", corrected.toString());
                value.put("dueAt", corrected.toString());
                value.put("followUpWindowStart", corrected.atTime(18, 0).toString());
                value.put("followUpWindowEnd", corrected.plusDays(2).atTime(21, 0).toString());
                validFrom = "USER_UPCOMING_EVENT".equals(row.type()) ? corrected.atStartOfDay() : reality.currentTime();
                validUntil = "USER_UPCOMING_EVENT".equals(row.type()) ? corrected.plusDays(1).atTime(23, 59, 59)
                    : corrected.plusDays(2).atTime(21, 0);
            }
            changed += jdbc.update("UPDATE pet_memory SET structured_content=CAST(? AS JSON),valid_from=?,valid_until=?,version=version+1,updated_at=? WHERE id=? AND pet_id=? AND memory_status='ACTIVE'",
                write(value), validFrom, validUntil, reality.currentTime(), row.id(), reality.petId());
        }
        return changed > 0
            ? success(ActionType.MEMORY_UPDATE, "MEMORY_CORRECTED", Map.of("updatedCount", String.valueOf(changed), "newValue", newValue),
                "你说得对，我已经把“" + oldValue + "”改成“" + newValue + "”了。")
            : failed(ActionType.MEMORY_UPDATE, "MEMORY_UPDATE_NOT_PERSISTED", "这次修正没有真正保存成功，我不会假装已经改好。");
    }

    private Map<String, String> mergeFacts(RealitySnapshot reality, Map<String, String> extra) {
        Map<String, String> value = new LinkedHashMap<>(facts(reality));
        value.putAll(extra);
        return Map.copyOf(value);
    }

    private Long targetMemoryId(ActionRequest request) {
        try {
            String value = request.parameters().get("targetMemoryId");
            return value == null || value.isBlank() ? null : Long.valueOf(value);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private void recordDecision(RealitySnapshot reality, long messageId, ActionRequest request, CapabilityDecision decision) {
        analytics.recordAfterCommit(new AnalyticsEventService.AnalyticsEventCommand(AnalyticsEventType.CHAT_CAPABILITY_DECIDED,
            AnalyticsEventService.deterministicId(AnalyticsEventType.CHAT_CAPABILITY_DECIDED, String.valueOf(messageId)),
            userId(reality.petId()), reality.petId(), String.valueOf(messageId), null, null, null,
            Map.of("action_type", request.actionType().name(), "capability_type", decision.capability().type().name(),
                "decision", decision.status().name(), "reason_code", decision.reasonCode())));
    }

    private void recordResult(RealitySnapshot reality, long messageId, ActionResult result) {
        AnalyticsEventType type = result.success() ? AnalyticsEventType.CHAT_ACTION_EXECUTED : AnalyticsEventType.CHAT_ACTION_REJECTED;
        analytics.recordAfterCommit(new AnalyticsEventService.AnalyticsEventCommand(type,
            AnalyticsEventService.deterministicId(type, String.valueOf(messageId)), userId(reality.petId()),
            reality.petId(), String.valueOf(messageId), null, null, null,
            Map.of("action_type", result.actionType().name(), "status", result.status().name(),
                "reason_code", result.reasonCode())));
        if (result.status() == ActionStatus.UNSUPPORTED) {
            analytics.recordAfterCommit(new AnalyticsEventService.AnalyticsEventCommand(AnalyticsEventType.UNSUPPORTED_CAPABILITY_REQUESTED,
                AnalyticsEventService.deterministicId(AnalyticsEventType.UNSUPPORTED_CAPABILITY_REQUESTED, String.valueOf(messageId)),
                userId(reality.petId()), reality.petId(), String.valueOf(messageId), null, null, null,
                Map.of("action_type", result.actionType().name(), "reason_code", result.reasonCode())));
        }
        if (result.status() == ActionStatus.MISSING_INFORMATION) {
            analytics.recordAfterCommit(new AnalyticsEventService.AnalyticsEventCommand(AnalyticsEventType.CLARIFICATION_REQUESTED,
                AnalyticsEventService.deterministicId(AnalyticsEventType.CLARIFICATION_REQUESTED, String.valueOf(messageId)),
                userId(reality.petId()), reality.petId(), String.valueOf(messageId), null, null, null,
                Map.of("action_type", result.actionType().name(), "reason_code", result.reasonCode())));
        }
    }

    private String limitation(ActionType type, String reason) {
        if ("STORY_OUTING_LOCKED".equals(reason)) return "这次是已经开始的剧情外出，我不能用普通召回把它强行结束；完成后我会按真实状态回家。";
        if ("PET_ALREADY_HOME".equals(reason)) return "我已经在湖边小屋了。";
        if ("PET_STATE_NOT_HOME".equals(reason)) return "我现在正忙着已有的事情，不能同时再开始一次普通外出。";
        if ("CARE_NOT_AVAILABLE".equals(reason)) return "我现在不在适合互动的状态，等我真正回家后再陪你。";
        return switch (type) {
            case REMINDER_CREATE -> "我现在还不能创建真的闹钟或定时通知。你可以先用手机闹钟；如果愿意，我能把这个计划记在我们的记忆里。";
            case PHONE_CALL -> "我不能替你拨打真实电话，不过可以陪你先想好要跟妈妈说什么。";
            case CAMERA_VIEW -> "我没有摄像头或视觉输入，所以看不到你现在穿什么；你可以描述给我听。";
            case DEVICE_CONTROL -> "我不能控制你的手机、空调或智能家居。";
            case PURCHASE -> "我不能替你购买真实物品，不过可以陪你整理想买的东西。";
            case INTERNET_SEARCH -> "当前聊天不能联网搜索；你可以把看到的内容发给我，我们一起看。";
            case PET_RENAME -> "你想给我改成什么名字？名字需要是 1 到 16 个字符。";
            case MEMORY_CREATE -> "你想让我具体记住什么？";
            case MEMORY_FORGET -> "你想让我忘掉哪件事？";
            case MEMORY_UPDATE -> "请告诉我原来哪一点不对，以及正确内容。";
            default -> "这件事现在还不能执行，我没有把它当成已经完成。";
        };
    }

    private ActionResult success(ActionType type, String code, Map<String, String> after, String hint) {
        return new ActionResult(type, ActionStatus.SUCCESS, code, after, hint);
    }
    private ActionResult failed(ActionType type, String code, String hint) {
        return new ActionResult(type, ActionStatus.FAILED, code, Map.of(), hint);
    }
    private Map<String, String> facts(RealitySnapshot value) {
        return Map.of("location", safe(value.location()), "behavior", safe(value.behavior()),
            "outingType", safe(value.outingType()), "eventPhase", safe(value.eventPhase()));
    }
    private State currentState(long petId) {
        return jdbc.query("SELECT current_status,current_location,state_expected_end_at FROM pet_state WHERE pet_id=?",
            (rs, row) -> new State(rs.getString(1), rs.getString(2), timestamp(rs.getTimestamp(3))), petId).getFirst();
    }
    private String state(long petId, String column) {
        if (!List.of("current_status", "current_location").contains(column)) throw new IllegalArgumentException("invalid state column");
        return jdbc.queryForObject("SELECT " + column + " FROM pet_state WHERE pet_id=?", String.class, petId);
    }
    private Long userId(long petId) { return jdbc.queryForObject("SELECT user_id FROM pet WHERE id=?", Long.class, petId); }
    private Map<String, Object> read(String value) { try { return json.readValue(value, new TypeReference<LinkedHashMap<String, Object>>() {}); } catch (Exception e) { return new LinkedHashMap<>(); } }
    private String write(Object value) { try { return json.writeValueAsString(value); } catch (Exception e) { throw new IllegalStateException(e); } }
    private void replaceStrings(Map<String, Object> value, String oldValue, String newValue) {
        value.replaceAll((key, raw) -> raw instanceof String text ? text.replace(oldValue, newValue) : raw);
    }
    private LocalDate correctedDate(Map<String, Object> value, String oldValue, String newValue, LocalDate today) {
        DayOfWeek target = weekday(newValue);
        if (target == null) return null;
        Object date = value.get("eventDate");
        if (date instanceof String text) {
            try {
                LocalDate oldDate = LocalDate.parse(text);
                int delta = target.getValue() - oldDate.getDayOfWeek().getValue();
                return oldDate.plusDays(delta);
            } catch (Exception ignored) { }
        }
        return today.with(TemporalAdjusters.nextOrSame(target));
    }
    private DayOfWeek weekday(String value) {
        if (contains(value, "周一", "星期一")) return DayOfWeek.MONDAY;
        if (contains(value, "周二", "星期二")) return DayOfWeek.TUESDAY;
        if (contains(value, "周三", "星期三")) return DayOfWeek.WEDNESDAY;
        if (contains(value, "周四", "星期四")) return DayOfWeek.THURSDAY;
        if (contains(value, "周五", "星期五")) return DayOfWeek.FRIDAY;
        if (contains(value, "周六", "星期六")) return DayOfWeek.SATURDAY;
        if (contains(value, "周日", "周天", "星期日", "星期天")) return DayOfWeek.SUNDAY;
        return null;
    }
    private Object[] args(Object first, List<Long> ids) { List<Object> result = new ArrayList<>(); result.add(first); result.addAll(ids); return result.toArray(); }
    private Object[] args(Object first, Object second, Object third, List<Long> ids) { List<Object> result = new ArrayList<>(); result.add(first); result.add(second); result.add(third); result.addAll(ids); return result.toArray(); }
    private String join(List<Long> ids) { return ids.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(",")); }
    private String safe(String value) { return value == null ? "" : value; }
    private boolean sensitive(String text) { return contains(text.toLowerCase(), "密码", "验证码", "银行卡", "身份证", "api key", "sk-", "token", "详细地址", "经纬度"); }
    private boolean contains(String value, String... terms) { if (value == null) return false; for (String term : terms) if (value.contains(term)) return true; return false; }
    private LocalDateTime timestamp(java.sql.Timestamp value) { return value == null ? null : value.toLocalDateTime(); }
    private record State(String status, String location, LocalDateTime expectedEndAt) {}
    private record MemoryRow(long id, String type, String content, LocalDateTime validFrom, LocalDateTime validUntil) {}
}
