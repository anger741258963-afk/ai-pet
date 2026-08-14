import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/features/home/home_content_resolver.dart';
import 'package:virtual_ai_pet/features/home/home_experience.dart';
import 'package:virtual_ai_pet/features/home/home_state.dart';
import 'package:virtual_ai_pet/models/api_models.dart';

void main() {
  const resolver = HomeContentResolver();
  final now = DateTime(2026, 7, 18, 10);

  test('pending event becomes a structured event bubble, never a CTA', () {
    final result = resolver.resolve(
      _snapshot(
        pending: const PendingDecisionView(
          eventRecordId: 11,
          eventId: 'D01_FOREST_BLUE_LIGHT',
          content: '我想去树林看看，你觉得呢？',
        ),
      ),
      now: now,
    );

    expect(result.mode, HomeExperienceMode.eventWaitingForUser);
    expect(result.petSpeech.sourceType, HomeSpeechSourceType.pendingAdvice);
    expect(result.petSpeech.eventRecordId, 11);
    expect(result.petSpeech.sourceId, '11');
    expect(result.petSpeech.text, '树林里的那件事，我有点拿不定主意。想和你聊聊吗？');
    expect(result.priority.primaryAction, isNull);
    expect(result.priority.navigationAction?.kind, HomePriorityActionKind.chat);
  });

  test('unread completed event uses a result bubble without result body', () {
    final result = resolver.resolve(
      _snapshot(proactive: _xiaolingResult()),
      now: now,
    );

    expect(result.mode, HomeExperienceMode.eventCompletedUnread);
    expect(result.petSpeech.sourceType, HomeSpeechSourceType.eventResult);
    expect(result.petSpeech.eventRecordId, 933);
    expect(result.petSpeech.text, '我回来啦。刚才的事情有结果了，想跟你说说。');
    expect(result.petSpeech.text, isNot(contains('安静休息')));
    expect(result.priority.title, isEmpty);
    expect(result.priority.summary, isEmpty);
    expect(result.priority.primaryActionCount, 0);
  });

  test('completed event never restores an advice CTA after refresh', () {
    final result = resolver.resolve(
      _snapshot(proactive: _xiaolingResult()),
      now: now,
    );

    expect(result.priority.primaryAction, isNull);
    expect(result.questions.join(' '), isNot(contains('准备什么时候出发')));
  });

  test('read event immediately restores ordinary status speech', () {
    final result = resolver.resolve(
      _snapshot(
        status: 'HOME_IDLE_AFTER_EVENT',
        proactive: _xiaolingResult(read: true),
      ),
      now: now,
    );

    expect(result.mode, HomeExperienceMode.eventCompletedRead);
    expect(result.petSpeech.sourceType, HomeSpeechSourceType.status);
    expect(result.petSpeech.eventRecordId, isNull);
    expect(result.petSpeech.text, isNot(contains('事情有结果')));
  });

  test('important proactive message remains a bubble without a card', () {
    final result = resolver.resolve(
      _snapshot(
        proactive: const ProactiveMessageView(
          messageId: 71,
          type: 'IMPORTANT_REMINDER',
          content: '你忙完以后，也要记得休息。',
        ),
      ),
      now: now,
    );

    expect(result.mode, HomeExperienceMode.proactiveMessage);
    expect(result.petSpeech.text, '你忙完以后，也要记得休息。');
    expect(result.priority.title, isEmpty);
    expect(result.priority.primaryAction, isNull);
  });

  test('memory recall stays in the scene bubble', () {
    final result = resolver.resolve(
      _snapshot(
        proactive: const ProactiveMessageView(
          type: 'MEMORY_RECALL',
          content: '我还记得你说过喜欢雨天。',
        ),
      ),
      now: now,
    );

    expect(result.priority.kind, HomePriorityKind.quietCompanion);
    expect(result.petSpeech.sourceType, HomeSpeechSourceType.todayThought);
  });

  test('fresh chat reply preserves the reveal source over event speech', () {
    final result = resolver.resolve(
      _snapshot(proactive: _xiaolingResult()),
      now: now,
      latestChatReply: const HomePetSpeech(
        sourceType: HomeSpeechSourceType.chatReply,
        sourceId: 'request-1',
        text: '我会慢慢告诉你。',
      ),
    );

    expect(result.petSpeech.sourceType, HomeSpeechSourceType.chatReply);
    expect(result.petSpeech.sourceId, 'request-1');
    expect(result.priority.primaryAction, isNull);
  });

  test('normal home uses deterministic copy and two ordinary questions', () {
    final result = resolver.resolve(_snapshot(), now: now);

    expect(result.mode, HomeExperienceMode.normalHome);
    expect(result.petSpeech.text, isNot(contains('也许')));
    expect(result.questions, ['你现在在做什么？', '你现在心情怎么样？']);
  });

  test('server care need only influences natural bubble copy', () {
    final result = resolver.resolve(
      _snapshot(),
      now: now,
      care: const CareStateView(
        currentNeed: 'WANTS_COMPANY',
        availableActions: ['KEEP_COMPANY'],
        recommendedActions: ['KEEP_COMPANY'],
        nextRefreshAt: null,
        careAvailable: true,
      ),
    );

    expect(result.petSpeech.text, '这会儿想离你近一点，陪我待一会吧。');
    expect(result.priority.primaryAction, isNull);
    expect(result.priority.secondaryAction, isNull);
  });

  test('care availability never changes HomePriorityContent', () {
    final available = resolver.resolve(
      _snapshot(),
      now: now,
      care: _care(available: const ['FEED'], recommended: const ['FEED']),
    );
    final unavailable = resolver.resolve(
      _snapshot(),
      now: now,
      care: _care(careAvailable: false),
    );

    expect(available.priority.kind, HomePriorityKind.quietCompanion);
    expect(unavailable.priority.kind, HomePriorityKind.quietCompanion);
    expect(available.priority.primaryAction, isNull);
    expect(unavailable.priority.primaryAction, isNull);
  });

  test('event quick question names entity and keeps exact event source', () {
    final result = resolver.resolve(
      _snapshot(proactive: _xiaolingResult()),
      now: now,
    );

    expect(result.questionItems, hasLength(1));
    expect(result.questionItems.single.label, '小翎现在怎么样了？');
    expect(result.questionItems.single.sourceType, 'EVENT_QUICK_QUESTION');
    expect(result.questionItems.single.sourceId, '933');
    expect(result.questionItems.single.eventRecordId, 933);
    expect(result.questions, isNot(contains('后来怎么样了？')));
  });

  test('waiting question keeps exact pending event source', () {
    final result = resolver.resolve(
      _snapshot(
        pending: const PendingDecisionView(
          eventRecordId: 12,
          eventId: 'D01_FOREST_BLUE_LIGHT',
          content: '树林边有一道蓝光。',
        ),
      ),
      now: now,
    );

    expect(result.questionItems.single.sourceId, '12');
    expect(result.questionItems.single.eventRecordId, 12);
    expect(result.questionItems.single.label, contains('蓝色微光'));
    expect(result.questionItems.single.semanticKey, 'EVENT_SAFETY');
  });

  test('server-consumed waiting question is not recommended again', () {
    final result = resolver.resolve(
      _snapshot(
        pending: const PendingDecisionView(
          eventRecordId: 12,
          eventId: 'D01_FOREST_BLUE_LIGHT',
          content: '树林边有一道蓝光。',
          consumedQuestionKeys: ['EVENT_SAFETY'],
        ),
      ),
      now: now,
    );

    expect(result.questionItems, isEmpty);
    expect(result.mode, HomeExperienceMode.eventWaitingForUser);
  });

  test('normal outing remains a bubble mode without recall CTA content', () {
    final result = resolver.resolve(
      _snapshot(status: 'NORMAL_OUTING', action: 'WALK'),
      now: now,
    );

    expect(result.mode, HomeExperienceMode.normalOuting);
    expect(result.petSpeech.text, '我出去转一小圈，很快就回来。');
    expect(result.priority.primaryAction, isNull);
  });

  test('story outing remains a bubble mode without a standalone card', () {
    final result = resolver.resolve(
      _snapshot(status: 'OUTING', action: 'WALK'),
      now: now,
    );

    expect(result.mode, HomeExperienceMode.storyOuting);
    expect(result.priority.title, isEmpty);
    expect(result.priority.primaryAction, isNull);
  });

  test('sleeping mode is presentation only and never filters care data', () {
    final result = resolver.resolve(
      _snapshot(status: 'SLEEPING', action: 'SLEEP'),
      now: now,
      care: _care(
        available: const ['FEED', 'PLAY', 'TOUCH_HEAD', 'KEEP_COMPANY'],
        recommended: const ['KEEP_COMPANY'],
      ),
    );

    expect(result.mode, HomeExperienceMode.sleeping);
    expect(result.priority.kind, HomePriorityKind.sleeping);
    expect(result.priority.primaryAction, isNull);
  });

  test('legacy preparing status does not replace behavior with event copy', () {
    final result = resolver.resolve(
      _snapshot(status: 'PREPARING_OUTING'),
      now: now,
    );
    expect(result.environmentSummary, '湖边小屋 · 正在休息');
    expect(result.heroStatement, isNot(contains('意见')));
    expect(result.environmentSummary, isNot(contains('回应')));
  });

  test('resting behavior and waiting event remain separate presentations', () {
    final result = resolver.resolve(
      _snapshot(
        status: 'RESTING',
        action: 'IDLE',
        pending: const PendingDecisionView(
          eventRecordId: 12,
          eventId: 'D01_FOREST_BLUE_LIGHT',
          content: '树林边有一道蓝光。',
        ),
      ),
      now: now,
      care: _care(
        available: const ['TOUCH_HEAD', 'TOUCH_CHEEK', 'KEEP_COMPANY'],
        recommended: const ['KEEP_COMPANY'],
      ),
    );

    expect(result.mode, HomeExperienceMode.eventWaitingForUser);
    expect(result.environmentSummary, '湖边小屋 · 正在休息');
    expect(result.petSpeech.sourceType, HomeSpeechSourceType.pendingAdvice);
    expect(result.petSpeech.text, contains('聊聊'));
  });

  test('outing status and question use the same server location', () {
    final result = resolver.resolve(
      _snapshot(status: 'OUTING', location: 'MIST_FOREST'),
      now: now,
    );
    expect(result.environmentSummary, contains('薄雾树林'));
    expect(result.questions.first, contains('薄雾树林'));
  });

  test('sleeping state has centralized natural first-person copy', () {
    final byStatus = resolver.resolve(
      _snapshot(status: 'SLEEPING', action: 'SIT'),
      now: now,
    );
    final byAction = resolver.resolve(
      _snapshot(status: 'HOME_IDLE', action: 'SLEEP'),
      now: now,
    );

    expect(byStatus.heroStatement, '有点困了，想安静歇一会。');
    expect(byAction.heroStatement, byStatus.heroStatement);
  });

  test('low mood remains natural and does not expose a mood label', () {
    final result = resolver.resolve(_snapshot(mood: 25), now: now);

    expect(result.heroStatement, '今天有点没精神，想和你安静待一会。');
    expect(result.environmentSummary, isNot(contains('心情')));
  });

  test('all generated questions use Chinese punctuation', () {
    final result = resolver.resolve(_snapshot(), now: now);
    expect(result.questions, everyElement(endsWith('？')));
    expect(result.questions, everyElement(isNot(contains('?'))));
  });

  test('every presentation has no Home CTA and at most two questions', () {
    final presentations = [
      resolver.resolve(_snapshot(), now: now),
      resolver.resolve(_snapshot(proactive: _xiaolingResult()), now: now),
      resolver.resolve(_snapshot(status: 'NORMAL_OUTING'), now: now),
      resolver.resolve(
        _snapshot(status: 'SLEEPING', action: 'SLEEP'),
        now: now,
      ),
    ];

    for (final result in presentations) {
      expect(result.priority.primaryActionCount, 0);
      expect(result.questionItems.length, lessThanOrEqualTo(2));
    }
  });

  test('event fact is expressed only once in the Home bubble', () {
    final result = resolver.resolve(
      _snapshot(name: '小灰', proactive: _xiaolingResult()),
      now: now,
    );

    expect(result.headline, '小灰的此刻');
    expect(result.priority.title, isEmpty);
    expect(result.priority.summary, isEmpty);
    expect(result.petSpeech.text, isNot(contains('小翎')));
  });

  test('questions regenerate after the pet returns home', () {
    final leaving = resolver.resolve(
      _snapshot(status: 'OUTING', location: 'MIST_FOREST'),
      now: now,
    );
    final home = resolver.resolve(
      _snapshot(status: 'HOME_IDLE', location: 'LAKE_HOUSE'),
      now: now,
    );

    expect(leaving.questions.first, contains('薄雾树林'));
    expect(home.questions, isNot(contains(leaving.questions.first)));
  });

  test('headline stays stable across modes and long names', () {
    final normal = resolver.resolve(_snapshot(name: '一只名字稍微有点长的宠物'), now: now);
    final outing = resolver.resolve(
      _snapshot(status: 'OUTING', location: 'MIST_FOREST'),
      now: now,
    );

    expect(normal.headline, '一只名字稍微有点长的宠物的此刻');
    expect(outing.headline, '来福的此刻');
    expect(outing.headline, isNot(contains('探索')));
  });

  test('greeting and scene label share the accepted server time period', () {
    final night = resolver.resolve(
      _snapshot(
        scene: const PetSceneView(
          family: 'LAKE_HOUSE',
          timePeriod: 'NIGHT',
          version: 1,
        ),
      ),
      now: DateTime(2026, 7, 18, 10),
    );
    expect(night.greeting, startsWith('晚上好'));
    expect(night.environmentSummary, '湖边小屋 · 夜晚');

    final unsupported = resolver.resolve(
      _snapshot(
        scene: const PetSceneView(
          family: 'MIST_FOREST',
          timePeriod: 'NIGHT',
          version: 99,
        ),
      ),
      now: DateTime(2026, 7, 18, 23),
    );
    expect(unsupported.greeting, startsWith('下午好'));
    expect(unsupported.environmentSummary, '湖边小屋 · 白天');
  });
}

PetSnapshot _snapshot({
  String name = '来福',
  String location = 'LAKE_HOUSE',
  String action = 'SIT',
  String status = 'HOME_IDLE',
  int mood = 65,
  ProactiveMessageView? proactive,
  PendingDecisionView? pending,
  PetSceneView? scene,
}) => PetSnapshot(
  source: PetStateView(
    petNo: 'PET_001',
    location: location,
    action: action,
    status: status,
    energy: 70,
    mood: mood,
    proactiveMessage: proactive,
    pendingDecision: pending,
    scene: scene,
  ),
  petName: name,
  updatedAt: DateTime(2026, 7, 18),
  revision: 1,
);

CareStateView _care({
  List<String> available = const [],
  List<String> recommended = const [],
  bool careAvailable = true,
}) => CareStateView(
  currentNeed: 'NONE',
  availableActions: available,
  recommendedActions: recommended,
  nextRefreshAt: null,
  careAvailable: careAvailable,
);

ProactiveMessageView _xiaolingResult({bool read = false}) =>
    ProactiveMessageView(
      messageId: 88,
      type: 'EVENT_RETURN',
      content:
          '我回来了。\n\n我慢慢靠近以后，小翎没有再躲得那么厉害。'
          '我把它带回来了，现在它正在安静休息。',
      navigationTarget: const ProactiveNavigationTargetView(
        type: ProactiveNavigationType.historicalEvent,
        eventRecordId: 933,
      ),
      eventResultReadAt: read ? DateTime(2026, 8, 9, 12) : null,
    );
