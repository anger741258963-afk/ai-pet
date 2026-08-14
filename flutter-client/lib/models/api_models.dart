import 'package:flutter/foundation.dart';

import 'pet_type.dart';
import 'world_display_resolver.dart';

typedef Json = Map<String, dynamic>;

String? _string(Json json, String key) {
  final value = json[key];
  return value?.toString();
}

int _integer(Json json, String key, [int fallback = 0]) {
  final value = json[key];
  if (value is int) return value;
  if (value is num) return value.toInt();
  return int.tryParse(value?.toString() ?? '') ?? fallback;
}

bool _boolean(Json json, String key, [bool fallback = false]) {
  final value = json[key];
  if (value is bool) return value;
  return switch (value?.toString().toLowerCase()) {
    'true' || '1' => true,
    'false' || '0' => false,
    _ => fallback,
  };
}

DateTime? _dateTime(Json json, String key) =>
    DateTime.tryParse(_string(json, key) ?? '');

String? _resolveDiaryLocation(Json json) {
  final displayName = _string(json, 'locationDisplayName');
  return WorldDisplayResolver.location(displayName) ??
      WorldDisplayResolver.location(_string(json, 'locationCode')) ??
      WorldDisplayResolver.location(_string(json, 'location'));
}

Json _json(Object? value) => value is Map<String, dynamic>
    ? value
    : Map<String, dynamic>.from(value as Map);

List<Json> _jsonList(Object? value) {
  if (value is! List) return const [];
  return value
      .whereType<Map>()
      .map((item) => Map<String, dynamic>.from(item))
      .toList();
}

List<String> _stringList(Object? value) => value is List
    ? value
          .map((item) => item?.toString().trim() ?? '')
          .where((item) => item.isNotEmpty)
          .toList()
    : const [];

class UserView {
  const UserView({
    required this.userNo,
    required this.nickname,
    required this.locale,
    required this.timezone,
    required this.newUser,
    required this.accessToken,
  });

  factory UserView.fromJson(Json json) => UserView(
    userNo: _string(json, 'userNo') ?? '',
    nickname: _string(json, 'nickname') ?? '',
    locale: _string(json, 'locale') ?? 'zh-CN',
    timezone: _string(json, 'timezone') ?? 'Asia/Shanghai',
    newUser: _boolean(json, 'newUser'),
    accessToken: _string(json, 'accessToken') ?? '',
  );

  final String userNo;
  final String nickname;
  final String locale;
  final String timezone;
  final bool newUser;
  final String accessToken;
}

class PetView {
  const PetView({
    required this.petNo,
    required this.petType,
    required this.name,
    required this.growthStage,
    required this.chapterId,
    required this.chapterCycle,
    this.personality,
    this.createdAt,
  });

  factory PetView.fromJson(Json json) => PetView(
    petNo: _string(json, 'petNo') ?? '',
    petType: PetType.fromApiValue(_string(json, 'petType')),
    name: _string(json, 'name') ?? '它',
    growthStage: _string(json, 'growthStage') ?? '',
    chapterId: _string(json, 'chapterId') ?? '',
    chapterCycle: _integer(json, 'chapterCycle', 1),
    personality: _string(json, 'personality'),
    createdAt: _dateTime(json, 'createdAt'),
  );

  final String petNo;
  final PetType petType;
  final String name;
  final String growthStage;
  final String chapterId;
  final int chapterCycle;
  final String? personality;
  final DateTime? createdAt;
}

class CurrentPetView {
  const CurrentPetView({
    required this.hasPet,
    required this.onboardingRequired,
    this.petNo,
    this.petStatus,
    this.pet,
  });

  factory CurrentPetView.fromJson(Json json) => CurrentPetView(
    hasPet: _boolean(json, 'hasPet'),
    onboardingRequired: _boolean(json, 'onboardingRequired', true),
    petNo: _string(json, 'petNo'),
    petStatus: _string(json, 'petStatus'),
    pet: json['pet'] is Map ? PetView.fromJson(_json(json['pet'])) : null,
  );

  final bool hasPet;
  final bool onboardingRequired;
  final String? petNo;
  final String? petStatus;
  final PetView? pet;
}

class ChatPolicyView {
  const ChatPolicyView({
    required this.planCode,
    required this.maxMessageCodePoints,
    required this.dailyLimit,
    required this.dailyUsed,
    required this.dailyRemaining,
    required this.resetAt,
    required this.canSend,
    required this.maxHistoryMessages,
    required this.maxOutputCodePoints,
  });

  factory ChatPolicyView.fromJson(Json json) => ChatPolicyView(
    planCode: _string(json, 'planCode') ?? 'FREE',
    maxMessageCodePoints: _integer(json, 'maxMessageCodePoints'),
    dailyLimit: _integer(json, 'dailyLimit'),
    dailyUsed: _integer(json, 'dailyUsed'),
    dailyRemaining: _integer(json, 'dailyRemaining'),
    resetAt: _dateTime(json, 'resetAt'),
    canSend: _boolean(json, 'canSend'),
    maxHistoryMessages: _integer(json, 'maxHistoryMessages'),
    maxOutputCodePoints: _integer(json, 'maxOutputCodePoints'),
  );

  final String planCode;
  final int maxMessageCodePoints;
  final int dailyLimit;
  final int dailyUsed;
  final int dailyRemaining;
  final DateTime? resetAt;
  final bool canSend;
  final int maxHistoryMessages;
  final int maxOutputCodePoints;
}

class DisplayStateView {
  const DisplayStateView({
    this.title,
    this.description,
    this.expectedReturnText,
  });

  factory DisplayStateView.fromJson(Json json) => DisplayStateView(
    title: _string(json, 'title'),
    description: _string(json, 'description'),
    expectedReturnText: _string(json, 'expectedReturnText'),
  );

  final String? title;
  final String? description;
  final String? expectedReturnText;
}

class QuickReplyView {
  const QuickReplyView({required this.code, required this.text});

  factory QuickReplyView.fromJson(Json json) => QuickReplyView(
    code: _string(json, 'code') ?? '',
    text: _string(json, 'text') ?? '',
  );

  final String code;
  final String text;
}

class PendingDecisionView {
  const PendingDecisionView({
    this.eventRecordId,
    this.eventId,
    this.type,
    this.content,
    this.deadlineAt,
    this.quickReplies = const [],
    this.consumedQuestionKeys = const [],
  });

  factory PendingDecisionView.fromJson(Json json) => PendingDecisionView(
    eventRecordId: json['eventRecordId'] == null
        ? null
        : _integer(json, 'eventRecordId'),
    eventId: _string(json, 'eventId'),
    type: _string(json, 'type'),
    content: _string(json, 'content'),
    deadlineAt: _dateTime(json, 'deadlineAt'),
    quickReplies: _jsonList(json['quickReplies'])
        .map(QuickReplyView.fromJson)
        .where((item) => item.text.isNotEmpty)
        .toList(),
    consumedQuestionKeys: _stringList(json['consumedQuestionKeys']),
  );

  final int? eventRecordId;
  final String? eventId;
  final String? type;
  final String? content;
  final DateTime? deadlineAt;
  final List<QuickReplyView> quickReplies;
  final List<String> consumedQuestionKeys;
}

class ProactiveMessageView {
  const ProactiveMessageView({
    this.messageId,
    this.type,
    required this.content,
    this.relatedMemoryId,
    this.createdAt,
    this.navigationTarget,
    this.eventResultReadAt,
  });

  factory ProactiveMessageView.fromJson(Json json) => ProactiveMessageView(
    messageId: json['messageId'] == null ? null : _integer(json, 'messageId'),
    type: _string(json, 'type'),
    content: _string(json, 'content') ?? '',
    relatedMemoryId: json['relatedMemoryId'] == null
        ? null
        : _integer(json, 'relatedMemoryId'),
    createdAt: _dateTime(json, 'createdAt'),
    navigationTarget: json['navigationTarget'] is Map
        ? ProactiveNavigationTargetView.fromJson(
            _json(json['navigationTarget']),
          )
        : null,
    eventResultReadAt: _dateTime(json, 'eventResultReadAt'),
  );

  final int? messageId;
  final String? type;
  final String content;
  final int? relatedMemoryId;
  final DateTime? createdAt;
  final ProactiveNavigationTargetView? navigationTarget;

  /// Persisted server fact for an event-return message. A static message is not
  /// automatically unread merely because it is still available in state.
  final DateTime? eventResultReadAt;
}

enum ProactiveNavigationType {
  currentEvent,
  historicalEvent,
  diary,
  sharedMemory,
  chatMessage,
  interaction,
  petPreferences,
  relationshipGrowth,
  none,
}

class ProactiveNavigationTargetView {
  const ProactiveNavigationTargetView({
    required this.type,
    this.eventRecordId,
    this.diaryId,
    this.memoryId,
    this.actionable = false,
  });
  factory ProactiveNavigationTargetView.fromJson(Json json) =>
      ProactiveNavigationTargetView(
        type: switch ((_string(json, 'type') ?? 'NONE').toUpperCase()) {
          'CURRENT_EVENT' => ProactiveNavigationType.currentEvent,
          'HISTORICAL_EVENT' => ProactiveNavigationType.historicalEvent,
          'DIARY' => ProactiveNavigationType.diary,
          'SHARED_MEMORY' => ProactiveNavigationType.sharedMemory,
          'CHAT_MESSAGE' => ProactiveNavigationType.chatMessage,
          'INTERACTION' => ProactiveNavigationType.interaction,
          'PET_PREFERENCES' => ProactiveNavigationType.petPreferences,
          'RELATIONSHIP_GROWTH' => ProactiveNavigationType.relationshipGrowth,
          _ => ProactiveNavigationType.none,
        },
        eventRecordId: json['eventRecordId'] == null
            ? null
            : _integer(json, 'eventRecordId'),
        diaryId: json['diaryId'] == null ? null : _integer(json, 'diaryId'),
        memoryId: json['memoryId'] == null ? null : _integer(json, 'memoryId'),
        actionable: _boolean(json, 'actionable'),
      );
  final ProactiveNavigationType type;
  final int? eventRecordId;
  final int? diaryId;
  final int? memoryId;
  final bool actionable;
  bool get isValid => switch (type) {
    ProactiveNavigationType.currentEvent ||
    ProactiveNavigationType.historicalEvent => eventRecordId != null,
    ProactiveNavigationType.diary => diaryId != null,
    ProactiveNavigationType.sharedMemory => memoryId != null,
    ProactiveNavigationType.chatMessage ||
    ProactiveNavigationType.interaction ||
    ProactiveNavigationType.petPreferences ||
    ProactiveNavigationType.relationshipGrowth ||
    ProactiveNavigationType.none => false,
  };
}

class PetStateView {
  const PetStateView({
    required this.petNo,
    required this.location,
    required this.action,
    required this.status,
    required this.energy,
    required this.mood,
    this.stateStartedAt,
    this.stateExpectedEndAt,
    this.nextEventTime,
    this.proactiveMessage,
    this.pendingDecision,
    this.displayState,
    this.scene,
    this.latestInsight,
  });

  factory PetStateView.fromJson(Json json) => PetStateView(
    petNo: _string(json, 'petNo') ?? '',
    location: _string(json, 'location') ?? 'LAKE_HOUSE',
    action: _string(json, 'action') ?? 'IDLE',
    status: _string(json, 'status') ?? 'UNKNOWN',
    energy: _integer(json, 'energy', 100),
    mood: _integer(json, 'mood', 50),
    stateStartedAt: _dateTime(json, 'stateStartedAt'),
    stateExpectedEndAt: _dateTime(json, 'stateExpectedEndAt'),
    nextEventTime: _dateTime(json, 'nextEventTime'),
    proactiveMessage: json['proactiveMessage'] is Map
        ? ProactiveMessageView.fromJson(_json(json['proactiveMessage']))
        : null,
    pendingDecision: json['pendingDecision'] is Map
        ? PendingDecisionView.fromJson(_json(json['pendingDecision']))
        : null,
    displayState: json['displayState'] is Map
        ? DisplayStateView.fromJson(_json(json['displayState']))
        : null,
    scene: json['scene'] is Map
        ? PetSceneView.fromJson(_json(json['scene']))
        : null,
    latestInsight: json['latestInsight'] is Map
        ? HomeInsightView.fromJson(_json(json['latestInsight']))
        : null,
  );

  final String petNo;
  final String location;
  final String action;
  final String status;
  final int energy;
  final int mood;
  final DateTime? stateStartedAt;
  final DateTime? stateExpectedEndAt;
  final DateTime? nextEventTime;
  final ProactiveMessageView? proactiveMessage;
  final PendingDecisionView? pendingDecision;
  final DisplayStateView? displayState;
  final PetSceneView? scene;
  final HomeInsightView? latestInsight;

  String get naturalLocation => WorldDisplayResolver.safeLocation(location);

  String get naturalAction => switch (action) {
    'WALK' => '正在散步',
    'SLEEP' => '正在休息',
    'SIT' => '安静陪着你',
    'OBSERVE' => '认真观察',
    _ => '正在休息',
  };

  String get statusLine => switch (status) {
    'OUTING' ||
    'EXPLORING' ||
    'NORMAL_OUTING' => '$naturalLocation · $naturalAction',
    'PREPARING_OUTING' => '$naturalLocation · $naturalAction',
    'HOME_IDLE_AFTER_EVENT' => '已经回到$naturalLocation',
    'RESTING' => '在$naturalLocation休息',
    _ => '$naturalLocation · $naturalAction',
  };

  String get displayTitle {
    final serverTitle = displayState?.title?.trim();
    if (serverTitle != null && serverTitle.isNotEmpty) return serverTitle;
    return switch (status) {
      'OUTING' || 'EXPLORING' || 'NORMAL_OUTING' => '正在外出',
      'PREPARING_OUTING' => '在$naturalLocation陪着你',
      'HOME_IDLE_AFTER_EVENT' => '已经回家',
      'RESTING' => '安静休息',
      _ => '在$naturalLocation陪着你',
    };
  }

  String get displayDescription {
    final value = displayState?.description?.trim();
    return value == null || value.isEmpty ? '它正在把今天的小事慢慢收进自己的日子里。' : value;
  }

  String get energyMoodText {
    final energyText = energy >= 65 ? '精力充足' : '精力有些疲惫';
    return '$energyText · $naturalMood';
  }

  String get naturalMood => mood >= 70
      ? '心情很好'
      : mood >= 40
      ? '心情平静'
      : '需要陪伴';
}

class HomeInsightView {
  const HomeInsightView({
    required this.id,
    required this.type,
    required this.title,
    required this.text,
    required this.targetType,
    this.sourceType,
    this.sourceId,
    this.targetId,
    this.occurredAt,
  });

  factory HomeInsightView.fromJson(Json json) => HomeInsightView(
    id: _integer(json, 'id'),
    type: _string(json, 'insightType') ?? _string(json, 'type') ?? '',
    title: _string(json, 'title') ?? '',
    text: _string(json, 'text') ?? '',
    targetType: _string(json, 'targetType') ?? '',
    sourceType: _string(json, 'sourceType'),
    sourceId: json['sourceId'] == null ? null : _integer(json, 'sourceId'),
    targetId: json['targetId'] == null ? null : _integer(json, 'targetId'),
    occurredAt: _dateTime(json, 'occurredAt'),
  );

  final int id;
  final String type;
  final String title;
  final String text;
  final String targetType;
  final String? sourceType;
  final int? sourceId;
  final int? targetId;
  final DateTime? occurredAt;
}

class PetSceneView {
  const PetSceneView({
    required this.family,
    required this.timePeriod,
    required this.version,
  });
  factory PetSceneView.fromJson(Json json) => PetSceneView(
    family: _string(json, 'family') ?? 'LAKE_HOUSE',
    timePeriod: _string(json, 'timePeriod') ?? 'DAY',
    version: _integer(json, 'version', 1),
  );
  final String family;
  final String timePeriod;
  final int version;
}

class ProgressView {
  const ProgressView({
    required this.petNo,
    required this.completedDays,
    required this.currentDay,
    required this.totalDays,
    required this.completedEventIds,
  });

  factory ProgressView.fromJson(Json json) => ProgressView(
    petNo: _string(json, 'petNo') ?? '',
    completedDays: _integer(json, 'completedDays'),
    currentDay: _integer(json, 'currentDay', 1),
    totalDays: _integer(json, 'totalDays', 7),
    completedEventIds: (json['completedEventIds'] as List? ?? const [])
        .map((value) => value.toString())
        .toList(),
  );

  final String petNo;
  final int completedDays;
  final int currentDay;
  final int totalDays;
  final List<String> completedEventIds;
}

/// Facts-only profile data. Both profile and growth screens render this same
/// server read model so they cannot derive contradictory companionship values.
class ProfileOverviewView {
  const ProfileOverviewView({
    required this.pet,
    required this.growth,
    required this.milestones,
    this.preferences = const [],
    this.latestSharedMemory,
    this.latestRelationshipMemory,
  });

  factory ProfileOverviewView.fromJson(Json json) => ProfileOverviewView(
    pet: ProfilePetOverviewView.fromJson(_json(json['pet'])),
    growth: ProfileGrowthOverviewView.fromJson(_json(json['growth'])),
    latestSharedMemory: json['latestSharedMemory'] == null
        ? null
        : ProfileSharedMemoryPreviewView.fromJson(
            _json(json['latestSharedMemory']),
          ),
    latestRelationshipMemory: json['latestRelationshipMemory'] == null
        ? null
        : ProfileRelationshipMemoryPreviewView.fromJson(
            _json(json['latestRelationshipMemory']),
          ),
    milestones: _jsonList(
      json['milestones'],
    ).map(ProfileMilestoneView.fromJson).toList(),
    preferences: _jsonList(
      json['preferences'],
    ).map(PetPreferenceView.fromJson).toList(),
  );

  final ProfilePetOverviewView pet;
  final ProfileGrowthOverviewView growth;
  final ProfileSharedMemoryPreviewView? latestSharedMemory;
  final ProfileRelationshipMemoryPreviewView? latestRelationshipMemory;
  final List<ProfileMilestoneView> milestones;
  final List<PetPreferenceView> preferences;
}

class PetPreferenceView {
  const PetPreferenceView({required this.level, required this.text, this.id});

  factory PetPreferenceView.fromJson(Json json) => PetPreferenceView(
    id: json['id'] == null ? null : _integer(json, 'id'),
    level: _string(json, 'level') ?? 'LIKE',
    text: _string(json, 'text') ?? '',
  );

  final int? id;
  final String level;
  final String text;
}

class ProfileSharedMemoryPreviewView {
  const ProfileSharedMemoryPreviewView({
    required this.memoryId,
    required this.title,
    required this.summary,
    String? displaySummary,
    this.occurredAt,
  }) : displaySummary = displaySummary ?? summary;

  factory ProfileSharedMemoryPreviewView.fromJson(Json json) =>
      ProfileSharedMemoryPreviewView(
        memoryId: _integer(json, 'memoryId'),
        title: _string(json, 'title') ?? '共同回忆',
        summary: _string(json, 'summary') ?? '',
        displaySummary:
            _string(json, 'displaySummary') ?? _string(json, 'summary') ?? '',
        occurredAt: _dateTime(json, 'occurredAt'),
      );

  final int memoryId;
  final String title;
  final String summary;
  final String displaySummary;
  final DateTime? occurredAt;
}

class ProfileRelationshipMemoryPreviewView {
  const ProfileRelationshipMemoryPreviewView({
    required this.group,
    required this.content,
  });

  factory ProfileRelationshipMemoryPreviewView.fromJson(Json json) =>
      ProfileRelationshipMemoryPreviewView(
        group: _string(json, 'group') ?? '关于我们',
        content: _string(json, 'content') ?? '',
      );

  final String group;
  final String content;
}

class RelationshipMemoryView {
  const RelationshipMemoryView({
    required this.memoryId,
    required this.group,
    required this.content,
    required this.status,
    required this.confirmed,
    required this.important,
    required this.version,
    this.createdAt,
    this.updatedAt,
  });

  factory RelationshipMemoryView.fromJson(Json json) => RelationshipMemoryView(
    memoryId: _integer(json, 'memoryId'),
    group: _string(json, 'group') ?? '关于我们',
    content: _string(json, 'content') ?? '',
    status: _string(json, 'status') ?? 'CANDIDATE',
    confirmed: _boolean(json, 'confirmed'),
    important: _boolean(json, 'important'),
    version: _integer(json, 'version'),
    createdAt: _dateTime(json, 'createdAt'),
    updatedAt: _dateTime(json, 'updatedAt'),
  );

  final int memoryId;
  final String group;
  final String content;
  final String status;
  final bool confirmed;
  final bool important;
  final int version;
  final DateTime? createdAt;
  final DateTime? updatedAt;
}

class RelationshipMemoryListView {
  const RelationshipMemoryListView(this.items);
  factory RelationshipMemoryListView.fromJson(Json json) =>
      RelationshipMemoryListView(
        _jsonList(json['items']).map(RelationshipMemoryView.fromJson).toList(),
      );
  final List<RelationshipMemoryView> items;
}

class TouchRegionView {
  const TouchRegionView({
    required this.region,
    required this.effectiveAffinity,
    required this.interactionCount,
    required this.habitStage,
  });
  factory TouchRegionView.fromJson(Json json) => TouchRegionView(
    region: _string(json, 'region') ?? '',
    effectiveAffinity: _integer(json, 'effectiveAffinity'),
    interactionCount: _integer(json, 'interactionCount'),
    habitStage: _string(json, 'habitStage') ?? 'NEW',
  );
  final String region;
  final int effectiveAffinity;
  final int interactionCount;
  final String habitStage;
}

class TouchProfileView {
  const TouchProfileView(this.regions);
  factory TouchProfileView.fromJson(Json json) => TouchProfileView(
    _jsonList(json['regions']).map(TouchRegionView.fromJson).toList(),
  );
  final List<TouchRegionView> regions;
}

class CareStateView {
  const CareStateView({
    required this.currentNeed,
    required this.availableActions,
    required this.recommendedActions,
    required this.nextRefreshAt,
    required this.careAvailable,
    this.unavailableReason,
    this.expectedReturnAt,
    this.expectedReturnAtRaw,
    this.returnTimeStatus = 'NOT_APPLICABLE',
  });
  factory CareStateView.fromJson(Json json) => CareStateView(
    currentNeed: _string(json, 'currentNeed') ?? 'NONE',
    availableActions: _stringList(json['availableActions']),
    recommendedActions: _stringList(json['recommendedActions']),
    nextRefreshAt: _dateTime(json, 'nextRefreshAt'),
    careAvailable: _boolean(json, 'careAvailable'),
    unavailableReason: _string(json, 'unavailableReason'),
    expectedReturnAt: _dateTime(json, 'expectedReturnAt'),
    expectedReturnAtRaw: _string(json, 'expectedReturnAt'),
    returnTimeStatus: _string(json, 'returnTimeStatus') ?? 'NOT_APPLICABLE',
  );
  final String currentNeed;
  final List<String> availableActions;
  final List<String> recommendedActions;
  final DateTime? nextRefreshAt;
  final bool careAvailable;
  final String? unavailableReason;
  final DateTime? expectedReturnAt;
  final String? expectedReturnAtRaw;
  final String returnTimeStatus;

  /// The API timestamp carries the pet owner's offset. Keep its wall-clock
  /// fields for presentation instead of converting it to the device timezone.
  DateTime? get expectedReturnWallTime {
    final match = RegExp(
      r'^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})(?::(\d{2}))?',
    ).firstMatch(expectedReturnAtRaw ?? '');
    if (match != null) {
      return DateTime(
        int.parse(match.group(1)!),
        int.parse(match.group(2)!),
        int.parse(match.group(3)!),
        int.parse(match.group(4)!),
        int.parse(match.group(5)!),
        int.parse(match.group(6) ?? '0'),
      );
    }
    return expectedReturnAt?.toLocal();
  }

  DateTime get expectedReturnReferenceTime {
    final match = RegExp(
      r'([+-])(\d{2}):(\d{2})$',
    ).firstMatch(expectedReturnAtRaw ?? '');
    if (match == null) return DateTime.now();
    final minutes =
        int.parse(match.group(2)!) * 60 + int.parse(match.group(3)!);
    final offset = match.group(1) == '-' ? -minutes : minutes;
    return DateTime.now().toUtc().add(Duration(minutes: offset));
  }
}

class CareActionView {
  const CareActionView({
    required this.actionType,
    required this.resultCode,
    required this.reactionCode,
    required this.repeatStage,
    required this.responseText,
    required this.needBefore,
    required this.needAfter,
    required this.emotionAfter,
    required this.effective,
    required this.cooldownUntil,
  });
  factory CareActionView.fromJson(Json json) => CareActionView(
    actionType: _string(json, 'actionType') ?? '',
    resultCode: _string(json, 'resultCode') ?? '',
    reactionCode: _string(json, 'reactionCode') ?? 'NEUTRAL',
    repeatStage: _string(json, 'repeatStage') ?? 'FRESH',
    responseText: _string(json, 'responseText') ?? '',
    needBefore: _string(json, 'needBefore') ?? 'NONE',
    needAfter: _string(json, 'needAfter') ?? 'NONE',
    emotionAfter: _string(json, 'emotionAfter') ?? 'CALM',
    effective: _boolean(json, 'effective'),
    cooldownUntil: _dateTime(json, 'cooldownUntil'),
  );
  final String actionType,
      resultCode,
      reactionCode,
      repeatStage,
      responseText,
      needBefore,
      needAfter,
      emotionAfter;
  final bool effective;
  final DateTime? cooldownUntil;
}

class TouchReactionView {
  const TouchReactionView({
    required this.accepted,
    required this.reactionCode,
    required this.reactionText,
    required this.animationState,
    required this.region,
  });
  factory TouchReactionView.fromJson(Json json) => TouchReactionView(
    accepted: _boolean(json, 'accepted'),
    reactionCode: _string(json, 'reactionCode') ?? '',
    reactionText: _string(json, 'reactionText') ?? '',
    animationState: _string(json, 'animationState') ?? 'IDLE',
    region: _string(json, 'region') ?? '',
  );
  final bool accepted;
  final String reactionCode;
  final String reactionText;
  final String animationState;
  final String region;
}

class ProfilePetOverviewView {
  const ProfilePetOverviewView({
    required this.petNo,
    required this.name,
    required this.personalityDisplayName,
    required this.personalityDescription,
    required this.companionDays,
    required this.relationshipStageDisplayName,
    required this.relationshipStageDescription,
  });

  factory ProfilePetOverviewView.fromJson(Json json) => ProfilePetOverviewView(
    petNo: _string(json, 'petNo') ?? '',
    name: _string(json, 'name') ?? '它',
    personalityDisplayName: _string(json, 'personalityDisplayName') ?? '暂未记录',
    personalityDescription: _string(json, 'personalityDescription') ?? '',
    companionDays: _integer(json, 'companionDays'),
    relationshipStageDisplayName:
        _string(json, 'relationshipStageDisplayName') ?? '关系阶段暂未记录',
    relationshipStageDescription:
        _string(json, 'relationshipStageDescription') ?? '',
  );

  final String petNo;
  final String name;
  final String personalityDisplayName;
  final String personalityDescription;
  final int companionDays;
  final String relationshipStageDisplayName;
  final String relationshipStageDescription;
}

class ProfileGrowthOverviewView {
  const ProfileGrowthOverviewView({
    this.sharedMemoryCount,
    this.confirmedMemoryCount,
    this.completedExperienceCount,
  });

  factory ProfileGrowthOverviewView.fromJson(Json json) =>
      ProfileGrowthOverviewView(
        sharedMemoryCount: json['sharedMemoryCount'] == null
            ? null
            : _integer(json, 'sharedMemoryCount'),
        confirmedMemoryCount: json['confirmedMemoryCount'] == null
            ? null
            : _integer(json, 'confirmedMemoryCount'),
        completedExperienceCount: json['completedExperienceCount'] == null
            ? null
            : _integer(json, 'completedExperienceCount'),
      );

  final int? sharedMemoryCount;
  final int? confirmedMemoryCount;
  final int? completedExperienceCount;
}

class ProfileMilestoneView {
  const ProfileMilestoneView({
    required this.milestoneId,
    required this.title,
    this.occurredAt,
    this.relatedMemoryId,
    this.relatedEventRecordId,
  });

  factory ProfileMilestoneView.fromJson(Json json) => ProfileMilestoneView(
    milestoneId: _string(json, 'milestoneId') ?? '',
    title: _string(json, 'title') ?? '',
    occurredAt: _dateTime(json, 'occurredAt'),
    relatedMemoryId: json['relatedMemoryId'] == null
        ? null
        : _integer(json, 'relatedMemoryId'),
    relatedEventRecordId: json['relatedEventRecordId'] == null
        ? null
        : _integer(json, 'relatedEventRecordId'),
  );

  final String milestoneId;
  final String title;
  final DateTime? occurredAt;
  final int? relatedMemoryId;
  final int? relatedEventRecordId;
}

class EventOption {
  const EventOption({
    required this.optionId,
    required this.text,
    this.enabled = true,
  });
  factory EventOption.fromJson(Json json) => EventOption(
    optionId: _string(json, 'optionId') ?? '',
    text: _string(json, 'text') ?? '',
    enabled: _boolean(json, 'enabled', true),
  );
  final String optionId;
  final String text;
  final bool enabled;
}

class ChatSendCommand {
  const ChatSendCommand({
    required this.petNo,
    required this.content,
    required this.clientRequestId,
    this.source,
    this.eventRecordId,
    this.notificationId,
    this.openTopicId,
    this.memoryId,
    this.optionCode,
  });

  final String petNo;
  final String content;
  final String clientRequestId;
  final String? source;
  final int? eventRecordId;
  final int? notificationId;
  final int? openTopicId;
  final int? memoryId;
  final String? optionCode;
}

class EventAdviceCommand {
  const EventAdviceCommand({
    required this.petNo,
    required this.eventRecordId,
    required this.adviceCode,
    required this.clientRequestId,
  });

  final String petNo;
  final int eventRecordId;
  final String adviceCode;
  final String clientRequestId;
}

class EventContextView {
  const EventContextView({
    required this.currentStage,
    this.location,
    this.npcName,
    this.npcStatus,
    this.npcLocation,
    this.relationshipDelta,
    this.newFacts = const [],
  });

  factory EventContextView.fromJson(Json json) => EventContextView(
    currentStage: _string(json, 'currentStage') ?? '状态正在更新',
    location: WorldDisplayResolver.location(_string(json, 'location')),
    npcName: _string(json, 'npcName'),
    npcStatus: _string(json, 'npcStatus'),
    npcLocation: WorldDisplayResolver.location(_string(json, 'npcLocation')),
    relationshipDelta: json['relationshipDelta'] is num
        ? (json['relationshipDelta'] as num).toInt()
        : null,
    newFacts: _stringList(json['newFacts']),
  );

  final String currentStage;
  final String? location;
  final String? npcName;
  final String? npcStatus;
  final String? npcLocation;
  final int? relationshipDelta;
  final List<String> newFacts;

  bool get hasNpcChange =>
      npcName != null || npcStatus != null || npcLocation != null;
}

class EventView {
  const EventView({
    required this.recordId,
    required this.dayIndex,
    required this.title,
    required this.description,
    required this.status,
    required this.options,
    this.userChoice,
    this.petDecision,
    this.resultText,
    this.context,
    this.actionable = false,
    this.resultReadAt,
  });

  factory EventView.fromJson(Json json) => EventView(
    recordId: _integer(json, 'recordId'),
    dayIndex: _integer(json, 'dayIndex', 1),
    title: _string(json, 'title') ?? '今天的事',
    description: _string(json, 'description') ?? '',
    status: _string(json, 'status') ?? 'UNKNOWN',
    options: _jsonList(json['options'])
        .map(EventOption.fromJson)
        .where((item) => item.optionId.isNotEmpty)
        .toList(),
    userChoice: _string(json, 'userChoice'),
    petDecision: _string(json, 'petDecision'),
    resultText: _string(json, 'resultText'),
    context: json['context'] is Map
        ? EventContextView.fromJson(_json(json['context']))
        : null,
    actionable: _boolean(json, 'actionable'),
    resultReadAt: _dateTime(json, 'resultReadAt'),
  );

  final int recordId;
  final int dayIndex;
  final String title;
  final String description;
  final String status;
  final List<EventOption> options;
  final String? userChoice;
  final String? petDecision;
  final String? resultText;
  final EventContextView? context;
  final bool actionable;
  final DateTime? resultReadAt;

  bool get isCompleted => status == 'COMPLETED';
  bool get isResultRead => resultReadAt != null;

  /// The server is the authority on whether this specific event instance accepts advice.
  /// Do not infer it from an unfinished status: a story can be progressing without a choice.
  bool get canSubmitAdvice =>
      actionable && options.any((option) => option.enabled);
  String get naturalDecision => switch (petDecision) {
    'CAREFUL_OBSERVE' => '小心地靠近观察',
    'DEEP_EXPLORE' => '继续向前探索',
    'STAY_HOME' => '今天留在家里',
    'RESCUE_HOME' => '把小翎带回小屋照顾',
    'HELP_AT_FOREST' => '留在林边帮助小翎',
    'OBSERVE_FROM_DISTANCE' => '保持距离继续观察',
    'STAY_NEAR_LAKE_HOUSE' => '留在湖边小屋附近',
    'RETURN_TO_FOREST' => '回到树林生活',
    'CONTINUE_RECOVERY' => '继续安心恢复',
    'FOLLOW_TRACE_CAREFULLY' => '小心跟随线索',
    'DOCUMENT_WITHOUT_TOUCHING' => '不触碰并记录现场',
    'PRESERVE_SITE_AND_RETURN' => '保留现场后返回',
    null || '' => '故事仍在继续',
    _ => '它做出了自己的选择',
  };
}

class ReplyView {
  const ReplyView({
    required this.reply,
    required this.remainingReplies,
    required this.memoryCreated,
    this.lifeState,
    this.suggestedAction,
    this.userCreatedAt,
    this.replyCreatedAt,
    this.safetyDecision,
    this.safetyMessage,
    this.safetyReasonCode,
    this.safetyFeedbackToken,
    this.chatPolicy,
    this.safetyAuditId,
    this.requestId,
    this.safetyCategory,
    this.safetyCreatedAt,
  });
  factory ReplyView.fromJson(Json json) => ReplyView(
    reply: _string(json, 'reply') ?? '',
    remainingReplies: _integer(json, 'remainingReplies'),
    memoryCreated: _boolean(json, 'memoryCreated'),
    lifeState: _string(json, 'lifeState'),
    suggestedAction: _string(json, 'suggestedAction'),
    userCreatedAt: _dateTime(json, 'userCreatedAt'),
    replyCreatedAt: _dateTime(json, 'replyCreatedAt'),
    safetyDecision: _string(json, 'safetyDecision'),
    safetyMessage: _string(json, 'safetyMessage'),
    safetyReasonCode: _string(json, 'safetyReasonCode'),
    safetyFeedbackToken: _string(json, 'safetyFeedbackToken'),
    chatPolicy: json['chatPolicy'] is Map
        ? ChatPolicyView.fromJson(_json(json['chatPolicy']))
        : null,
    safetyAuditId:
        _string(json, 'safetyAuditId') ?? _string(json, 'safetyFeedbackToken'),
    requestId: _string(json, 'requestId'),
    safetyCategory: _string(json, 'safetyCategory'),
    safetyCreatedAt: _dateTime(json, 'safetyCreatedAt'),
  );
  final String reply;
  final int remainingReplies;
  final bool memoryCreated;
  final String? lifeState;
  final String? suggestedAction;
  final DateTime? userCreatedAt;
  final DateTime? replyCreatedAt;
  final String? safetyDecision;
  final String? safetyMessage;
  final String? safetyReasonCode;
  final String? safetyFeedbackToken;
  final ChatPolicyView? chatPolicy;
  final String? safetyAuditId;
  final String? requestId;
  final String? safetyCategory;
  final DateTime? safetyCreatedAt;

  bool get interceptedBySafety => const {
    'SAFE_RESPONSE',
    'BLOCK',
    'CRISIS_SUPPORT',
  }.contains(safetyDecision);
}

class SafetyFeedbackCommand {
  const SafetyFeedbackCommand({
    required this.safetyAuditId,
    required this.feedbackType,
    required this.source,
    this.requestId,
    this.userComment,
  });

  final String safetyAuditId;
  final String? requestId;
  final String feedbackType;
  final String source;
  final String? userComment;
}

class SafetyFeedbackView {
  const SafetyFeedbackView({required this.success, required this.feedbackId});

  factory SafetyFeedbackView.fromJson(Json json) => SafetyFeedbackView(
    success: _boolean(json, 'success'),
    feedbackId: _string(json, 'feedbackId') ?? '',
  );

  final bool success;
  final String feedbackId;
}

enum ChatRole { user, pet, system }

enum ChatMessageDeliveryStatus { sending, sent, failed }

enum ChatMessageFailureType {
  retryable,
  nonRetryable,
  authRequired,
  safetyBlocked,
  quotaExhausted,
  contentInvalid,
}

ChatRole parseChatRole(Object? raw) {
  final normalized = raw?.toString().trim().toUpperCase();
  return switch (normalized) {
    'USER' || 'HUMAN' || 'OWNER' => ChatRole.user,
    'PET' || 'ASSISTANT' => ChatRole.pet,
    'SYSTEM' => ChatRole.system,
    _ => _unknownChatRole(raw),
  };
}

ChatRole _unknownChatRole(Object? raw) {
  if (kDebugMode) {
    debugPrint(
      '[ChatRole] Unknown or empty role ${raw == null ? '<null>' : '"$raw"'}; '
      'rendering as SYSTEM.',
    );
  }
  return ChatRole.system;
}

class ChatMessageView {
  const ChatMessageView({
    this.messageId,
    this.requestId,
    this.localMessageId,
    required this.role,
    required this.content,
    required this.messageType,
    this.createdAt,
    this.localOnly = false,
    this.deliveryStatus,
    this.failureType,
    this.failureCode,
    this.source,
    this.eventRecordId,
    this.notificationId,
    this.openTopicId,
    this.memoryId,
    this.optionCode,
    this.navigationTarget,
    this.insightType,
    this.insightSourceType,
    this.insightSourceId,
  });

  factory ChatMessageView.fromJson(Json json) {
    final role = parseChatRole(json['role']);
    return ChatMessageView(
      messageId: json['messageId'] == null ? null : _integer(json, 'messageId'),
      requestId: _string(json, 'requestId'),
      role: role,
      content: _string(json, 'content') ?? '',
      messageType: _string(json, 'messageType') ?? 'NORMAL',
      createdAt: _dateTime(json, 'createdAt'),
      navigationTarget: json['navigationTarget'] is Map
          ? ProactiveNavigationTargetView.fromJson(
              _json(json['navigationTarget']),
            )
          : null,
      insightType: _string(json, 'insightType'),
      insightSourceType: _string(json, 'sourceType'),
      insightSourceId: json['sourceId'] == null
          ? null
          : _integer(json, 'sourceId'),
      deliveryStatus: role == ChatRole.user
          ? ChatMessageDeliveryStatus.sent
          : null,
    );
  }

  final int? messageId;
  final String? requestId;
  final String? localMessageId;
  final ChatRole role;
  final String content;
  final String messageType;
  final DateTime? createdAt;
  final bool localOnly;
  final ChatMessageDeliveryStatus? deliveryStatus;
  final ChatMessageFailureType? failureType;
  final String? failureCode;
  final String? source;
  final int? eventRecordId;
  final int? notificationId;
  final int? openTopicId;
  final int? memoryId;
  final String? optionCode;
  final ProactiveNavigationTargetView? navigationTarget;
  final String? insightType;
  final String? insightSourceType;
  final int? insightSourceId;

  int? get serverMessageId => messageId;
  String? get clientRequestId => requestId;

  bool get isUser => role == ChatRole.user;
  bool get isPet => role == ChatRole.pet;
  bool get isSystem => role == ChatRole.system;
  bool get isStory =>
      isPet &&
      (insightType == 'STORY_EVENT' ||
          const {
            'STORY_EVENT',
            'EVENT_PROPOSAL',
            'EVENT_RETURN',
          }.contains(messageType));
  bool get isInsight =>
      isPet &&
      const {
        'PET_PREFERENCE',
        'INTERACTION_HABIT',
        'RELATIONSHIP_CHANGE',
      }.contains(insightType ?? messageType);
  String? get insightLabel => switch (insightType ?? messageType) {
    'PET_PREFERENCE' => '它形成了新的喜好',
    'INTERACTION_HABIT' => '你们形成了新的互动习惯',
    'RELATIONSHIP_CHANGE' => '你们之间有了点变化',
    _ => null,
  };
  bool get retryableFailure =>
      isUser &&
      deliveryStatus == ChatMessageDeliveryStatus.failed &&
      failureType == ChatMessageFailureType.retryable;

  ChatMessageView withDelivery(
    ChatMessageDeliveryStatus status, {
    ChatMessageFailureType? failureType,
    String? failureCode,
    DateTime? createdAt,
    bool? localOnly,
  }) => ChatMessageView(
    messageId: messageId,
    requestId: requestId,
    localMessageId: localMessageId,
    role: role,
    content: content,
    messageType: messageType,
    createdAt: createdAt ?? this.createdAt,
    localOnly: localOnly ?? this.localOnly,
    deliveryStatus: status,
    failureType: status == ChatMessageDeliveryStatus.failed
        ? failureType
        : null,
    failureCode: status == ChatMessageDeliveryStatus.failed
        ? failureCode
        : null,
    source: source,
    eventRecordId: eventRecordId,
    notificationId: notificationId,
    openTopicId: openTopicId,
    memoryId: memoryId,
    optionCode: optionCode,
    navigationTarget: navigationTarget,
    insightType: insightType,
    insightSourceType: insightSourceType,
    insightSourceId: insightSourceId,
  );

  String get stableKey {
    if (messageId != null) return 'id:$messageId';
    if (localMessageId != null && localMessageId!.isNotEmpty) {
      return 'local:$localMessageId';
    }
    if (requestId != null && requestId!.isNotEmpty) return 'request:$requestId';
    return 'fallback:${role.name}|$messageType|${createdAt?.toIso8601String()}|$content';
  }
}

List<ChatMessageView> deduplicateMessages(Iterable<ChatMessageView> messages) {
  final result = <ChatMessageView>[];
  final keys = <String>{};
  for (final message in messages) {
    if (keys.add(message.stableKey)) result.add(message);
  }
  result.sort((left, right) {
    final leftDate = left.createdAt ?? DateTime.fromMillisecondsSinceEpoch(0);
    final rightDate = right.createdAt ?? DateTime.fromMillisecondsSinceEpoch(0);
    return leftDate.compareTo(rightDate);
  });
  return result;
}

class ChatHistoryView {
  const ChatHistoryView({
    required this.petNo,
    required this.lifeState,
    required this.messages,
  });
  factory ChatHistoryView.fromJson(Json json) => ChatHistoryView(
    petNo: _string(json, 'petNo') ?? '',
    lifeState: _string(json, 'lifeState') ?? '',
    messages: deduplicateMessages(
      _jsonList(json['messages']).map(ChatMessageView.fromJson),
    ),
  );
  final String petNo;
  final String lifeState;
  final List<ChatMessageView> messages;
}

class DiarySummaryView {
  const DiarySummaryView({
    required this.diaryDate,
    required this.title,
    required this.preview,
    required this.hasPetEvent,
    required this.hasUserEvent,
    this.createdAt,
    this.readAt,
    this.diaryId,
    this.memoryType,
    this.generationReason,
    this.read = false,
    this.favorite = false,
  });
  factory DiarySummaryView.fromJson(Json json) => DiarySummaryView(
    diaryDate: _string(json, 'diaryDate') ?? _string(json, 'date') ?? '',
    title: _string(json, 'title') ?? '共同回忆',
    preview: _string(json, 'preview') ?? _string(json, 'content') ?? '',
    hasPetEvent: _boolean(json, 'hasPetEvent'),
    hasUserEvent: _boolean(json, 'hasUserEvent'),
    createdAt: _dateTime(json, 'createdAt'),
    readAt: _dateTime(json, 'readAt'),
    diaryId: json['diaryId'] == null ? null : _integer(json, 'diaryId'),
    memoryType: _string(json, 'memoryType'),
    generationReason: _string(json, 'generationReason'),
    read: _boolean(json, 'read') || _dateTime(json, 'readAt') != null,
    favorite: _boolean(json, 'favorite'),
  );
  final String diaryDate;
  final String title;
  final String preview;
  final bool hasPetEvent;
  final bool hasUserEvent;
  final DateTime? createdAt;
  final DateTime? readAt;
  final int? diaryId;
  final String? memoryType;
  final String? generationReason;
  final bool read;
  final bool favorite;

  DiarySummaryView copyWith({bool? read, bool? favorite}) => DiarySummaryView(
    diaryDate: diaryDate,
    title: title,
    preview: preview,
    hasPetEvent: hasPetEvent,
    hasUserEvent: hasUserEvent,
    createdAt: createdAt,
    readAt: readAt,
    diaryId: diaryId,
    memoryType: memoryType,
    generationReason: generationReason,
    read: read ?? this.read,
    favorite: favorite ?? this.favorite,
  );

  /// Prefer the explicit shared-memory type. Old diary-shaped responses only
  /// use their legacy event flags when the type was not supplied at all.
  SharedMemoryKind get sharedMemoryKind {
    final type = memoryType?.trim().toUpperCase();
    if (type != null && type.isNotEmpty) {
      return switch (type) {
        'EVENT' => SharedMemoryKind.event,
        'COMPANION' => SharedMemoryKind.companion,
        'RELATIONSHIP' => SharedMemoryKind.relationship,
        _ => SharedMemoryKind.unknown,
      };
    }
    if (hasPetEvent) return SharedMemoryKind.event;
    if (hasUserEvent) return SharedMemoryKind.relationship;
    return SharedMemoryKind.companion;
  }
}

class TimelineView {
  const TimelineView({required this.items, this.nextCursor});
  factory TimelineView.fromJson(Json json) => TimelineView(
    items: _jsonList(json['items']).map(TimelineItemView.fromJson).toList(),
    nextCursor: _string(json, 'nextCursor'),
  );
  final List<TimelineItemView> items;
  final String? nextCursor;
}

class TimelineItemView {
  const TimelineItemView({
    required this.id,
    required this.timelineType,
    required this.subType,
    required this.occurredAt,
    required this.title,
    required this.summary,
    required this.sourceLabel,
    required this.targetType,
    required this.targetId,
    required this.favorite,
  });
  factory TimelineItemView.fromJson(Json json) => TimelineItemView(
    id: _string(json, 'id') ?? '',
    timelineType: _string(json, 'timelineType') ?? '',
    subType: _string(json, 'subType') ?? '',
    occurredAt: _dateTime(json, 'occurredAt'),
    title: _string(json, 'title') ?? '',
    summary: _string(json, 'summary') ?? '',
    sourceLabel: _string(json, 'sourceLabel') ?? '',
    targetType: _string(json, 'targetType') ?? '',
    targetId: _integer(json, 'targetId'),
    favorite: _boolean(json, 'favorite'),
  );
  final String id;
  final String timelineType;
  final String subType;
  final DateTime? occurredAt;
  final String title;
  final String summary;
  final String sourceLabel;
  final String targetType;
  final int targetId;
  final bool favorite;
}

/// `RELATIONSHIP` remains parseable for a future server response, but current
/// shared-memory production only exposes EVENT and COMPANION to the product.
enum SharedMemoryKind { event, companion, relationship, unknown }

class DiaryListView {
  const DiaryListView(this.items);
  factory DiaryListView.fromJson(Json json) {
    final primary = _jsonList(json['items']);
    final legacy = _jsonList(json['diaries']);
    return DiaryListView(
      (primary.isNotEmpty ? primary : legacy)
          .map(DiarySummaryView.fromJson)
          .toList(),
    );
  }
  final List<DiarySummaryView> items;
}

class DiaryEventDetailView {
  const DiaryEventDetailView({
    required this.title,
    this.userAdvice,
    this.petDecision,
    this.resultText,
    this.location,
    this.locationCode,
    this.locationDisplayName,
    this.npcName,
    this.npcStatus,
    this.npcLocation,
    this.relationshipDelta,
    this.newFacts = const [],
  });

  factory DiaryEventDetailView.fromJson(Json json) => DiaryEventDetailView(
    title: _string(json, 'title') ?? '今天的经历',
    userAdvice: _string(json, 'userAdvice'),
    petDecision: _string(json, 'petDecision'),
    resultText: _string(json, 'resultText'),
    locationCode: _string(json, 'locationCode'),
    locationDisplayName: _string(json, 'locationDisplayName'),
    location: _resolveDiaryLocation(json),
    npcName: _string(json, 'npcName'),
    npcStatus: _string(json, 'npcStatus'),
    npcLocation: WorldDisplayResolver.location(_string(json, 'npcLocation')),
    relationshipDelta: json['relationshipDelta'] is num
        ? (json['relationshipDelta'] as num).toInt()
        : null,
    newFacts: _stringList(json['newFacts']),
  );

  final String title;
  final String? userAdvice;
  final String? petDecision;
  final String? resultText;
  final String? location;
  final String? locationCode;
  final String? locationDisplayName;
  final String? npcName;
  final String? npcStatus;
  final String? npcLocation;
  final int? relationshipDelta;
  final List<String> newFacts;

  bool get hasNpcChange =>
      npcName != null || npcStatus != null || npcLocation != null;

  bool get hasPresentationInfo =>
      userAdvice != null ||
      petDecision != null ||
      resultText != null ||
      location != null ||
      hasNpcChange ||
      newFacts.isNotEmpty;
}

class DiaryUserMomentView {
  const DiaryUserMomentView({this.summary, this.outcome, this.emotion});

  factory DiaryUserMomentView.fromJson(Json json) => DiaryUserMomentView(
    summary: _string(json, 'summary'),
    outcome: _string(json, 'outcome'),
    emotion: _string(json, 'emotion'),
  );

  final String? summary;
  final String? outcome;
  final String? emotion;

  String? get naturalEmotion => switch (emotion) {
    'HAPPY' => '开心',
    'HOPEFUL' => '期待',
    'RELIEVED' => '放松',
    'CARING' => '关心',
    'THOUGHTFUL' => '沉思',
    'WORRIED' => '担心',
    'TIRED' => '疲惫',
    'CALM' => '平静',
    'BRAVE' => '勇敢',
    'STEADY' => '安定',
    'WARM' => '温暖',
    null || '' => null,
    _ => null,
  };
}

class DiaryDetailView {
  const DiaryDetailView({
    required this.diaryDate,
    required this.title,
    required this.content,
    this.emotion,
    this.createdAt,
    this.readAt,
    this.diaryId,
    this.events = const [],
    this.userMoments = const [],
    this.sharedMoments = const [],
    this.favorite = false,
  });
  factory DiaryDetailView.fromJson(Json json) => DiaryDetailView(
    diaryDate: _string(json, 'diaryDate') ?? '',
    title: _string(json, 'title') ?? '共同回忆',
    content: _string(json, 'content') ?? '',
    emotion: _string(json, 'emotion'),
    createdAt: _dateTime(json, 'createdAt'),
    readAt: _dateTime(json, 'readAt'),
    diaryId: json['diaryId'] == null ? null : _integer(json, 'diaryId'),
    events: _jsonList(
      json['events'],
    ).map(DiaryEventDetailView.fromJson).toList(),
    userMoments: _jsonList(
      json['userMoments'],
    ).map(DiaryUserMomentView.fromJson).toList(),
    sharedMoments: _stringList(json['sharedMoments']),
    favorite: _boolean(json, 'favorite'),
  );
  final String diaryDate;
  final String title;
  final String content;
  final String? emotion;
  final DateTime? createdAt;
  final DateTime? readAt;
  final int? diaryId;
  final List<DiaryEventDetailView> events;
  final List<DiaryUserMomentView> userMoments;
  final List<String> sharedMoments;
  final bool favorite;

  DiaryDetailView copyWith({bool? favorite}) => DiaryDetailView(
    diaryDate: diaryDate,
    title: title,
    content: content,
    emotion: emotion,
    createdAt: createdAt,
    readAt: readAt,
    diaryId: diaryId,
    events: events,
    userMoments: userMoments,
    sharedMoments: sharedMoments,
    favorite: favorite ?? this.favorite,
  );

  String get naturalEmotion => switch (emotion) {
    'BRAVE' => '勇敢',
    'STEADY' => '安定',
    'WARM' => '温暖',
    'HAPPY' => '开心',
    'HOPEFUL' => '期待',
    'RELIEVED' => '放松',
    'CARING' => '关心',
    'THOUGHTFUL' => '沉思',
    'CALM' => '平静',
    _ => '平静',
  };
}

class DiaryFavoriteView {
  const DiaryFavoriteView({required this.diaryDate, required this.favorite});

  factory DiaryFavoriteView.fromJson(Json json) => DiaryFavoriteView(
    diaryDate: _string(json, 'diaryDate') ?? '',
    favorite: _boolean(json, 'favorite'),
  );

  final String diaryDate;
  final bool favorite;
}

class ChoiceResult {
  const ChoiceResult({required this.event, required this.state});
  factory ChoiceResult.fromJson(Json json) => ChoiceResult(
    event: EventView.fromJson(_json(json['event'])),
    state: PetStateView.fromJson(_json(json['state'])),
  );
  final EventView event;
  final PetStateView state;
}

class AiStatusView {
  const AiStatusView({required this.dailyReplyLimit, required this.available});
  factory AiStatusView.fromJson(Json json) => AiStatusView(
    dailyReplyLimit: _integer(json, 'dailyReplyLimit'),
    available: _boolean(json, 'available', _boolean(json, 'enabled')),
  );
  final int dailyReplyLimit;
  final bool available;
}

class AiUsageView {
  const AiUsageView({required this.requestCount});
  factory AiUsageView.fromJson(Json json) =>
      AiUsageView(requestCount: _integer(json, 'requestCount'));
  final int requestCount;
}

class HealthView {
  const HealthView({required this.status, required this.service, this.time});
  factory HealthView.fromJson(Json json) => HealthView(
    status: _string(json, 'status') ?? 'UNKNOWN',
    service: _string(json, 'service') ?? '',
    time: _dateTime(json, 'time'),
  );
  final String status;
  final String service;
  final DateTime? time;
}
