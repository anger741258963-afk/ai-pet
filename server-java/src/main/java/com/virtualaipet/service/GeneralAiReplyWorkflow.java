package com.virtualaipet.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.virtualaipet.ai.AiModels.GenerationResult;
import com.virtualaipet.ai.AiModels.PetGeneratedContent;
import com.virtualaipet.ai.PetContentService;
import com.virtualaipet.api.ApiException;
import com.virtualaipet.api.ApiModels.PetReplyRequest;
import com.virtualaipet.api.ApiModels.PetReplyView;
import com.virtualaipet.api.ApiModels.PendingDecisionView;
import com.virtualaipet.api.UiFactText;
import com.virtualaipet.chat.ChatRole;
import com.virtualaipet.chat.ChatIntent;
import com.virtualaipet.chat.GroundedFactResult;
import com.virtualaipet.chat.GroundedReplyContext;
import com.virtualaipet.memory.PetMemoryService;
import com.virtualaipet.memory.MemoryCandidate;
import com.virtualaipet.memory.SharedMemoryService;
import com.virtualaipet.memory.OpenTopicService;
import com.virtualaipet.relationship.RelationshipCoreService;
import com.virtualaipet.story.engine.StoryExecutionRouter;
import com.virtualaipet.time.AppClock;
import com.virtualaipet.safety.ChatSafetyService;
import com.virtualaipet.safety.SafetyDirection;
import com.virtualaipet.analytics.AnalyticsEventService;
import com.virtualaipet.analytics.AnalyticsEventType;
import com.virtualaipet.analytics.ProviderCallRecorder;
import com.virtualaipet.conversation.ConversationContextBuilder;
import com.virtualaipet.conversation.ConversationUnderstandingService;
import com.virtualaipet.conversation.ConversationModels.ConversationContext;
import com.virtualaipet.conversation.ConversationModels.RealitySnapshot;
import com.virtualaipet.conversation.MemoryWritePolicy;
import com.virtualaipet.conversation.RelevantMemoryRetriever;
import com.virtualaipet.conversation.ReferenceResolver;
import com.virtualaipet.conversation.ChatDecisionBuilder;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Duration;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Keeps external provider work outside the two small database transactions. */
@Service
public class GeneralAiReplyWorkflow {
    private static final Logger log = LoggerFactory.getLogger(GeneralAiReplyWorkflow.class);
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final PetContentService content;
    private final ChatMemoryExtractor extractor;
    private final PetMemoryService memories;
    private final HardFactReplyService hardFacts;
    private final StoryExecutionRouter storyRouter;
    private final AppClock clock;
    private final TransactionTemplate transactions;
    private final long pendingTimeoutSeconds;
    private final ChatSafetyService safety;
    private final PetReplyOrchestrator orchestrator;
    private final ChatQuotaService chatQuota;
    private final SharedMemoryService sharedMemories;
    private final RelationshipCoreService relationshipCore;
    private final OpenTopicService openTopics;
    private final AnalyticsEventService analytics;
    private final PetProfileSettingsService profileSettings;
    private final ConversationContextBuilder contextBuilder;
    private final ConversationUnderstandingService understanding;
    private final MemoryWritePolicy memoryWritePolicy;
    private final RelevantMemoryRetriever relevantMemories;
    private final ReferenceResolver referenceResolver = new ReferenceResolver();
    private final ChatDecisionBuilder chatDecisions = new ChatDecisionBuilder();
    private final Environment environment;

    public GeneralAiReplyWorkflow(JdbcTemplate jdbc, ObjectMapper json, PetContentService content,
                                  ChatMemoryExtractor extractor, PetMemoryService memories, AppClock clock,
                                  HardFactReplyService hardFacts, StoryExecutionRouter storyRouter,
                                  PlatformTransactionManager transactionManager,
                                  @org.springframework.beans.factory.annotation.Value("${virtual-pet.ai.pending-timeout-seconds:60}") long pendingTimeoutSeconds,
                                  ChatSafetyService safety, PetReplyOrchestrator orchestrator,
                                  ChatQuotaService chatQuota, SharedMemoryService sharedMemories,
                                  RelationshipCoreService relationshipCore, OpenTopicService openTopics,
                                  AnalyticsEventService analytics, ConversationContextBuilder contextBuilder,
                                  MemoryWritePolicy memoryWritePolicy,
                                  ConversationUnderstandingService understanding,
                                  RelevantMemoryRetriever relevantMemories,
                                  Environment environment) {
        this.jdbc = jdbc; this.json = json; this.content = content; this.extractor = extractor;
        this.memories = memories; this.clock = clock; this.hardFacts = hardFacts;
        this.storyRouter = storyRouter;
        this.transactions = new TransactionTemplate(transactionManager);
        this.pendingTimeoutSeconds = Math.max(1, pendingTimeoutSeconds);
        this.safety = safety;
        this.orchestrator = orchestrator;
        this.chatQuota = chatQuota;
        this.sharedMemories = sharedMemories;
        this.relationshipCore = relationshipCore;
        this.openTopics = openTopics;
        this.analytics = analytics;
        this.contextBuilder = contextBuilder;
        this.memoryWritePolicy = memoryWritePolicy;
        this.understanding = understanding;
        this.relevantMemories = relevantMemories;
        this.environment = environment;
        this.profileSettings = new PetProfileSettingsService(jdbc, understanding);
    }

    public PetReplyView reply(String petNo, PetReplyRequest request) {
        Draft draft = transactions.execute(status -> prepare(petNo, request));
        if (draft.completed() != null) return draft.completed();
        // This call is intentionally outside @Transactional methods in this bean.
        try {
            PetReplyOrchestrator.OrchestrationResult generated = orchestrator.reply(draft.context(),
                new ProviderCallRecorder.ProviderCallRequest(draft.reservation().quotaRequestId(), draft.reservation().pet().userId(),
                    "CHAT", "OPENAI_COMPATIBLE", content.model(), 0));
            return transactions.execute(status -> finalizeReply(draft, generated));
        } catch (RuntimeException failure) {
            transactions.executeWithoutResult(status -> failReservation(draft.reservation()));
            if (failure instanceof ApiException api) throw api;
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "CHAT_PROVIDER_UNAVAILABLE",
                "宠物暂时没有生成可展示的回复，请稍后再试");
        }
    }

    public Draft prepare(String petNo, PetReplyRequest request) {
        PetRow pet = pet(petNo);
        chatQuota.validateMessage(pet.userId(), request.message());
        ZoneId zone = ZoneId.of(pet.timezone());
        LocalDateTime now = clock.now(zone);
        LocalDate day = clock.today(zone);
        String requestId = request.requestId() == null || request.requestId().isBlank() ? null : request.requestId().trim();
        if (requestId != null) {
            PetReplyView existing = existingUserReply(pet, requestId, day, now);
            if (existing != null) return new Draft(null, null, existing);
        }
        long sessionId = session(pet.id());
        String message = request.message().trim();
        long userId;
        try {
            userId = save(sessionId, pet.id(), requestId, ChatRole.USER, message, "NORMAL", null,
                sourceMetadata(request.source()), 0, 0, now);
        } catch (DuplicateKeyException duplicate) {
            PetReplyView existing = existingUserReply(pet, requestId, day, now);
            if (existing != null) return new Draft(null, null, existing);
            throw duplicate;
        }
        analytics.recordAfterCommit(new AnalyticsEventService.AnalyticsEventCommand(AnalyticsEventType.CHAT_REQUEST_ACCEPTED,
            AnalyticsEventService.deterministicId(AnalyticsEventType.CHAT_REQUEST_ACCEPTED, String.valueOf(userId)), pet.userId(), pet.id(),
            requestId, null, null, null, Map.of("message_id", userId, "pet_id", pet.id(), "source", request.source() == null ? "UNKNOWN" : request.source())));
        PendingDecisionView pendingDecision = storyRouter.pendingDecision(pet.id(), pet.species());
        String currentEvent = currentEvent(pet.id(), pendingDecision);
        List<String> recentConversation = recentMessagesBefore(pet.id(), userId);
        ConversationContext conversation = contextBuilder.build(reality(pet, currentEvent, now), message,
            recentConversation, Map.of("gender", pet.gender()),
            relationshipCore == null ? Map.of() : relationshipCore.promptFacts(pet.id()));
        var understood = conversation.understanding();
        boolean explicitOpenTopic = request.openTopicId() != null
            || "OPEN_TOPIC_REPLY".equals(request.source()) || "NOTIFICATION_REPLY".equals(request.source());
        OpenTopicService.PendingUpdate openTopicUpdate = openTopics == null
            || (!explicitOpenTopic && understood.intent() != ChatIntent.RECENT_EXPERIENCE
                && understood.intent() != ChatIntent.MEMORY_COMMAND) ? null
            : openTopics.planUserMessage(pet.id(), userId, message, now,
                request.openTopicId(), explicitOpenTopic).orElse(null);
        SharedMemoryService.ExplicitRequestPlan explicitMemoryPlan = sharedMemories == null
            || understood.actionRequest().actionType()
                != com.virtualaipet.conversation.ConversationModels.ActionType.MEMORY_CREATE
            ? null : sharedMemories.planExplicitRequest(pet.id(), userId, message, now);
        SharedMemoryService.ExplicitRequestResult explicitMemory = explicitMemoryPlan == null || !explicitMemoryPlan.requested()
            ? SharedMemoryService.ExplicitRequestResult.notRequestedResult()
            : explicitMemoryPlan.contextRequired()
                ? new SharedMemoryService.ExplicitRequestResult(true, true, false, "你想让我记下刚才哪件事？")
                : new SharedMemoryService.ExplicitRequestResult(true, false, true, "好，我会把刚才那件事记在我们的共同回忆里。");
        String quotaRequestId = requestId == null ? "USER:" + userId : requestId;
        chatQuota.reserve(pet.userId(), pet.id(), pet.petNo(), day, quotaRequestId);
        boolean profileIntent = switch (understood.intent()) {
            case PET_GENDER_QUERY, PET_GENDER_ASSIGNMENT, PET_GENDER_CONFIRM, PET_GENDER_CANCEL -> true;
            default -> false;
        };
        PetProfileSettingsService.Decision profileDecision = explicitMemory.requested() || !profileIntent ? null
            : profileSettings.plan(pet.id(), pet.gender(), message, userId, now);
        var candidateFact = profileDecision == null ? hardFacts.ground(new HardFactReplyService.Context(pet.userId(), pet.id(), pet.name(), pet.species(), pet.personality(),
            pet.location(), pet.status(), pet.action(), pet.mood(), pet.energy(), now, currentEvent,
            pendingDecision != null), message, userId, now) : java.util.Optional.<GroundedFactResult>empty();
        String reserveId = "AI_REPLY:" + userId;
        // A completed story may answer an explicit pet/event question, but never
        // preempt a clear first-person user-life statement such as a return from
        // hospital or work. Current message subject is determined before routing.
        boolean currentUserStatement = understood.subject()
            == com.virtualaipet.conversation.ConversationModels.ConversationSubject.USER;
        ReferenceResolver.ReferenceResolution reference = resolveReference(pet, request, message);
        boolean referenceClarification = reference.clarificationNeeded();
        Long selectedEventRecordId = selectedEventRecordId(request, reference);
        // One request has one winning route. Explicit/bounded event identity outranks
        // a hard fact for that same request, but it is never copied to later requests.
        var fact = selectedEventRecordId == null
            ? candidateFact : java.util.Optional.<GroundedFactResult>empty();
        var explicitEventFact = selectedEventRecordId == null
            ? java.util.Optional.<com.virtualaipet.story.engine.GenericStoryEngine.FactReply>empty()
            : explicitEventFact(pet.id(), selectedEventRecordId, message);
        var storyFact = referenceClarification ? java.util.Optional.<com.virtualaipet.story.engine.GenericStoryEngine.FactReply>empty()
            : explicitEventFact.isPresent() ? explicitEventFact
            : profileDecision != null || fact.isPresent() || currentUserStatement
                || understood.intent() != ChatIntent.CURRENT_EVENT
            ? java.util.Optional.<com.virtualaipet.story.engine.GenericStoryEngine.FactReply>empty()
            : storyRouter.factReply(pet.id(), message);
        boolean memoryCreated = explicitMemory.recorded();
        ChatIntent detected = explicitMemory.requested() ? ChatIntent.MEMORY_COMMAND
            : profileDecision != null ? profileDecision.intent()
            : selectedEventRecordId != null ? ChatIntent.CURRENT_EVENT
            : fact.map(GroundedFactResult::intent).orElse(understood.intent());
        if (referenceClarification) detected = ChatIntent.MEMORY_COMMAND;
        if (storyFact.isPresent() && detected == ChatIntent.OPEN_COMPANION_CHAT) detected = ChatIntent.CURRENT_EVENT;
        analytics.recordAfterCommit(new AnalyticsEventService.AnalyticsEventCommand(AnalyticsEventType.CHAT_INTENT_DETECTED,
            AnalyticsEventService.deterministicId(AnalyticsEventType.CHAT_INTENT_DETECTED, String.valueOf(userId)),
            pet.userId(), pet.id(), String.valueOf(userId), null, null, null,
            Map.of("intent", detected.name(), "need", conversation.understanding().need().name(),
                "emotion", conversation.understanding().emotion().name(),
                "strategy", conversation.understanding().strategy().name())));
        List<MemoryCandidate> pendingMemoryCandidates = List.of();
        var memoryPersistence = memoryWritePolicy.plan(message, conversation.understanding(),
            request.source(), request.memoryId());
        if (fact.isEmpty() && storyFact.isEmpty()
            && memoryPersistence.shouldPersist() && !"SENSITIVE".equals(memoryPersistence.sensitivity())) {
            pendingMemoryCandidates = extractor.extract(message, zone, now, userId);
            if (!pendingMemoryCandidates.isEmpty()) memoryCreated = true;
        }
        Map<String, String> groundedFacts = new java.util.LinkedHashMap<>();
        List<String> factIds = new java.util.ArrayList<>();
        List<String> unknownFacts = new java.util.ArrayList<>();
        groundedFacts.put("petGender", genderText(pet.gender()));
        groundedFacts.put("userNeed", conversation.understanding().need().name());
        groundedFacts.put("detectedEmotion", conversation.understanding().emotion().name());
        groundedFacts.put("responseStrategy", conversation.understanding().strategy().name());
        groundedFacts.put("conversationFocus", conversation.focus().currentTopic());
        groundedFacts.put("conversationSubject", conversation.focus().subject().name());
        groundedFacts.put("speechAct", conversation.understanding().speechAct().name());
        groundedFacts.put("actionTarget", conversation.understanding().actionTarget().name());
        groundedFacts.put("focusSource", conversation.focus().sourceId());
        groundedFacts.put("topicShift", String.valueOf(conversation.focus().topicShift()));
        if (selectedEventRecordId != null) {
            groundedFacts.put("explicitSourceType", "EVENT");
            groundedFacts.put("explicitSourceId", selectedEventRecordId.toString());
            groundedFacts.put("conversationSubject", "EVENT_NPC");
        }
        if (referenceClarification) {
            groundedFacts.put("confirmedSummary", "你是想问我刚才的经历，还是你之前提到的那件事？");
            groundedFacts.put("referenceResolution", "CLARIFICATION_REQUIRED");
            factIds.add("REFERENCE.AMBIGUOUS");
        } else if (reference.sourceId() != null) {
            groundedFacts.put("referenceSourceType", reference.sourceType().name());
            groundedFacts.put("referenceSourceId", reference.sourceId());
        }
        groundedFacts.put("allowedContextSources", switch (conversation.focus().subject()) {
            case USER -> "CURRENT_USER,USER_MEMORY,CURRENT_PET_REALITY";
            case PET -> "CURRENT_PET_REALITY,PET_EVENT";
            case SHARED -> "CURRENT_USER,CURRENT_PET_REALITY,SHARED_EVENT";
            case EVENT_NPC -> "PET_EVENT,CURRENT_PET_REALITY";
            default -> "CURRENT_USER,CURRENT_PET_REALITY";
        });
        groundedFacts.put("currentTime", now.toString());
        groundedFacts.put("timezone", zone.getId());
        boolean exact = false;
        if (referenceClarification) exact = true;
        if (profileDecision != null) {
            groundedFacts.put("confirmedSummary", profileDecision.reply());
            groundedFacts.put("gender", pet.gender());
            if (profileDecision.suggestedAction() != null) groundedFacts.put("profileSuggestedAction", profileDecision.suggestedAction());
            factIds.add("PET_PROFILE.GENDER");
            exact = true;
        }
        if (explicitMemory.requested()) {
            groundedFacts.put("confirmedSummary", explicitMemory.reply());
            factIds.add(explicitMemory.contextRequired() ? "SHARED_MEMORY.CONTEXT_REQUIRED" : "SHARED_MEMORY.COMPANION");
            exact = true;
        }
        if (fact.isPresent()) {
            groundedFacts.putAll(fact.get().facts()); factIds.addAll(fact.get().factIds());
            unknownFacts.addAll(fact.get().unknownFacts()); exact = fact.get().exactAnswerRequired();
        }
        if (storyFact.isPresent()) {
            groundedFacts.put("confirmedSummary", storyFact.get().content());
            groundedFacts.put("currentEvent", currentEvent);
            factIds.add("STORY_FACT." + storyFact.get().source()); exact = true;
        }
        if (detected == ChatIntent.RELATIONSHIP_AFFECTION || detected == ChatIntent.RELATIONSHIP_REASSURANCE) {
            groundedFacts.put("relationshipStage", relationshipStage(pet.id()));
            factIds.add("PET_RELATIONSHIP.STAGE");
        }
        if (relationshipCore != null) {
            groundedFacts.putAll(relationshipCore.promptFacts(pet.id()));
            factIds.add("PET_RELATIONSHIP.CURRENT_CONTEXT");
        }
        List<String> immutableFacts = new java.util.ArrayList<>();
        immutableFacts.add("petName=" + pet.name()); immutableFacts.add("species=" + pet.species());
        groundedFacts.forEach((key, value) -> immutableFacts.add(key + "=" + value));
        List<String> selectedMemories = new java.util.ArrayList<>(conversation.relevantMemories().stream()
            .map(value -> "[RELEVANT_USER_MEMORY] 记忆#" + value.id() + " [" + value.category() + "/" + value.freshness() + "] " + value.text())
            .toList());
        // A completed pet episode is historical context. It must never be injected
        // into a clear first-person user-life update just because it is recent.
        if (sharedMemories != null && selectedMemories.size() < 4
            && conversation.focus().subject() != com.virtualaipet.conversation.ConversationModels.ConversationSubject.USER) {
            selectedMemories.addAll(sharedMemories.retrieve(pet.id(), message, 4 - selectedMemories.size()).stream()
                .map(value -> "[RECENT_COMPLETED_EVENT] " + value).toList());
        }
        selectedMemories = selectedMemories.stream().filter(java.util.Objects::nonNull)
            .filter(value -> !value.isBlank()).distinct().limit(4).toList();
        GroundedReplyContext grounded = new GroundedReplyContext(message, detected, pet.name(), pet.species(), pet.personality(),
            relationshipStage(pet.id()), pet.location(), pet.action(), pet.mood(), pet.lifeState(), currentEvent,
            groundedFacts, factIds, exact, null, selectedMemories, recentConversation,
            immutableFacts, unknownFacts);
        String fallback = orchestrator.fallback(grounded);
        Map<String, Object> pendingMetadata = new java.util.LinkedHashMap<>();
        pendingMetadata.put("source", "REPLY_ORCHESTRATOR");
        pendingMetadata.put("generationStatus", "PENDING");
        pendingMetadata.put("userMessageId", userId);
        pendingMetadata.put("requestId", requestId == null ? "" : requestId);
        pendingMetadata.put("detectedIntent", detected.name());
        pendingMetadata.put("groundedFactIds", factIds);
        pendingMetadata.put("replyPath", "PENDING");
        pendingMetadata.put("modelInvoked", content.available());
        pendingMetadata.put("provider", "OPENAI_COMPATIBLE");
        pendingMetadata.put("attemptCount", 0);
        pendingMetadata.put("detectedSubject", conversation.focus().subject().name());
        pendingMetadata.put("speechAct", conversation.understanding().speechAct().name());
        pendingMetadata.put("actionTarget", conversation.understanding().actionTarget().name());
        pendingMetadata.put("topicType", diagnosticTopicType(
            conversation.focus().currentTopic(), conversation.focus().subject().name()));
        pendingMetadata.put("previousFocusPresent", !recentConversation.isEmpty());
        pendingMetadata.put("topicShift", conversation.focus().topicShift());
        pendingMetadata.put("selectedMemoryIds", conversation.relevantMemories().stream().map(value -> value.id()).toList());
        pendingMetadata.put("dominantContextSource", "CURRENT_USER_STATEMENT");
        var decisionSubject = selectedEventRecordId == null
            ? conversation.understanding().subject()
            : com.virtualaipet.conversation.ConversationModels.ConversationSubject.EVENT_NPC;
        var decisionTarget = selectedEventRecordId == null
            ? conversation.understanding().actionTarget()
            : com.virtualaipet.conversation.ConversationModels.ActionTarget.EVENT_NPC;
        var semanticDecision = new com.virtualaipet.conversation.ConversationModels.Understanding(
            detected, conversation.understanding().need(), conversation.understanding().emotion(),
            conversation.understanding().strategy(), conversation.understanding().actionRequest(),
            conversation.understanding().clarificationAppropriate(), decisionSubject,
            conversation.understanding().speechAct(), decisionTarget);
        List<String> pendingEffectNames = java.util.stream.Stream.of(
            openTopicUpdate == null ? null : "OPEN_TOPIC",
            explicitMemoryPlan == null || !explicitMemoryPlan.requested() ? null : "EXPLICIT_MEMORY",
            profileDecision == null ? null : "PROFILE",
            pendingMemoryCandidates.isEmpty() ? null : "AUTO_MEMORY")
            .filter(java.util.Objects::nonNull).toList();
        Map<String, String> explicitSource = request.eventRecordId() == null ? Map.of()
            : Map.of("type", "EVENT", "id", request.eventRecordId().toString());
        String hardFactType = fact.map(value -> value.facts().getOrDefault("hardFactType", "NONE"))
            .orElse("NONE");
        String selectedRoute = selectedRoute(referenceClarification, selectedEventRecordId,
            hardFactType, detected);
        var chatDecision = chatDecisions.build(userId, semanticDecision, reference,
            explicitSource, selectedRoute,
            selectedEventRecordId, openTopicUpdate == null ? null : openTopicUpdate.topicId(),
            conversation.relevantMemories().stream().map(value -> value.id()).toList(),
            factIds, pendingEffectNames, exact ? "DETERMINISTIC" : "PROVIDER", hardFactType);
        pendingMetadata.put("chatDecision", chatDecision);
        pendingMetadata.put("decisionTrace", decisionTrace(pet.id(), requestId, request, conversation,
            recentConversation, chatDecision, hardFactType));
        logDecisionTrace(pendingMetadata.get("decisionTrace"));
        try {
            save(sessionId, pet.id(), reserveId, ChatRole.PET, fallback, "NORMAL", null,
                toJson(pendingMetadata), 0, 0, now);
        } catch (DuplicateKeyException ignored) {
            return new Draft(null, null, reservedReply(pet, reserveId, day));
        }
        PendingDomainEffects effects = new PendingDomainEffects(openTopicUpdate, explicitMemoryPlan,
            profileDecision, memoryPersistence, pendingMemoryCandidates);
        return new Draft(new Reservation(pet, userId, reserveId, quotaRequestId, day, now, memoryCreated), grounded, effects, null);
    }

    public PetReplyView finalizeReply(Draft draft, PetReplyOrchestrator.OrchestrationResult orchestration) {
        Reservation reservation = draft.reservation();
        Reserved row = jdbc.query("SELECT id, content, CAST(structured_metadata_json AS CHAR) metadata FROM pet_chat_message WHERE pet_id=? AND request_id=? FOR UPDATE",
            (rs, n) -> new Reserved(rs.getLong("id"), rs.getString("content"), rs.getString("metadata")), reservation.pet().id(), reservation.reserveId()).stream().findFirst().orElseThrow();
        String status = metadata(row.metadata(), "generationStatus", "PENDING");
        if (!"PENDING".equals(status)) return view(row.content(), status, reservation.pet(), reservation.day(),
            reservation.now(), reservation.now());
        GenerationResult result = orchestration.generation();
        boolean success = orchestration.modelSucceeded();
        String finalStatus = success ? "SUCCESS" : "FALLBACK";
        String reply = safeReply(reservation.pet(), reservation.reserveId(), success ? result.content().petSpeech() : row.content());
        Map<String, Object> debug = new java.util.LinkedHashMap<>(orchestration.metadata(
            originalRequestId(reservation.pet().id(), reservation.userMessageId()), "REPLY_ORCHESTRATOR"));
        debug.put("replyRoute", orchestration.replyPath());
        debug.put("replyReason", orchestration.fallbackType() == null ? orchestration.detectedIntent() : orchestration.fallbackType());
        debug.put("providerUsed", orchestration.modelInvoked());
        debug.put("providerName", success ? result.model() : "");
        debug.put("fallbackType", orchestration.fallbackType() == null ? "" : orchestration.fallbackType());
        debug.put("contextVersion", "CONVERSATION_CONTEXT_V1");
        debug.put("selectedMemoryIds", memoryIds(draft.context().relevantMemories()));
        debug.put("detectedNeed", draft.context().groundedFacts().getOrDefault("userNeed", "UNKNOWN"));
        debug.put("detectedEmotion", draft.context().groundedFacts().getOrDefault("detectedEmotion", "UNKNOWN"));
        debug.put("responseStrategy", draft.context().groundedFacts().getOrDefault("responseStrategy", "CASUAL_COMPANION"));
        debug.put("detectedSubject", draft.context().groundedFacts().getOrDefault("conversationSubject", "UNKNOWN"));
        debug.put("speechAct", draft.context().groundedFacts().getOrDefault("speechAct", "UNKNOWN"));
        debug.put("actionTarget", draft.context().groundedFacts().getOrDefault("actionTarget", "UNKNOWN"));
        debug.put("topicType", diagnosticTopicType(
            draft.context().groundedFacts().get("conversationFocus"),
            draft.context().groundedFacts().get("conversationSubject")));
        debug.put("verifierResult", "PASS");
        debug.put("generationStatus", finalStatus); debug.put("userMessageId", reservation.userMessageId());
        debug.put("provider", success ? "OPENAI_COMPATIBLE" : "TEMPLATE");
        debug.put("attemptCount", content.lastAttemptCount()); debug.put("errorCategory", success ? "" : safe(result.failureReason()));
        try {
            var pending = json.readTree(row.metadata() == null ? "{}" : row.metadata());
            if (pending.has("chatDecision")) debug.put("chatDecision", pending.get("chatDecision"));
            if (pending.has("decisionTrace")) debug.put("decisionTrace", pending.get("decisionTrace"));
        } catch (Exception ignored) {
            // Reply correctness does not depend on optional local/dev trace metadata.
        }
        String metadata = toJson(debug);
        jdbc.update("UPDATE pet_chat_message SET content=?, structured_metadata_json=CAST(? AS JSON), model_name=?, input_tokens=?, output_tokens=? WHERE id=?",
            reply, metadata, success ? result.model() : "template", success ? result.usage().inputTokens() : 0,
            success ? result.usage().outputTokens() : 0, row.id());
        boolean memoryCreated = applyDomainEffects(draft.effects(), reservation);
        if (success) recordUsage(reservation, result);
        if (success) relevantMemories.recordUsed(validUsedMemoryIds(draft.context().relevantMemories(),
            result.content().usedMemoryIds()), reservation.now());
        analytics.recordAfterCommit(new AnalyticsEventService.AnalyticsEventCommand(success ? AnalyticsEventType.CHAT_REPLY_SUCCEEDED : AnalyticsEventType.CHAT_REPLY_FAILED,
            AnalyticsEventService.deterministicId(success ? AnalyticsEventType.CHAT_REPLY_SUCCEEDED : AnalyticsEventType.CHAT_REPLY_FAILED,
                String.valueOf(reservation.userMessageId())), reservation.pet().userId(), reservation.pet().id(), reservation.quotaRequestId(), null, null, null,
            success ? Map.of("message_id", reservation.userMessageId(), "pet_id", reservation.pet().id(),
                    "reply_mode", content.available() ? "PROVIDER" : "DETERMINISTIC", "feature", "CHAT", "latency_ms", orchestration.providerLatencyMs())
                : Map.of("message_id", reservation.userMessageId(), "pet_id", reservation.pet().id(), "error_type", safe(result.failureReason()), "feature", "CHAT", "retry_count", content.lastAttemptCount() - 1)));
        if (success && relationshipCore != null) relationshipCore.recordMeaningfulChat(reservation.pet().id(), reservation.now());
        if (environment.acceptsProfiles(Profiles.of("local", "dev"))) {
            log.info("chatDecisionResult requestId={} generationStatus={} replyRoute={} groundedFactIds={}",
                reservation.quotaRequestId(), finalStatus, orchestration.replyPath(),
                draft.context().groundedFactIds());
        }
        var policy = chatQuota.consume(reservation.pet().userId(), reservation.pet().id(),
            reservation.pet().petNo(), reservation.day(), reservation.quotaRequestId(),
            ZoneId.of(reservation.pet().timezone()));
        return new PetReplyView(reply, finalStatus, success ? result.model() : "template",
            policy.dailyRemaining(), reservation.memoryCreated() || memoryCreated,
            reservation.pet().lifeState(), result.content().suggestedAction(),
            offset(reservation.pet(), reservation.now()), offset(reservation.pet(), reservation.now()), policy);
    }

    private void recordUsage(Reservation r, GenerationResult g) {
        jdbc.update("INSERT INTO ai_usage_daily (user_id,pet_id,biz_date,chat_message_count,input_tokens,output_tokens,estimated_cost_micros) VALUES (?,?,?,0,?,?,?) ON DUPLICATE KEY UPDATE input_tokens=input_tokens+VALUES(input_tokens),output_tokens=output_tokens+VALUES(output_tokens),estimated_cost_micros=estimated_cost_micros+VALUES(estimated_cost_micros)",
            r.pet().userId(), r.pet().id(), r.day(), g.usage().inputTokens(), g.usage().outputTokens(), g.usage().estimatedCostMicros());
    }

    private boolean applyDomainEffects(PendingDomainEffects effects, Reservation reservation) {
        if (effects == null) return false;
        if (effects.openTopicUpdate() != null && openTopics != null) {
            openTopics.apply(effects.openTopicUpdate(), reservation.now());
        }
        boolean memoryCreated = false;
        if (effects.explicitMemory() != null && sharedMemories != null) {
            memoryCreated = sharedMemories.applyExplicitRequest(effects.explicitMemory(), reservation.now()).recorded();
        }
        profileSettings.apply(effects.profileDecision(), reservation.now());
        for (MemoryCandidate candidate : effects.memoryCandidates()) {
            if (memories.upsertMemoryCandidate(reservation.pet().id(), candidate).created()) memoryCreated = true;
        }
        return memoryCreated;
    }

    private PetReplyView existingUserReply(PetRow p, String request, LocalDate day, LocalDateTime now) {
        return jdbc.query("SELECT m.id,m.content,CAST(m.structured_metadata_json AS CHAR) metadata,u.created_at user_created_at,m.created_at reply_created_at FROM pet_chat_message u JOIN pet_chat_message m ON m.pet_id=u.pet_id AND m.reply_to_message_id=u.id WHERE u.pet_id=? AND u.request_id=? AND u.role='USER' FOR UPDATE",
            (rs,n) -> new Reserved(rs.getLong("id"),rs.getString("content"),rs.getString("metadata"),
                rs.getTimestamp("user_created_at").toLocalDateTime(),rs.getTimestamp("reply_created_at").toLocalDateTime()), p.id(), request).stream().findFirst().map(row -> {
                String status=metadata(row.metadata(),"generationStatus","PENDING");
                if ("PENDING".equals(status) && Duration.between(row.createdAt(),now).getSeconds() > pendingTimeoutSeconds) {
                    jdbc.update("UPDATE pet_chat_message SET structured_metadata_json=CAST(? AS JSON),model_name='template' WHERE id=?",toJson(Map.of("source","AI_PROVIDER","generationStatus","FALLBACK","fallbackReason","STALE_PENDING","errorCategory","UNKNOWN","completedAt",now.toString())),row.id());
                    chatQuota.release(p.id(), request);
                    status="FALLBACK";
                }
                return view(row.content(),status,p,day,row.userCreatedAt(),row.createdAt());
            }).orElse(null);
    }
    private PetReplyView reservedReply(PetRow p, String reserve, LocalDate day) { return jdbc.query("SELECT content, CAST(structured_metadata_json AS CHAR) metadata,created_at FROM pet_chat_message WHERE pet_id=? AND request_id=?", (rs,n) -> view(rs.getString("content"), metadata(rs.getString("metadata"), "generationStatus", "PENDING"),p,day,null,rs.getTimestamp("created_at").toLocalDateTime()),p.id(),reserve).stream().findFirst().orElse(null); }
    private PetReplyView view(String contentValue,String status,PetRow p,LocalDate day,LocalDateTime userCreatedAt,LocalDateTime replyCreatedAt){var policy=chatQuota.view(p.userId(),p.id(),p.petNo(),day,ZoneId.of(p.timezone()));return new PetReplyView(contentValue,status,"PENDING".equals(status)?"template":content.model(),policy.dailyRemaining(),false,p.lifeState(),"IDLE",offset(p,userCreatedAt),offset(p,replyCreatedAt),policy);}
    private java.time.OffsetDateTime offset(PetRow p,LocalDateTime value){return value==null?null:value.atZone(ZoneId.of(p.timezone())).toOffsetDateTime();}
    private PetRow pet(String no){return jdbc.query("SELECT p.id,p.user_id,p.pet_no,p.species,p.name,p.gender,CAST(s.personality_json AS CHAR) personality,s.mood,s.energy,s.current_location,s.current_action,s.current_status,s.state_expected_end_at,u.timezone FROM pet p JOIN pet_state s ON s.pet_id=p.id JOIN `user` u ON u.id=p.user_id WHERE p.pet_no=? AND p.status=1",(rs,n)->new PetRow(rs.getLong("id"),rs.getLong("user_id"),rs.getString("pet_no"),rs.getString("species"),rs.getString("name"),rs.getString("gender"),rs.getString("personality"),rs.getInt("mood"),rs.getInt("energy"),rs.getString("current_location"),rs.getString("current_action"),rs.getString("current_status"),rs.getTimestamp("state_expected_end_at")==null?null:rs.getTimestamp("state_expected_end_at").toLocalDateTime(),rs.getString("timezone")),no).stream().findFirst().orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"宠物不存在"));}
    private long session(long pet){Long id=jdbc.query("SELECT id FROM pet_chat_session WHERE pet_id=? AND ended_at IS NULL ORDER BY started_at DESC LIMIT 1",(rs,n)->rs.getLong(1),pet).stream().findFirst().orElse(null);if(id!=null)return id;String no="CHAT_"+UUID.randomUUID().toString().replace("-","").substring(0,16).toUpperCase();jdbc.update("INSERT INTO pet_chat_session(pet_id,session_no) VALUES (?,?)",pet,no);return jdbc.queryForObject("SELECT id FROM pet_chat_session WHERE session_no=?",Long.class,no);}
    private long save(long session,long pet,String request,ChatRole role,String value,String type,String model,String metadata,long in,long out,LocalDateTime time){KeyHolder k=new GeneratedKeyHolder();jdbc.update(c->{PreparedStatement s=c.prepareStatement("INSERT INTO pet_chat_message(session_id,pet_id,request_id,reply_to_message_id,role,content,message_type,model_name,structured_metadata_json,input_tokens,output_tokens,created_at) VALUES (?,?,?,?,?,?,?,?,CASE WHEN ? IS NULL THEN NULL ELSE CAST(? AS JSON) END,?,?,?)",Statement.RETURN_GENERATED_KEYS);s.setLong(1,session);s.setLong(2,pet);s.setString(3,request);if(role==ChatRole.PET&&request!=null&&request.startsWith("AI_REPLY:"))s.setLong(4,Long.parseLong(request.substring(9)));else s.setNull(4,java.sql.Types.BIGINT);s.setString(5,role.name());s.setString(6,value);s.setString(7,type);s.setString(8,model);s.setString(9,metadata);s.setString(10,metadata);s.setLong(11,in);s.setLong(12,out);s.setTimestamp(13,Timestamp.valueOf(time));return s;},k);jdbc.update("UPDATE pet_chat_session SET message_count=message_count+1 WHERE id=?",session);return k.getKey().longValue();}
    private List<String> recentMessagesBefore(long p,long currentMessageId){return jdbc.query("SELECT CONCAT(role,': ',content) FROM pet_chat_message WHERE pet_id=? AND id<? ORDER BY id DESC LIMIT 8",(rs,n)->rs.getString(1),p,currentMessageId).reversed();}
    private String diagnosticTopicType(String topic, String subject) {
        return topic != null && topic.matches("[A-Z][A-Z0-9_]{0,63}")
            ? topic : subject == null || subject.isBlank() ? "UNKNOWN" : subject;
    }
    private List<String> relevantMemories(long p,String message){
        List<String> result=new java.util.ArrayList<>();
        if(sharedMemories!=null) result.addAll(sharedMemories.retrieve(p,message,2));
        if(relationshipCore!=null) result.addAll(relationshipCore.context(p,message,Math.max(0,3-result.size())));
        if(openTopics!=null && result.size()<3) result.addAll(openTopics.context(p));
        return result.stream().filter(java.util.Objects::nonNull).filter(value -> !value.isBlank()).distinct().limit(3).toList();
    }
    private RealitySnapshot reality(PetRow pet, String currentEvent, LocalDateTime now) {
        boolean story = "OUTING".equals(pet.status()) || "EXPLORING".equals(pet.status());
        String outing = "NORMAL_OUTING".equals(pet.status()) ? "NORMAL" : story ? "STORY" : "NONE";
        boolean sleeping = "SLEEP".equals(pet.action()) || "RESTING".equals(pet.status());
        boolean careAvailable = !sleeping && !story && !"NORMAL_OUTING".equals(pet.status())
            && !"PREPARING_OUTING".equals(pet.status());
        return new RealitySnapshot(pet.id(), pet.petNo(), pet.name(), pet.species(), pet.personality(),
            pet.location(), pet.action(), pet.mood(), sleeping, outing, pet.expectedEndAt(), currentEvent,
            eventPhaseOrPetStatus(pet.id(), pet.status()), careAvailable, relationshipStage(pet.id()), now, ZoneId.of(pet.timezone()),
            Map.of("location", com.virtualaipet.conversation.ConversationModels.Freshness.REALTIME,
                "behavior", com.virtualaipet.conversation.ConversationModels.Freshness.REALTIME,
                "mood", com.virtualaipet.conversation.ConversationModels.Freshness.REALTIME,
                "activeEvent", com.virtualaipet.conversation.ConversationModels.Freshness.RECENT,
                "relationshipStage", com.virtualaipet.conversation.ConversationModels.Freshness.STABLE));
    }
    private String eventPhaseOrPetStatus(long petId, String petStatus) {
        return jdbc.query("SELECT status FROM pet_event_record WHERE pet_id=? AND status IN ('PENDING','WAITING_USER_CHOICE','EXECUTING') ORDER BY id DESC LIMIT 1",
            (rs, rowNum) -> rs.getString(1), petId).stream().findFirst().orElse(petStatus);
    }
    private List<String> recentMemories(long p){
        return relationshipCore == null ? List.of() : relationshipCore.context(p, "", 3);
    }
    private String relationshipStage(long petId) {
        return relationshipCore == null ? "NEW_COMPANION" : relationshipCore.stage(petId);
    }
    private String genderText(String gender) { return switch (gender == null ? "UNSPECIFIED" : gender) { case "MALE" -> "男孩子"; case "FEMALE" -> "女孩子"; default -> "尚未设定"; }; }
    private String originalRequestId(long petId, long userMessageId) {
        return jdbc.query("SELECT request_id FROM pet_chat_message WHERE pet_id=? AND id=? AND role='USER'",
            (rs,n) -> rs.getString(1), petId, userMessageId).stream().filter(java.util.Objects::nonNull).findFirst().orElse("");
    }
    private String currentEvent(long petId, PendingDecisionView pendingDecision) {
        if (pendingDecision != null) {
            String contentValue = pendingDecision.content() == null || pendingDecision.content().isBlank()
                ? "有一件事正在等待用户建议" : pendingDecision.content();
            return contentValue + "；当前等待用户建议；出发时间尚未确定";
        }
        return jdbc.query("SELECT event_id,status FROM pet_event_record WHERE pet_id=? AND status<>'COMPLETED' ORDER BY created_at DESC,id DESC LIMIT 1",
            (rs,n) -> UiFactText.eventTitle(rs.getString("event_id")) + " · " + UiFactText.eventStage(rs.getString("status")), petId)
            .stream().findFirst().orElse("暂无待处理事件");
    }

    private Long selectedEventRecordId(PetReplyRequest request,
                                       ReferenceResolver.ReferenceResolution reference) {
        if (request.eventRecordId() != null) return request.eventRecordId();
        if (reference.clarificationNeeded() || reference.sourceType() != ReferenceResolver.SourceType.EVENT
            || reference.sourceId() == null) return null;
        try {
            return Long.valueOf(reference.sourceId());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private String selectedRoute(boolean clarification, Long eventRecordId,
                                 String hardFactType, ChatIntent detected) {
        if (clarification) return "REFERENCE_CLARIFICATION";
        if (eventRecordId != null || detected == ChatIntent.CURRENT_EVENT) return "EVENT_FACT";
        if (hardFactType != null && !"NONE".equals(hardFactType)) {
            return hardFactType.startsWith("MEMORY_") ? "MEMORY_QUERY" : "CURRENT_REALITY";
        }
        return switch (detected) {
            case MEMORY_COMMAND -> "MEMORY_QUERY";
            case RECENT_EXPERIENCE -> "OPEN_TOPIC_OR_MEMORY";
            default -> "GENERAL_CONVERSATION";
        };
    }

    private Map<String, Object> decisionTrace(long petId, String requestId, PetReplyRequest request,
                                              ConversationContext conversation,
                                              List<String> recentConversation,
                                              com.virtualaipet.conversation.ConversationModels.ChatDecision decision,
                                              String hardFactType) {
        var semantic = decision.semantic();
        Map<String, Object> trace = new java.util.LinkedHashMap<>();
        trace.put("requestId", requestId == null ? "USER:" + decision.currentMessageId() : requestId);
        trace.put("explicitSourceType", request.eventRecordId() == null ? "NONE" : "EVENT");
        trace.put("explicitSourceId", request.eventRecordId() == null ? "" : request.eventRecordId());
        trace.put("intent", semantic.intent().name());
        trace.put("subject", semantic.subject().name());
        trace.put("speechAct", semantic.speechAct().name());
        trace.put("target", semantic.target().name());
        trace.put("referenceResolution", Map.of(
            "sourceType", decision.referenceResolution().sourceType().name(),
            "sourceId", decision.referenceResolution().sourceId() == null ? "" : decision.referenceResolution().sourceId(),
            "clarificationNeeded", decision.referenceResolution().clarificationNeeded(),
            "confidence", decision.referenceResolution().confidence()));
        trace.put("oldConversationFocus", previousFocus(petId, decision.currentMessageId(),
            recentConversation, conversation.currentTime()));
        trace.put("newConversationFocus", decision.selectedEventRecordId() == null
            ? focusValue(conversation.focus())
            : Map.of("topic", "EVENT_RESULT", "subject", "EVENT_NPC",
                "source", request.eventRecordId() == null ? "RESOLVED_REFERENCE" : "EXPLICIT_SOURCE",
                "topicShift", true));
        trace.put("selectedRoute", decision.selectedRoute());
        trace.put("selectedCapability", decision.selectedCapability().name());
        trace.put("selectedEventRecordId", decision.selectedEventRecordId() == null ? "" : decision.selectedEventRecordId());
        trace.put("selectedOpenTopicId", decision.selectedOpenTopicId() == null ? "" : decision.selectedOpenTopicId());
        trace.put("selectedMemoryIds", decision.selectedMemoryIds());
        trace.put("hardFactType", hardFactType);
        trace.put("responseMode", decision.responseMode());
        trace.put("groundedFactIds", decision.groundedFactIds());
        return trace;
    }

    private Map<String, Object> previousFocus(long petId, long currentMessageId,
                                              List<String> messages, LocalDateTime now) {
        var persisted = jdbc.query("""
            SELECT JSON_UNQUOTE(JSON_EXTRACT(structured_metadata_json,'$.decisionTrace.newConversationFocus.topic')) topic,
                   JSON_UNQUOTE(JSON_EXTRACT(structured_metadata_json,'$.decisionTrace.newConversationFocus.subject')) subject,
                   JSON_UNQUOTE(JSON_EXTRACT(structured_metadata_json,'$.decisionTrace.newConversationFocus.source')) source,
                   JSON_EXTRACT(structured_metadata_json,'$.decisionTrace.newConversationFocus.topicShift') topic_shift
            FROM pet_chat_message
            WHERE pet_id=? AND role='PET' AND id<?
              AND JSON_EXTRACT(structured_metadata_json,'$.decisionTrace.newConversationFocus') IS NOT NULL
            ORDER BY id DESC LIMIT 1
            """, (rs, row) -> Map.<String, Object>of(
                "topic", rs.getString("topic"), "subject", rs.getString("subject"),
                "source", rs.getString("source"), "topicShift", rs.getBoolean("topic_shift")),
            petId, currentMessageId).stream().findFirst();
        if (persisted.isPresent()) return persisted.get();
        for (int index = messages.size() - 1; index >= 0; index--) {
            String entry = messages.get(index);
            if (entry == null || !entry.regionMatches(true, 0, "USER:", 0, 5)) continue;
            String previousMessage = entry.substring(5).trim();
            return focusValue(understanding.focus(messages.subList(0, index), previousMessage, now));
        }
        return Map.of("topic", "", "subject", "UNKNOWN", "source", "NONE", "topicShift", false);
    }

    private Map<String, Object> focusValue(
        com.virtualaipet.conversation.ConversationModels.ConversationFocus focus) {
        return Map.of("topic", focus.currentTopic(), "subject", focus.subject().name(),
            "source", focus.sourceId(), "topicShift", focus.topicShift());
    }

    private void logDecisionTrace(Object trace) {
        if (environment.acceptsProfiles(Profiles.of("local", "dev"))) {
            log.info("chatDecisionTrace={}", toJson(trace));
        }
    }

    private ReferenceResolver.ReferenceResolution resolveReference(PetRow pet, PetReplyRequest request, String message) {
        ReferenceResolver.ExplicitSourceContext explicit = request.eventRecordId() == null ? null
            : new ReferenceResolver.ExplicitSourceContext(ReferenceResolver.SourceType.EVENT,
                request.eventRecordId().toString(),
                com.virtualaipet.conversation.ConversationModels.ConversationSubject.EVENT_NPC);
        List<ReferenceResolver.ReferenceCandidate> candidates = new java.util.ArrayList<>();
        jdbc.query("""
            SELECT id FROM pet_event_record
            WHERE pet_id=? AND status='COMPLETED'
            ORDER BY completed_at DESC,id DESC LIMIT 1
            """, (rs, row) -> rs.getLong(1), pet.id()).stream().findFirst().ifPresent(id ->
            candidates.add(new ReferenceResolver.ReferenceCandidate(ReferenceResolver.SourceType.EVENT,
                id.toString(), com.virtualaipet.conversation.ConversationModels.ConversationSubject.EVENT_NPC, 0.82)));
        jdbc.query("""
            SELECT id FROM pet_memory
            WHERE pet_id=? AND memory_type='OPEN_TOPIC' AND memory_status='ACTIVE'
              AND COALESCE(JSON_UNQUOTE(JSON_EXTRACT(structured_content,'$.status')),'PENDING')
                  IN ('PENDING','FOLLOWED_UP')
            ORDER BY updated_at DESC,id DESC LIMIT 1
            """, (rs, row) -> rs.getLong(1), pet.id()).stream().findFirst().ifPresent(id ->
            candidates.add(new ReferenceResolver.ReferenceCandidate(ReferenceResolver.SourceType.OPEN_TOPIC,
                id.toString(), com.virtualaipet.conversation.ConversationModels.ConversationSubject.USER, 0.8)));
        return referenceResolver.resolve(new ReferenceResolver.ReferenceRequest(
            message, pet.name(), explicit, candidates));
    }
    private java.util.Optional<com.virtualaipet.story.engine.GenericStoryEngine.FactReply> explicitEventFact(
        long petId, long eventRecordId, String question) {
        var fact = jdbc.query("""
            SELECT r.event_id,r.status,r.pet_decision,CAST(r.structured_result_json AS CHAR) result_json,
              (SELECT m.content FROM pet_chat_message m
               WHERE m.pet_id=r.pet_id AND m.related_event_record_id=r.id AND m.role='PET'
                 AND m.message_type='PROACTIVE'
               ORDER BY m.id DESC LIMIT 1) content
            FROM pet_event_record r WHERE r.id=? AND r.pet_id=?
            """, (rs, row) -> {
                String contentValue = rs.getString("content");
                String title = UiFactText.eventTitle(rs.getString("event_id"));
                String summary = questionSpecificEventAnswer(question, rs.getString("pet_decision"),
                    rs.getString("result_json"));
                if (summary == null || summary.isBlank()) summary = contentValue == null || contentValue.isBlank()
                    ? title + "已经" + UiFactText.eventStage(rs.getString("status")) + "。"
                    : contentValue;
                return new com.virtualaipet.story.engine.GenericStoryEngine.FactReply(eventRecordId, summary, "BOUND_EVENT_SOURCE");
            }, eventRecordId, petId).stream().findFirst();
        if (fact.isEmpty()) throw new ApiException(HttpStatus.NOT_FOUND, "指定事件不存在或不属于当前宠物");
        return fact;
    }

    private String questionSpecificEventAnswer(String question, String decision, String resultJson) {
        String text = question == null ? "" : question;
        if (!(text.contains("小翎") || text.contains("小鸟") || text.contains("带回来"))) return null;
        try {
            var root = json.readTree(resultJson == null ? "{}" : resultJson);
            if (text.contains("带回来")) {
                boolean broughtHome = "RESCUE_HOME".equals(decision)
                    || root.path("facts").toString().contains("XIAOLING_BROUGHT_HOME");
                return broughtHome ? "我把小翎带回湖边小屋了，它现在正在安静休息。"
                    : "我没有把小翎带回小屋；它最后确认的位置仍在树林边缘。";
            }
            String status = UiFactText.npcStatus(root.path("npcStatus").asText());
            String location = UiFactText.location(root.path("npcLocation").asText());
            if (status != null && location != null) return "小翎现在" + status + "，位置在" + location + "。";
            if (status != null) return "小翎现在" + status + "。";
            if (location != null) return "小翎最近一次确认的位置在" + location + "。";
        } catch (Exception ignored) {
            // Fall through to the persisted event summary; never invent missing structure.
        }
        return null;
    }
    private String fallback(PetRow p,String state,String currentEvent,boolean awaitingAdvice,String message){
        return ContextualChatFallback.reply(new ContextualChatFallback.Context(p.name(),p.personality(),p.location(),
            p.action(),p.mood(),state,currentEvent,awaitingAdvice,recentMemories(p.id())),message);
    }
    private String metadata(String raw,String key,String def){try{return json.readTree(raw).path(key).asText(def);}catch(Exception e){return def;}}
    private String toJson(Object value){try{return json.writeValueAsString(value);}catch(JsonProcessingException e){throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR,"聊天元数据无法保存");}}
    private String safe(String value){return value==null?"UNKNOWN":value.length()>64?value.substring(0,64):value;}
    private String sourceMetadata(String source){return source==null||source.isBlank()?null:toJson(Map.of("source",source,"messageKind","USER_INPUT"));}
    private boolean claimsWrongIdentity(String reply, PetRow pet) {
        if (reply == null || !reply.contains("我叫")) return false;
        return !reply.contains("我叫" + pet.name()) && !reply.contains("我叫“" + pet.name()) && !reply.contains("我叫「" + pet.name());
    }
    private String safeReply(PetRow pet, String requestId, String reply) {
        var verdict = safety.reviewOutput(pet.userId(), pet.id(), requestId, reply, SafetyDirection.OUTPUT);
        return verdict.canContinue() ? verdict.normalizedText() : "我想换一种更安全的方式和你聊这件事。";
    }
    private void failReservation(Reservation reservation) {
        if (reservation == null) return;
        chatQuota.release(reservation.pet().id(), reservation.quotaRequestId());
        jdbc.update("DELETE FROM pet_chat_message WHERE pet_id=? AND request_id=? AND role='PET'",
            reservation.pet().id(), reservation.reserveId());
        jdbc.update("DELETE FROM pet_chat_message WHERE id=? AND pet_id=? AND role='USER'",
            reservation.userMessageId(), reservation.pet().id());
        analytics.recordAfterCommit(new AnalyticsEventService.AnalyticsEventCommand(AnalyticsEventType.CHAT_REPLY_FAILED,
            AnalyticsEventService.deterministicId(AnalyticsEventType.CHAT_REPLY_FAILED, String.valueOf(reservation.userMessageId())),
            reservation.pet().userId(), reservation.pet().id(), reservation.quotaRequestId(), null, null, null,
            Map.of("message_id", reservation.userMessageId(), "pet_id", reservation.pet().id(), "error_type", "UNHANDLED", "feature", "CHAT", "retry_count", 0)));
    }
    private List<Long> memoryIds(List<String> values) { return values.stream().map(value -> java.util.regex.Pattern.compile("#(\\d+)").matcher(value)).filter(java.util.regex.Matcher::find).map(value -> Long.valueOf(value.group(1))).toList(); }
    private List<Long> validUsedMemoryIds(List<String> values, List<Long> providerIds) {
        if (providerIds == null || providerIds.isEmpty()) return List.of();
        java.util.Set<Long> selected = new java.util.HashSet<>(memoryIds(values));
        return providerIds.stream().filter(java.util.Objects::nonNull).filter(selected::contains).distinct().toList();
    }
    private record PetRow(long id,long userId,String petNo,String species,String name,String gender,String personality,int mood,int energy,String location,String action,String status,LocalDateTime expectedEndAt,String timezone){String lifeState(){return "OUTING".equals(status)||"EXPLORING".equals(status)||"NORMAL_OUTING".equals(status)?"OUTING":"PREPARING_OUTING".equals(status)?"PREPARING_OUTING":"HOME_IDLE";}}
    private record Reservation(PetRow pet,long userMessageId,String reserveId,String quotaRequestId,LocalDate day,LocalDateTime now,boolean memoryCreated){}
    public record PendingDomainEffects(OpenTopicService.PendingUpdate openTopicUpdate,
                                       SharedMemoryService.ExplicitRequestPlan explicitMemory,
                                       PetProfileSettingsService.Decision profileDecision,
                                       com.virtualaipet.conversation.ConversationModels.MemoryPersistenceDecision memoryDecision,
                                       List<MemoryCandidate> memoryCandidates) {}
    public record Draft(Reservation reservation,GroundedReplyContext context,PendingDomainEffects effects,PetReplyView completed){
        Draft(Reservation reservation, GroundedReplyContext context, PetReplyView completed) {
            this(reservation, context, null, completed);
        }
    }
    private record Reserved(long id,String content,String metadata,LocalDateTime userCreatedAt,LocalDateTime createdAt){ Reserved(long id,String content,String metadata){this(id,content,metadata,null,null);} }
}
