import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/features/chat/chat_presentation.dart';
import 'package:virtual_ai_pet/features/home/event_presentation.dart';
import 'package:virtual_ai_pet/features/home/home_state.dart';
import 'package:virtual_ai_pet/models/api_models.dart';

void main() {
  const resolver = ChatPresentationResolver();

  test('header only presents location and compact action', () {
    final result = resolver.header(_snapshot());

    expect(result.statusLine, '湖边小屋 · 正在休息');
    expect(result.statusLine, isNot(contains('考虑要不要外出')));
  });

  test('pending event becomes a lightweight marker with its route id', () {
    final result = resolver.header(_snapshot(withEvent: true));

    expect(result.hasPendingEvent, isTrue);
    expect(result.eventRecordId, 11);
  });

  test('current outing event produces contextual questions', () {
    final result = resolver.questions(_snapshot(withEvent: true), const []);

    expect(result, contains('为什么想去树林附近？'));
    expect(result, contains('你准备什么时候出发？'));
    expect(result, hasLength(2));
  });

  test('event quick questions retain their exact source record', () {
    final result = resolver.questionItems(_snapshot(withEvent: true), const []);

    expect(result, hasLength(2));
    expect(result.map((item) => item.sourceType), {'EVENT_QUICK_QUESTION'});
    expect(result.map((item) => item.sourceId), {'11'});
    expect(result.map((item) => item.eventRecordId), {11});
    expect(result.map((item) => item.semanticKey), {
      'EVENT_REASON',
      'EVENT_DEPARTURE_TIME',
    });
  });

  test('server-consumed event key is removed across chat and home refresh', () {
    final result = resolver.questionItems(
      _snapshot(withEvent: true, consumedQuestionKeys: const ['EVENT_REASON']),
      const [],
    );

    expect(result.map((item) => item.label), isNot(contains('为什么想去树林附近？')));
    expect(result.map((item) => item.label), contains('你准备什么时候出发？'));
  });

  test('equivalent manual safety questions use one semantic key', () {
    expect(eventQuestionSemanticKey('那道蓝色微光安全吗？'), 'EVENT_SAFETY');
    expect(eventQuestionSemanticKey('那边会不会危险'), 'EVENT_SAFETY');
  });

  test('completed event binds only the event question, never current mood', () {
    final result = resolver.questionItems(_completedSnapshot(), const []);

    expect(result, hasLength(2));
    expect(result.first.label, '后来怎么样了？');
    expect(result.first.sourceType, 'EVENT_QUICK_QUESTION');
    expect(result.first.eventRecordId, 11);
    expect(result.last.label, '你现在心情怎么样？');
    expect(result.last.sourceType, 'CHAT_QUICK_QUESTION');
    expect(result.last.eventRecordId, isNull);
  });

  test('already asked semantic question is removed', () {
    final result = resolver.questions(_snapshot(), [
      _message(ChatRole.user, '你现在在哪儿？', DateTime(2026, 7, 18, 10)),
    ]);

    expect(result, isNot(contains('你现在在哪里？')));
    expect(result, contains('今天有没有什么想告诉我的？'));
  });

  test('high-value insight replaces the repetitive generic question', () {
    final result = resolver.questions(_insightSnapshot(), const []);

    expect(result, contains('你现在心情怎么样？'));
    expect(result, isNot(contains('今天有没有什么想告诉我的？')));
  });

  test('same role and message type within five minutes form a group', () {
    final messages = [
      _message(ChatRole.pet, '第一句', DateTime(2026, 7, 18, 10)),
      _message(ChatRole.pet, '第二句', DateTime(2026, 7, 18, 10, 3)),
    ];

    expect(resolver.groupAt(messages, 0).startsGroup, isTrue);
    expect(resolver.groupAt(messages, 0).endsGroup, isFalse);
    expect(resolver.groupAt(messages, 1).startsGroup, isFalse);
    expect(resolver.groupAt(messages, 1).endsGroup, isTrue);
  });

  test('role, message type, or time gap starts a new group', () {
    final messages = [
      _message(ChatRole.pet, '普通', DateTime(2026, 7, 18, 10)),
      _message(
        ChatRole.pet,
        '主动消息',
        DateTime(2026, 7, 18, 10, 1),
        type: 'PROACTIVE',
      ),
      _message(ChatRole.user, '收到', DateTime(2026, 7, 18, 10, 2)),
      _message(ChatRole.user, '过了一会儿', DateTime(2026, 7, 18, 10, 9)),
    ];

    for (var index = 0; index < messages.length; index++) {
      expect(resolver.groupAt(messages, index).startsGroup, isTrue);
    }
  });

  test('date separators use Chinese local labels', () {
    final now = DateTime(2026, 7, 18, 12);

    expect(resolver.dateLabel(DateTime(2026, 7, 18, 8), now: now), '今天');
    expect(resolver.dateLabel(DateTime(2026, 7, 17, 8), now: now), '昨天');
    expect(resolver.dateLabel(DateTime(2026, 7, 10, 8), now: now), '7月10日');
    expect(
      resolver.dateLabel(DateTime(2025, 12, 31, 8), now: now),
      '2025年12月31日',
    );
  });

  test(
    'group time appears only for first, cross-day, or over-five-minute gaps',
    () {
      final messages = [
        _message(ChatRole.user, '第一条', DateTime(2026, 7, 18, 9, 6)),
        _message(ChatRole.pet, '马上回复', DateTime(2026, 7, 18, 9, 7)),
        _message(ChatRole.user, '过一会儿', DateTime(2026, 7, 18, 9, 13)),
        _message(ChatRole.pet, '第二天', DateTime(2026, 7, 19, 8)),
      ];

      expect(resolver.shouldShowGroupTime(messages, 0), isTrue);
      expect(resolver.shouldShowGroupTime(messages, 1), isFalse);
      expect(resolver.shouldShowGroupTime(messages, 2), isTrue);
      expect(resolver.shouldShowGroupTime(messages, 3), isTrue);
    },
  );
}

PetSnapshot _snapshot({
  bool withEvent = false,
  List<String> consumedQuestionKeys = const [],
}) => PetSnapshot(
  source: PetStateView(
    petNo: 'PET_001',
    location: 'LAKE_HOUSE',
    action: 'SIT',
    status: withEvent ? 'PREPARING_OUTING' : 'HOME_IDLE',
    energy: 70,
    mood: 65,
    pendingDecision: withEvent
        ? PendingDecisionView(
            eventRecordId: 11,
            content: '我想去树林附近看看，你觉得呢？',
            consumedQuestionKeys: consumedQuestionKeys,
          )
        : null,
  ),
  petName: '栗子',
  updatedAt: DateTime(2026, 7, 18),
  revision: 1,
);

PetSnapshot _completedSnapshot() => PetSnapshot(
  source: const PetStateView(
    petNo: 'PET_001',
    location: 'LAKE_HOUSE',
    action: 'SIT',
    status: 'HOME_IDLE_AFTER_EVENT',
    energy: 70,
    mood: 65,
    proactiveMessage: ProactiveMessageView(
      type: 'EVENT_RETURN',
      content: '我回来了。',
      navigationTarget: ProactiveNavigationTargetView(
        type: ProactiveNavigationType.historicalEvent,
        eventRecordId: 11,
      ),
    ),
  ),
  petName: '栗子',
  updatedAt: DateTime(2026, 7, 18),
  revision: 1,
);

PetSnapshot _insightSnapshot() => PetSnapshot(
  source: const PetStateView(
    petNo: 'PET_001',
    location: 'LAKE_HOUSE',
    action: 'SIT',
    status: 'HOME_IDLE',
    energy: 70,
    mood: 65,
    latestInsight: HomeInsightView(
      id: 21,
      type: 'PET_PREFERENCE',
      title: '关于栗子的新发现',
      text: '它开始喜欢你摸摸它的头顶了。',
      targetType: 'PET_PREFERENCES',
    ),
  ),
  petName: '栗子',
  updatedAt: DateTime(2026, 8, 11),
  revision: 1,
);

ChatMessageView _message(
  ChatRole role,
  String content,
  DateTime createdAt, {
  String type = 'NORMAL',
}) => ChatMessageView(
  role: role,
  content: content,
  messageType: type,
  createdAt: createdAt,
);
