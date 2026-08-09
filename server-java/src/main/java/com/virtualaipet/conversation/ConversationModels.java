package com.virtualaipet.conversation;

import com.virtualaipet.chat.ChatIntent;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

/** Typed contracts shared by understanding, capability, retrieval and verification. */
public final class ConversationModels {
    private ConversationModels() {}

    public enum UserNeed {
        FACT_QUESTION, EMOTIONAL_SUPPORT, VENTING, ADVICE, BRAINSTORM, COMPANIONSHIP,
        ACTION_REQUEST, MEMORY_COMMAND, PET_WORLD_QUERY, EVENT_DECISION,
        META_CAPABILITY_QUERY, CASUAL_CHAT, UNKNOWN
    }

    public enum EmotionSignal { POSITIVE, LOW, ANXIOUS, FRUSTRATED, EXCITED, LONELY, NEUTRAL, UNKNOWN }

    /** The entity the user is currently talking about. Explicit pronouns win over history. */
    public enum ConversationSubject { USER, PET, SHARED, EVENT_NPC, UNKNOWN }

    /** What the utterance does, independent of its punctuation or candidate intent. */
    public enum SpeechAct { STATEMENT, QUESTION, COMMAND, REQUEST, CONFIRMATION, CORRECTION, REJECTION, UNKNOWN }

    /** The world entity a requested action is directed at. */
    public enum ActionTarget { USER, PET, ACTIVE_EVENT, EVENT_NPC, EXTERNAL_PERSON, UNKNOWN }

    public enum ResponseStrategy {
        ANSWER_FACT, EXECUTE_ACTION, CLARIFY, EMPATHIZE, LISTEN, ADVISE, CELEBRATE,
        FOLLOW_UP_MEMORY, CONTINUE_EVENT, STATE_LIMITATION, CASUAL_COMPANION
    }

    public enum ActionType {
        NONE, PET_RECALL, MEMORY_CREATE, MEMORY_FORGET, MEMORY_UPDATE,
        CARE_FEED, CARE_TOUCH, CARE_PLAY, EVENT_SUGGEST, NORMAL_OUTING_START, PET_RENAME,
        GET_CURRENT_LOCATION, GET_CURRENT_STATE, GET_EVENT_STATUS,
        REMINDER_CREATE, PHONE_CALL, CAMERA_VIEW, DEVICE_CONTROL, PURCHASE, INTERNET_SEARCH
    }

    public enum ActionStatus { SUCCESS, REJECTED, UNSUPPORTED, MISSING_INFORMATION, CONFLICT, FAILED }

    public enum CapabilityType { SUPPORTED_ACTION, SUPPORTED_INFORMATION, UNSUPPORTED_CAPABILITY, STATE_BLOCKED }

    public enum Freshness { REALTIME, RECENT, HISTORICAL, STABLE }

    public enum MemoryCategory {
        USER_FACT, USER_PREFERENCE, USER_PLAN, USER_GOAL, USER_EMOTION_CONTEXT,
        INTERACTION_PREFERENCE, SHARED_EPISODE, IMPORTANT_RELATIONSHIP_FACT,
        NEGATIVE_PREFERENCE, USER_BOUNDARY
    }

    public enum MemoryWriteDecision {
        IGNORE, SHORT_TERM, CANDIDATE_LONG_TERM, EXPLICIT_MEMORY, EXPLICIT_FORGET, EXPLICIT_UPDATE
    }

    public record MemoryPersistenceDecision(
        MemoryWriteDecision decision,
        ConversationSubject subject,
        SpeechAct speechAct,
        String memoryType,
        String sensitivity,
        String source,
        double confidence,
        String transactionPhase,
        Long targetId
    ) {
        public boolean shouldPersist() {
            return decision != MemoryWriteDecision.IGNORE
                && decision != MemoryWriteDecision.EXPLICIT_FORGET
                && decision != MemoryWriteDecision.EXPLICIT_UPDATE;
        }
    }

    public record RealitySnapshot(
        long petId, String petNo, String petName, String species, String personality,
        String location, String behavior, int mood, boolean sleeping, String outingType,
        LocalDateTime expectedReturnAt, String activeEvent, String eventPhase,
        boolean careAvailable, String relationshipStage, LocalDateTime currentTime, ZoneId timezone,
        Map<String, Freshness> factFreshness
    ) {
        public RealitySnapshot {
            factFreshness = factFreshness == null ? Map.of() : Map.copyOf(factFreshness);
        }
    }

    public record ActionRequest(ActionType actionType, Map<String, String> parameters,
                                double confidence, String sourceMessage) {
        public ActionRequest {
            parameters = parameters == null ? Map.of() : Map.copyOf(parameters);
        }
        public static ActionRequest none(String source) {
            return new ActionRequest(ActionType.NONE, Map.of(), 1, source);
        }
    }

    public record Capability(String name, String description, CapabilityType type,
                             List<String> requiredPreconditions, boolean sideEffect,
                             String executorName, String resultType) {
        public Capability {
            requiredPreconditions = requiredPreconditions == null ? List.of() : List.copyOf(requiredPreconditions);
        }
    }

    public record CapabilityDecision(Capability capability, boolean canExecute,
                                     ActionStatus status, String reasonCode) {}

    public record ActionResult(ActionType actionType, ActionStatus status, String reasonCode,
                               Map<String, String> factsAfterAction, String userSafeMessageHint) {
        public ActionResult {
            factsAfterAction = factsAfterAction == null ? Map.of() : Map.copyOf(factsAfterAction);
        }
        public boolean success() { return status == ActionStatus.SUCCESS; }
    }

    public record RetrievedMemory(long id, MemoryCategory category, String text, String sourceType,
                                  Freshness freshness, double score, LocalDateTime updatedAt) {}

    public record ConversationFocus(String currentTopic, String referencedEntity,
                                    String unresolvedQuestion, ActionType currentAction,
                                    ConversationSubject subject, String sourceId,
                                    LocalDateTime updatedAt, double confidence, boolean topicShift) {}

    public record Understanding(ChatIntent intent, UserNeed need, EmotionSignal emotion,
                                ResponseStrategy strategy, ActionRequest actionRequest,
                                boolean clarificationAppropriate, ConversationSubject subject,
                                SpeechAct speechAct, ActionTarget actionTarget) {}

    public record ConversationContext(
        LocalDateTime currentTime, ZoneId timezone, RealitySnapshot petReality,
        Map<String, String> userContext, Map<String, String> relationshipContext,
        String currentMessage, List<String> previousMessages, List<RetrievedMemory> relevantMemories,
        ConversationFocus focus, List<Capability> availableCapabilities, Understanding understanding
    ) {
        public ConversationContext {
            userContext = userContext == null ? Map.of() : Map.copyOf(userContext);
            relationshipContext = relationshipContext == null ? Map.of() : Map.copyOf(relationshipContext);
            currentMessage = currentMessage == null ? "" : currentMessage;
            previousMessages = previousMessages == null ? List.of() : List.copyOf(previousMessages);
            relevantMemories = relevantMemories == null ? List.of() : List.copyOf(relevantMemories);
            availableCapabilities = availableCapabilities == null ? List.of() : List.copyOf(availableCapabilities);
        }
    }

    /** Immutable routing envelope passed from semantic selection to executors. */
    public record ChatDecision(
        long currentMessageId,
        SemanticDecision semantic,
        ReferenceResolver.ReferenceResolution referenceResolution,
        Map<String, String> explicitSourceContext,
        String selectedRoute,
        ActionType selectedCapability,
        Long selectedEventRecordId,
        Long selectedOpenTopicId,
        List<Long> selectedMemoryIds,
        String hardFactType,
        String sideEffectDecision,
        List<String> groundedFactIds,
        List<String> pendingDomainEffects,
        String responseMode
    ) {
        public ChatDecision {
            explicitSourceContext = explicitSourceContext == null ? Map.of() : Map.copyOf(explicitSourceContext);
            selectedMemoryIds = selectedMemoryIds == null ? List.of() : List.copyOf(selectedMemoryIds);
            hardFactType = hardFactType == null ? "NONE" : hardFactType;
            groundedFactIds = groundedFactIds == null ? List.of() : List.copyOf(groundedFactIds);
            pendingDomainEffects = pendingDomainEffects == null ? List.of() : List.copyOf(pendingDomainEffects);
        }
    }

    public record SemanticDecision(ChatIntent intent, ConversationSubject subject,
                                   SpeechAct speechAct, ActionTarget target,
                                   double confidence) {}

    public record VerificationResult(boolean accepted, String reasonCode, String safeFallback) {
        public static VerificationResult pass() { return new VerificationResult(true, "PASS", null); }
        public static VerificationResult fail(String code, String fallback) {
            return new VerificationResult(false, code, fallback);
        }
    }
}
