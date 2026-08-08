import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/features/home/home_content_resolver.dart';
import 'package:virtual_ai_pet/features/home/home_state.dart';
import 'package:virtual_ai_pet/models/api_models.dart';

void main() {
  const resolver = HomeContentResolver();
  final now = DateTime(2026, 7, 18, 10);

  test('pending advice has the highest priority', () {
    final result = resolver.resolve(
      _snapshot(
        proactive: const ProactiveMessageView(
          type: 'EVENT_RETURN',
          content: '我从树林回来了。',
        ),
        pending: const PendingDecisionView(
          eventRecordId: 11,
          content: '我想去树林看看，你觉得呢？',
        ),
      ),
      now: now,
    );

    expect(result.primary!.kind, HomePrimaryKind.pendingAdvice);
    expect(result.primary!.eventRecordId, 11);
    expect(result.primary!.message, '我想去树林看看，你觉得呢？');
    expect(result.primary!.actionLabel, '告诉它你的建议');
  });

  test('event return becomes the primary content without pending advice', () {
    final result = resolver.resolve(
      _snapshot(
        proactive: const ProactiveMessageView(
          type: 'EVENT_RETURN',
          content: '我从树林回来了。',
        ),
      ),
      now: now,
    );

    expect(result.primary!.kind, HomePrimaryKind.eventResult);
    expect(result.primary!.title, '刚刚发生的事');
  });

  test('important proactive message outranks fallback', () {
    final result = resolver.resolve(
      _snapshot(
        proactive: const ProactiveMessageView(
          type: 'IMPORTANT_REMINDER',
          content: '你忙完以后，也要记得休息。',
        ),
      ),
      now: now,
    );

    expect(result.primary!.kind, HomePrimaryKind.proactiveMessage);
    expect(result.petSpeech.text, '你忙完以后，也要记得休息。');
  });

  test(
    'memory recall stays in the pet speech instead of creating a second card',
    () {
      final result = resolver.resolve(
        _snapshot(
          proactive: const ProactiveMessageView(
            type: 'MEMORY_RECALL',
            content: '我还记得你说过喜欢雨天。',
          ),
        ),
        now: now,
      );

      expect(result.primary, isNull);
      expect(result.petSpeech.sourceType, HomeSpeechSourceType.todayThought);
    },
  );

  test('missing dynamic content produces deterministic companion copy', () {
    final result = resolver.resolve(_snapshot(), now: now);

    expect(result.primary, isNull);
    expect(result.petSpeech.text, isNot(contains('也许')));
  });

  test('recent memory does not create a permanent homepage primary card', () {
    final result = resolver.resolve(_snapshot(), now: now);

    expect(result.primary, isNull);
  });

  test('a fresh chat reply is the only speech source, not a second card', () {
    final result = resolver.resolve(
      _snapshot(
        pending: const PendingDecisionView(
          eventRecordId: 11,
          content: '我想去树林看看，你觉得呢？',
        ),
      ),
      now: now,
      latestChatReply: const HomePetSpeech(
        sourceType: HomeSpeechSourceType.chatReply,
        sourceId: 'request-1',
        text: '我会慢慢走，记得带上你给我的建议。',
      ),
    );

    expect(result.petSpeech.sourceType, HomeSpeechSourceType.chatReply);
    expect(result.petSpeech.sourceId, 'request-1');
    expect(result.primary!.kind, HomePrimaryKind.pendingAdvice);
    expect(result.primary!.message, isNot(result.petSpeech.text));
  });

  test('morning greeting is deterministic from supplied time', () {
    final result = resolver.resolve(_snapshot(), now: now);
    expect(result.greeting, '早上好，今天也见到你了');
  });

  test('preparing outing status uses first-person voice', () {
    final result = resolver.resolve(
      _snapshot(status: 'PREPARING_OUTING'),
      now: now,
    );
    expect(result.heroStatement, '我在湖边小屋休息，正想着要不要出去走走。');
  });

  test('outing status and question use the same snapshot location', () {
    final result = resolver.resolve(
      _snapshot(status: 'OUTING', location: 'MIST_FOREST'),
      now: now,
    );
    expect(result.heroStatement, contains('薄雾树林'));
    expect(result.questions.first, contains('薄雾树林'));
  });

  test('resting status stays in first person', () {
    final result = resolver.resolve(
      _snapshot(status: 'RESTING', action: 'SLEEP'),
      now: now,
    );
    expect(result.heroStatement, '我在湖边小屋休息，正在慢慢恢复精神。');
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

    expect(byStatus.heroStatement, '我正在湖边小屋睡觉，想安静地休息一会儿。');
    expect(byAction.heroStatement, byStatus.heroStatement);
  });

  test('ordinary sitting state uses natural first-person copy', () {
    final result = resolver.resolve(
      _snapshot(status: 'HOME_IDLE', action: 'SIT'),
      now: now,
    );
    expect(result.heroStatement, '我在湖边小屋安静待着，正等你回来。');
  });

  test('generated home questions use Chinese punctuation', () {
    final result = resolver.resolve(_snapshot(), now: now);
    expect(result.questions, everyElement(endsWith('？')));
    expect(result.questions, everyElement(isNot(contains('?'))));
    expect(result.heroStatement, endsWith('。'));
  });

  test('status summary has exactly location and mood tags', () {
    final result = resolver.resolve(
      _snapshot(action: 'WALK', mood: 80),
      now: now,
    );
    expect(result.tags, hasLength(2));
    expect(result.tags.map((item) => item.kind), [
      HomeStatusTagKind.location,
      HomeStatusTagKind.mood,
    ]);
    expect(result.tags.map((item) => item.label), isNot(contains('正在散步')));
  });

  test('context questions never exceed two', () {
    final result = resolver.resolve(_snapshot(), now: now);
    expect(result.questions, hasLength(2));
  });

  test(
    'questions are regenerated from the new snapshot after returning home',
    () {
      final leaving = resolver.resolve(
        _snapshot(status: 'OUTING', location: 'MIST_FOREST'),
        now: now,
      );
      final home = resolver.resolve(
        _snapshot(status: 'HOME_IDLE_AFTER_EVENT', location: 'LAKE_HOUSE'),
        now: now,
      );

      expect(leaving.questions.first, contains('薄雾树林'));
      expect(home.questions, isNot(contains(leaving.questions.first)));
      expect(home.questions.join(), isNot(contains('什么时候出发')));
    },
  );

  test('long pet name is retained in the structured headline', () {
    final result = resolver.resolve(_snapshot(name: '一只名字稍微有点长的宠物'), now: now);
    expect(result.headline, startsWith('一只名字稍微有点长的宠物'));
  });

  test(
    'headline establishes the companion moment instead of repeating status',
    () {
      final result = resolver.resolve(
        _snapshot(status: 'OUTING', location: 'MIST_FOREST', action: 'WALK'),
        now: now,
      );

      expect(result.headline, '来福 的此刻');
      expect(result.headline, isNot(contains('探索')));
      expect(result.heroStatement, contains('薄雾树林'));
      expect(result.heroStatement, contains('散步'));
    },
  );
}

PetSnapshot _snapshot({
  String name = '来福',
  String location = 'LAKE_HOUSE',
  String action = 'SIT',
  String status = 'HOME_IDLE',
  int mood = 65,
  ProactiveMessageView? proactive,
  PendingDecisionView? pending,
}) {
  return PetSnapshot(
    source: PetStateView(
      petNo: 'PET_001',
      location: location,
      action: action,
      status: status,
      energy: 70,
      mood: mood,
      proactiveMessage: proactive,
      pendingDecision: pending,
    ),
    petName: name,
    updatedAt: DateTime(2026, 7, 18),
    revision: 1,
  );
}
