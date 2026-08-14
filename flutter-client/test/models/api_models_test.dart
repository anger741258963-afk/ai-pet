import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/models/api_models.dart';
import 'package:virtual_ai_pet/models/pet_type.dart';

void main() {
  test(
    'pet type reads the current contract and falls back to DOG for old data',
    () {
      expect(
        PetView.fromJson({'petNo': 'PET_CAT', 'petType': 'CAT'}).petType,
        PetType.cat,
      );
      expect(PetView.fromJson({'petNo': 'PET_OLD'}).petType, PetType.dog);
    },
  );

  test('care state keeps server action string arrays', () {
    final value = CareStateView.fromJson({
      'currentNeed': 'HUNGRY',
      'availableActions': ['FEED', 'PLAY'],
      'recommendedActions': ['FEED'],
      'careAvailable': true,
    });

    expect(value.availableActions, ['FEED', 'PLAY']);
    expect(value.recommendedActions, ['FEED']);
  });

  test('care state parses structured outing availability', () {
    final value = CareStateView.fromJson({
      'currentNeed': 'NONE',
      'careAvailable': false,
      'unavailableReason': 'PET_OUTING',
      'expectedReturnAt': '2026-07-24T09:00:00+08:00',
      'returnTimeStatus': 'ESTIMATED',
    });

    expect(value.unavailableReason, 'PET_OUTING');
    expect(value.expectedReturnAt, isNotNull);
    expect(value.expectedReturnWallTime, DateTime(2026, 7, 24, 9));
    expect(value.returnTimeStatus, 'ESTIMATED');
  });

  test('care action keeps semantic reaction and repeat stage', () {
    final value = CareActionView.fromJson({
      'actionType': 'TOUCH_HEAD',
      'resultCode': 'NEED_MATCHED',
      'reactionCode': 'ENJOYED',
      'repeatStage': 'FRESH',
      'responseText': '它舒服地眯起了眼睛。',
      'needBefore': 'WANTS_COMPANY',
      'needAfter': 'NONE',
      'emotionAfter': 'CALM',
      'effective': true,
    });

    expect(value.reactionCode, 'ENJOYED');
    expect(value.repeatStage, 'FRESH');
  });

  test(
    'reply parses structured safety decision without creating chat roles',
    () {
      final reply = ReplyView.fromJson({
        'reply': '',
        'remainingReplies': 30,
        'memoryCreated': false,
        'safetyDecision': 'CRISIS_SUPPORT',
        'safetyMessage': '请先联系身边可信任的人。',
        'safetyReasonCode': 'IMMINENT_SELF_HARM',
        'safetyFeedbackToken': 'feedback',
      });

      expect(reply.interceptedBySafety, isTrue);
      expect(reply.safetyDecision, 'CRISIS_SUPPORT');
      expect(reply.safetyFeedbackToken, 'feedback');
    },
  );

  test('pet state parses display, proactive message and pending decision', () {
    final state = PetStateView.fromJson({
      'petNo': 'PET_1',
      'location': 'MIST_FOREST',
      'action': 'OBSERVE',
      'status': 'PREPARING_OUTING',
      'energy': 70,
      'mood': 61,
      'scene': {'family': 'MIST_FOREST', 'timePeriod': 'SUNSET', 'version': 1},
      'displayState': {'title': '正在观察', 'description': '它在认真看。'},
      'proactiveMessage': {
        'messageId': 3,
        'type': 'EVENT_RETURN',
        'content': '我回来了。',
      },
      'pendingDecision': {
        'eventRecordId': 9,
        'eventId': 'D01_FOREST_BLUE_LIGHT',
        'type': 'OUTING_PROPOSAL',
        'content': '要去看看吗？',
        'quickReplies': [
          {'code': 'YES', 'text': '小心一点'},
        ],
      },
    });

    expect(state.displayTitle, '正在观察');
    expect(state.proactiveMessage?.content, '我回来了。');
    expect(state.pendingDecision?.quickReplies.single.text, '小心一点');
    expect(state.pendingDecision?.eventId, 'D01_FOREST_BLUE_LIGHT');
    expect(state.statusLine, '薄雾树林 · 认真观察');
    expect(state.scene?.family, 'MIST_FOREST');
    expect(state.scene?.timePeriod, 'SUNSET');
    expect(state.scene?.version, 1);
  });

  test('unknown display state safely falls back to natural copy', () {
    final state = PetStateView.fromJson({'status': 'NEW_UNKNOWN_STATE'});
    expect(state.displayTitle, '在湖边小屋陪着你');
    expect(state.displayDescription, isNotEmpty);
  });

  test('pet state parses one structured home insight target', () {
    final state = PetStateView.fromJson({
      'petNo': 'PET_1',
      'latestInsight': {
        'id': 19,
        'insightType': 'PET_PREFERENCE',
        'sourceType': 'PET_SELF_PREFERENCE',
        'sourceId': 73,
        'title': '关于栗子的新发现',
        'text': '它好像越来越喜欢和你一起玩了。',
        'targetType': 'PET_PREFERENCES',
        'targetId': 19,
      },
    });

    expect(state.latestInsight?.id, 19);
    expect(state.latestInsight?.type, 'PET_PREFERENCE');
    expect(state.latestInsight?.sourceType, 'PET_SELF_PREFERENCE');
    expect(state.latestInsight?.sourceId, 73);
    expect(state.latestInsight?.targetType, 'PET_PREFERENCES');
    expect(state.latestInsight?.text, '它好像越来越喜欢和你一起玩了。');
  });

  test(
    'profile overview keeps profile and growth facts in one server model',
    () {
      final overview = ProfileOverviewView.fromJson({
        'pet': {
          'petNo': 'PET_1',
          'name': '栗子',
          'personalityDisplayName': '温柔',
          'personalityDescription': '认真听你说话。',
          'companionDays': 12,
          'relationshipStageDisplayName': '正在慢慢熟悉彼此',
          'relationshipStageDescription': '正在形成自己的生活节奏。',
        },
        'growth': {
          'sharedMemoryCount': 2,
          'confirmedMemoryCount': 3,
          'completedExperienceCount': 1,
        },
        'latestSharedMemory': {
          'memoryId': 8,
          'title': '门外的蓝色微光',
          'summary': '它把看见的微光告诉了你。',
          'displaySummary': '你和栗子一起在门外看见了蓝色微光。',
          'occurredAt': '2026-07-18T09:00:00+08:00',
        },
        'latestRelationshipMemory': {'group': '关于你', 'content': '你喜欢安静的地方。'},
        'milestones': [
          {
            'milestoneId': 'MEM_8',
            'title': '门外的蓝色微光',
            'occurredAt': '2026-07-18T09:00:00+08:00',
            'relatedMemoryId': 8,
          },
        ],
        'preferences': [
          {'id': 4, 'level': 'LIKE', 'text': '安静地陪伴'},
        ],
      });

      expect(overview.pet.companionDays, 12);
      expect(overview.growth.sharedMemoryCount, 2);
      expect(overview.growth.confirmedMemoryCount, 3);
      expect(overview.latestSharedMemory?.memoryId, 8);
      expect(overview.latestSharedMemory?.summary, '它把看见的微光告诉了你。');
      expect(overview.latestSharedMemory?.displaySummary, '你和栗子一起在门外看见了蓝色微光。');
      expect(overview.latestRelationshipMemory?.group, '关于你');
      expect(overview.latestRelationshipMemory?.content, '你喜欢安静的地方。');
      expect(overview.milestones.single.relatedMemoryId, 8);
      expect(overview.milestones.single.relatedEventRecordId, isNull);
      expect(overview.preferences.single.text, '安静地陪伴');
      expect(overview.preferences.single.level, 'LIKE');
    },
  );

  test('messages deduplicate by messageId then requestId', () {
    final messages = deduplicateMessages(const [
      ChatMessageView(
        messageId: 1,
        role: ChatRole.user,
        content: 'a',
        messageType: 'NORMAL',
      ),
      ChatMessageView(
        messageId: 1,
        role: ChatRole.user,
        content: 'a duplicate',
        messageType: 'NORMAL',
      ),
      ChatMessageView(
        requestId: 'r1',
        role: ChatRole.pet,
        content: 'b',
        messageType: 'NORMAL',
      ),
      ChatMessageView(
        requestId: 'r1',
        role: ChatRole.pet,
        content: 'b',
        messageType: 'NORMAL',
      ),
    ]);
    expect(messages, hasLength(2));
  });

  test(
    'reply timestamps preserve server ISO offsets for local calibration',
    () {
      final reply = ReplyView.fromJson({
        'reply': '我还没决定。',
        'remainingReplies': 29,
        'memoryCreated': false,
        'userCreatedAt': '2026-07-18T18:53:01+08:00',
        'replyCreatedAt': '2026-07-18T18:53:02+08:00',
      });

      expect(reply.userCreatedAt, DateTime.parse('2026-07-18T18:53:01+08:00'));
      expect(reply.replyCreatedAt, DateTime.parse('2026-07-18T18:53:02+08:00'));
    },
  );

  test('chat roles normalize legacy aliases without defaulting to pet', () {
    for (final value in const ['USER', 'user', 'HUMAN', 'OWNER']) {
      expect(
        ChatMessageView.fromJson({
          'role': value,
          'content': '用户消息',
          'messageType': 'NORMAL',
        }).role,
        ChatRole.user,
      );
    }
    for (final value in const ['PET', 'pet', 'ASSISTANT', 'assistant']) {
      expect(
        ChatMessageView.fromJson({
          'role': value,
          'content': '宠物消息',
          'messageType': 'NORMAL',
        }).role,
        ChatRole.pet,
      );
    }
    for (final value in const ['SYSTEM', 'system', 'UNKNOWN_LEGACY_ROLE']) {
      expect(
        ChatMessageView.fromJson({
          'role': value,
          'content': '系统消息',
          'messageType': 'NORMAL',
        }).role,
        ChatRole.system,
      );
    }
    expect(
      ChatMessageView.fromJson({
        'content': '缺少角色',
        'messageType': 'NORMAL',
      }).role,
      ChatRole.system,
    );
  });

  test('diary list and detail models parse nullable content', () {
    final list = DiaryListView.fromJson({
      'items': [
        {
          'diaryDate': '2026-07-16',
          'title': '一天',
          'preview': '摘要',
          'createdAt': '2026-07-16T21:05:00',
          'read': true,
        },
      ],
    });
    final detail = DiaryDetailView.fromJson({
      'diaryDate': '2026-07-16',
      'title': '一天',
      'content': '正文',
      'emotion': 'WARM',
      'events': [
        {
          'title': '受伤的小翎',
          'userAdvice': '把小翎带回小屋照顾',
          'relationshipDelta': 30,
          'newFacts': ['小翎愿意接受帮助'],
        },
      ],
    });
    expect(list.items.single.preview, '摘要');
    expect(list.items.single.read, isTrue);
    expect(list.items.single.createdAt, isNotNull);
    expect(detail.naturalEmotion, '温暖');
    expect(detail.events.single.userAdvice, '把小翎带回小屋照顾');
    expect(detail.events.single.relationshipDelta, 30);
    expect(detail.events.single.newFacts, ['小翎愿意接受帮助']);
  });

  test(
    'diary display fields hide internal location codes and retain read data',
    () {
      final list = DiaryListView.fromJson({
        'items': [
          {
            'diaryId': 42,
            'diaryDate': '2026-07-16',
            'title': '一天',
            'preview': '摘要',
            'readAt': '2026-07-16T21:05:00+08:00',
          },
        ],
      });
      final detail = DiaryDetailView.fromJson({
        'diaryId': 42,
        'diaryDate': '2026-07-16',
        'title': '一天',
        'content': '正文',
        'events': [
          {'title': '林边的光', 'locationCode': 'MIST_FOREST_EDGE'},
          {'title': '未知地点', 'locationCode': 'UNMAPPED_INTERNAL_CODE'},
        ],
      });

      expect(list.items.single.diaryId, 42);
      expect(list.items.single.read, isTrue);
      expect(list.items.single.readAt, isNotNull);
      expect(detail.events.first.location, '薄雾树林边缘');
      expect(detail.events.last.location, isNull);
      expect(detail.events.last.location, isNot('UNMAPPED_INTERNAL_CODE'));
    },
  );

  test('event context parses only server presentation fields', () {
    final event = EventView.fromJson({
      'recordId': 9,
      'status': 'COMPLETED',
      'context': {
        'currentStage': '这段经历已完成',
        'location': '薄雾树林边缘',
        'npcName': '小翎',
        'relationshipDelta': 15,
        'newFacts': ['在林边留下了食物和水'],
      },
    });

    expect(event.context?.currentStage, '这段经历已完成');
    expect(event.context?.hasNpcChange, isTrue);
    expect(event.context?.newFacts, ['在林边留下了食物和水']);
  });

  test(
    'only an actionable server event with enabled options accepts advice',
    () {
      const progressing = EventView(
        recordId: 10,
        dayIndex: 2,
        title: '受伤的小翎',
        description: '它正在处理这件事。',
        status: 'EXECUTING',
        options: [EventOption(optionId: 'BE_CAREFUL', text: '可以去，但要小心')],
      );
      const actionable = EventView(
        recordId: 11,
        dayIndex: 2,
        title: '受伤的小翎',
        description: '它正在等你的建议。',
        status: 'WAITING_USER_CHOICE',
        options: [EventOption(optionId: 'TAKE_HOME', text: '把它带回来照顾')],
        actionable: true,
      );

      expect(progressing.canSubmitAdvice, isFalse);
      expect(actionable.canSubmitAdvice, isTrue);
    },
  );
}
