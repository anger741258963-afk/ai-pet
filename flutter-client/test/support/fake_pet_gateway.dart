import 'dart:async';

import 'package:virtual_ai_pet/core/api/pet_gateway.dart';
import 'package:virtual_ai_pet/models/api_models.dart';
import 'package:virtual_ai_pet/models/pet_type.dart';

class FakePetGateway implements PetGateway {
  PetView currentPet = const PetView(
    petNo: 'PET_001',
    petType: PetType.cat,
    name: '栗子',
    growthStage: 'CHILD',
    chapterId: 'CHAPTER_01',
    chapterCycle: 1,
  );

  PetStateView currentState = samplePetState();
  CareStateView careStateValue = const CareStateView(
    currentNeed: 'WANTS_COMPANY',
    availableActions: ['TOUCH_HEAD', 'TOUCH_CHEEK', 'KEEP_COMPANY'],
    recommendedActions: ['KEEP_COMPANY', 'TOUCH_HEAD'],
    nextRefreshAt: null,
    careAvailable: true,
  );
  int careActionCalls = 0;
  final List<String> careActionTypes = [];
  CareActionView? careActionOverride;
  final List<CareActionView> careActionResponses = [];
  Completer<CareActionView>? careActionGate;
  EventView currentEvent = samplePendingEvent();
  bool serverHasPet = true;
  Object? currentPetFailure;
  Completer<CurrentPetView>? currentPetGate;
  Object? chatPolicyFailure;
  Object? safetyFeedbackFailure;
  int currentPetCalls = 0;
  int recallOutingCalls = 0;
  Object? recallOutingFailure;
  int chatPolicyCalls = 0;
  int dailyUsed = 0;
  int maxMessageCodePoints = 100;
  int dailyLimit = 30;
  Completer<void>? replyGate;
  Completer<void>? chooseGate;
  Object? replyFailure;
  ReplyView? replyOverride;
  DateTime? replyUserCreatedAtOverride;
  DateTime? replyPetCreatedAtOverride;
  Object? stateFailure;
  Object? progressFailure;
  Object? profileOverviewFailure;
  ProfileOverviewView profileOverviewValue = const ProfileOverviewView(
    pet: ProfilePetOverviewView(
      petNo: 'PET_001',
      name: '栗子',
      personalityDisplayName: '温柔',
      personalityDescription: '它更习惯温和地回应，也愿意认真听你说话。',
      companionDays: 3,
      relationshipStageDisplayName: '正在慢慢熟悉彼此',
      relationshipStageDescription: '你们正在了解彼此的习惯和节奏。',
    ),
    growth: ProfileGrowthOverviewView(
      sharedMemoryCount: 1,
      confirmedMemoryCount: 1,
      completedExperienceCount: 0,
    ),
    latestSharedMemory: ProfileSharedMemoryPreviewView(
      memoryId: 1,
      title: '树林边缘的小翎',
      summary: '《受伤的小翎》告一段落了。我最后选择了把小翎带回小屋照顾。',
      displaySummary: '你和栗子把受伤的小翎带回了湖边小屋。',
      occurredAt: null,
    ),
    latestRelationshipMemory: ProfileRelationshipMemoryPreviewView(
      group: '关于你',
      content: '你喜欢安静的地方。',
    ),
    milestones: [],
  );
  List<RelationshipMemoryView> relationshipMemoryItems = const [
    RelationshipMemoryView(
      memoryId: 91,
      group: '关于你',
      content: '你喜欢安静的地方。',
      status: 'ACTIVE',
      confirmed: true,
      important: false,
      version: 0,
    ),
  ];
  Object? aiStatusFailure;
  Object? diaryFailure;
  Object? favoriteFailure;
  Object? chooseFailure;
  int chooseCalls = 0;
  int forgetRelationshipMemoryCalls = 0;
  int markEventReadCalls = 0;
  Object? markEventReadFailure;
  int stateCalls = 0;
  int markInsightSeenCalls = 0;
  Object? markInsightSeenFailure;
  final List<Completer<PetStateView>> stateResponses = [];
  final List<ChatSendCommand> replyCommands = [];
  final List<EventAdviceCommand> choiceCommands = [];
  final Set<String> favoriteDates = <String>{};
  final Set<String> readDiaryDates = <String>{};
  List<DiarySummaryView>? diaryItemsOverride;
  DiaryDetailView? diaryDetailOverride;
  final Map<String, DiaryDetailView> diaryDetailsByDate =
      <String, DiaryDetailView>{};
  int favoriteCalls = 0;
  int nextMessageId = 4;
  final List<ChatMessageView> serverMessages = [
    ChatMessageView(
      messageId: 1,
      role: ChatRole.user,
      content: '今天过得很好。',
      messageType: 'NORMAL',
      createdAt: DateTime(2026, 7, 16, 9),
    ),
    ChatMessageView(
      messageId: 2,
      role: ChatRole.pet,
      content: '那我们晚一点一起看看湖边吧。',
      messageType: 'NORMAL',
      createdAt: DateTime(2026, 7, 16, 9, 1),
    ),
    ChatMessageView(
      messageId: 3,
      role: ChatRole.pet,
      content: '我在树林边看见了一点淡蓝色的光。',
      messageType: 'STORY_EVENT',
      insightType: 'STORY_EVENT',
      createdAt: DateTime(2026, 7, 16, 9, 2),
    ),
  ];

  @override
  Future<UserView> deviceLogin({
    required String deviceId,
    required String nickname,
  }) async => const UserView(
    userNo: 'USR_001',
    nickname: '湖边旅人',
    locale: 'zh-CN',
    timezone: 'Asia/Shanghai',
    newUser: false,
    accessToken: 'test-token',
  );

  @override
  Future<UserView> mockPasswordLogin({
    required String account,
    required String password,
    String? nickname,
    required bool register,
  }) => deviceLogin(deviceId: account, nickname: nickname ?? account);

  @override
  Future<PetView> adopt({
    required String userNo,
    required PetType petType,
    required String name,
    String? personality,
  }) async {
    currentPet = PetView(
      petNo: 'PET_001',
      petType: petType,
      name: name,
      growthStage: 'CHILD',
      chapterId: 'CHAPTER_01',
      chapterCycle: 1,
    );
    return currentPet;
  }

  @override
  Future<PetView> pet(String petNo) async => currentPet;

  @override
  Future<CurrentPetView> currentAccountPet() async {
    currentPetCalls++;
    if (currentPetFailure != null) throw currentPetFailure!;
    if (currentPetGate case final gate?) return gate.future;
    return CurrentPetView(
      hasPet: serverHasPet,
      onboardingRequired: !serverHasPet,
      petNo: serverHasPet ? currentPet.petNo : null,
      petStatus: serverHasPet ? currentState.status : null,
      pet: serverHasPet ? currentPet : null,
    );
  }

  ChatPolicyView get currentPolicy => ChatPolicyView(
    planCode: 'FREE',
    maxMessageCodePoints: maxMessageCodePoints,
    dailyLimit: dailyLimit,
    dailyUsed: dailyUsed,
    dailyRemaining: (dailyLimit - dailyUsed).clamp(0, dailyLimit),
    resetAt: DateTime(2026, 7, 19),
    canSend: dailyUsed < dailyLimit,
    maxHistoryMessages: 20,
    maxOutputCodePoints: 1000,
  );

  @override
  Future<ChatPolicyView> chatPolicy(String petNo) async {
    chatPolicyCalls++;
    if (chatPolicyFailure != null) throw chatPolicyFailure!;
    return currentPolicy;
  }

  @override
  Future<PetView> renamePet(String petNo, String name) async {
    currentPet = PetView(
      petNo: currentPet.petNo,
      petType: currentPet.petType,
      name: name,
      growthStage: currentPet.growthStage,
      chapterId: currentPet.chapterId,
      chapterCycle: currentPet.chapterCycle,
      personality: currentPet.personality,
      createdAt: currentPet.createdAt,
    );
    final profilePet = profileOverviewValue.pet;
    profileOverviewValue = ProfileOverviewView(
      pet: ProfilePetOverviewView(
        petNo: profilePet.petNo,
        name: name,
        personalityDisplayName: profilePet.personalityDisplayName,
        personalityDescription: profilePet.personalityDescription,
        companionDays: profilePet.companionDays,
        relationshipStageDisplayName: profilePet.relationshipStageDisplayName,
        relationshipStageDescription: profilePet.relationshipStageDescription,
      ),
      growth: profileOverviewValue.growth,
      latestSharedMemory: profileOverviewValue.latestSharedMemory,
      latestRelationshipMemory: profileOverviewValue.latestRelationshipMemory,
      milestones: profileOverviewValue.milestones,
      preferences: profileOverviewValue.preferences,
    );
    return currentPet;
  }

  @override
  Future<PetStateView> state(String petNo) async {
    stateCalls++;
    if (stateFailure != null) throw stateFailure!;
    if (stateResponses.isNotEmpty) {
      return stateResponses.removeAt(0).future;
    }
    return currentState;
  }

  @override
  Future<HomeInsightView> markInsightSeen(String petNo, int insightId) async {
    markInsightSeenCalls++;
    if (markInsightSeenFailure != null) throw markInsightSeenFailure!;
    final insight = currentState.latestInsight;
    if (insight == null || insight.id != insightId) {
      throw StateError('Insight not found');
    }
    return insight;
  }

  @override
  Future<CareStateView> careState(String petNo) async => careStateValue;
  @override
  Future<CareActionView> careAction(
    String petNo, {
    required String requestId,
    required String actionType,
  }) async {
    careActionCalls++;
    careActionTypes.add(actionType);
    if (careActionGate case final gate?) return gate.future;
    if (careActionResponses.isNotEmpty) return careActionResponses.removeAt(0);
    if (careActionOverride case final value?) return value;
    return CareActionView(
      actionType: actionType,
      resultCode: 'NEED_MATCHED',
      reactionCode: actionType == 'PLAY'
          ? 'PLAYFUL'
          : actionType == 'FEED'
          ? 'SATISFIED'
          : actionType == 'KEEP_COMPANY'
          ? 'RELAXED'
          : 'ENJOYED',
      repeatStage: 'FRESH',
      responseText: '你坐在旁边后，它慢慢放松下来了。',
      needBefore: careStateValue.currentNeed,
      needAfter: 'NONE',
      emotionAfter: 'CALM',
      effective: true,
      cooldownUntil: DateTime.now().add(const Duration(minutes: 5)),
    );
  }

  @override
  Future<ProgressView> progress(String petNo) async {
    if (progressFailure != null) throw progressFailure!;
    return const ProgressView(
      petNo: 'PET_001',
      completedDays: 0,
      currentDay: 1,
      totalDays: 7,
      completedEventIds: [],
    );
  }

  @override
  Future<ProfileOverviewView> profileOverview(String petNo) async {
    if (profileOverviewFailure != null) throw profileOverviewFailure!;
    return profileOverviewValue;
  }

  @override
  Future<RelationshipMemoryListView> relationshipMemories(String petNo) async =>
      RelationshipMemoryListView(relationshipMemoryItems);

  @override
  Future<RelationshipMemoryView> confirmRelationshipMemory(
    String petNo,
    int memoryId,
  ) async {
    final index = relationshipMemoryItems.indexWhere(
      (item) => item.memoryId == memoryId,
    );
    final value = relationshipMemoryItems[index];
    final updated = RelationshipMemoryView(
      memoryId: value.memoryId,
      group: value.group,
      content: value.content,
      status: 'ACTIVE',
      confirmed: true,
      important: value.important,
      version: value.version + 1,
    );
    relationshipMemoryItems = [...relationshipMemoryItems]..[index] = updated;
    return updated;
  }

  @override
  Future<RelationshipMemoryView> updateRelationshipMemory(
    String petNo,
    int memoryId, {
    required String content,
    required int version,
  }) async {
    final index = relationshipMemoryItems.indexWhere(
      (item) => item.memoryId == memoryId,
    );
    final value = relationshipMemoryItems[index];
    final updated = RelationshipMemoryView(
      memoryId: value.memoryId,
      group: value.group,
      content: content,
      status: 'ACTIVE',
      confirmed: true,
      important: value.important,
      version: value.version + 1,
    );
    relationshipMemoryItems = [...relationshipMemoryItems]..[index] = updated;
    return updated;
  }

  @override
  Future<void> forgetRelationshipMemory(String petNo, int memoryId) async {
    forgetRelationshipMemoryCalls++;
    relationshipMemoryItems = relationshipMemoryItems
        .where((item) => item.memoryId != memoryId)
        .toList();
  }

  @override
  Future<RelationshipMemoryView> setRelationshipMemoryImportant(
    String petNo,
    int memoryId,
    bool important,
  ) async {
    final index = relationshipMemoryItems.indexWhere(
      (item) => item.memoryId == memoryId,
    );
    final value = relationshipMemoryItems[index];
    final updated = RelationshipMemoryView(
      memoryId: value.memoryId,
      group: value.group,
      content: value.content,
      status: value.status,
      confirmed: value.confirmed,
      important: important,
      version: value.version + 1,
    );
    relationshipMemoryItems = [...relationshipMemoryItems]..[index] = updated;
    return updated;
  }

  @override
  Future<TouchProfileView> touchProfile(String petNo) async =>
      const TouchProfileView([
        TouchRegionView(
          region: 'HEAD',
          effectiveAffinity: 64,
          interactionCount: 0,
          habitStage: 'NEW',
        ),
        TouchRegionView(
          region: 'CHEEK',
          effectiveAffinity: 61,
          interactionCount: 0,
          habitStage: 'NEW',
        ),
      ]);

  @override
  Future<TouchReactionView> touch(
    String petNo, {
    required String requestId,
    required String region,
    required String gesture,
    required int durationMs,
  }) async => TouchReactionView(
    accepted: true,
    reactionCode: 'PLEASED',
    reactionText: '栗子舒服地眯起眼睛。',
    animationState: 'HAPPY',
    region: region,
  );

  @override
  Future<EventView> todayEvent(String petNo) async => currentEvent;

  @override
  Future<EventView> event(String petNo, int eventRecordId) async =>
      currentEvent;

  @override
  Future<EventView> markEventResultRead(String petNo, int eventRecordId) async {
    markEventReadCalls++;
    if (markEventReadFailure case final failure?) throw failure;
    currentEvent = EventView(
      recordId: currentEvent.recordId,
      dayIndex: currentEvent.dayIndex,
      title: currentEvent.title,
      description: currentEvent.description,
      status: currentEvent.status,
      options: currentEvent.options,
      userChoice: currentEvent.userChoice,
      petDecision: currentEvent.petDecision,
      resultText: currentEvent.resultText,
      context: currentEvent.context,
      actionable: currentEvent.actionable,
      resultReadAt: currentEvent.resultReadAt ?? DateTime.now(),
    );
    final proactive = currentState.proactiveMessage;
    if (proactive?.navigationTarget?.eventRecordId == eventRecordId) {
      currentState = PetStateView(
        petNo: currentState.petNo,
        location: currentState.location,
        action: currentState.action,
        status: currentState.status,
        energy: currentState.energy,
        mood: currentState.mood,
        stateStartedAt: currentState.stateStartedAt,
        stateExpectedEndAt: currentState.stateExpectedEndAt,
        nextEventTime: currentState.nextEventTime,
        pendingDecision: currentState.pendingDecision,
        displayState: currentState.displayState,
        scene: currentState.scene,
        proactiveMessage: ProactiveMessageView(
          messageId: proactive?.messageId,
          type: proactive?.type,
          content: proactive?.content ?? '',
          relatedMemoryId: proactive?.relatedMemoryId,
          createdAt: proactive?.createdAt,
          navigationTarget: proactive?.navigationTarget,
          eventResultReadAt: currentEvent.resultReadAt,
        ),
      );
    }
    return currentEvent;
  }

  @override
  Future<ChoiceResult> choose(EventAdviceCommand command) async {
    chooseCalls++;
    choiceCommands.add(command);
    if (chooseGate != null) await chooseGate!.future;
    if (chooseFailure != null) throw chooseFailure!;
    currentEvent = const EventView(
      recordId: 11,
      dayIndex: 1,
      title: '门外的蓝色微光',
      description: '它准备去树林附近看看。',
      status: 'COMPLETED',
      options: [],
      userChoice: '可以去，但要小心',
      petDecision: 'CAREFUL_OBSERVE',
      resultText: '它小心地记下了已经确认的线索。',
      context: EventContextView(
        currentStage: '这段经历已完成',
        location: '薄雾树林边缘',
        npcName: '小翎',
        npcStatus: '正在湖边小屋休息恢复',
        npcLocation: '湖边小屋',
        relationshipDelta: 30,
        newFacts: ['发现了一根蓝色羽毛'],
      ),
    );
    return ChoiceResult(event: currentEvent, state: currentState);
  }

  @override
  Future<ReplyView> reply(ChatSendCommand command) async {
    replyCommands.add(command);
    if (replyGate != null) await replyGate!.future;
    if (replyFailure != null) throw replyFailure!;
    if (replyOverride != null) return replyOverride!;
    final userCreatedAt = replyUserCreatedAtOverride ?? DateTime.now();
    final petCreatedAt =
        replyPetCreatedAtOverride ??
        userCreatedAt.add(const Duration(milliseconds: 1));
    serverMessages.add(
      ChatMessageView(
        messageId: nextMessageId++,
        role: ChatRole.user,
        requestId: command.clientRequestId,
        content: command.content,
        messageType: 'NORMAL',
        createdAt: userCreatedAt,
      ),
    );
    final content = switch (command.content) {
      '你现在在哪里？' => '我现在在湖边小屋。',
      '今天心情怎么样？' => '我今天心情很好。',
      '最近发生了什么？' => '最近发生了门外的蓝色微光。',
      _ => '我听见了“${command.content}”，也想听你多说一点。',
    };
    serverMessages.add(
      ChatMessageView(
        messageId: nextMessageId++,
        role: ChatRole.pet,
        content: content,
        messageType: 'NORMAL',
        createdAt: petCreatedAt,
      ),
    );
    dailyUsed++;
    return ReplyView(
      reply: content,
      remainingReplies: currentPolicy.dailyRemaining,
      memoryCreated: false,
      lifeState: 'HOME',
      userCreatedAt: userCreatedAt,
      replyCreatedAt: petCreatedAt,
      chatPolicy: currentPolicy,
      requestId: command.clientRequestId,
    );
  }

  final List<SafetyFeedbackCommand> safetyFeedbackCommands = [];
  List<String> get safetyFeedbackTokens => safetyFeedbackCommands
      .map((command) => command.safetyAuditId)
      .toList(growable: false);

  @override
  Future<SafetyFeedbackView> reportSafetyFalsePositive(
    SafetyFeedbackCommand command,
  ) async {
    if (safetyFeedbackFailure != null) throw safetyFeedbackFailure!;
    safetyFeedbackCommands.add(command);
    return const SafetyFeedbackView(success: true, feedbackId: 'SFB_001');
  }

  @override
  Future<ChatHistoryView> chatHistory(
    String petNo, {
    int limit = 20,
    int? beforeMessageId,
  }) async {
    final eligible = serverMessages
        .where(
          (message) =>
              beforeMessageId == null ||
              (message.messageId != null &&
                  message.messageId! < beforeMessageId),
        )
        .toList();
    final start = eligible.length > limit ? eligible.length - limit : 0;
    return ChatHistoryView(
      petNo: petNo,
      lifeState: 'HOME',
      messages: eligible.sublist(start),
    );
  }

  @override
  Future<DiaryListView> diaries(
    String petNo, {
    int limit = 20,
    int? beforeDiaryId,
    String? beforeDate,
  }) async {
    if (diaryFailure != null) throw diaryFailure!;
    if (diaryItemsOverride != null) {
      return DiaryListView(
        diaryItemsOverride!
            .map(
              (item) => item.copyWith(
                favorite: favoriteDates.contains(_memoryKey(item)),
                read: item.read || readDiaryDates.contains(_memoryKey(item)),
              ),
            )
            .toList(),
      );
    }
    return DiaryListView([
      DiarySummaryView(
        diaryDate: '2026-07-16',
        title: '湖边的一点蓝光',
        preview: '它把傍晚看见的淡蓝色光，轻轻写进了今天。',
        hasPetEvent: true,
        hasUserEvent: false,
        diaryId: 1,
        createdAt: DateTime(2026, 7, 16, 23, 7),
        read: readDiaryDates.contains('1'),
        favorite: favoriteDates.contains('1'),
      ),
    ]);
  }

  @override
  Future<DiaryListView> favoriteDiaries(
    String petNo, {
    int limit = 20,
    int? beforeDiaryId,
    String? beforeDate,
  }) async {
    if (favoriteFailure != null) throw favoriteFailure!;
    final all = await diaries(
      petNo,
      limit: limit,
      beforeDiaryId: beforeDiaryId,
      beforeDate: beforeDate,
    );
    return DiaryListView(all.items.where((item) => item.favorite).toList());
  }

  @override
  Future<DiaryDetailView> diary(String petNo, String date) async {
    if (diaryFailure != null) throw diaryFailure!;
    readDiaryDates.add(date);
    return diaryDetailsByDate[date] ??
        diaryDetailOverride ??
        DiaryDetailView(
          diaryId: 1,
          diaryDate: '2026-07-16',
          title: '湖边的一点蓝光',
          content: '傍晚的湖面很安静。它在门口停了一会儿，把已经发生的小事慢慢说给你听。',
          emotion: 'STEADY',
          createdAt: DateTime(2026, 7, 16, 23, 7),
          favorite: favoriteDates.contains(date),
          events: [
            DiaryEventDetailView(
              title: '受伤的小翎',
              userAdvice: '把小翎带回小屋照顾',
              petDecision: '把小翎带回小屋照顾',
              resultText: '小翎被带回湖边小屋安静休息。',
              location: '薄雾树林边缘',
              npcName: '小翎',
              npcStatus: '正在湖边小屋休息恢复',
              npcLocation: '湖边小屋',
              relationshipDelta: 30,
              newFacts: ['确认小翎的一边翅膀看起来受伤'],
            ),
          ],
        );
  }

  @override
  Future<DiaryFavoriteView> setDiaryFavorite(
    String petNo,
    String date,
    bool favorite,
  ) async {
    favoriteCalls++;
    if (favoriteFailure != null) throw favoriteFailure!;
    favorite ? favoriteDates.add(date) : favoriteDates.remove(date);
    return DiaryFavoriteView(diaryDate: date, favorite: favorite);
  }

  List<TimelineItemView>? timelineItemsOverride;
  int timelineCalls = 0;

  @override
  Future<TimelineView> timeline(
    String petNo, {
    String type = 'ALL',
    bool favorite = false,
    int limit = 20,
    String? beforeCursor,
  }) async {
    timelineCalls++;
    final all =
        timelineItemsOverride ??
        (await diaries(petNo)).items
            .map(
              (item) => TimelineItemView(
                id: 'SHARED_MEMORY:${item.diaryId ?? 0}',
                timelineType: 'SHARED_MEMORY',
                subType: item.sharedMemoryKind == SharedMemoryKind.companion
                    ? 'COMPANION'
                    : 'EVENT',
                occurredAt: item.createdAt,
                title: item.title,
                summary: item.preview,
                sourceLabel: item.sharedMemoryKind == SharedMemoryKind.companion
                    ? '来自日常陪伴'
                    : '来自一次事件',
                targetType: 'SHARED_MEMORY',
                targetId: item.diaryId ?? 0,
                favorite: item.favorite,
              ),
            )
            .toList();
    final filtered = all.where((item) {
      if (favorite && !item.favorite) return false;
      return switch (type) {
        'SHARED_MEMORY' => item.timelineType == 'SHARED_MEMORY',
        'GROWTH' => item.timelineType == 'GROWTH_MILESTONE',
        _ => true,
      };
    }).toList();
    return TimelineView(items: filtered.take(limit).toList());
  }

  @override
  Future<AiStatusView> aiStatus() async {
    if (aiStatusFailure != null) throw aiStatusFailure!;
    return const AiStatusView(dailyReplyLimit: 30, available: true);
  }

  @override
  Future<AiUsageView> aiUsage(String petNo) async =>
      const AiUsageView(requestCount: 1);

  @override
  Future<HealthView> health() async =>
      const HealthView(status: 'UP', service: 'virtual-ai-pet-server');

  @override
  Future<PetStateView> startNormalOuting(String petNo) async {
    currentState = PetStateView(
      petNo: petNo,
      location: 'NEIGHBORHOOD',
      action: 'WALK',
      status: 'NORMAL_OUTING',
      energy: currentState.energy,
      mood: currentState.mood,
      stateExpectedEndAt: DateTime.now().add(const Duration(seconds: 60)),
    );
    return currentState;
  }

  @override
  Future<PetStateView> recallNormalOuting(String petNo) async {
    recallOutingCalls++;
    if (recallOutingFailure != null) throw recallOutingFailure!;
    currentState = PetStateView(
      petNo: petNo,
      location: 'LAKE_HOUSE',
      action: 'IDLE',
      status: 'HOME_IDLE',
      energy: currentState.energy,
      mood: currentState.mood,
    );
    careStateValue = const CareStateView(
      currentNeed: 'NONE',
      availableActions: ['TOUCH_HEAD', 'TOUCH_CHEEK', 'KEEP_COMPANY'],
      recommendedActions: ['KEEP_COMPANY'],
      nextRefreshAt: null,
      careAvailable: true,
    );
    return currentState;
  }

  @override
  Future<PetStateView> advance(String petNo, {int minutes = 10}) async =>
      currentState;

  @override
  Future<String?> setDevClock(String isoDateTime) async => isoDateTime;

  @override
  Future<void> resetDevClock() async {}

  @override
  Future<DiaryDetailView> generateDiary(String petNo, String date) =>
      diary(petNo, date);
}

String _memoryKey(DiarySummaryView value) =>
    value.diaryId?.toString() ?? value.diaryDate;

PetStateView samplePetState() => PetStateView(
  petNo: 'PET_001',
  location: 'LAKE_HOUSE',
  action: 'SIT',
  status: 'RESTING',
  energy: 76,
  mood: 72,
  displayState: const DisplayStateView(
    title: '正在考虑要不要外出',
    description: '它望向薄雾树林，好像发现了什么。',
  ),
  proactiveMessage: const ProactiveMessageView(
    messageId: 3,
    type: 'MEMORY_RECALL',
    content: '你今天是不是要去面试？回来以后告诉我结果吧。',
  ),
  pendingDecision: const PendingDecisionView(
    eventRecordId: 11,
    eventId: 'D01_FOREST_BLUE_LIGHT',
    type: 'OUTING_PROPOSAL',
    content: '我想去树林附近看看，你觉得呢？',
    quickReplies: [
      QuickReplyView(code: 'EXPLORE_CAREFULLY', text: '可以去，但要小心'),
      QuickReplyView(code: 'STAY_HOME', text: '今天先别去了'),
    ],
  ),
);

EventView samplePendingEvent() => const EventView(
  recordId: 11,
  dayIndex: 1,
  title: '门外的蓝色微光',
  description: '它在门口停下来，想听听你的建议。',
  status: 'WAITING_USER_CHOICE',
  options: [
    EventOption(optionId: 'CAREFUL', text: '可以去，但要小心'),
    EventOption(optionId: 'STAY', text: '今天先留在家里'),
  ],
  actionable: true,
);
