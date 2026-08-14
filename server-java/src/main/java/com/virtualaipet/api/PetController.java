package com.virtualaipet.api;

import static com.virtualaipet.api.ApiModels.*;

import com.virtualaipet.service.PetService;
import com.virtualaipet.diary.DailyDiaryService;
import com.virtualaipet.diary.DiaryFavoriteService;
import com.virtualaipet.memory.SharedMemoryService;
import com.virtualaipet.profile.ProfileOverviewService;
import com.virtualaipet.relationship.RelationshipCoreService;
import com.virtualaipet.relationship.PetPreferenceInsightService;
import com.virtualaipet.care.PetCareService;
import com.virtualaipet.timeline.PetTimelineService;
import com.virtualaipet.auth.AuthInterceptor;
import com.virtualaipet.auth.CurrentUserContext;
import com.virtualaipet.auth.OwnedPetResolver;
import com.virtualaipet.safety.ChatAbuseGuard;
import com.virtualaipet.safety.SafetyFeedbackService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.util.List;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.beans.factory.annotation.Autowired;

@RestController
@RequestMapping("/api")
public class PetController {
    private final PetService service;
    private final DailyDiaryService diaries;
    private final DiaryFavoriteService favorites;
    private final OwnedPetResolver ownership;
    private final ChatAbuseGuard abuseGuard;
    private final SafetyFeedbackService safetyFeedback;
    private final SharedMemoryService sharedMemories;
    private final ProfileOverviewService profileOverview;
    private final RelationshipCoreService relationshipCore;
    private final PetCareService care;
    private final PetTimelineService timeline;
    private final PetPreferenceInsightService preferenceInsights;

    public PetController(PetService service, DailyDiaryService diaries, DiaryFavoriteService favorites,
                         OwnedPetResolver ownership, ChatAbuseGuard abuseGuard, SafetyFeedbackService safetyFeedback) {
        this(service, diaries, favorites, ownership, abuseGuard, safetyFeedback, null, null, null, null, null, null);
    }

    public PetController(PetService service, DailyDiaryService diaries, DiaryFavoriteService favorites,
                         OwnedPetResolver ownership, ChatAbuseGuard abuseGuard, SafetyFeedbackService safetyFeedback,
                         SharedMemoryService sharedMemories) {
        this(service, diaries, favorites, ownership, abuseGuard, safetyFeedback, sharedMemories, null, null, null, null, null);
    }

    public PetController(PetService service, DailyDiaryService diaries, DiaryFavoriteService favorites,
                         OwnedPetResolver ownership, ChatAbuseGuard abuseGuard, SafetyFeedbackService safetyFeedback,
                         SharedMemoryService sharedMemories, ProfileOverviewService profileOverview,
                         RelationshipCoreService relationshipCore, PetCareService care, PetTimelineService timeline) {
        this(service, diaries, favorites, ownership, abuseGuard, safetyFeedback, sharedMemories, profileOverview,
            relationshipCore, care, timeline, null);
    }

    @Autowired
    public PetController(PetService service, DailyDiaryService diaries, DiaryFavoriteService favorites,
                         OwnedPetResolver ownership, ChatAbuseGuard abuseGuard, SafetyFeedbackService safetyFeedback,
                         SharedMemoryService sharedMemories, ProfileOverviewService profileOverview,
                         RelationshipCoreService relationshipCore, PetCareService care, PetTimelineService timeline,
                         PetPreferenceInsightService preferenceInsights) {
        this.service = service;
        this.diaries = diaries;
        this.favorites = favorites;
        this.ownership = ownership;
        this.abuseGuard = abuseGuard;
        this.safetyFeedback = safetyFeedback;
        this.sharedMemories = sharedMemories;
        this.profileOverview = profileOverview;
        this.relationshipCore = relationshipCore;
        this.care = care;
        this.timeline = timeline;
        this.preferenceInsights = preferenceInsights;
    }

    @GetMapping("/pets/{petNo}/care-state") public CareStateView careState(@org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,@PathVariable String petNo){ ownership.require(user.userId(),petNo); var s=care.state(petNo); return new CareStateView(s.currentNeed(),s.availableActions(),s.recommendedActions(),s.nextRefreshAt(),s.careAvailable(),s.unavailableReason(),s.expectedReturnAt(),s.returnTimeStatus()); }
    @PostMapping("/pets/{petNo}/care-actions") public CareActionView careAction(@org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,@PathVariable String petNo,@Valid @RequestBody CareActionRequest request){ ownership.require(user.userId(),petNo); var r=care.act(petNo,request.requestId(),request.actionType()); return new CareActionView(r.actionType(),r.resultCode(),r.reactionCode(),r.repeatStage(),r.responseText(),r.needBefore(),r.needAfter(),r.emotionAfter(),r.effective(),r.cooldownUntil()); }

    @GetMapping("/health")
    public HealthView health() {
        return new HealthView("UP", "virtual-ai-pet-server", LocalDateTime.now());
    }

    @GetMapping("/ai/status")
    public AiStatusView aiStatus() {
        return service.aiStatus();
    }

    @PostMapping("/auth/device")
    public UserView login(@Valid @RequestBody DeviceLoginRequest request) {
        return service.login(request);
    }

    @PostMapping("/pets/adopt")
    public PetView adopt(@org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,
                         @Valid @RequestBody AdoptRequest request) {
        ownership.requireUserNo(user.userId(), request.userNo());
        return service.adopt(request);
    }

    @GetMapping("/pets/{petNo}")
    public PetView pet(@org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user, @PathVariable String petNo) {
        ownership.require(user.userId(), petNo);
        return service.pet(petNo);
    }

    @GetMapping("/users/me/pet")
    public CurrentPetView currentPet(
        @org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user
    ) {
        return service.currentPet(user.userId());
    }

    @GetMapping("/pets/{petNo}/chat-policy")
    public ChatPolicyView chatPolicy(
        @org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,
        @PathVariable String petNo
    ) {
        ownership.require(user.userId(), petNo);
        return service.chatPolicy(petNo);
    }

    @PatchMapping("/pets/{petNo}")
    public PetView renamePet(
        @org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,
        @PathVariable String petNo,
        @Valid @RequestBody RenamePetRequest request
    ) {
        ownership.require(user.userId(), petNo);
        return service.renamePet(petNo, request.name());
    }

    @GetMapping("/pets/{petNo}/state")
    public StateView state(@org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user, @PathVariable String petNo) {
        ownership.require(user.userId(), petNo);
        var state = service.state(petNo);
        var insight = requirePreferenceInsights().latestUnseen(petNo);
        return new StateView(state.petNo(), state.location(), state.action(), state.status(), state.energy(), state.mood(),
            state.stateStartedAt(), state.stateExpectedEndAt(), state.nextEventTime(), state.proactiveMessage(),
            state.pendingDecision(), state.displayState(), state.scene(), insight == null ? null : new InsightView(
                insight.id(), insight.insightType(), insight.sourceType(), insight.sourceId(), insight.title(),
                insight.text(), insight.targetType(), insight.targetId(), insight.occurredAt()));
    }

    @PostMapping("/pets/{petNo}/insights/{insightId}/seen")
    public InsightView markInsightSeen(
        @org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,
        @PathVariable String petNo, @PathVariable long insightId
    ) {
        ownership.require(user.userId(), petNo);
        var insight = requirePreferenceInsights().markSeen(petNo, insightId);
        return new InsightView(insight.id(), insight.insightType(), insight.sourceType(), insight.sourceId(),
            insight.title(), insight.text(), insight.targetType(), insight.targetId(), insight.occurredAt());
    }

    @GetMapping("/pets/{petNo}/events/today")
    public EventView todayEvent(@org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user, @PathVariable String petNo) {
        ownership.require(user.userId(), petNo);
        return service.todayEvent(petNo);
    }

    @GetMapping("/pets/{petNo}/events/{recordId}")
    public EventView event(@org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,
                           @PathVariable String petNo, @PathVariable long recordId) {
        ownership.require(user.userId(), petNo);
        return service.event(petNo, recordId);
    }

    @PostMapping("/pets/{petNo}/events/{recordId}/read")
    public EventView markEventResultRead(@org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,
                                         @PathVariable String petNo, @PathVariable long recordId) {
        ownership.require(user.userId(), petNo);
        return service.markEventResultRead(petNo, recordId);
    }

    @PostMapping("/pets/{petNo}/events/{recordId}/choice")
    public ChoiceResult choose(@org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user, @PathVariable String petNo, @PathVariable long recordId,
                               @Valid @RequestBody ChoiceRequest request) {
        ownership.require(user.userId(), petNo); return service.choose(petNo, recordId, request);
    }

    @PostMapping("/pets/{petNo}/advance")
    public StateView advance(@org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user, @PathVariable String petNo, @RequestBody(required = false) AdvanceRequest request) {
        ownership.require(user.userId(), petNo);
        return service.advance(petNo, request == null ? new AdvanceRequest(10) : request);
    }

    @PostMapping("/pets/{petNo}/outing")
    public StateView startNormalOuting(@org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,
                                       @PathVariable String petNo) {
        ownership.require(user.userId(), petNo);
        return service.startNormalOuting(petNo);
    }

    @PostMapping("/pets/{petNo}/outing/recall")
    public StateView recallNormalOuting(@org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,
                                        @PathVariable String petNo) {
        ownership.require(user.userId(), petNo);
        return service.recallNormalOuting(petNo);
    }

    @GetMapping("/pets/{petNo}/progress")
    public ProgressView progress(@org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user, @PathVariable String petNo) {
        ownership.require(user.userId(), petNo);
        return service.progress(petNo);
    }

    @GetMapping("/pets/{petNo}/profile-overview")
    public ProfileOverviewView profileOverview(@org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,
                                               @PathVariable String petNo) {
        ownership.require(user.userId(), petNo);
        var value = requireProfileOverview().overview(petNo);
        var pet = value.pet();
        var growth = value.growth();
        return new ProfileOverviewView(new ProfilePetOverviewView(pet.petNo(), pet.name(), pet.personalityCode(),
            pet.personalityDisplayName(), pet.personalityDescription(), pet.companionDays(), pet.relationshipStageCode(),
            pet.relationshipStageDisplayName(), pet.relationshipStageDescription()),
            new ProfileGrowthOverviewView(growth.sharedMemoryCount(), growth.confirmedMemoryCount(), growth.completedExperienceCount()),
            value.latestSharedMemory() == null ? null : new ProfileSharedMemoryPreviewView(
                value.latestSharedMemory().memoryId(), value.latestSharedMemory().title(),
                value.latestSharedMemory().summary(), value.latestSharedMemory().displaySummary(),
                value.latestSharedMemory().occurredAt()),
            value.latestRelationshipMemory() == null ? null : new ProfileRelationshipMemoryPreviewView(
                value.latestRelationshipMemory().group(), value.latestRelationshipMemory().content()),
            value.milestones().stream().map(item -> new ProfileMilestoneView(item.milestoneId(), item.title(), item.occurredAt(),
                item.relatedMemoryId(), item.relatedEventRecordId())).toList(),
            requirePreferenceInsights().revealedPreferences(petNo).stream().map(item ->
                new PetPreferenceView(item.id(), item.level(), item.text())).toList());
    }

    @GetMapping("/pets/{petNo}/relationship-memories")
    public RelationshipMemoryListView relationshipMemories(
        @org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,
        @PathVariable String petNo
    ) {
        ownership.require(user.userId(), petNo);
        return new RelationshipMemoryListView(requireRelationshipCore().memories(petNo).stream().map(value ->
            new RelationshipMemoryView(value.memoryId(), value.group(), value.content(), value.status(), value.confirmed(),
                value.important(), value.createdAt(), value.updatedAt(), value.version())).toList());
    }

    @PostMapping("/pets/{petNo}/relationship-memories/{memoryId}/confirm")
    public RelationshipMemoryView confirmRelationshipMemory(
        @org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,
        @PathVariable String petNo, @PathVariable long memoryId
    ) {
        ownership.require(user.userId(), petNo);
        var value = requireRelationshipCore().confirm(petNo, memoryId);
        return relationshipMemoryView(value);
    }

    @PatchMapping("/pets/{petNo}/relationship-memories/{memoryId}")
    public RelationshipMemoryView updateRelationshipMemory(
        @org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,
        @PathVariable String petNo, @PathVariable long memoryId, @Valid @RequestBody RelationshipMemoryPatchRequest request
    ) {
        ownership.require(user.userId(), petNo);
        return relationshipMemoryView(requireRelationshipCore().update(petNo, memoryId, request.content(), request.version()));
    }

    @DeleteMapping("/pets/{petNo}/relationship-memories/{memoryId}")
    public void forgetRelationshipMemory(
        @org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,
        @PathVariable String petNo, @PathVariable long memoryId
    ) {
        ownership.require(user.userId(), petNo);
        requireRelationshipCore().forget(petNo, memoryId);
    }

    @PostMapping("/pets/{petNo}/relationship-memories/{memoryId}/important")
    public RelationshipMemoryView importantRelationshipMemory(
        @org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,
        @PathVariable String petNo, @PathVariable long memoryId
    ) {
        ownership.require(user.userId(), petNo);
        return relationshipMemoryView(requireRelationshipCore().important(petNo, memoryId, true));
    }

    @DeleteMapping("/pets/{petNo}/relationship-memories/{memoryId}/important")
    public RelationshipMemoryView unimportantRelationshipMemory(
        @org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,
        @PathVariable String petNo, @PathVariable long memoryId
    ) {
        ownership.require(user.userId(), petNo);
        return relationshipMemoryView(requireRelationshipCore().important(petNo, memoryId, false));
    }

    @GetMapping("/pets/{petNo}/interactions/touch-profile")
    public TouchProfileView touchProfile(
        @org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,
        @PathVariable String petNo
    ) {
        ownership.require(user.userId(), petNo);
        return new TouchProfileView(requireRelationshipCore().profile(petNo).regions().stream().map(value ->
            new TouchRegionView(value.region(), value.effectiveAffinity(), value.interactionCount(), value.habitStage())).toList());
    }

    @PostMapping("/pets/{petNo}/interactions/touch")
    public TouchReactionView touch(
        @org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,
        @PathVariable String petNo, @Valid @RequestBody TouchRequest request
    ) {
        ownership.require(user.userId(), petNo);
        var result = requireRelationshipCore().touch(petNo, request.requestId(), request.region(), request.gesture(), request.durationMs());
        return new TouchReactionView(result.accepted(), result.reactionCode(), result.reactionText(), result.animationState(),
            result.relationshipFeedback(), result.region());
    }

    @GetMapping("/pets/{petNo}/diaries")
    public DiaryListView diaries(@org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user, @PathVariable String petNo,
                                 @RequestParam(defaultValue = "20") int limit,
                                 @RequestParam(required = false) Long beforeDiaryId,
                                 @RequestParam(required = false) LocalDate beforeDate) {
        ownership.require(user.userId(), petNo); List<DailyDiaryService.DiarySummary> values = diaries.listDiaries(petNo, limit, beforeDiaryId, beforeDate);
        List<DiarySummaryView> items = values.stream().map(value -> new DiarySummaryView(value.diaryDate(), value.title(),
            value.preview(), value.generationStatus(), value.hasPetEvent(), value.hasUserEvent(), value.createdAt(), value.read(), value.favorite(), value.diaryId(), value.readAt())).toList();
        List<DiaryView> legacy = values.stream().map(value -> new DiaryView(value.diaryDate(), value.title(),
            value.preview(), null, false)).toList();
        return new DiaryListView(items, legacy);
    }

    /** Product-facing API; old diary APIs above intentionally remain available. */
    @GetMapping("/pets/{petNo}/memories")
    public DiaryListView memories(@org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,
                                  @PathVariable String petNo, @RequestParam(defaultValue = "20") int limit,
                                  @RequestParam(required = false) Long beforeMemoryId,
                                  @RequestParam(required = false) String type,
                                  @RequestParam(defaultValue = "false") boolean favoritesOnly) {
        ownership.require(user.userId(), petNo);
        return memoryList(requireMemories().list(petNo, limit, beforeMemoryId, type, favoritesOnly));
    }

    @GetMapping("/pets/{petNo}/timeline")
    public TimelineView timeline(@org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,
                                 @PathVariable String petNo, @RequestParam(defaultValue = "ALL") String type,
                                 @RequestParam(defaultValue = "false") boolean favorite,
                                 @RequestParam(defaultValue = "20") int limit,
                                 @RequestParam(required = false) String beforeCursor) {
        ownership.require(user.userId(), petNo);
        var page = requireTimeline().list(petNo, type, favorite, limit, beforeCursor);
        return new TimelineView(page.items().stream().map(value -> new TimelineItemView(
            value.timelineType() + ":" + value.targetId(), value.timelineType(), value.subType(), value.occurredAt(),
            value.title(), value.summary(), value.sourceLabel(), value.timelineType(), value.targetId(), value.favorite())).toList(), page.nextCursor());
    }

    @GetMapping("/pets/{petNo}/memories/{memoryId}")
    public DiaryDetailView memory(@org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,
                                  @PathVariable String petNo, @PathVariable long memoryId) {
        ownership.require(user.userId(), petNo);
        return memoryDetail(requireMemories().get(petNo, memoryId));
    }

    @PutMapping("/pets/{petNo}/memories/{memoryId}/favorite")
    public DiaryFavoriteView favoriteMemory(@org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,
                                            @PathVariable String petNo, @PathVariable long memoryId) {
        ownership.require(user.userId(), petNo);
        var result = requireMemories().setFavorite(petNo, memoryId, true);
        return new DiaryFavoriteView(null, result.favorite());
    }

    @DeleteMapping("/pets/{petNo}/memories/{memoryId}/favorite")
    public DiaryFavoriteView unfavoriteMemory(@org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,
                                              @PathVariable String petNo, @PathVariable long memoryId) {
        ownership.require(user.userId(), petNo);
        var result = requireMemories().setFavorite(petNo, memoryId, false);
        return new DiaryFavoriteView(null, result.favorite());
    }

    @GetMapping("/pets/{petNo}/diaries/favorites")
    public DiaryListView favoriteDiaries(
        @org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,
        @PathVariable String petNo,
        @RequestParam(defaultValue = "20") int limit,
        @RequestParam(required = false) Long beforeDiaryId,
        @RequestParam(required = false) LocalDate beforeDate
    ) {
        ownership.require(user.userId(), petNo);
        List<DailyDiaryService.DiarySummary> values = diaries.listFavoriteDiaries(petNo, limit, beforeDiaryId, beforeDate);
        List<DiarySummaryView> items = values.stream().map(value -> new DiarySummaryView(value.diaryDate(), value.title(),
            value.preview(), value.generationStatus(), value.hasPetEvent(), value.hasUserEvent(), value.createdAt(), value.read(), true, value.diaryId(), value.readAt())).toList();
        return new DiaryListView(items, List.of());
    }

    @PutMapping("/pets/{petNo}/diaries/{diaryDate}/favorite")
    public DiaryFavoriteView favoriteDiary(
        @org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,
        @PathVariable String petNo,
        @PathVariable LocalDate diaryDate
    ) {
        ownership.require(user.userId(), petNo);
        DiaryFavoriteService.FavoriteResult result = favorites.setFavorite(petNo, diaryDate, true);
        return new DiaryFavoriteView(result.diaryDate(), result.favorite());
    }

    @DeleteMapping("/pets/{petNo}/diaries/{diaryDate}/favorite")
    public DiaryFavoriteView unfavoriteDiary(
        @org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,
        @PathVariable String petNo,
        @PathVariable LocalDate diaryDate
    ) {
        ownership.require(user.userId(), petNo);
        DiaryFavoriteService.FavoriteResult result = favorites.setFavorite(petNo, diaryDate, false);
        return new DiaryFavoriteView(result.diaryDate(), result.favorite());
    }

    @GetMapping("/pets/{petNo}/diaries/{diaryDate}")
    public DiaryDetailView diary(@org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user, @PathVariable String petNo, @PathVariable LocalDate diaryDate) {
        ownership.require(user.userId(), petNo);
        DailyDiaryService.DiaryDetail value = diaries.getDiary(petNo, diaryDate);
        return diaryDetailView(value, favorites.isFavorite(petNo, diaryDate));
    }

    @PostMapping("/pets/{petNo}/diaries/first-memory")
    public DiaryDetailView firstMemory(
        @org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,
        @PathVariable String petNo
    ) {
        ownership.require(user.userId(), petNo);
        DailyDiaryService.DiaryDetail value = diaries.forceFirstMemory(petNo);
        if (sharedMemories != null) sharedMemories.ensureLegacyDiary(value.diaryId());
        return diaryDetailView(value, favorites.isFavorite(petNo, value.diaryDate()));
    }

    @PostMapping("/pets/{petNo}/replies")
    public PetReplyView reply(@org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,
                              @PathVariable String petNo, @Valid @RequestBody PetReplyRequest request,
                              HttpServletRequest servletRequest) {
        ownership.require(user.userId(), petNo);
        try (ChatAbuseGuard.Lease ignored = abuseGuard.acquire(user.userId(), servletRequest.getRemoteAddr(),
            request.requestId(), request.message())) {
            return service.reply(petNo, request);
        }
    }

    @PostMapping("/chat-safety/feedback")
    public SafetyFeedbackView safetyFeedback(
        @org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,
        @Valid @RequestBody SafetyFeedbackRequest request
    ) {
        return safetyFeedback.create(user.userId(), request);
    }

    @GetMapping("/pets/{petNo}/chat/history")
    public ChatHistoryView chatHistory(@org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,
                                       @PathVariable String petNo,
                                       @org.springframework.web.bind.annotation.RequestParam(defaultValue = "20") int limit,
                                       @org.springframework.web.bind.annotation.RequestParam(required = false) Long beforeMessageId) {
        ownership.require(user.userId(), petNo);
        return service.chatHistory(petNo, limit, beforeMessageId);
    }

    private DiaryDetailView diaryDetailView(DailyDiaryService.DiaryDetail value, boolean favorite) {
        List<DiaryEventDetailView> events = value.events().stream().map(event -> new DiaryEventDetailView(
            event.title(), event.userAdvice(), event.petDecision(), event.resultText(), event.locationDisplayName(),
            event.npcName(), event.npcStatus(), event.npcLocation(), event.relationshipDelta(), event.newFacts(),
            event.locationCode(), event.locationDisplayName())).toList();
        List<DiaryUserMomentView> userMoments = value.userMoments().stream().map(moment ->
            new DiaryUserMomentView(moment.summary(), moment.outcome(), moment.emotion())).toList();
        return new DiaryDetailView(value.diaryDate(), value.title(), value.content(), value.emotion(),
            value.generationStatus(), value.createdAt(), events, userMoments, value.sharedMoments(), favorite,
            value.diaryId(), value.readAt());
    }

    private SharedMemoryService requireMemories() {
        if (sharedMemories == null) throw new IllegalStateException("Shared memory service is unavailable");
        return sharedMemories;
    }

    private ProfileOverviewService requireProfileOverview() {
        if (profileOverview == null) throw new IllegalStateException("Profile overview service is unavailable");
        return profileOverview;
    }

    private PetPreferenceInsightService requirePreferenceInsights() {
        if (preferenceInsights == null) throw new IllegalStateException("Preference insight service is unavailable");
        return preferenceInsights;
    }

    private PetTimelineService requireTimeline() {
        if (timeline == null) throw new IllegalStateException("Pet timeline service is unavailable");
        return timeline;
    }

    private RelationshipCoreService requireRelationshipCore() {
        if (relationshipCore == null) throw new IllegalStateException("Relationship core service is unavailable");
        return relationshipCore;
    }

    private RelationshipMemoryView relationshipMemoryView(RelationshipCoreService.MemoryView value) {
        return new RelationshipMemoryView(value.memoryId(), value.group(), value.content(), value.status(), value.confirmed(),
            value.important(), value.createdAt(), value.updatedAt(), value.version());
    }

    private DiaryListView memoryList(List<SharedMemoryService.MemorySummary> values) {
        List<DiarySummaryView> items = values.stream().map(value -> new DiarySummaryView(value.occurredDate(), value.title(),
            value.preview(), value.reason(), "EVENT".equals(value.type()), "RELATIONSHIP".equals(value.type()), value.occurredAt(),
            value.read(), value.favorite(), value.id(), value.readAt(), value.type(), value.reason())).toList();
        return new DiaryListView(items, List.of());
    }

    private DiaryDetailView memoryDetail(SharedMemoryService.MemoryDetail value) {
        List<DiaryEventDetailView> events = value.events().stream().map(event -> new DiaryEventDetailView(event.title(),
            event.userAdvice(), event.petDecision(), event.resultText(), event.location(), null, null, null, null,
            event.newFacts(), null, event.location())).toList();
        return new DiaryDetailView(value.occurredDate(), value.title(), value.content(), value.emotion(), value.reason(),
            value.occurredAt(), events, List.of(), value.sharedMoments(), value.favorite(), value.id(), value.readAt());
    }

    @GetMapping("/pets/{petNo}/ai-usage")
    public AiUsageView aiUsage(@org.springframework.web.bind.annotation.RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user, @PathVariable String petNo) {
        ownership.require(user.userId(), petNo);
        return service.aiUsage(petNo);
    }
}
