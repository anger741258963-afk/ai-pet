package com.virtualaipet.service;

import static com.virtualaipet.api.ApiModels.*;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.virtualaipet.api.UiFactText;
import com.virtualaipet.api.PetTypeEnum;
import com.virtualaipet.outing.NormalOutingService;
import com.virtualaipet.ai.AiModels.GenerationResult;
import com.virtualaipet.ai.AiModels.PetGeneratedContent;
import com.virtualaipet.ai.ChatRoute;
import com.virtualaipet.ai.PetContentService;
import com.virtualaipet.auth.BearerTokenService;
import com.virtualaipet.api.ApiException;
import com.virtualaipet.chat.ChatRole;
import com.virtualaipet.chat.ChatIntent;
import com.virtualaipet.chat.EventQuestionSemanticKey;
import com.virtualaipet.chat.GroundedReplyContext;
import com.virtualaipet.chat.StoryActionResult;
import com.virtualaipet.memory.MemoryCandidate;
import com.virtualaipet.memory.MemoryStatus;
import com.virtualaipet.memory.MemoryType;
import com.virtualaipet.memory.MemoryRecallResult;
import com.virtualaipet.memory.PetMemory;
import com.virtualaipet.memory.PetMemoryService;
import com.virtualaipet.memory.UserEventFollowupService;
import com.virtualaipet.memory.OpenTopicService;
import com.virtualaipet.relationship.RelationshipCoreService;
import com.virtualaipet.relationship.FirstWeekRelationshipService;
import com.virtualaipet.story.engine.GenericStoryEngine;
import com.virtualaipet.story.engine.StoryExecutionContext;
import com.virtualaipet.story.engine.StoryExecutionRouter;
import com.virtualaipet.safety.ChatSafetyService;
import com.virtualaipet.safety.SafetyResult;
import com.virtualaipet.safety.SafetyDirection;
import com.virtualaipet.time.AppClock;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import com.virtualaipet.analytics.AnalyticsEventService;
import com.virtualaipet.analytics.AnalyticsEventType;
import com.virtualaipet.conversation.ReliableActionService;
import com.virtualaipet.conversation.ConversationModels.ActionResult;
import com.virtualaipet.conversation.ConversationModels.ActionType;
import com.virtualaipet.conversation.ConversationModels.RealitySnapshot;
import com.virtualaipet.conversation.ConversationModels.Understanding;
import com.virtualaipet.conversation.MemoryWritePolicy;
import com.virtualaipet.conversation.ChatDecisionBuilder;
import com.virtualaipet.conversation.ReferenceResolver;
import com.virtualaipet.conversation.ConversationModels.ChatDecision;

@Service
public class PetService {
    private static final String D01_EVENT_ID = "D01_FOREST_BLUE_LIGHT";
    private static final String HOME_IDLE = "HOME_IDLE";
    private static final String PREPARING_OUTING = "PREPARING_OUTING";
    private static final String OUTING = "OUTING";
    private static final String HOME_IDLE_AFTER_EVENT = "HOME_IDLE_AFTER_EVENT";

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final PetContentService content;
    private final ChatMemoryExtractor memoryExtractor;
    private final PetMemoryService memoryService;
    private final UserEventFollowupService userEventFollowupService;
    private final OpenTopicService openTopics;
    private final GeneralAiReplyWorkflow generalAiReplyWorkflow;
    private final HardFactReplyService hardFactReplyService;
    private final AppClock clock;
    private final BearerTokenService tokens;
    private final StoryExecutionRouter storyRouter;
    private final ChatSafetyService safety;
    private final PetReplyOrchestrator replyOrchestrator;
    private final ChatQuotaService chatQuota;
    private final TransactionTemplate transactions;
    private final RelationshipCoreService relationshipCore;
    private final AnalyticsEventService analytics;
    private final PetSceneResolver scenes;
    private final NormalOutingService normalOutings;
    private final FirstWeekRelationshipService firstWeek;
    private final ReliableActionService reliableActions;
    private final MemoryWritePolicy memoryWritePolicy;
    private final ChatDecisionBuilder chatDecisions = new ChatDecisionBuilder();
    private final ReferenceResolver referenceResolver = new ReferenceResolver();

    public PetService(JdbcTemplate jdbc, ObjectMapper json, PetContentService content,
                      ChatMemoryExtractor memoryExtractor, PetMemoryService memoryService,
                      UserEventFollowupService userEventFollowupService,
                      OpenTopicService openTopics,
                      GeneralAiReplyWorkflow generalAiReplyWorkflow, HardFactReplyService hardFactReplyService, AppClock clock,
                      BearerTokenService tokens, StoryExecutionRouter storyRouter, ChatSafetyService safety,
                      PetReplyOrchestrator replyOrchestrator,
                      ChatQuotaService chatQuota, PlatformTransactionManager transactionManager,
                      RelationshipCoreService relationshipCore, AnalyticsEventService analytics, PetSceneResolver scenes,
                      NormalOutingService normalOutings, FirstWeekRelationshipService firstWeek,
                      ReliableActionService reliableActions, MemoryWritePolicy memoryWritePolicy) {
        this.jdbc = jdbc;
        this.json = json;
        this.content = content;
        this.memoryExtractor = memoryExtractor;
        this.memoryService = memoryService;
        this.userEventFollowupService = userEventFollowupService;
        this.openTopics = openTopics;
        this.generalAiReplyWorkflow = generalAiReplyWorkflow;
        this.hardFactReplyService = hardFactReplyService;
        this.clock = clock;
        this.tokens = tokens;
        this.storyRouter = storyRouter;
        this.safety = safety;
        this.replyOrchestrator = replyOrchestrator;
        this.chatQuota = chatQuota;
        this.transactions = new TransactionTemplate(transactionManager);
        this.relationshipCore = relationshipCore;
        this.analytics = analytics;
        this.scenes = scenes;
        this.normalOutings = normalOutings;
        this.firstWeek = firstWeek;
        this.reliableActions = reliableActions;
        this.memoryWritePolicy = memoryWritePolicy;
    }

    @Transactional
    public UserView login(DeviceLoginRequest request) {
        List<UserView> users = jdbc.query("""
            SELECT id, user_no, nickname, locale, timezone FROM `user` WHERE device_id = ?
            """, (rs, rowNum) -> new UserView(rs.getString("user_no"), rs.getString("nickname"),
            rs.getString("locale"), rs.getString("timezone"), false, tokens.issue(rs.getLong("id"))), request.deviceId());
        if (!users.isEmpty()) {
            jdbc.update("UPDATE `user` SET last_login_at = NOW(3) WHERE user_no = ?", users.getFirst().userNo());
            return users.getFirst();
        }

        String userNo = "USR_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase();
        String nickname = request.nickname() == null || request.nickname().isBlank()
            ? null : request.nickname().trim();
        jdbc.update("""
            INSERT INTO `user` (user_no, auth_type, device_id, nickname, last_login_at)
            VALUES (?, 'DEVICE', ?, ?, NOW(3))
            """, userNo, request.deviceId(), nickname);
        Long newUserId = queryLong("SELECT id FROM `user` WHERE user_no = ?", userNo);
        return new UserView(userNo, nickname,
            "zh-CN", "Asia/Shanghai", true, tokens.issue(newUserId));
    }

    @Transactional
    public PetView adopt(AdoptRequest request) {
        Long userId = queryLong("SELECT id FROM `user` WHERE user_no = ? AND status = 1", request.userNo());
        if (userId == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "用户不存在，请先进行设备登录");
        }

        List<PetView> existing = jdbc.query("""
            SELECT p.pet_no, p.species, p.name, p.growth_stage, p.chapter_id, p.chapter_cycle,
                   CAST(s.personality_json AS CHAR) personality_json, p.birth_time
            FROM pet p JOIN pet_state s ON s.pet_id = p.id
            WHERE p.user_id = ? AND p.status = 1
            """, this::mapPet, userId);
        if (!existing.isEmpty()) {
            return existing.getFirst();
        }

        String petNo = "PET_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase();
        jdbc.update("""
            INSERT INTO pet (user_id, pet_no, species, name, birth_time) VALUES (?, ?, ?, ?, ?)
            """, userId, petNo, request.petType().name(), request.name().trim(), clock.now(ZoneId.of("Asia/Shanghai")));
        Long petId = queryLong("SELECT id FROM pet WHERE pet_no = ?", petNo);
        String personality = personalityProfile(request.personality(), request.petType().name());
        jdbc.update("""
            INSERT INTO pet_state (pet_id, current_status, personality_json, next_event_time)
            VALUES (?, 'HOME_IDLE', CAST(? AS JSON), NOW(3))
            """, petId, personality);
        jdbc.update("""
            INSERT INTO pet_memory
                (pet_id, memory_type, subject, structured_content, importance, emotion, recall_tags,
                 memory_status, is_user_confirmed)
            VALUES (?, 'SHARED_IMPORTANT_EVENT', 'ADOPTION',
                    JSON_OBJECT('text', ?, 'petName', ?), 100, 'WARM', JSON_ARRAY('ADOPTION', 'NAME'),
                    'ACTIVE', 1)
            """, petId, "主人为我取了名字：" + request.name().trim(), request.name().trim());
        analytics.recordAfterCommit(new AnalyticsEventService.AnalyticsEventCommand(AnalyticsEventType.ADOPTION_COMPLETED,
            AnalyticsEventService.deterministicId(AnalyticsEventType.ADOPTION_COMPLETED, userId + ":" + petId), userId, petId, null,
            null, null, null, Map.of("adoption_id", petId, "pet_id", petId, "species", request.petType().name())));
        return pet(petNo);
    }

    public PetView pet(String petNo) {
        return jdbc.query("""
            SELECT p.pet_no, p.species, p.name, p.growth_stage, p.chapter_id, p.chapter_cycle,
                   CAST(s.personality_json AS CHAR) personality_json, p.birth_time
            FROM pet p JOIN pet_state s ON s.pet_id = p.id
            WHERE p.pet_no = ? AND p.status = 1
            """, this::mapPet, petNo).stream().findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "宠物不存在"));
    }

    @Transactional
    public CurrentPetView currentPet(long userId) {
        String petNo = jdbc.query("""
            SELECT pet_no FROM pet WHERE user_id=? AND status=1 ORDER BY id LIMIT 1
            """, (rs, n) -> rs.getString(1), userId).stream().findFirst().orElse(null);
        if (petNo == null) return new CurrentPetView(false, null, null, true, null);
        PetRow pet = requirePetRow(petNo);
        LocalDateTime now = clock.now(zoneId(pet));
        normalOutings.completeIfDue(pet.id(), now);
        if (isExpiredStoryOuting(pet.id(), now)) {
            advanceOverdueOuting(pet, now);
        }
        pet = requirePetRow(petNo);
        return new CurrentPetView(true, petNo, pet.status(), false, pet(petNo));
    }

    public ChatPolicyView chatPolicy(String petNo) {
        PetRow pet = requirePetRow(petNo);
        ZoneId zone = zoneId(pet);
        return chatQuota.view(pet.userId(), pet.id(), petNo, clock.today(zone), zone);
    }

    @Transactional
    public PetView renamePet(String petNo, String rawName) {
        String name = rawName == null ? "" : rawName.trim().replaceAll("\\s+", " ");
        if (name.isEmpty() || name.length() > 16) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "宠物名称需要为 1 至 16 个字符");
        }
        RenameTarget target = jdbc.query("""
            SELECT p.id,p.user_id,p.name,u.timezone FROM pet p JOIN `user` u ON u.id=p.user_id
            WHERE p.pet_no=? AND p.status=1 FOR UPDATE
            """, (rs, row) -> new RenameTarget(rs.getLong("id"), rs.getLong("user_id"), rs.getString("name"), rs.getString("timezone")), petNo)
            .stream().findFirst().orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "宠物不存在"));
        if (name.equals(target.oldName())) return pet(petNo);
        jdbc.update("UPDATE pet SET name = ? WHERE id = ?", name, target.petId());
        LocalDateTime now = clock.now(ZoneId.of(target.timezone()));
        memoryService.upsertMemoryCandidate(target.petId(), new MemoryCandidate(MemoryType.SHARED_IMPORTANT_EVENT,
            "PET_RENAMED", Map.of("oldName", target.oldName(), "newName", name,
                "summary", "你把我的名字从“" + target.oldName() + "”改成了“" + name + "”。"),
            1.0, MemoryStatus.ACTIVE, 90, "WARM", now, null,
            "PET_RENAMED:" + target.petId() + ":" + target.oldName() + ":" + name, null, null,
            List.of("PET_RENAMED", "NAME")));
        return pet(petNo);
    }

    @Transactional
    public StateView state(String petNo) {
        lockPetState(petNo);
        PetRow pet = requirePetRow(petNo);
        ZoneId zoneId = zoneId(pet);
        LocalDateTime now = clock.now(zoneId);
        // Lock the state before any consistent reads. Concurrent return handling must not
        // retain an older MySQL snapshot that can see the new state but miss its return message.
        boolean hadEventReturn = returnedHomeBeforeThisInteraction(pet.id(), now);
        memoryService.expireMemories(pet.id(), now);
        boolean normalOutingReturned = normalOutings.completeIfDue(pet.id(), now);
        if (normalOutingReturned) {
            return currentStateView(petNo, requirePetRow(petNo));
        }
        advanceOverdueOuting(pet, now);
        pet = requirePetRow(petNo);
        if (hadEventReturn && HOME_IDLE_AFTER_EVENT.equals(pet.status()) && pendingDecision(pet.id(), pet.species()) == null) {
            storyRouter.closeReturnedHome(pet.id(), now);
            pet = requirePetRow(petNo);
            advanceOverdueOuting(pet, now);
            pet = requirePetRow(petNo);
        }
        storyRouter.triggerAvailableStories(storyContext(pet), now);
        PendingDecisionView pendingDecision = pendingDecision(pet.id(), pet.species());
        var openTopicFollowUp = openTopics.createDueFollowUp(pet.id(), pet.name(), now,
            pendingDecision != null || hadEventReturn);
        if (openTopicFollowUp.isPresent()) {
            firstWeek.recordFuturePlanFollowUp(firstWeekContext(pet), openTopicFollowUp.get(), now);
        }
        StateView view = jdbc.query("""
            SELECT p.pet_no, s.current_location, s.current_action, s.current_status,
                   s.energy, s.mood, s.state_started_at, s.state_expected_end_at, s.next_event_time
            FROM pet p JOIN pet_state s ON s.pet_id = p.id WHERE p.pet_no = ?
            FOR UPDATE
            """, this::mapState, petNo).stream().findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "宠物状态不存在"));
        GenericStoryEngine.ReturnMessage eventReturn = HOME_IDLE_AFTER_EVENT.equals(view.status())
            ? storyRouter.latestEventReturn(pet.id()) : null;
        var firstWeekMoment = openTopicFollowUp.isEmpty()
            ? firstWeek.maybeDeliver(firstWeekContext(pet), now, pendingDecision != null || eventReturn != null)
            : java.util.Optional.<FirstWeekRelationshipService.DeliveredMoment>empty();
        RelationshipCoreService.ProactiveEmotion emotionalMessage = openTopicFollowUp.isEmpty() && firstWeekMoment.isEmpty()
            ? relationshipCore.proactiveForState(
            pet.id(), pet.name(), pet.personalityJson(), pet.timezone(), pendingDecision != null || eventReturn != null)
            : null;
        RelationshipCoreService.ProactiveEmotion relationshipMessage = emotionalMessage == null && openTopicFollowUp.isEmpty()
            && firstWeekMoment.isEmpty() ? relationshipCore.latestRelationshipProactive(pet.id(), pet.timezone()) : null;
        MemoryRecallResult recall = openTopicFollowUp.isPresent() || firstWeekMoment.isPresent()
            ? MemoryRecallResult.none() : createProactiveRecall(pet, now, clock.today(zoneId));
        ProactiveMessageView proactive = eventReturn != null
            ? new ProactiveMessageView(eventReturn.messageId(), "EVENT_RETURN", eventReturn.content(), null, now,
                new ProactiveNavigationTargetView("HISTORICAL_EVENT", eventReturn.eventRecordId(), null, false),
                eventReturn.resultReadAt())
            : openTopicFollowUp.isPresent()
            ? new ProactiveMessageView(null, openTopicFollowUp.get().type(), openTopicFollowUp.get().content(),
                openTopicFollowUp.get().memoryId(), openTopicFollowUp.get().createdAt(),
                new ProactiveNavigationTargetView("CHAT_MESSAGE", null, null, false))
            : firstWeekMoment.isPresent()
            ? new ProactiveMessageView(firstWeekMoment.get().messageId(), firstWeekMoment.get().type(), firstWeekMoment.get().content(),
                firstWeekMoment.get().sharedMemoryId(), firstWeekMoment.get().createdAt(),
                new ProactiveNavigationTargetView(firstWeekMoment.get().navigationType(), null, null,
                    firstWeekMoment.get().sharedMemoryId(), false))
            : emotionalMessage != null
            ? new ProactiveMessageView(emotionalMessage.messageId(), emotionalMessage.type(), emotionalMessage.content(),
                null, emotionalMessage.createdAt(), new ProactiveNavigationTargetView("CHAT_MESSAGE", null, null, false))
            : relationshipMessage != null
            ? new ProactiveMessageView(relationshipMessage.messageId(), relationshipMessage.type(), relationshipMessage.content(),
                null, relationshipMessage.createdAt(), new ProactiveNavigationTargetView(
                    "TOUCH_HABIT_NOTICE".equals(relationshipMessage.type()) ? "INTERACTION" : "CHAT_MESSAGE", null, null, false))
            : recall.present()
            ? new ProactiveMessageView(recall.messageId(), "MEMORY_RECALL", recall.content(),
                recall.memoryId(), recall.createdAt())
            : null;
        if (pendingDecision == null) pendingDecision = pendingDecision(pet.id(), pet.species());
        return new StateView(view.petNo(), view.location(), view.action(), view.status(), view.energy(), view.mood(),
            view.stateStartedAt(), view.stateExpectedEndAt(), view.nextEventTime(), proactive, pendingDecision,
            displayState(pet.id(), view.status(), view.location(), view.action(), view.stateExpectedEndAt()),
            scenes.resolve(view.location(), view.action(), pet.timezone(), lastTrustedLocation(pet.id())));
    }

    @Transactional
    public EventView todayEvent(String petNo) {
        PetRow pet = requirePetRow(petNo);
        int completed = completedDays(pet.id());
        int day = Math.min(completed + 1, 7);

        if (completed >= 7) {
            return eventByDay(pet.id(), 7);
        }

        EventDefinitionRow definition = definitionForDay(day);
        if (D01_EVENT_ID.equals(definition.eventId())) {
            storyRouter.triggerAvailableStories(storyContext(pet), clock.now(zoneId(pet)));
            return eventByDay(pet.id(), day);
        }
        String key = petNo + ":" + pet.chapterCycle() + ":" + definition.eventId();
        try {
            jdbc.update("""
            INSERT INTO pet_event_record
                    (pet_id, event_definition_id, event_id, event_version, chapter_id,
                     chapter_cycle, status, choice_deadline_at, idempotency_key)
                VALUES (?, ?, ?, 1, 'CHAPTER_01', ?, 'WAITING_USER_CHOICE',
                        DATE_ADD(NOW(3), INTERVAL 4 HOUR), ?)
                """, pet.id(), definition.id(), definition.eventId(), pet.chapterCycle(), key);
        } catch (DuplicateKeyException ignored) {
            // A retry returns the existing event instance.
        }
        return eventByDay(pet.id(), day);
    }

    /** Fetches a persisted event by its immutable record id, including historical rows. */
    public EventView event(String petNo, long recordId) {
        PetRow pet = requirePetRow(petNo);
        return eventByRecord(pet.id(), recordId);
    }

    /** Marks a completed event result as viewed without changing any event outcome facts. */
    @Transactional
    public EventView markEventResultRead(String petNo, long recordId) {
        PetRow pet = requirePetRow(petNo);
        EventView existing = eventByRecord(pet.id(), recordId);
        if (!existing.status().equals("COMPLETED")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "事件尚未完成，不能标记为已读");
        }
        jdbc.update("""
            UPDATE pet_event_record
            SET result_read_at=COALESCE(result_read_at, ?)
            WHERE id=? AND pet_id=? AND status='COMPLETED'
            """, clock.now(zoneId(pet)), recordId, pet.id());
        return eventByRecord(pet.id(), recordId);
    }

    @Transactional
    public ChoiceResult choose(String petNo, long recordId, ChoiceRequest request) {
        PetRow pet = requirePetRow(petNo);
        lockPetState(petNo);
        EventRecordRow record = jdbc.query("""
            SELECT r.id, r.event_id, r.status, r.user_choice, r.structured_result_json,
                   d.day_index, d.definition_json
            FROM pet_event_record r
            JOIN event_definition d ON d.id = r.event_definition_id
            WHERE r.id = ? AND r.pet_id = ? FOR UPDATE
            """, this::mapEventRecordRow, recordId, pet.id()).stream().findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "事件不存在"));

        if (genericRecord(record)) {
            if (record.userChoice() != null) {
                if (!request.optionId().equals(record.userChoice())) {
                    throw new ApiException(HttpStatus.CONFLICT, "事件已经选择，不能修改原选择");
                }
            } else {
                var advice = storyRouter.applyAdvice(storyContext(pet), 0, request.optionId(), clock.now(zoneId(pet)));
                if (advice == null || advice.eventRecordId() != recordId) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "当前通用剧情不接受该选项");
                }
            }
            return new ChoiceResult(eventByRecord(recordId), state(petNo),
                diaryForDate(pet.id(), clock.today(zoneId(pet))), memoriesForRecord(recordId), rewardsForRecord(recordId));
        }

        EventDefinition definition = parseDefinition(record.definitionJson());
        if ("COMPLETED".equals(record.status())) {
            if (!request.optionId().equals(record.userChoice())) {
                throw new ApiException(HttpStatus.CONFLICT, "事件已经完成，不能修改原选择");
            }
            EventView event = eventByRecord(recordId);
            return new ChoiceResult(event, state(petNo), diaryForDate(pet.id(), clock.today(zoneId(pet))),
                memoriesForRecord(recordId), rewardsForRecord(recordId));
        }

        EventOutcome outcome = definition.outcomes().get(request.optionId());
        boolean validOption = definition.options().stream()
            .anyMatch(option -> option.optionId().equals(request.optionId()));
        if (!validOption || outcome == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "事件选项不存在");
        }

        String petResult = speciesResult(pet.species(), pet.name(), outcome.result());
        Map<String, Object> result = Map.of(
            "decision", outcome.decision(),
            "resultText", petResult,
            "dayIndex", definition.dayIndex()
        );
        jdbc.update("""
            UPDATE pet_event_record
            SET status = 'COMPLETED', choice_time = NOW(3), user_choice = ?, pet_decision = ?,
                matched_branch = ?, structured_result_json = CAST(? AS JSON),
                ai_generation_status = 'FALLBACK', completed_at = NOW(3)
            WHERE id = ?
            """, request.optionId(), outcome.decision(), request.optionId(), toJson(result), recordId);

        jdbc.update("""
            UPDATE pet_state
            SET current_location = ?, current_action = ?, current_status = ?,
                energy = LEAST(100, GREATEST(0, energy + ?)),
                mood = LEAST(100, GREATEST(0, mood + ?)),
                state_started_at = NOW(3), state_expected_end_at = DATE_ADD(NOW(3), INTERVAL 5 MINUTE),
                last_advance_time = NOW(3), next_event_time = DATE_ADD(NOW(3), INTERVAL 1 DAY),
                version = version + 1
            WHERE pet_id = ?
            """, definition.location(), outcome.action(), outcome.status(),
            outcome.energyDelta(), outcome.moodDelta(), pet.id());

        jdbc.update("""
            INSERT INTO pet_memory
                (pet_id, memory_type, subject, structured_content, importance, emotion,
                 related_event_record_id, recall_tags)
            VALUES (?, 'PET_EXPERIENCE', ?, JSON_OBJECT('text', ?, 'choice', ?, 'decision', ?),
                    75, ?, ?, JSON_ARRAY(?, 'CHAPTER_01'))
            """, pet.id(), definition.eventId(), outcome.memory(), request.optionId(), outcome.decision(),
            outcome.emotion(), recordId, definition.eventId());

        List<String> rewards = new ArrayList<>();
        if (outcome.reward() != null && !outcome.reward().isBlank()) {
            jdbc.update("""
                INSERT INTO pet_inventory
                    (pet_id, item_id, quantity, source_event_record_id, metadata_json)
                VALUES (?, ?, 1, ?, JSON_OBJECT('sourceEvent', ?))
                ON DUPLICATE KEY UPDATE quantity = quantity + 1,
                    source_event_record_id = VALUES(source_event_record_id), updated_at = NOW(3)
                """, pet.id(), outcome.reward(), recordId, definition.eventId());
            rewards.add(outcome.reward());
        }

        List<String> memories = recentMemories(pet.id(), 6);
        List<String> facts = new ArrayList<>();
        facts.add("事件结果：" + outcome.result());
        facts.add("地点：" + definition.location());
        facts.add("宠物决定：" + outcome.decision());
        if (outcome.reward() != null && !outcome.reward().isBlank()) facts.add("获得道具：" + outcome.reward());
        GenerationResult generation = content.event(content.eventContext(
            definition.eventId(), definition.dayIndex(), pet.name(), pet.species(), pet.personalityJson(),
            String.valueOf(pet.mood()), definition.location(), facts, memories, request.optionId(),
            outcome.decision(), 180, petResult, outcome.diaryContent(), outcome.emotion(), outcome.action()));
        jdbc.update("""
            UPDATE pet_event_record
            SET ai_content_json = CAST(? AS JSON), ai_generation_status = ? WHERE id = ?
            """, toJson(generation.content()), generation.status(), recordId);
        recordAiUsage(pet, recordId, "AI_CONTENT_GENERATION", generation);
        recordDailyAiUsage(pet, "EVENT", generation, clock.today(zoneId(pet)));

        return new ChoiceResult(eventByRecord(recordId), state(petNo),
            diaryForDate(pet.id(), clock.today(zoneId(pet))), List.of(outcome.memory()), rewards);
    }

    @Transactional
    public StateView advance(String petNo, AdvanceRequest request) {
        PetRow pet = requirePetRow(petNo);
        LocalDateTime now = clock.now(zoneId(pet));
        normalOutings.completeIfDue(pet.id(), now);
        advanceOverdueOuting(pet, now);
        pet = requirePetRow(petNo);
        if (OUTING.equals(pet.status()) || NormalOutingService.STATUS.equals(pet.status())) return state(petNo);
        int minutes = request.minutes() == null ? 10 : Math.max(1, Math.min(request.minutes(), 1440));
        jdbc.update("""
            UPDATE pet_state SET current_location = 'LAKE_HOUSE', current_action = 'IDLE',
                current_status = CASE WHEN current_status = 'HOME_IDLE_AFTER_EVENT' THEN current_status ELSE 'HOME_IDLE' END,
                energy = LEAST(100, energy + 5),
                state_started_at = NOW(3), state_expected_end_at = NULL,
                last_advance_time = DATE_ADD(last_advance_time, INTERVAL ? MINUTE), version = version + 1
            WHERE pet_id = ?
            """, minutes, pet.id());
        return state(petNo);
    }

    @Transactional
    public StateView startNormalOuting(String petNo) {
        lockPetState(petNo);
        PetRow pet = requirePetRow(petNo);
        normalOutings.start(pet.id(), clock.now(zoneId(pet)));
        return currentStateView(petNo, requirePetRow(petNo));
    }

    @Transactional
    public StateView recallNormalOuting(String petNo) {
        lockPetState(petNo);
        PetRow pet = requirePetRow(petNo);
        if (OUTING.equals(pet.status()) || "EXPLORING".equals(pet.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "剧情外出不能通过普通召回结束");
        }
        normalOutings.recall(pet.id(), clock.now(zoneId(pet)));
        return currentStateView(petNo, requirePetRow(petNo));
    }

    public ProgressView progress(String petNo) {
        PetRow pet = requirePetRow(petNo);
        List<String> completedIds = jdbc.queryForList("""
            SELECT event_id FROM pet_event_record
            WHERE pet_id = ? AND status = 'COMPLETED' ORDER BY completed_at
            """, String.class, pet.id());
        int completed = completedIds.size();
        return new ProgressView(petNo, completed, Math.min(completed + 1, 7), 7, completedIds);
    }

    public List<DiaryView> diaries(String petNo) {
        PetRow pet = requirePetRow(petNo);
        return jdbc.query("""
            SELECT biz_date, title, content, emotion, is_read
            FROM pet_diary WHERE pet_id = ? ORDER BY biz_date DESC
            """, this::mapDiary, pet.id());
    }

    public PetReplyView reply(String petNo, PetReplyRequest request) {
        PetRow pet = requirePetRow(petNo);
        chatQuota.validateMessage(pet.userId(), request.message());
        String safetyRequestId = normalizedRequestId(request.requestId());
        SafetyResult safetyResult = safety.reviewInput(pet.userId(), pet.id(), safetyRequestId,
            request.message(), hardFactReplyService.isCandidate(request.message()),
            chatQuota.plan(pet.userId()).maxMessageCodePoints());
        if (!safetyResult.canContinue()) {
            LocalDate businessDate = clock.today(zoneId(pet));
            recordSafetyReplyTrace(pet, safetyRequestId, safetyResult);
            ChatPolicyView policy = chatQuota.view(pet.userId(), pet.id(), petNo, businessDate, zoneId(pet));
            String categories = safetyResult.categories().stream().map(Enum::name).sorted()
                .reduce((left, right) -> left + "," + right).orElse("");
            return new PetReplyView("", "SAFETY", "local-safety", policy.dailyRemaining(), false,
                lifeState(pet), "IDLE", null, null, safetyResult.decision().name(),
                safetyResult.userMessage(), safetyResult.reasonCode(), safetyResult.feedbackToken(),
                policy, safetyResult.feedbackToken(), safetyRequestId, categories,
                clock.now(zoneId(pet)).atZone(zoneId(pet)).toOffsetDateTime());
        }
        request = new PetReplyRequest(safetyResult.normalizedText(), request.requestId(), request.source(),
            request.eventRecordId(), request.notificationId(), request.openTopicId(), request.memoryId(), request.optionCode());
        LocalDateTime entryNow = clock.now(zoneId(pet));
        normalOutings.completeIfDue(pet.id(), entryNow);
        advanceOverdueOuting(pet, entryNow);
        pet = requirePetRow(petNo);
        String eventQuestionKey = EventQuestionSemanticKey.classify(request.message());
        if (eventQuestionKey != null && request.eventRecordId() == null) {
            PendingDecisionView activeDecision = storyRouter.pendingDecision(pet.id(), pet.species());
            if (activeDecision != null && activeDecision.eventRecordId() != null) {
                request = new PetReplyRequest(request.message(), request.requestId(), request.source(),
                    activeDecision.eventRecordId(), request.notificationId(), request.openTopicId(),
                    request.memoryId(), request.optionCode());
            }
        }
        if (request.eventRecordId() != null && !eventBelongsToPet(pet.id(), request.eventRecordId())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "指定事件不存在或不属于当前宠物");
        }
        Understanding semantic = reliableActions.understand(request.message());
        ChatDecision decision = preflightDecision(request, semantic);
        ChatIntent detectedIntent = semantic.intent();
        if (reliableActions.requiresReliableRoute(semantic)) {
            PetReplyRequest recallRequest = request;
            return transactions.execute(status -> legacyReply(petNo, recallRequest, semantic, decision));
        }
        boolean storyAdviceAction = detectedIntent == ChatIntent.EVENT_ADVICE
            && reliableActions.allowsEventAdvice(reality(pet, entryNow), request.message(),
                storyRouter.isPendingAdvice(pet.id(), request.message()));
        if (eventQuestionKey == null && !storyAdviceAction
            && (hardFactReplyService.isCandidate(request.message()) || routeFor(semantic) == ChatRoute.GENERAL_COMPANION_CHAT)) {
            return generalAiReplyWorkflow.reply(petNo, request);
        }
        PetReplyRequest transactionalRequest = request;
        return transactions.execute(status -> legacyReply(petNo, transactionalRequest, semantic, decision));
    }

    /** Keeps legacy story and business reply writes atomic with quota reservation/consumption. */
    private PetReplyView legacyReply(String petNo, PetReplyRequest request, Understanding semantic,
                                     ChatDecision decision) {
        PetRow pet = requirePetRow(petNo);
        ZoneId zoneId = zoneId(pet);
        LocalDateTime now = clock.now(zoneId);
        LocalDate businessDate = clock.today(zoneId);
        boolean hadEventReturn = storyRouter.latestEventReturn(pet.id()) != null;
        memoryService.expireMemories(pet.id(), now);
        advanceOverdueOuting(pet, now);
        pet = requirePetRow(petNo);
        if (hadEventReturn && HOME_IDLE_AFTER_EVENT.equals(pet.status())) {
            storyRouter.closeReturnedHome(pet.id(), now);
            pet = requirePetRow(petNo);
        }
        String requestId = normalizedRequestId(request.requestId());
        if (requestId != null) {
            PetReplyView duplicate = duplicateReply(pet, requestId, businessDate);
            if (duplicate != null) return duplicate;
        }
        String userMessage = request.message().trim();
        Long sessionId = openChatSession(pet.id());
        String lifeState = lifeState(pet);
        String messageType = messageType(userMessage, lifeState);
        long sourceMessageId;
        try {
            sourceMessageId = saveChatMessage(sessionId, pet.id(), requestId, null, null, ChatRole.USER, userMessage, messageType,
                null, chatSourceMetadata(request.source(), decision, request.eventRecordId(),
                    EventQuestionSemanticKey.classify(userMessage)), 0, 0, now);
        } catch (DuplicateKeyException ignored) {
            PetReplyView duplicate = duplicateReply(pet, requestId, businessDate);
            if (duplicate != null) return duplicate;
            throw ignored;
        }
        String quotaRequestId = requestId == null ? "USER:" + sourceMessageId : requestId;
        if (reliableActions.requiresReliableRoute(semantic)) {
            chatQuota.reserve(pet.userId(), pet.id(), petNo, businessDate, quotaRequestId);
            ActionResult action = reliableActions.execute(reality(pet, now), semantic, sourceMessageId, request.memoryId())
                .orElseThrow(() -> new IllegalStateException("reliable action route produced no result"));
            return reliableActionReply(pet, petNo, sessionId, sourceMessageId, requestId, quotaRequestId,
                businessDate, zoneId, now, action);
        }
        var topicUpdate = (semantic.intent() == ChatIntent.RECENT_EXPERIENCE
            || semantic.intent() == ChatIntent.MEMORY_COMMAND)
            ? openTopics.handleUserMessage(pet.id(), sourceMessageId, userMessage, now)
            : java.util.Optional.<OpenTopicService.UserReply>empty();
        chatQuota.reserve(pet.userId(), pet.id(), petNo, businessDate, quotaRequestId);

        boolean storyAdviceAuthorized = semantic.intent() == ChatIntent.EVENT_ADVICE
            && reliableActions.allowsEventAdvice(reality(pet, now), userMessage,
                storyRouter.isPendingAdvice(pet.id(), userMessage));
        OutingReply outingReply = storyAdviceAuthorized
            ? handleOutingAdvice(pet, sourceMessageId, userMessage, now) : null;
        if (outingReply != null) {
            pet = requirePetRow(petNo);
            Map<String, String> facts = Map.of(
                "acceptedAdvice", "true", "petDecision", outingReply.petDecision(),
                "newStage", outingReply.lifeState(), "userVisibleSummary", outingReply.content());
            StoryActionResult action = new StoryActionResult(true, outingReply.lifeState(), pet.location(), pet.action(),
                List.of("petDecision=" + outingReply.petDecision()), outingReply.content());
            var orchestration = orchestrate(pet, userMessage, ChatIntent.EVENT_ADVICE, facts,
                List.of("STORY_ACTION." + outingReply.eventRecordId()), action);
            GenerationResult generation = orchestration.generation();
            String safeContent = safeTrusted(pet, requestId, generation.content().petSpeech(), SafetyDirection.OUTPUT);
            saveChatMessage(sessionId, pet.id(), null, sourceMessageId, outingReply.eventRecordId(), ChatRole.PET, safeContent,
                "NORMAL", generation.model(), orchestrationMetadata(orchestration, requestId, outingReply.lifeState(),
                    outingReply.suggestedAction(), Map.of("petDecision", outingReply.petDecision())),
                generation.usage().inputTokens(), generation.usage().outputTokens(), now);
            recordAiUsage(pet, outingReply.eventRecordId(), "AI_PET_REPLY", generation);
            recordDailyAiUsage(pet, "CHAT", generation, businessDate);
            ChatPolicyView policy = chatQuota.consume(pet.userId(), pet.id(), petNo, businessDate,
                quotaRequestId, zoneId);
            return new PetReplyView(safeContent, generation.status(), generation.model(),
                policy.dailyRemaining(), true, outingReply.lifeState(), outingReply.suggestedAction(), policy);
        }

        if (topicUpdate.isPresent()) {
            String contentValue = safeTrusted(pet, requestId, topicUpdate.get().content(), SafetyDirection.OUTPUT);
            saveChatMessage(sessionId, pet.id(), null, sourceMessageId, null, ChatRole.PET, contentValue,
                "NORMAL", "template", toJson(Map.of("businessSource", "OPEN_TOPIC", "topicStatus", topicUpdate.get().status())),
                0, 0, now);
            ChatPolicyView policy = chatQuota.consume(pet.userId(), pet.id(), petNo, businessDate, quotaRequestId, zoneId);
            return new PetReplyView(contentValue, "FALLBACK", "template", policy.dailyRemaining(), false,
                lifeState(pet), "IDLE", policy);
        }

        var eventFollowup = semantic.intent() == ChatIntent.RECENT_EXPERIENCE
            ? userEventFollowupService.handleFeedback(pet.id(), sourceMessageId, userMessage, now)
            : java.util.Optional.<UserEventFollowupService.FollowupResult>empty();
        if (eventFollowup.isPresent()) {
            Map<String, String> facts = Map.of("confirmedSummary", eventFollowup.get().reply(),
                "eventResolved", String.valueOf(eventFollowup.get().resolved()));
            StoryActionResult action = eventFollowup.get().resolved()
                ? new StoryActionResult(true, lifeState(pet), pet.location(), pet.action(),
                    List.of("userEventResolved=true"), eventFollowup.get().reply()) : null;
            var orchestration = orchestrate(pet, userMessage, ChatIntent.RECENT_EXPERIENCE, facts,
                List.of("USER_EVENT.FOLLOWUP"), action);
            GenerationResult generation = orchestration.generation();
            String contentValue = safeTrusted(pet, requestId, generation.content().petSpeech(), SafetyDirection.OUTPUT);
            saveChatMessage(sessionId, pet.id(), null, sourceMessageId, null, ChatRole.PET, contentValue,
                "NORMAL", generation.model(), orchestrationMetadata(orchestration, requestId, lifeState(pet), "IDLE",
                    Map.of("businessSource", "USER_EVENT_FOLLOWUP")), generation.usage().inputTokens(),
                generation.usage().outputTokens(), now);
            recordAiUsage(pet, null, "AI_PET_REPLY", generation);
            recordDailyAiUsage(pet, "CHAT", generation, businessDate);
            ChatPolicyView policy = chatQuota.consume(pet.userId(), pet.id(), petNo, businessDate,
                quotaRequestId, zoneId);
            return new PetReplyView(contentValue, generation.status(), generation.model(),
                policy.dailyRemaining(), eventFollowup.get().resolved(), lifeState(pet), "IDLE", policy);
        }

        var eventRecall = (semantic.intent() == ChatIntent.RECENT_EXPERIENCE
            || semantic.intent() == ChatIntent.MEMORY_COMMAND)
            ? userEventFollowupService.recall(pet.id(), userMessage)
            : java.util.Optional.<String>empty();
        if (eventRecall.isPresent()) {
            var orchestration = orchestrate(pet, userMessage, ChatIntent.RECENT_EXPERIENCE,
                Map.of("confirmedSummary", eventRecall.get()), List.of("USER_EVENT.RECALL"), null);
            GenerationResult generation = orchestration.generation();
            String contentValue = safeTrusted(pet, requestId, generation.content().petSpeech(), SafetyDirection.OUTPUT);
            saveChatMessage(sessionId, pet.id(), null, sourceMessageId, null, ChatRole.PET, contentValue, "NORMAL", generation.model(),
                orchestrationMetadata(orchestration, requestId, lifeState(pet), "IDLE",
                    Map.of("businessSource", "USER_EVENT_RECALL")), generation.usage().inputTokens(),
                generation.usage().outputTokens(), now);
            recordAiUsage(pet, null, "AI_PET_REPLY", generation);
            recordDailyAiUsage(pet, "CHAT", generation, businessDate);
            ChatPolicyView policy = chatQuota.consume(pet.userId(), pet.id(), petNo, businessDate,
                quotaRequestId, zoneId);
            return new PetReplyView(contentValue, generation.status(), generation.model(),
                policy.dailyRemaining(), false, lifeState(pet), "IDLE", policy);
        }

        String eventQuestionKey = EventQuestionSemanticKey.classify(userMessage);
        var factReply = (semantic.intent() == ChatIntent.CURRENT_EVENT || eventQuestionKey != null)
            ? storyRouter.factReply(pet.id(), userMessage)
            : java.util.Optional.<GenericStoryEngine.FactReply>empty();
        if (factReply.isPresent()) {
            ChatIntent intent = semantic.intent();
            if (intent == ChatIntent.OPEN_COMPANION_CHAT) intent = ChatIntent.CURRENT_EVENT;
            var orchestration = orchestrate(pet, userMessage, intent,
                Map.of("confirmedSummary", factReply.get().content()),
                List.of("STORY_FACT." + factReply.get().source()), null);
            GenerationResult generation = orchestration.generation();
            String contentValue = safeTrusted(pet, requestId, generation.content().petSpeech(), SafetyDirection.OUTPUT);
            saveChatMessage(sessionId, pet.id(), null, sourceMessageId, factReply.get().eventRecordId(), ChatRole.PET, contentValue,
                "NORMAL", generation.model(), orchestrationMetadata(orchestration, requestId, lifeState(pet), "IDLE",
                    Map.of("businessSource", factReply.get().source())), generation.usage().inputTokens(),
                generation.usage().outputTokens(), now);
            recordAiUsage(pet, factReply.get().eventRecordId(), "AI_PET_REPLY", generation);
            recordDailyAiUsage(pet, "CHAT", generation, businessDate);
            ChatPolicyView policy = chatQuota.consume(pet.userId(), pet.id(), petNo, businessDate,
                quotaRequestId, zoneId);
            return new PetReplyView(contentValue, generation.status(), generation.model(),
                policy.dailyRemaining(), false, lifeState(pet), "IDLE", policy);
        }

        ChatRoute route = routeFor(semantic);
        if (route != ChatRoute.GENERAL_COMPANION_CHAT) {
            ChatIntent intent = semantic.intent();
            var orchestration = orchestrate(pet, userMessage, intent,
                Map.of("route", route.name()), List.of("CHAT_ROUTE." + route.name()), null);
            GenerationResult generation = orchestration.generation();
            String contentValue = safeTrusted(pet, requestId, generation.content().petSpeech(), SafetyDirection.OUTPUT);
            saveChatMessage(sessionId, pet.id(), null, sourceMessageId, null, ChatRole.PET, contentValue, "NORMAL", generation.model(),
                orchestrationMetadata(orchestration, requestId, lifeState, "IDLE", Map.of("chatRoute", route.name())),
                generation.usage().inputTokens(), generation.usage().outputTokens(), now);
            recordAiUsage(pet, null, "AI_PET_REPLY", generation);
            recordDailyAiUsage(pet, "CHAT", generation, businessDate);
            ChatPolicyView policy = chatQuota.consume(pet.userId(), pet.id(), petNo, businessDate,
                quotaRequestId, zoneId);
            return new PetReplyView(contentValue, generation.status(), generation.model(),
                policy.dailyRemaining(), false, lifeState, "IDLE", policy);
        }

        var orchestration = orchestrate(pet, userMessage, semantic.intent(), Map.of(), List.of(), null);
        GenerationResult generation = orchestration.generation();
        String replyContent = safeTrusted(pet, requestId, generation.content().petSpeech(), SafetyDirection.OUTPUT);
        recordAiUsage(pet, null, "AI_PET_REPLY", generation);
        recordDailyAiUsage(pet, "CHAT", generation, businessDate);
        saveChatMessage(sessionId, pet.id(), null, sourceMessageId, null, ChatRole.PET, replyContent, "NORMAL", generation.model(),
            orchestrationMetadata(orchestration, requestId, lifeState, generation.content().suggestedAction(),
                Map.of("chatRoute", ChatRoute.GENERAL_COMPANION_CHAT.name())),
            generation.usage().inputTokens(), generation.usage().outputTokens(), now);
        boolean memoryCreated = persistChatMemories(pet, sourceMessageId, userMessage, now, semantic, request);
        ChatPolicyView policy = chatQuota.consume(pet.userId(), pet.id(), petNo, businessDate,
            quotaRequestId, zoneId);
        return new PetReplyView(replyContent, generation.status(), generation.model(),
            policy.dailyRemaining(), memoryCreated, lifeState, generation.content().suggestedAction(), policy);
    }

    public ChatHistoryView chatHistory(String petNo) {
        return chatHistory(petNo, 20, null);
    }

    public ChatHistoryView chatHistory(String petNo, int requestedLimit, Long beforeMessageId) {
        PetRow pet = requirePetRow(petNo);
        int limit = Math.max(1, Math.min(requestedLimit, 50));
        var mapper = (org.springframework.jdbc.core.RowMapper<ChatMessageView>) (rs, rowNum) -> {
            LocalDateTime createdAt = timestamp(rs, "created_at");
            Long relatedEventId = rs.getObject("related_event_record_id", Long.class);
            String messageType = rs.getString("message_type");
            String metadata = rs.getString("metadata");
            ProactiveNavigationTargetView target = proactiveTarget(messageType, relatedEventId, metadata);
            ChatInsight insight = chatInsight(messageType, relatedEventId, metadata);
            return new ChatMessageView(rs.getLong("id"), rs.getString("request_id"),
                ChatRole.fromStored(rs.getString("role")).name(), rs.getString("content"), messageType,
                createdAt == null ? null : createdAt.atZone(zoneId(pet)).toOffsetDateTime(), target,
                insight.insightType(), insight.sourceType(), insight.sourceId());
        };
        List<ChatMessageView> messages = beforeMessageId == null
            ? jdbc.query("SELECT id,request_id,role,content,message_type,related_event_record_id,CAST(structured_metadata_json AS CHAR) metadata,created_at FROM pet_chat_message WHERE pet_id=? ORDER BY id DESC LIMIT ?",
                mapper, pet.id(), limit)
            : jdbc.query("SELECT id,request_id,role,content,message_type,related_event_record_id,CAST(structured_metadata_json AS CHAR) metadata,created_at FROM pet_chat_message WHERE pet_id=? AND id<? ORDER BY id DESC LIMIT ?",
                mapper, pet.id(), beforeMessageId, limit);
        return new ChatHistoryView(petNo, lifeState(pet), messages.reversed());
    }

    public AiStatusView aiStatus() {
        return new AiStatusView(content.enabled(), content.enabled() ? "OPENAI_COMPATIBLE" : "TEMPLATE",
            content.model(), chatQuota.defaultPlan().dailyLimit(), content.mode(), content.available(), true, content.lastErrorCategory());
    }

    private ProactiveNavigationTargetView proactiveTarget(String messageType, Long relatedEventId, String metadata) {
        if (relatedEventId != null) return new ProactiveNavigationTargetView("HISTORICAL_EVENT", relatedEventId, null, false);
        try {
            var tree = json.readTree(metadata == null ? "{}" : metadata);
            String type = tree.path("navigationType").asText("");
            String source = tree.path("source").asText("");
            Long memoryId = tree.path("memoryId").canConvertToLong() ? tree.path("memoryId").asLong() : null;
            if ("SHARED_MEMORY".equals(type) && memoryId != null) {
                return new ProactiveNavigationTargetView("SHARED_MEMORY", null, null, memoryId, false);
            }
            if ("PET_PREFERENCES".equals(type) || "TOUCH_HABIT_NOTICE".equals(source)) {
                return new ProactiveNavigationTargetView("PET_PREFERENCES", null, null, false);
            }
            if ("RELATIONSHIP_GROWTH".equals(type)) {
                return new ProactiveNavigationTargetView("RELATIONSHIP_GROWTH", null, null, false);
            }
            if ("INTERACTION".equals(type)) return new ProactiveNavigationTargetView("INTERACTION", null, null, false);
            if ("CHAT_MESSAGE".equals(type)) return new ProactiveNavigationTargetView("CHAT_MESSAGE", null, null, false);
        } catch (Exception ignored) { }
        if ("PET_PREFERENCE".equals(messageType)) {
            return new ProactiveNavigationTargetView("PET_PREFERENCES", null, null, false);
        }
        if ("RELATIONSHIP_CHANGE".equals(messageType)) {
            return new ProactiveNavigationTargetView("RELATIONSHIP_GROWTH", null, null, false);
        }
        return null;
    }

    private ChatInsight chatInsight(String messageType, Long relatedEventId, String metadata) {
        String insightType = null;
        String sourceType = null;
        Long sourceId = null;
        try {
            var tree = json.readTree(metadata == null ? "{}" : metadata);
            insightType = controlledInsightType(tree.path("insightType").asText(null));
            String source = tree.path("source").asText("");
            sourceType = tree.path("sourceType").asText(null);
            sourceId = tree.path("sourceId").canConvertToLong() ? tree.path("sourceId").asLong() : null;
            if (insightType == null && "TOUCH_HABIT_NOTICE".equals(source)) {
                insightType = "INTERACTION_HABIT";
                sourceType = "PET_MEMORY";
            }
        } catch (Exception ignored) { }
        if (insightType == null) insightType = controlledInsightType(messageType);
        if (insightType == null && (relatedEventId != null
            || "EVENT_PROPOSAL".equals(messageType) || "EVENT_RETURN".equals(messageType))) {
            insightType = "STORY_EVENT";
        }
        if ("STORY_EVENT".equals(insightType)) {
            sourceType = "PET_EVENT_RECORD";
            sourceId = relatedEventId != null ? relatedEventId : sourceId;
        }
        return new ChatInsight(insightType, sourceType, sourceId);
    }

    private static String controlledInsightType(String value) {
        return switch (value == null ? "" : value.trim().toUpperCase(java.util.Locale.ROOT)) {
            case "PET_PREFERENCE", "INTERACTION_HABIT", "RELATIONSHIP_CHANGE", "STORY_EVENT" ->
                value.trim().toUpperCase(java.util.Locale.ROOT);
            default -> null;
        };
    }

    private record ChatInsight(String insightType, String sourceType, Long sourceId) {}

    public AiUsageView aiUsage(String petNo) {
        PetRow pet = requirePetRow(petNo);
        return jdbc.query("""
            SELECT COUNT(*) request_count,
                   COALESCE(SUM(CAST(JSON_UNQUOTE(JSON_EXTRACT(properties_json, '$.inputTokens')) AS UNSIGNED)), 0) input_tokens,
                   COALESCE(SUM(CAST(JSON_UNQUOTE(JSON_EXTRACT(properties_json, '$.outputTokens')) AS UNSIGNED)), 0) output_tokens,
                   COALESCE(SUM(CAST(JSON_UNQUOTE(JSON_EXTRACT(properties_json, '$.estimatedCostMicros')) AS UNSIGNED)), 0) cost_micros
            FROM analytics_event
            WHERE pet_id = ? AND event_name IN ('AI_CONTENT_GENERATION', 'AI_PET_REPLY')
            """, (rs, rowNum) -> new AiUsageView(petNo, rs.getInt("request_count"),
            rs.getLong("input_tokens"), rs.getLong("output_tokens"), rs.getLong("cost_micros")), pet.id()).getFirst();
    }

    private boolean returnedHomeBeforeThisInteraction(long petId, LocalDateTime now) {
        return jdbc.query("""
            SELECT current_status, state_started_at
            FROM pet_state
            WHERE pet_id = ?
            FOR UPDATE
            """, (rs, rowNum) -> HOME_IDLE_AFTER_EVENT.equals(rs.getString("current_status"))
                && timestamp(rs, "state_started_at") != null
                && timestamp(rs, "state_started_at").isBefore(now), petId)
            .stream().findFirst().orElse(false);
    }

    private void advanceOverdueOuting(PetRow pet, LocalDateTime now) {
        storyRouter.triggerOrAdvance(storyContext(pet), now);
    }

    private boolean isExpiredStoryOuting(long petId, LocalDateTime now) {
        return jdbc.query("""
            SELECT current_status, state_expected_end_at FROM pet_state WHERE pet_id = ? FOR UPDATE
            """, (rs, row) -> (OUTING.equals(rs.getString("current_status")) || "EXPLORING".equals(rs.getString("current_status")))
                && timestamp(rs, "state_expected_end_at") != null
                && !timestamp(rs, "state_expected_end_at").isAfter(now), petId)
            .stream().findFirst().orElse(false);
    }

    private PetReplyView recallFromChat(PetRow pet, String petNo, long sessionId, String requestId,
                                         String quotaRequestId, LocalDate businessDate, ZoneId zoneId, LocalDateTime now) {
        String content;
        if (NormalOutingService.STATUS.equals(pet.status())) {
            normalOutings.recall(pet.id(), now);
            pet = requirePetRow(petNo);
            content = "好，我已经回到湖边小屋了。";
        } else if (OUTING.equals(pet.status()) || "EXPLORING".equals(pet.status())) {
            content = "我正在完成这段已经开始的外出，不能把它当成已经回家；结束后我会告诉你。";
        } else {
            content = "我已经在湖边小屋了。";
        }
        saveChatMessage(sessionId, pet.id(), null, null, null, ChatRole.PET, content, "NORMAL", "template",
            toJson(Map.of("businessSource", "PET_RECALL", "lifeState", lifeState(pet))), 0, 0, now);
        ChatPolicyView policy = chatQuota.consume(pet.userId(), pet.id(), petNo, businessDate, quotaRequestId, zoneId);
        return new PetReplyView(content, "FALLBACK", "template", policy.dailyRemaining(), false,
            lifeState(pet), "IDLE", policy);
    }

    private PetReplyView reliableActionReply(PetRow pet, String petNo, long sessionId, long sourceMessageId, String requestId,
                                             String quotaRequestId, LocalDate businessDate, ZoneId zoneId,
                                             LocalDateTime now, ActionResult action) {
        PetRow current = requirePetRow(petNo);
        String contentValue = safeTrusted(current, requestId, action.userSafeMessageHint(), SafetyDirection.OUTPUT);
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("businessSource", "RELIABLE_ACTION");
        metadata.put("actionType", action.actionType().name());
        metadata.put("actionStatus", action.status().name());
        metadata.put("reasonCode", action.reasonCode());
        metadata.put("factsAfterAction", action.factsAfterAction());
        metadata.put("executeBeforeClaim", true);
        metadata.put("lifeState", lifeState(current));
        metadata.put("suggestedAction", action.actionType() == ActionType.NORMAL_OUTING_START && action.success() ? "WALK" : "IDLE");
        saveChatMessage(sessionId, current.id(), null, sourceMessageId, null, ChatRole.PET, contentValue, "NORMAL", "rule",
            toJson(metadata), 0, 0, now);
        ChatPolicyView policy = chatQuota.consume(current.userId(), current.id(), petNo, businessDate, quotaRequestId, zoneId);
        boolean memoryCreated = action.success() && action.actionType() == ActionType.MEMORY_CREATE;
        return new PetReplyView(contentValue, action.success() ? "SUCCESS" : "REJECTED", "rule",
            policy.dailyRemaining(), memoryCreated, lifeState(current),
            action.actionType() == ActionType.NORMAL_OUTING_START && action.success() ? "WALK" : "IDLE", policy);
    }

    private RealitySnapshot reality(PetRow pet, LocalDateTime now) {
        boolean storyOuting = OUTING.equals(pet.status()) || "EXPLORING".equals(pet.status());
        String outingType = NormalOutingService.STATUS.equals(pet.status()) ? "NORMAL" : storyOuting ? "STORY" : "NONE";
        boolean sleeping = "SLEEP".equals(pet.action()) || "RESTING".equals(pet.status());
        DisplayStateView event = storyRouter.displayState(pet.id());
        boolean careAvailable = !storyOuting && !NormalOutingService.STATUS.equals(pet.status())
            && !"EVENT_LOCKED".equals(pet.status());
        return new RealitySnapshot(pet.id(), pet.petNo(), pet.name(), pet.species(), pet.personalityJson(),
            pet.location(), pet.action(), pet.mood(), sleeping, outingType, pet.expectedEndAt(),
            event == null ? null : event.title(), eventPhaseOrPetStatus(pet.id(), pet.status()), careAvailable, relationshipStage(pet.id()),
            now, zoneId(pet), Map.of("location", com.virtualaipet.conversation.ConversationModels.Freshness.REALTIME,
                "behavior", com.virtualaipet.conversation.ConversationModels.Freshness.REALTIME,
                "mood", com.virtualaipet.conversation.ConversationModels.Freshness.REALTIME,
                "activeEvent", com.virtualaipet.conversation.ConversationModels.Freshness.RECENT,
                "relationshipStage", com.virtualaipet.conversation.ConversationModels.Freshness.STABLE));
    }

    private String eventPhaseOrPetStatus(long petId, String petStatus) {
        return jdbc.query("SELECT status FROM pet_event_record WHERE pet_id=? AND status IN ('PENDING','WAITING_USER_CHOICE','EXECUTING') ORDER BY id DESC LIMIT 1",
            (rs, rowNum) -> rs.getString(1), petId).stream().findFirst().orElse(petStatus);
    }

    private OutingReply handleOutingAdvice(PetRow pet, long sourceMessageId, String userMessage, LocalDateTime now) {
        GenericStoryEngine.AdviceResult result = storyRouter.applyAdvice(storyContext(pet), sourceMessageId, userMessage, now);
        return result == null ? null : new OutingReply(result.eventRecordId(), result.reply(), result.lifeState(),
            result.decision(), true, result.suggestedAction());
    }

    private PendingDecisionView pendingDecision(long petId, String species) {
        PendingDecisionView decision = storyRouter.pendingDecision(petId, species);
        if (decision == null || decision.eventRecordId() == null) return decision;
        List<String> consumed = jdbc.query("""
            SELECT DISTINCT JSON_UNQUOTE(JSON_EXTRACT(structured_metadata_json,'$.semanticKey')) semantic_key
            FROM pet_chat_message
            WHERE pet_id=? AND role='USER'
              AND JSON_UNQUOTE(JSON_EXTRACT(structured_metadata_json,'$.semanticConsumed'))='true'
              AND CAST(JSON_UNQUOTE(JSON_EXTRACT(structured_metadata_json,'$.eventRecordId')) AS UNSIGNED)=?
              AND JSON_UNQUOTE(JSON_EXTRACT(structured_metadata_json,'$.semanticKey')) IS NOT NULL
            ORDER BY semantic_key
            """, (rs, rowNum) -> rs.getString("semantic_key"), petId, decision.eventRecordId());
        return new PendingDecisionView(decision.eventRecordId(), decision.eventId(), decision.type(),
            decision.content(), decision.deadlineAt(), decision.quickReplies(), consumed);
    }

    private String normalizedRequestId(String requestId) {
        if (requestId == null || requestId.isBlank()) return null;
        return requestId.trim();
    }

    private String chatSourceMetadata(String source, ChatDecision decision, Long eventRecordId, String semanticKey) {
        Map<String, Object> value = new LinkedHashMap<>();
        if (source != null && !source.isBlank()) value.put("source", source);
        value.put("messageKind", "USER_INPUT");
        value.put("chatDecision", decision);
        if (eventRecordId != null && semanticKey != null) {
            value.put("eventRecordId", eventRecordId);
            value.put("semanticKey", semanticKey);
            value.put("semanticConsumed", true);
        }
        return toJson(value);
    }

    private boolean eventBelongsToPet(long petId, long eventRecordId) {
        return jdbc.query("SELECT 1 FROM pet_event_record WHERE id=? AND pet_id=?",
            (rs, rowNum) -> true, eventRecordId, petId).stream().findFirst().orElse(false);
    }

    private ChatDecision preflightDecision(PetReplyRequest request, Understanding semantic) {
        ReferenceResolver.ExplicitSourceContext explicit = request.eventRecordId() == null ? null
            : new ReferenceResolver.ExplicitSourceContext(ReferenceResolver.SourceType.EVENT,
                request.eventRecordId().toString(),
                com.virtualaipet.conversation.ConversationModels.ConversationSubject.EVENT_NPC);
        var reference = referenceResolver.resolve(new ReferenceResolver.ReferenceRequest(
            request.message(), null, explicit, List.of()));
        String hardFactType = switch (semantic.intent()) {
            case CURRENT_MOOD -> "MOOD";
            case CURRENT_LOCATION -> "LOCATION";
            case CURRENT_ACTIVITY -> "BEHAVIOR";
            case RETURN_TIMING -> "RETURN_TIME";
            default -> "NONE";
        };
        String route = reference.clarificationNeeded() ? "REFERENCE_CLARIFICATION"
            : request.eventRecordId() != null ? "EVENT_FACT"
            : !"NONE".equals(hardFactType) ? "CURRENT_REALITY"
            : routeFor(semantic) == ChatRoute.WORLD_FACT_QUERY ? "EVENT_FACT"
            : routeFor(semantic).name();
        Map<String, String> source = explicit == null ? Map.of()
            : Map.of("type", explicit.sourceType().name(), "id", explicit.sourceId());
        return chatDecisions.build(0, semantic, reference, source, route,
            request.eventRecordId(), request.openTopicId(), request.memoryId() == null
                ? List.of() : List.of(request.memoryId()), List.of(), List.of(),
            reliableActions.requiresReliableRoute(semantic) ? "DETERMINISTIC" : "PROVIDER",
            hardFactType);
    }

    private PetReplyView duplicateReply(PetRow pet, String requestId, LocalDate businessDate) {
        if (requestId == null) return null;
        PetReplyView completed = jdbc.query("""
            SELECT p.content, p.model_name, p.structured_metadata_json
            FROM pet_chat_message u
            JOIN pet_chat_message p ON p.pet_id = u.pet_id
             AND p.role = 'PET'
             AND p.reply_to_message_id = u.id
            WHERE u.pet_id = ? AND u.request_id = ? AND u.role = 'USER'
            LIMIT 1
            """, (rs, rowNum) -> {
            String metadata = rs.getString("structured_metadata_json");
            String lifeState = lifeState(pet);
            String action = "IDLE";
            if (metadata != null) {
                try {
                    var node = json.readTree(metadata);
                    lifeState = node.path("lifeState").asText(lifeState);
                    action = node.path("suggestedAction").asText(action);
                } catch (JsonProcessingException ignored) {
                    // Keep safe defaults.
                }
            }
            ChatPolicyView policy = chatQuota.view(pet.userId(), pet.id(), pet.petNo(), businessDate, zoneId(pet));
            return new PetReplyView(rs.getString("content"), "FALLBACK",
                blankToDefault(rs.getString("model_name"), "template"), policy.dailyRemaining(), false,
                lifeState, action, policy);
        }, pet.id(), requestId).stream().findFirst().orElse(null);
        if (completed != null) return completed;
        // A concurrent twin can arrive after the user row is committed but before its deterministic reply is saved.
        // It is already accepted, so acknowledge it without writing another message or repeating side effects.
        Integer accepted = jdbc.queryForObject("SELECT COUNT(*) FROM pet_chat_message WHERE pet_id=? AND request_id=? AND role='USER'",
            Integer.class, pet.id(), requestId);
        if (accepted == null || accepted == 0) return null;
        String state = lifeState(pet);
        ChatPolicyView policy = chatQuota.view(pet.userId(), pet.id(), pet.petNo(), businessDate, zoneId(pet));
        return new PetReplyView("我已经收到这条建议，会按刚才的决定继续。", "FALLBACK", "template",
            policy.dailyRemaining(), false, state, OUTING.equals(state) ? "WALK" : "IDLE", policy);
    }

    private Long openChatSession(long petId) {
        Long existing = queryLong("""
            SELECT id FROM pet_chat_session
            WHERE pet_id = ? AND ended_at IS NULL
            ORDER BY started_at DESC LIMIT 1
            """, petId);
        if (existing != null) return existing;
        String sessionNo = "CHAT_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase();
        jdbc.update("INSERT INTO pet_chat_session (pet_id, session_no) VALUES (?, ?)", petId, sessionNo);
        return queryLong("SELECT id FROM pet_chat_session WHERE session_no = ?", sessionNo);
    }

    private long saveChatMessage(Long sessionId, long petId, String requestId, Long replyToMessageId, Long relatedEventRecordId,
                                 ChatRole role, String contentValue, String messageType, String modelName, String metadataJson,
                                 long inputTokens, long outputTokens, LocalDateTime createdAt) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO pet_chat_message
                    (session_id, pet_id, request_id, reply_to_message_id, related_event_record_id, role, content, message_type, structured_metadata_json,
                     model_name, input_tokens, output_tokens, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, CASE WHEN ? IS NULL THEN NULL ELSE CAST(? AS JSON) END, ?, ?, ?, ?)
                """, Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, sessionId);
            statement.setLong(2, petId);
            statement.setString(3, requestId);
            if (replyToMessageId == null) statement.setNull(4, java.sql.Types.BIGINT);
            else statement.setLong(4, replyToMessageId);
            if (relatedEventRecordId == null) statement.setNull(5, java.sql.Types.BIGINT);
            else statement.setLong(5, relatedEventRecordId);
            statement.setString(6, role.name());
            statement.setString(7, contentValue);
            statement.setString(8, messageType);
            statement.setString(9, metadataJson);
            statement.setString(10, metadataJson);
            statement.setString(11, modelName);
            statement.setLong(12, inputTokens);
            statement.setLong(13, outputTokens);
            statement.setTimestamp(14, Timestamp.valueOf(createdAt));
            return statement;
        }, keyHolder);
        jdbc.update("UPDATE pet_chat_session SET message_count = message_count + 1 WHERE id = ?", sessionId);
        Number key = keyHolder.getKey();
        if (key == null) throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "聊天消息写入后未返回ID");
        return key.longValue();
    }

    private List<String> recentChatMessages(long petId, int limit) {
        return jdbc.query("""
            SELECT CONCAT(role, ': ', content) message
            FROM pet_chat_message WHERE pet_id = ?
            ORDER BY created_at DESC LIMIT ?
            """, (rs, rowNum) -> rs.getString("message"), petId, Math.max(1, Math.min(limit, 10)))
            .reversed();
    }

    private boolean persistChatMemories(PetRow pet, long sourceMessageId, String userMessage,
                                        LocalDateTime now, Understanding semantic,
                                        PetReplyRequest request) {
        var decision = memoryWritePolicy.plan(userMessage, semantic, request.source(), request.memoryId());
        if (!decision.shouldPersist() || "SENSITIVE".equals(decision.sensitivity())) return false;
        boolean created = false;
        for (MemoryCandidate candidate : memoryExtractor.extract(userMessage, zoneId(pet), now, sourceMessageId)) {
            var result = memoryService.upsertMemoryCandidate(pet.id(), candidate);
            if (result.created()) created = true;
        }
        return created;
    }

    private PetReplyOrchestrator.OrchestrationResult orchestrate(
        PetRow pet,
        String userMessage,
        ChatIntent forcedIntent,
        Map<String, String> groundedFacts,
        List<String> groundedFactIds,
        StoryActionResult actionResult
    ) {
        ChatIntent intent = java.util.Objects.requireNonNull(forcedIntent, "selected chat intent");
        DisplayStateView display = storyRouter.displayState(pet.id());
        String currentEvent = display == null ? "暂无待处理事件" : display.title();
        List<String> immutable = new ArrayList<>();
        immutable.add("petName=" + pet.name()); immutable.add("species=" + pet.species());
        groundedFacts.forEach((key, value) -> immutable.add(key + "=" + value));
        if (actionResult != null) {
            immutable.add("story.newStage=" + actionResult.newStage());
            immutable.add("story.newLocation=" + actionResult.newLocation());
            immutable.add("story.newActivity=" + actionResult.newActivity());
            immutable.addAll(actionResult.resultFacts());
        }
        List<String> unknown = groundedFacts.entrySet().stream()
            .filter(entry -> "UNKNOWN".equals(entry.getValue()))
            .map(Map.Entry::getKey).toList();
        GroundedReplyContext context = new GroundedReplyContext(userMessage, intent, pet.name(), pet.species(),
            pet.personalityJson(), relationshipStage(pet.id()), pet.location(), pet.action(), pet.mood(), lifeState(pet),
            currentEvent, groundedFacts, groundedFactIds, !groundedFacts.isEmpty(), actionResult,
            recentMemories(pet.id(), 6), recentChatMessages(pet.id(), 8), immutable, unknown);
        return replyOrchestrator.reply(context);
    }

    private String relationshipStage(long petId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM pet_chat_message WHERE pet_id=? AND role='USER'", Integer.class, petId);
        int value = count == null ? 0 : count;
        return value < 5 ? "NEW_COMPANION" : value < 30 ? "FAMILIAR_COMPANION" : "TRUSTED_COMPANION";
    }

    private String orchestrationMetadata(PetReplyOrchestrator.OrchestrationResult result, String requestId,
                                         String lifeState, String suggestedAction, Map<String, Object> extra) {
        Map<String, Object> metadata = new LinkedHashMap<>(result.metadata(requestId, "REPLY_ORCHESTRATOR"));
        metadata.put("lifeState", lifeState);
        metadata.put("suggestedAction", suggestedAction);
        metadata.putAll(extra);
        return toJson(metadata);
    }

    private void recordSafetyReplyTrace(PetRow pet, String requestId, SafetyResult result) {
        // Safety audit has its own content-minimised store. It is deliberately not a free-form analytics event.
    }

    private String messageType(String userMessage, String lifeState) {
        String message = userMessage == null ? "" : userMessage;
        if ("SLEEPING".equals(lifeState)) return "DELAYED";
        if (message.contains("小心") || message.contains("别去太远") || message.contains("早点回家")
            || message.contains("早点回来") || message.contains("别走太远") || message.contains("不要走太远")
            || message.contains("不要冒险") || message.contains("不要去")) return "ADVICE";
        return "NORMAL";
    }

    private ChatRoute routeFor(Understanding semantic) {
        return switch (semantic.intent()) {
            case CURRENT_EVENT -> ChatRoute.WORLD_FACT_QUERY;
            case RECENT_EXPERIENCE -> ChatRoute.USER_EVENT_FEEDBACK;
            case EVENT_ADVICE -> ChatRoute.OUTING_ADVICE;
            case MEMORY_COMMAND -> ChatRoute.MEMORY_QUERY;
            default -> ChatRoute.GENERAL_COMPANION_CHAT;
        };
    }

    private String fallbackReply(PetRow pet, String lifeState) {
        if ("SLEEPING".equals(lifeState)) {
            return pet.name() + "醒来后看见了你的话，把它轻轻收进了枕边。";
        }
        if ("OUTING".equals(lifeState)) {
            return "我还在看，等我回去再告诉你。";
        }
        if (PREPARING_OUTING.equals(lifeState)) {
            return pet.species().equals("CAT")
                ? "我还在门口想一想。你说的话，会影响我怎么走。"
                : "我在门口等你的建议！我会自己做最后决定。";
        }
        return pet.species().equals("CAT")
            ? "我听见啦。先让我把这句话安静地收好。"
            : "我听见啦！我会把你的话好好记在今天里。";
    }

    private String lifeState(PetRow pet) {
        if ("RESTING".equals(pet.status()) || "SLEEP".equals(pet.action())) return "SLEEPING";
        if ("EXPLORING".equals(pet.status()) || OUTING.equals(pet.status()) || NormalOutingService.STATUS.equals(pet.status())) return OUTING;
        if (PREPARING_OUTING.equals(pet.status())) return PREPARING_OUTING;
        return HOME_IDLE_AFTER_EVENT.equals(pet.status()) ? HOME_IDLE_AFTER_EVENT : HOME_IDLE;
    }

    private void recordDailyAiUsage(PetRow pet, String kind, GenerationResult generation, LocalDate businessDate) {
        boolean providerSuccess = "SUCCESS".equals(generation.status());
        int chat = 0;
        int event = "EVENT".equals(kind) && providerSuccess ? 1 : 0;
        int diary = "DIARY".equals(kind) && providerSuccess ? 1 : 0;
        jdbc.update("""
            INSERT INTO ai_usage_daily
                (user_id, pet_id, biz_date, chat_message_count, event_generation_count,
                 diary_generation_count, input_tokens, output_tokens, estimated_cost_micros)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON DUPLICATE KEY UPDATE
                chat_message_count = chat_message_count + VALUES(chat_message_count),
                event_generation_count = event_generation_count + VALUES(event_generation_count),
                diary_generation_count = diary_generation_count + VALUES(diary_generation_count),
                input_tokens = input_tokens + VALUES(input_tokens),
                output_tokens = output_tokens + VALUES(output_tokens),
                estimated_cost_micros = estimated_cost_micros + VALUES(estimated_cost_micros),
                updated_at = NOW(3)
            """, pet.userId(), pet.id(), businessDate, chat, event, diary, generation.usage().inputTokens(),
            generation.usage().outputTokens(), generation.usage().estimatedCostMicros());
    }

    private MemoryRecallResult createProactiveRecall(PetRow pet, LocalDateTime now, LocalDate businessDate) {
        List<PetMemory> memories = memoryService.findDueMemories(pet.id(), now, 6);
        for (PetMemory memory : memories) {
            // F17 owns the follow-up lifecycle. Do not let the older generic
            // memory-recall path create a second question for the same topic.
            Integer openTopic = jdbc.queryForObject("""
                SELECT COUNT(*) FROM pet_memory
                WHERE pet_id=? AND memory_type='OPEN_TOPIC' AND subject=? AND memory_status='ACTIVE'
                """, Integer.class, pet.id(), memory.subject());
            if (openTopic != null && openTopic > 0) continue;
            if (memoryService.recalledOnBusinessDate(memory, businessDate)) continue;
            String contentValue = safeTrusted(pet, null, proactiveText(pet, memory), SafetyDirection.PROACTIVE);
            String requestId = "PROACTIVE:" + memory.id() + ":" + businessDate;
            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("source", "MEMORY_RECALL");
            metadata.put("memoryId", memory.id());
            metadata.put("memoryType", memory.memoryType().name());
            metadata.put("subject", memory.subject());
            metadata.put("bizDate", businessDate.toString());
            try {
                long messageId = saveChatMessage(openChatSession(pet.id()), pet.id(), requestId, null, null, ChatRole.PET,
                    contentValue, "PROACTIVE", "template", toJson(metadata), 0, 0, now);
                memoryService.markRecalled(memory.id(), now);
                return new MemoryRecallResult(messageId, memory.id(), contentValue, now);
            } catch (DuplicateKeyException ignored) {
                return MemoryRecallResult.none();
            }
        }
        return MemoryRecallResult.none();
    }

    private String proactiveText(PetRow pet, PetMemory memory) {
        String title = memoryService.eventTitle(memory);
        boolean nervous = "NERVOUS".equals(memoryService.eventEmotion(memory));
        if ("DOG".equals(pet.species())) {
            return nervous
                ? "你今天是不是要去" + title + "？我一直记着呢，回来以后告诉我！"
                : "你今天是不是要去" + title + "？回来以后告诉我！";
        }
        return nervous
            ? "你今天是不是要去" + title + "？昨天你说有点紧张，回来以后告诉我结果吧。"
            : "你今天是不是要去" + title + "？回来以后告诉我结果吧。";
    }

    private String safeTrusted(PetRow pet, String requestId, String value, SafetyDirection direction) {
        SafetyResult verdict = safety.reviewTrustedOutput(pet.userId(), pet.id(), requestId, value, direction);
        return verdict.canContinue() ? verdict.normalizedText() : "我想换一种更安全的方式说这件事。";
    }

    private EventView eventByDay(long petId, int day) {
        return jdbc.query("""
            SELECT r.id, r.pet_id, r.event_id, r.status, r.user_choice, r.pet_decision,
                   r.structured_result_json, r.ai_content_json, r.result_read_at, d.day_index, d.definition_json
            FROM pet_event_record r JOIN event_definition d ON d.id = r.event_definition_id
            WHERE r.pet_id = ? AND d.day_index = ? ORDER BY r.id DESC LIMIT 1
            """, this::mapEventView, petId, day).stream().findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "当天事件不存在"));
    }

    private EventView eventByRecord(long recordId) {
        return eventByRecord(null, recordId);
    }

    private EventView eventByRecord(Long petId, long recordId) {
        return jdbc.query("""
            SELECT r.id, r.pet_id, r.event_id, r.status, r.user_choice, r.pet_decision,
                   r.structured_result_json, r.ai_content_json, r.result_read_at, d.day_index, d.definition_json
            FROM pet_event_record r JOIN event_definition d ON d.id = r.event_definition_id
            WHERE r.id = ? AND (? IS NULL OR r.pet_id = ?)
            """, this::mapEventView, recordId, petId, petId).stream().findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "事件不存在"));
    }

    private EventView mapEventView(ResultSet rs, int rowNum) throws SQLException {
        EventDefinition definition = parseDefinition(rs.getString("definition_json"));
        String resultText = null;
        String resultJson = rs.getString("structured_result_json");
        JsonNode result = json.createObjectNode();
        if (resultJson != null) {
            try {
                result = json.readTree(resultJson);
                resultText = result.path("resultText").asText(null);
            } catch (JsonProcessingException ignored) {
                resultText = "这段旅程已经完成。";
            }
        }
        String aiJson = rs.getString("ai_content_json");
        if (aiJson != null) {
            try {
                String petSpeech = json.readTree(aiJson).path("petSpeech").asText(null);
                if (petSpeech != null && !petSpeech.isBlank()) resultText = petSpeech;
            } catch (JsonProcessingException ignored) {
                // Keep the deterministic event result.
            }
        }
        String status = rs.getString("status");
        String userChoice = optionText(definition.options(), rs.getString("user_choice"));
        String petDecision = rs.getString("pet_decision");
        long recordId = rs.getLong("id");
        List<String> confirmedFacts = new ArrayList<>(UiFactText.confirmedFacts(result));
        boolean blueFeatherConfirmed = !"D01_FOREST_BLUE_LIGHT".equals(rs.getString("event_id"))
            || !"DEEP_EXPLORE".equals(petDecision) || hasEventInventory(recordId, "BLUE_FEATHER");
        if (!blueFeatherConfirmed) confirmedFacts.remove("发现了一根蓝色羽毛");
        if ((resultText == null || resultText.isBlank()) && "COMPLETED".equals(status)) {
            resultText = UiFactText.resultText(rs.getString("event_id"), petDecision, result);
            if (!blueFeatherConfirmed) resultText = "它从树林深处平安回来，并记下了听见的声音。";
        }
        String locationCode = firstText(result, "location", "clueLocation");
        if (locationCode == null) locationCode = definition.location();
        String npcStatusCode = firstText(result, "npcStatus", "xiaolingStatus");
        String npcLocationCode = firstText(result, "npcLocation", "xiaolingLocation");
        Integer relationshipDelta = result.has("relationshipDelta") && result.path("relationshipDelta").canConvertToInt()
            ? result.path("relationshipDelta").asInt() : null;
        EventContextView context = new EventContextView(
            UiFactText.eventStage(status), UiFactText.location(locationCode),
            npcStatusCode == null && npcLocationCode == null ? null : "小翎",
            UiFactText.npcStatus(npcStatusCode), UiFactText.location(npcLocationCode),
            relationshipDelta, confirmedFacts);
        boolean generic = genericRecord(resultJson);
        boolean actionable = "WAITING_USER_CHOICE".equals(status) && rs.getString("user_choice") == null;
        List<EventOption> options = definition.options();
        if (generic) {
            options = actionable
                ? storyRouter.actionableOptions(rs.getLong("pet_id"), recordId)
                : List.of();
            // A Generic instance with no declared executable option is intentionally read-only.
            actionable = actionable && !options.isEmpty();
        }
        Timestamp resultReadAt = rs.getTimestamp("result_read_at");
        return new EventView(recordId, rs.getString("event_id"), rs.getInt("day_index"),
            definition.title(), definition.description(), status, options,
            userChoice, petDecision, resultText, context, actionable,
            resultReadAt == null ? null : resultReadAt.toLocalDateTime());
    }

    private String optionText(List<EventOption> options, String optionId) {
        if (optionId == null || optionId.isBlank()) return null;
        return options.stream().filter(option -> option.optionId().equals(optionId))
            .map(EventOption::text).findFirst().orElseGet(() -> UiFactText.decision(optionId));
    }

    private String firstText(JsonNode node, String... fields) {
        for (String field : fields) {
            String value = node.path(field).asText(null);
            if (value != null && !value.isBlank() && !"UNKNOWN".equals(value)) return value;
        }
        return null;
    }

    private boolean hasEventInventory(long eventRecordId, String itemId) {
        Integer count = jdbc.queryForObject("""
            SELECT COUNT(*) FROM pet_inventory
            WHERE source_event_record_id=? AND item_id=? AND quantity>=1
            """, Integer.class, eventRecordId, itemId);
        return count != null && count > 0;
    }

    private DiaryView diaryForDate(long petId, LocalDate date) {
        return jdbc.query("""
            SELECT biz_date, title, content, emotion, is_read
            FROM pet_diary WHERE pet_id = ? AND biz_date = ?
            """, this::mapDiary, petId, date).stream().findFirst().orElse(null);
    }

    private List<String> memoriesForRecord(long recordId) {
        return jdbc.query("SELECT JSON_UNQUOTE(JSON_EXTRACT(structured_content, '$.text')) FROM pet_memory WHERE related_event_record_id = ?",
            (rs, rowNum) -> rs.getString(1), recordId);
    }

    private List<String> rewardsForRecord(long recordId) {
        return jdbc.query("SELECT item_id FROM pet_inventory WHERE source_event_record_id = ?",
            (rs, rowNum) -> rs.getString(1), recordId);
    }

    private List<String> recentMemories(long petId, int limit) {
        return jdbc.query("""
            SELECT JSON_UNQUOTE(JSON_EXTRACT(structured_content, '$.text')) memory_text
            FROM pet_memory WHERE pet_id = ? AND memory_status='ACTIVE'
              AND sensitivity_level <> 'SENSITIVE'
              AND (valid_until IS NULL OR valid_until >= NOW(3))
            ORDER BY importance DESC, created_at DESC LIMIT ?
            """, (rs, rowNum) -> rs.getString("memory_text"), petId, Math.max(1, Math.min(limit, 3)))
            .stream().filter(java.util.Objects::nonNull).toList();
    }

    private void recordAiUsage(PetRow pet, Long eventRecordId, String eventName, GenerationResult generation) {
        AnalyticsEventType type = "SUCCESS".equals(generation.status()) ? AnalyticsEventType.CHAT_REPLY_SUCCEEDED : AnalyticsEventType.CHAT_REPLY_FAILED;
        String key = "legacy:" + pet.id() + ":" + (eventRecordId == null ? eventName : eventRecordId) + ":" + generation.model();
        analytics.recordAfterCommit(new AnalyticsEventService.AnalyticsEventCommand(type,
            AnalyticsEventService.deterministicId(type, key), pet.userId(), pet.id(), eventRecordId == null ? null : String.valueOf(eventRecordId),
            null, eventRecordId, null, "SUCCESS".equals(generation.status())
                ? Map.of("message_id", 0L, "pet_id", pet.id(), "reply_mode", "PROVIDER", "feature", "CHAT", "latency_ms", 0L)
                : Map.of("message_id", 0L, "pet_id", pet.id(), "error_type", generation.failureReason() == null ? "UNKNOWN" : generation.failureReason(), "feature", "CHAT", "retry_count", 0)));
    }

    private EventDefinitionRow definitionForDay(int day) {
        return jdbc.query("""
            SELECT id, event_id, definition_json FROM event_definition
            WHERE chapter_id = 'CHAPTER_01' AND day_index = ? AND enabled = 1
            ORDER BY version DESC LIMIT 1
            """, (rs, rowNum) -> new EventDefinitionRow(rs.getLong("id"), rs.getString("event_id"),
            rs.getString("definition_json")), day).stream().findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "第 " + day + " 天事件尚未配置"));
    }

    private EventDefinitionRow definitionForEvent(String eventId) {
        return jdbc.query("""
            SELECT id, event_id, definition_json FROM event_definition
            WHERE chapter_id = 'CHAPTER_01' AND event_id = ? AND enabled = 1
            ORDER BY version DESC LIMIT 1
            """, (rs, rowNum) -> new EventDefinitionRow(rs.getLong("id"), rs.getString("event_id"),
            rs.getString("definition_json")), eventId).stream().findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "事件尚未配置：" + eventId));
    }

    private PetRow requirePetRow(String petNo) {
        return jdbc.query("""
            SELECT p.id, p.user_id, p.pet_no, p.species, p.name, p.chapter_cycle,
                   CAST(s.personality_json AS CHAR) personality_json, s.energy, s.mood,
                   s.current_location, s.current_action, s.current_status, s.state_expected_end_at, u.timezone
            FROM pet p JOIN pet_state s ON s.pet_id = p.id
            JOIN `user` u ON u.id = p.user_id
            WHERE p.pet_no = ? AND p.status = 1
            """, (rs, rowNum) -> new PetRow(rs.getLong("id"), rs.getLong("user_id"), rs.getString("pet_no"),
                rs.getString("species"), rs.getString("name"), rs.getInt("chapter_cycle"),
                rs.getString("personality_json"), rs.getInt("energy"), rs.getInt("mood"), rs.getString("current_location"),
                rs.getString("current_action"), rs.getString("current_status"), timestamp(rs, "state_expected_end_at"),
                rs.getString("timezone")), petNo)
            .stream().findFirst().orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "宠物不存在"));
    }

    private void lockPetState(String petNo) {
        jdbc.query("""
            SELECT s.pet_id
            FROM pet_state s
            JOIN pet p ON p.id = s.pet_id
            WHERE p.pet_no = ? AND p.status = 1
            FOR UPDATE
            """, (rs, rowNum) -> rs.getLong("pet_id"), petNo)
            .stream().findFirst().orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "宠物不存在"));
    }

    private int completedDays(long petId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM pet_event_record WHERE pet_id = ? AND status = 'COMPLETED'",
            Integer.class, petId);
        return count == null ? 0 : count;
    }

    private Long queryLong(String sql, Object... args) {
        return jdbc.query(sql, (rs, rowNum) -> rs.getLong(1), args).stream().findFirst().orElse(null);
    }

    private PetView mapPet(ResultSet rs, int rowNum) throws SQLException {
        return new PetView(rs.getString("pet_no"), PetTypeEnum.fromDatabase(rs.getString("species")), rs.getString("name"),
            rs.getString("growth_stage"), rs.getString("chapter_id"), rs.getInt("chapter_cycle"),
            personalityCode(rs.getString("personality_json")), timestamp(rs, "birth_time"));
    }

    private String personalityProfile(String requested, String species) {
        if ("CLINGY".equals(requested)) {
            return "{\"CURIOSITY\":55,\"COURAGE\":52,\"CAUTION\":45,\"ATTACHMENT\":82}";
        }
        if ("INDEPENDENT".equals(requested)) {
            return "{\"CURIOSITY\":76,\"COURAGE\":65,\"CAUTION\":42,\"ATTACHMENT\":34}";
        }
        if ("GENTLE".equals(requested)) {
            return "{\"CURIOSITY\":58,\"COURAGE\":48,\"CAUTION\":62,\"ATTACHMENT\":62}";
        }
        return "CAT".equals(species)
            ? "{\"CURIOSITY\":65,\"COURAGE\":48,\"CAUTION\":55,\"ATTACHMENT\":45}"
            : "{\"CURIOSITY\":58,\"COURAGE\":62,\"CAUTION\":42,\"ATTACHMENT\":65}";
    }

    private String personalityCode(String source) {
        try {
            var node = json.readTree(source == null ? "{}" : source);
            int attachment = node.path("ATTACHMENT").asInt(50);
            int curiosity = node.path("CURIOSITY").asInt(50);
            if (attachment >= 70) return "黏人";
            if (attachment <= 40 && curiosity >= 60) return "独立";
            return "温柔";
        } catch (JsonProcessingException ignored) {
            return "温柔";
        }
    }

    private StateView mapState(ResultSet rs, int rowNum) throws SQLException {
        return new StateView(rs.getString("pet_no"), rs.getString("current_location"),
            rs.getString("current_action"), rs.getString("current_status"), rs.getInt("energy"),
            rs.getInt("mood"), timestamp(rs, "state_started_at"), timestamp(rs, "state_expected_end_at"),
            timestamp(rs, "next_event_time"));
    }

    /** Reads the persisted state without initiating a new story during an outing transition. */
    private StateView currentStateView(String petNo, PetRow pet) {
        StateView view = jdbc.query("""
            SELECT p.pet_no, s.current_location, s.current_action, s.current_status,
                   s.energy, s.mood, s.state_started_at, s.state_expected_end_at, s.next_event_time
            FROM pet p JOIN pet_state s ON s.pet_id = p.id WHERE p.pet_no = ?
            FOR UPDATE
            """, this::mapState, petNo).stream().findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "宠物状态不存在"));
        return new StateView(view.petNo(), view.location(), view.action(), view.status(), view.energy(), view.mood(),
            view.stateStartedAt(), view.stateExpectedEndAt(), view.nextEventTime(), null, null,
            persistedDisplayState(view.status(), view.location(), view.action(), view.stateExpectedEndAt()),
            scenes.resolve(view.location(), view.action(), pet.timezone(), lastTrustedLocation(pet.id())));
    }

    private String lastTrustedLocation(long petId) {
        return jdbc.query("""
            SELECT JSON_UNQUOTE(JSON_EXTRACT(structured_result_json,'$.location'))
            FROM pet_event_record
            WHERE pet_id=? AND status='COMPLETED'
              AND JSON_UNQUOTE(JSON_EXTRACT(structured_result_json,'$.location')) IS NOT NULL
            ORDER BY completed_at DESC,id DESC LIMIT 1
            """, (rs, row) -> rs.getString(1), petId).stream().findFirst().orElse(null);
    }

    private DisplayStateView displayState(long petId, String status, String location, String action, LocalDateTime expectedEndAt) {
        DisplayStateView story = storyRouter.displayState(petId);
        if (story != null && !"等你的建议".equals(story.expectedReturnText())) return story;
        return persistedDisplayState(status, location, action, expectedEndAt);
    }

    private DisplayStateView persistedDisplayState(String status, String location, String action, LocalDateTime expectedEndAt) {
        String expected = expectedEndAt == null ? null : "一会儿后回来";
        return switch (status == null ? "" : status) {
            case "HOME_IDLE", "AT_HOME" -> new DisplayStateView("在湖边小屋休息", "它正在安静待着，等你说话。", null);
            case "OUTING" -> new DisplayStateView("正在外出", "它正在薄雾树林附近散步。", expected);
            case "NORMAL_OUTING" -> new DisplayStateView("正在外出", "它去小屋附近散步了，过一会儿就回来。", expected);
            case "HOME_IDLE_AFTER_EVENT" -> new DisplayStateView("已经回家", "它已经平安回来，想把经历讲给你听。", null);
            default -> "SLEEP".equals(action) || "RESTING".equals(status) || PREPARING_OUTING.equals(status)
                ? new DisplayStateView("正在休息", "它在湖边小屋安静休息。", null)
                : new DisplayStateView("正在生活", "它正在度过自己的小日子。", expected);
        };
    }

    private DiaryView mapDiary(ResultSet rs, int rowNum) throws SQLException {
        return new DiaryView(rs.getObject("biz_date", LocalDate.class), rs.getString("title"),
            rs.getString("content"), rs.getString("emotion"), rs.getBoolean("is_read"));
    }

    private EventRecordRow mapEventRecordRow(ResultSet rs, int rowNum) throws SQLException {
        return new EventRecordRow(rs.getLong("id"), rs.getString("event_id"), rs.getInt("day_index"),
            rs.getString("status"), rs.getString("user_choice"), rs.getString("structured_result_json"),
            rs.getString("definition_json"));
    }

    private EventDefinition parseDefinition(String value) {
        try {
            return json.readValue(value, EventDefinition.class);
        } catch (JsonProcessingException exception) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "事件配置无法解析");
        }
    }

    private boolean genericRecord(EventRecordRow record) {
        return genericRecord(record.resultJson());
    }

    private boolean genericRecord(String resultJson) {
        if (resultJson == null || resultJson.isBlank()) return false;
        try {
            var value = json.readTree(resultJson);
            return value.path("definitionVersion").asInt(0) > 0
                && (value.path("engineType").asText().isBlank() || "GENERIC".equals(value.path("engineType").asText()));
        } catch (JsonProcessingException ignored) {
            return false;
        }
    }

    private String toJson(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "事件结果无法保存");
        }
    }

    private LocalDateTime timestamp(ResultSet rs, String column) throws SQLException {
        var value = rs.getTimestamp(column);
        return value == null ? null : value.toLocalDateTime();
    }

    private String blankToDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private String speciesResult(String species, String name, String result) {
        String voice = species.equals("CAT") ? "尾巴轻轻一摆" : "开心地摇了摇尾巴";
        return name + voice + "。" + result;
    }

    private ZoneId zoneId(PetRow pet) {
        try {
            return ZoneId.of(blankToDefault(pet.timezone(), "Asia/Shanghai"));
        } catch (Exception ignored) {
            return ZoneId.of("Asia/Shanghai");
        }
    }

    private StoryExecutionContext storyContext(PetRow pet) {
        return new StoryExecutionContext(pet.userId(), pet.id(), pet.petNo(), pet.species(), pet.name(), pet.chapterCycle(),
            pet.personalityJson(), pet.energy(), pet.mood(), pet.location(), pet.action(), pet.status(), pet.timezone());
    }

    private FirstWeekRelationshipService.PetContext firstWeekContext(PetRow pet) {
        return new FirstWeekRelationshipService.PetContext(pet.userId(), pet.id(), pet.species(), pet.name(),
            pet.personalityJson(), zoneId(pet));
    }

    private record PetRow(long id, long userId, String petNo, String species, String name, int chapterCycle,
                          String personalityJson, int energy, int mood, String location, String action, String status,
                          LocalDateTime expectedEndAt, String timezone) {}
    private record RenameTarget(long petId, long userId, String oldName, String timezone) {}
    private record EventDefinitionRow(long id, String eventId, String definitionJson) {}
    private record EventRecordRow(long id, String eventId, int dayIndex, String status,
                                  String userChoice, String resultJson, String definitionJson) {}
    private record OutingReply(long eventRecordId, String content, String lifeState, String petDecision,
                               boolean memoryCreated, String suggestedAction) {}
}
