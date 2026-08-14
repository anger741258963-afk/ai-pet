package com.virtualaipet.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

public final class ApiModels {
    private ApiModels() {}

    public record DeviceLoginRequest(
        @NotBlank @Size(max = 128) String deviceId,
        @Size(max = 64) String nickname
    ) {}

    public record UserView(String userNo, String nickname, String locale, String timezone, boolean newUser, String accessToken) {
        public UserView(String userNo, String nickname, String locale, String timezone, boolean newUser) {
            this(userNo, nickname, locale, timezone, newUser, null);
        }
    }

    public record AdoptRequest(
        @NotBlank String userNo,
        @NotNull PetTypeEnum petType,
        @NotBlank @Size(max = 32) String name,
        @Pattern(regexp = "CLINGY|INDEPENDENT|GENTLE") String personality
    ) {
        public AdoptRequest(String userNo, PetTypeEnum petType, String name) {
            this(userNo, petType, name, null);
        }
    }

    public record RenamePetRequest(@NotBlank @Size(max = 16) String name) {}

    public record PetView(String petNo, PetTypeEnum petType, String name, String growthStage,
                          String chapterId, int chapterCycle, String personality,
                          LocalDateTime createdAt) {
        public PetView(String petNo, PetTypeEnum petType, String name, String growthStage,
                       String chapterId, int chapterCycle) {
            this(petNo, petType, name, growthStage, chapterId, chapterCycle, null, null);
        }
    }

    public record CurrentPetView(boolean hasPet, String petNo, String petStatus,
                                 boolean onboardingRequired, PetView pet) {}

    public record ProactiveNavigationTargetView(String type, Long eventRecordId, Long diaryId, Long memoryId,
                                                boolean actionable) {
        public ProactiveNavigationTargetView(String type, Long eventRecordId, Long diaryId, boolean actionable) {
            this(type, eventRecordId, diaryId, null, actionable);
        }
    }

    public record ProactiveMessageView(Long messageId, String type, String content,
                                       Long relatedMemoryId, LocalDateTime createdAt,
                                       ProactiveNavigationTargetView navigationTarget,
                                       LocalDateTime eventResultReadAt) {
        public ProactiveMessageView(Long messageId, String type, String content,
                                    Long relatedMemoryId, LocalDateTime createdAt,
                                    ProactiveNavigationTargetView navigationTarget) {
            this(messageId, type, content, relatedMemoryId, createdAt, navigationTarget, null);
        }

        public ProactiveMessageView(Long messageId, String type, String content,
                                    Long relatedMemoryId, LocalDateTime createdAt) {
            this(messageId, type, content, relatedMemoryId, createdAt, null, null);
        }
    }

    public record QuickReplyView(String code, String text) {}

    public record PendingDecisionView(Long eventRecordId, String eventId, String type, String content,
                                      LocalDateTime deadlineAt, List<QuickReplyView> quickReplies,
                                      List<String> consumedQuestionKeys) {
        public PendingDecisionView(Long eventRecordId, String eventId, String type, String content,
                                   LocalDateTime deadlineAt, List<QuickReplyView> quickReplies) {
            this(eventRecordId, eventId, type, content, deadlineAt, quickReplies, List.of());
        }
    }

    public record DisplayStateView(String title, String description, String expectedReturnText) {}
    public record SceneView(String family, String timePeriod, int version) {}
    public record InsightView(long id, String insightType, String sourceType, Long sourceId,
                              String title, String text, String targetType, Long targetId,
                              LocalDateTime occurredAt) {}

    public record StateView(String petNo, String location, String action, String status,
                            int energy, int mood, LocalDateTime stateStartedAt,
                            LocalDateTime stateExpectedEndAt, LocalDateTime nextEventTime,
                            ProactiveMessageView proactiveMessage,
                            PendingDecisionView pendingDecision,
                            DisplayStateView displayState,
                            SceneView scene,
                            InsightView latestInsight) {
        public StateView(String petNo, String location, String action, String status,
                         int energy, int mood, LocalDateTime stateStartedAt,
                         LocalDateTime stateExpectedEndAt, LocalDateTime nextEventTime) {
            this(petNo, location, action, status, energy, mood, stateStartedAt,
                stateExpectedEndAt, nextEventTime, null, null, null, null, null);
        }

        public StateView(String petNo, String location, String action, String status,
                         int energy, int mood, LocalDateTime stateStartedAt,
                         LocalDateTime stateExpectedEndAt, LocalDateTime nextEventTime,
                         ProactiveMessageView proactiveMessage) {
            this(petNo, location, action, status, energy, mood, stateStartedAt,
                stateExpectedEndAt, nextEventTime, proactiveMessage, null, null, null, null);
        }

        public StateView(String petNo, String location, String action, String status,
                         int energy, int mood, LocalDateTime stateStartedAt,
                         LocalDateTime stateExpectedEndAt, LocalDateTime nextEventTime,
                         ProactiveMessageView proactiveMessage, PendingDecisionView pendingDecision,
                         DisplayStateView displayState, SceneView scene) {
            this(petNo, location, action, status, energy, mood, stateStartedAt,
                stateExpectedEndAt, nextEventTime, proactiveMessage, pendingDecision, displayState, scene, null);
        }
    }

    public record EventOption(String optionId, String text, Boolean enabled) {
        public EventOption {
            enabled = enabled == null ? Boolean.TRUE : enabled;
        }

        public EventOption(String optionId, String text) {
            this(optionId, text, true);
        }
    }

    public record EventContextView(String currentStage, String location, String npcName,
                                   String npcStatus, String npcLocation, Integer relationshipDelta,
                                   List<String> newFacts) {}

    public record EventView(Long recordId, String eventId, int dayIndex, String title,
                            String description, String status, List<EventOption> options,
                            String userChoice, String petDecision, String resultText,
                            EventContextView context, boolean actionable,
                            LocalDateTime resultReadAt) {
        public EventView(Long recordId, String eventId, int dayIndex, String title,
                         String description, String status, List<EventOption> options,
                         String userChoice, String petDecision, String resultText) {
            this(recordId, eventId, dayIndex, title, description, status, options,
                userChoice, petDecision, resultText, null, false, null);
        }
    }

    public record ChoiceRequest(@NotBlank String optionId,
                                @Size(max = 128) String requestId) {
        public ChoiceRequest(String optionId) {
            this(optionId, null);
        }
    }

    /** Legacy diary shape is kept for clients built before the daily fact loop. */
    public record DiaryView(LocalDate date, String title, String content, String emotion, boolean read) {}

    public record DiarySummaryView(LocalDate diaryDate, String title, String preview, String generationStatus,
                                   boolean hasPetEvent, boolean hasUserEvent, LocalDateTime createdAt,
                                   boolean read, boolean favorite, Long diaryId, LocalDateTime readAt,
                                   String memoryType, String generationReason) {
        public DiarySummaryView(LocalDate diaryDate, String title, String preview, String generationStatus,
                                boolean hasPetEvent, boolean hasUserEvent, LocalDateTime createdAt,
                                boolean read, boolean favorite, Long diaryId, LocalDateTime readAt) {
            this(diaryDate, title, preview, generationStatus, hasPetEvent, hasUserEvent, createdAt, read, favorite,
                diaryId, readAt, null, null);
        }
        public DiarySummaryView(LocalDate diaryDate, String title, String preview, String generationStatus,
                                boolean hasPetEvent, boolean hasUserEvent) {
            this(diaryDate, title, preview, generationStatus, hasPetEvent, hasUserEvent, null, false, false, null, null, null, null);
        }

        public DiarySummaryView(LocalDate diaryDate, String title, String preview, String generationStatus,
                                boolean hasPetEvent, boolean hasUserEvent, LocalDateTime createdAt,
                                boolean read, boolean favorite) {
            this(diaryDate, title, preview, generationStatus, hasPetEvent, hasUserEvent, createdAt, read, favorite, null, null, null, null);
        }
    }

    public record DiaryEventDetailView(String title, String userAdvice, String petDecision,
                                       String resultText, String location, String npcName,
                                       String npcStatus, String npcLocation, Integer relationshipDelta,
                                       List<String> newFacts, String locationCode, String locationDisplayName) {
        public DiaryEventDetailView(String title, String userAdvice, String petDecision,
                                    String resultText, String location, String npcName,
                                    String npcStatus, String npcLocation, Integer relationshipDelta,
                                    List<String> newFacts) {
            this(title, userAdvice, petDecision, resultText, location, npcName, npcStatus, npcLocation,
                relationshipDelta, newFacts, null, location);
        }
    }

    public record DiaryUserMomentView(String summary, String outcome, String emotion) {}

    public record DiaryDetailView(LocalDate diaryDate, String title, String content, String emotion,
                                  String generationStatus, LocalDateTime createdAt,
                                  List<DiaryEventDetailView> events,
                                  List<DiaryUserMomentView> userMoments,
                                  List<String> sharedMoments, boolean favorite, Long diaryId, LocalDateTime readAt) {
        public DiaryDetailView(LocalDate diaryDate, String title, String content, String emotion,
                               String generationStatus, LocalDateTime createdAt,
                               List<DiaryEventDetailView> events,
                               List<DiaryUserMomentView> userMoments,
                               List<String> sharedMoments) {
            this(diaryDate, title, content, emotion, generationStatus, createdAt,
                events, userMoments, sharedMoments, false, null, null);
        }

        public DiaryDetailView(LocalDate diaryDate, String title, String content, String emotion,
                               String generationStatus, LocalDateTime createdAt) {
            this(diaryDate, title, content, emotion, generationStatus, createdAt,
                List.of(), List.of(), List.of(), false, null, null);
        }

        public DiaryDetailView(LocalDate diaryDate, String title, String content, String emotion,
                               String generationStatus, LocalDateTime createdAt,
                               List<DiaryEventDetailView> events,
                               List<DiaryUserMomentView> userMoments,
                               List<String> sharedMoments, boolean favorite) {
            this(diaryDate, title, content, emotion, generationStatus, createdAt,
                events, userMoments, sharedMoments, favorite, null, null);
        }
    }

    public record DiaryFavoriteView(LocalDate diaryDate, boolean favorite) {}

    public record DiaryListView(List<DiarySummaryView> items, List<DiaryView> diaries) {}

    public record TimelineItemView(String id, String timelineType, String subType, java.time.OffsetDateTime occurredAt,
                                   String title, String summary, String sourceLabel, String targetType,
                                   long targetId, boolean favorite) {}
    public record TimelineView(List<TimelineItemView> items, String nextCursor) {}

    public record ProgressView(String petNo, int completedDays, int currentDay, int totalDays,
                               List<String> completedEventIds) {}

    public record ProfileOverviewView(ProfilePetOverviewView pet, ProfileGrowthOverviewView growth,
                                      ProfileSharedMemoryPreviewView latestSharedMemory,
                                      ProfileRelationshipMemoryPreviewView latestRelationshipMemory,
                                      List<ProfileMilestoneView> milestones,
                                      List<PetPreferenceView> preferences) {
        public ProfileOverviewView(ProfilePetOverviewView pet, ProfileGrowthOverviewView growth,
                                   ProfileSharedMemoryPreviewView latestSharedMemory,
                                   ProfileRelationshipMemoryPreviewView latestRelationshipMemory,
                                   List<ProfileMilestoneView> milestones) {
            this(pet, growth, latestSharedMemory, latestRelationshipMemory, milestones, List.of());
        }
    }
    public record PetPreferenceView(Long id, String level, String text) {}
    public record ProfilePetOverviewView(String petNo, String name, String personalityCode,
                                         String personalityDisplayName, String personalityDescription,
                                         int companionDays, String relationshipStageCode,
                                         String relationshipStageDisplayName, String relationshipStageDescription) {}
    public record ProfileGrowthOverviewView(Integer sharedMemoryCount, Integer confirmedMemoryCount,
                                            Integer completedExperienceCount) {}
    public record ProfileSharedMemoryPreviewView(long memoryId, String title, String summary, String displaySummary,
                                                 java.time.OffsetDateTime occurredAt) {}
    public record ProfileRelationshipMemoryPreviewView(String group, String content) {}
    public record ProfileMilestoneView(String milestoneId, String title, java.time.OffsetDateTime occurredAt,
                                       Long relatedMemoryId, Long relatedEventRecordId) {}

    /** User-facing relationship memories deliberately hide confidence, sources and internal keys. */
    public record RelationshipMemoryView(long memoryId, String group, String content, String status,
                                         boolean confirmed, boolean important, LocalDateTime createdAt,
                                         LocalDateTime updatedAt, int version) {}
    public record RelationshipMemoryListView(List<RelationshipMemoryView> items) {}
    public record RelationshipMemoryPatchRequest(@NotBlank @Size(max = 240) String content, Integer version) {}
    public record RelationshipMemoryImportantRequest(boolean important) {}
    public record TouchRequest(@NotBlank @Size(max = 128) String requestId,
                               @NotBlank @Pattern(regexp = "HEAD|CHEEK") String region,
                               @NotBlank @Pattern(regexp = "TAP|LONG_PRESS|STROKE") String gesture,
                               Integer durationMs) {}
    public record TouchReactionView(boolean accepted, String reactionCode, String reactionText,
                                    String animationState, int relationshipFeedback, String region) {}
    public record TouchRegionView(String region, int effectiveAffinity, int interactionCount, String habitStage) {}
    public record TouchProfileView(List<TouchRegionView> regions) {}
    public record CareActionRequest(@NotBlank @Size(max = 128) String requestId,
                                    @NotBlank @Pattern(regexp = "FEED|TOUCH_HEAD|TOUCH_CHEEK|PLAY|KEEP_COMPANY") String actionType) {}
    public record CareStateView(String currentNeed,List<String> availableActions,List<String> recommendedActions,
                                LocalDateTime nextRefreshAt,boolean careAvailable,String unavailableReason,
                                OffsetDateTime expectedReturnAt,String returnTimeStatus) {}
    /** Stable care semantics; clients map these values to local feedback. */
    public record CareActionView(String actionType,String resultCode,String reactionCode,String repeatStage,String responseText,String needBefore,String needAfter,String emotionAfter,boolean effective,LocalDateTime cooldownUntil) {}

    public record ChoiceResult(EventView event, StateView state, DiaryView diary,
                               List<String> memories, List<String> rewards) {}

    public record AdvanceRequest(Integer minutes) {}

    public record HealthView(String status, String service, LocalDateTime time) {}

    public record PetReplyRequest(@NotBlank String message,
                                  @Size(max = 128) String requestId,
                                  @com.fasterxml.jackson.annotation.JsonAlias({"source", "sourceType"})
                                  @Pattern(regexp = "ONBOARDING_FIRST_CHAT|PROFILE_GENDER_CONFIRM|PROFILE_GENDER_CANCEL|GENERAL_CHAT|EVENT_ADVICE|EVENT_QUICK_QUESTION|HOME_QUICK_QUESTION|CHAT_QUICK_QUESTION|NOTIFICATION_REPLY|OPEN_TOPIC_REPLY|MEMORY_ACTION|SHARED_MEMORY_REQUEST") String source,
                                  Long eventRecordId, Long notificationId, Long openTopicId, Long memoryId,
                                  @Size(max = 64) String optionCode) {
        public PetReplyRequest(String message, String requestId) {
            this(message, requestId, null, null, null, null, null, null);
        }

        public PetReplyRequest(String message, String requestId, String source) {
            this(message, requestId, source, null, null, null, null, null);
        }
    }

    public record ChatPolicyView(String planCode, int maxMessageCodePoints, int dailyLimit,
                                 int dailyUsed, int dailyRemaining, OffsetDateTime resetAt,
                                 boolean canSend, int maxHistoryMessages, int maxOutputCodePoints) {}

    public record PetReplyView(String reply, String generationStatus, String model,
                               int remainingReplies, boolean memoryCreated,
                               String lifeState, String suggestedAction,
                               OffsetDateTime userCreatedAt, OffsetDateTime replyCreatedAt,
                               String safetyDecision, String safetyMessage,
                               String safetyReasonCode, String safetyFeedbackToken,
                               ChatPolicyView chatPolicy, String safetyAuditId,
                               String requestId, String safetyCategory,
                               OffsetDateTime safetyCreatedAt) {
        public PetReplyView(String reply, String generationStatus, String model,
                            int remainingReplies, boolean memoryCreated,
                            String lifeState, String suggestedAction) {
            this(reply, generationStatus, model, remainingReplies, memoryCreated,
                lifeState, suggestedAction, null, null, null, null, null, null,
                null, null, null, null, null);
        }

        public PetReplyView(String reply, String generationStatus, String model,
                            int remainingReplies, boolean memoryCreated,
                            String lifeState, String suggestedAction, ChatPolicyView chatPolicy) {
            this(reply, generationStatus, model, remainingReplies, memoryCreated,
                lifeState, suggestedAction, null, null, null, null, null, null,
                chatPolicy, null, null, null, null);
        }

        public PetReplyView(String reply, String generationStatus, String model,
                            int remainingReplies, boolean memoryCreated,
                            String lifeState, String suggestedAction,
                            OffsetDateTime userCreatedAt, OffsetDateTime replyCreatedAt) {
            this(reply, generationStatus, model, remainingReplies, memoryCreated, lifeState,
                suggestedAction, userCreatedAt, replyCreatedAt, null, null, null, null,
                null, null, null, null, null);
        }

        public PetReplyView(String reply, String generationStatus, String model,
                            int remainingReplies, boolean memoryCreated,
                            String lifeState, String suggestedAction,
                            OffsetDateTime userCreatedAt, OffsetDateTime replyCreatedAt,
                            ChatPolicyView chatPolicy) {
            this(reply, generationStatus, model, remainingReplies, memoryCreated, lifeState,
                suggestedAction, userCreatedAt, replyCreatedAt, null, null, null, null,
                chatPolicy, null, null, null, null);
        }

        public PetReplyView(String reply, String generationStatus, String model,
                            int remainingReplies, boolean memoryCreated,
                            String lifeState, String suggestedAction,
                            OffsetDateTime userCreatedAt, OffsetDateTime replyCreatedAt,
                            String safetyDecision, String safetyMessage,
                            String safetyReasonCode, String safetyFeedbackToken) {
            this(reply, generationStatus, model, remainingReplies, memoryCreated, lifeState,
                suggestedAction, userCreatedAt, replyCreatedAt, safetyDecision, safetyMessage,
                safetyReasonCode, safetyFeedbackToken, null, safetyFeedbackToken, null, null, null);
        }
    }

    public record SafetyFeedbackRequest(
        @NotBlank @Size(max = 64) String safetyAuditId,
        @Size(max = 128) String requestId,
        @Pattern(regexp = "FALSE_POSITIVE") String feedbackType,
        @Pattern(regexp = "CHAT|ONBOARDING|HOME_QUICK_CHAT") String source,
        @Size(max = 256) String userComment
    ) {}
    public record SafetyFeedbackView(boolean success, String feedbackId) {}

    public record ChatMessageView(Long messageId, String requestId, String role, String content,
                                  String messageType, OffsetDateTime createdAt,
                                  ProactiveNavigationTargetView navigationTarget,
                                  String insightType, String sourceType, Long sourceId) {
        public ChatMessageView(Long messageId, String requestId, String role, String content,
                               String messageType, OffsetDateTime createdAt) {
            this(messageId, requestId, role, content, messageType, createdAt, null, null, null, null);
        }

        public ChatMessageView(Long messageId, String requestId, String role, String content,
                               String messageType, OffsetDateTime createdAt,
                               ProactiveNavigationTargetView navigationTarget) {
            this(messageId, requestId, role, content, messageType, createdAt,
                navigationTarget, null, null, null);
        }
    }

    public record ChatHistoryView(String petNo, String lifeState, List<ChatMessageView> messages) {}

    public record AiStatusView(boolean enabled, String provider, String model,
                               int dailyReplyLimit, String mode, boolean available,
                               boolean templateFallbackEnabled, String lastErrorCategory) {
        public AiStatusView(boolean enabled, String provider, String model, int dailyReplyLimit) {
            this(enabled, provider, model, dailyReplyLimit, enabled ? "PROVIDER" : "TEMPLATE",
                enabled, true, null);
        }
    }

    public record AiUsageView(String petNo, int requestCount, long inputTokens,
                              long outputTokens, long estimatedCostMicros) {}

    public record EventDefinition(String eventId, int dayIndex, String title, String description,
                                  String location, List<EventOption> options,
                                  Map<String, EventOutcome> outcomes) {}

    public record EventOutcome(String decision, String result, String action, String status,
                               int energyDelta, int moodDelta, String memory, String reward,
                               String diaryTitle, String diaryContent, String emotion) {}
}
