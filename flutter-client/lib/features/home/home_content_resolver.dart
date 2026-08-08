import '../../models/api_models.dart';
import 'home_state.dart';

enum HomePrimaryKind { pendingAdvice, eventResult, proactiveMessage }

enum HomeSpeechSourceType {
  chatReply,
  proactiveMessage,
  pendingAdvice,
  todayThought,
  status,
}

class HomePetSpeech {
  const HomePetSpeech({
    required this.sourceType,
    required this.text,
    this.sourceId,
  });

  final HomeSpeechSourceType sourceType;
  final String text;
  final String? sourceId;
}

class HomePrimaryContent {
  const HomePrimaryContent({
    required this.kind,
    required this.title,
    required this.message,
    this.actionLabel,
    this.eventRecordId,
    this.sharedMemoryId,
  });

  final HomePrimaryKind kind;
  final String title;
  final String message;
  final String? actionLabel;
  final int? eventRecordId;
  final int? sharedMemoryId;

  bool get needsAttention => kind == HomePrimaryKind.pendingAdvice;
}

class HomeViewModel {
  const HomeViewModel({
    required this.greeting,
    required this.headline,
    required this.petSpeech,
    required this.environmentSummary,
    required this.questions,
    this.primary,
  });

  final String greeting;
  final String headline;
  final HomePetSpeech petSpeech;
  final String environmentSummary;
  final List<String> questions;
  final HomePrimaryContent? primary;

  /// Compatibility alias for state-copy tests; the scene renders [petSpeech].
  String get heroStatement => petSpeech.text;
}

/// Centralized first-person copy for every supported pet state/action pair.
class HomePetStatusResolver {
  const HomePetStatusResolver();

  String resolve(
    PetSnapshot snapshot, {
    required DateTime now,
    CareStateView? care,
  }) {
    final status = snapshot.outingStatus.trim().toUpperCase();
    final action = snapshot.source.action.trim().toUpperCase();
    return switch (status) {
      'PREPARING_OUTING' => '有点想出去走走，先听听你的意见。',
      'NORMAL_OUTING' => '我出去转一小圈，很快就回来。',
      'OUTING' || 'EXPLORING' => '我还在外面慢慢看看，回来再告诉你。',
      'HOME_IDLE_AFTER_EVENT' => '回来啦。现在想在你身边歇一会。',
      'RESTING' || 'SLEEPING' => _resting(now.hour),
      _ => _atHome(snapshot, care, action, now.hour),
    };
  }

  String _atHome(
    PetSnapshot snapshot,
    CareStateView? care,
    String action,
    int hour,
  ) {
    final need = care?.currentNeed.trim().toUpperCase();
    if (need == 'HUNGRY') return '肚子有点空，想吃点东西。';
    if (need == 'WANTS_PLAY') return '有点想动一动，陪我玩一会吧。';
    if (need == 'WANTS_COMPANY') return '这会儿想离你近一点，陪我待一会吧。';
    if (need == 'TIRED') return _resting(hour);
    if (snapshot.source.mood < 40) return '今天有点没精神，想和你安静待一会。';
    if (snapshot.source.mood >= 70) return '见到你就精神了一点。';
    return switch (action) {
      'WALK' => '这会儿想活动一下，慢慢走走。',
      'SLEEP' => _resting(hour),
      'OBSERVE' => '刚才在看周围的小动静，你来了就更好了。',
      _ => hour >= 18 || hour < 6
          ? '今晚想安静一点，和你待在一起就好。'
          : '这会儿没什么急事，想和你待在一起。',
    };
  }

  String _resting(int hour) => hour >= 18 || hour < 6
      ? '今晚有点懒，想安静睡一会。'
      : '有点困了，想安静歇一会。';
}

/// Produces the whole homepage from one current snapshot plus explicitly
/// supplied, server-confirmed memory and one transient chat reply.
class HomeContentResolver {
  const HomeContentResolver({
    this.statusResolver = const HomePetStatusResolver(),
  });

  final HomePetStatusResolver statusResolver;

  HomeViewModel resolve(
    PetSnapshot snapshot, {
    required DateTime now,
    HomePetSpeech? latestChatReply,
    CareStateView? care,
  }) {
    final primary = _primary(snapshot);
    return HomeViewModel(
      greeting: _greeting(now.hour),
      headline: _headline(snapshot, primary),
      petSpeech: _speech(snapshot, latestChatReply, now: now, care: care),
      environmentSummary: _environmentSummary(snapshot, now),
      primary: primary,
      questions: _questions(snapshot, primary),
    );
  }

  HomePrimaryContent? _primary(PetSnapshot snapshot) {
    final pending = snapshot.currentEvent;
    if (pending != null) {
      final content = pending.content?.trim();
      return HomePrimaryContent(
        kind: HomePrimaryKind.pendingAdvice,
        title: '想听听你的建议',
        message: content?.isNotEmpty == true ? content! : '我有件事想听听你的建议。',
        actionLabel: '告诉它你的建议',
        eventRecordId: pending.eventRecordId,
      );
    }
    final proactive = snapshot.source.proactiveMessage;
    final content = proactive?.content.trim() ?? '';
    if (content.isNotEmpty && _isEventResult(proactive?.type)) {
      return HomePrimaryContent(
        kind: HomePrimaryKind.eventResult,
        title: '刚刚发生的事',
        message: content,
        actionLabel: '看看这段经历',
      );
    }
    if (content.isNotEmpty && !_isTodayThought(proactive?.type)) {
      final type = proactive?.type?.toUpperCase() ?? '';
      final isFirstWeekRecap = type == 'FIRST_WEEK_RECAP';
      return HomePrimaryContent(
        kind: HomePrimaryKind.proactiveMessage,
        title: isFirstWeekRecap
            ? '我们认识的第一周'
            : type.startsWith('EMOTION_')
            ? '${snapshot.petName}想和你说句话'
            : '它想告诉你',
        message: type.startsWith('TOUCH_HABIT')
            ? '它想和你说说最近形成的互动习惯。'
            : '打开看看它刚刚留下的消息。',
        actionLabel: isFirstWeekRecap
            ? '回看这一周'
            : type.startsWith('TOUCH_HABIT')
            ? '去互动'
            : '和它聊聊',
        sharedMemoryId: proactive?.navigationTarget?.memoryId,
      );
    }
    return null;
  }

  HomePetSpeech _speech(
    PetSnapshot snapshot,
    HomePetSpeech? latestChatReply, {
    required DateTime now,
    CareStateView? care,
  }) {
    if (latestChatReply != null && latestChatReply.text.trim().isNotEmpty) {
      return latestChatReply;
    }
    final pending = snapshot.currentEvent;
    if (pending != null) {
      return HomePetSpeech(
        sourceType: HomeSpeechSourceType.pendingAdvice,
        sourceId: pending.eventRecordId?.toString(),
        text: '我有件事想听听你的建议。',
      );
    }
    final proactive = snapshot.source.proactiveMessage;
    final content = proactive?.content.trim() ?? '';
    if (content.isNotEmpty &&
        !_isEventResult(proactive?.type) &&
        !_isTodayThought(proactive?.type)) {
      return HomePetSpeech(
        sourceType: HomeSpeechSourceType.proactiveMessage,
        sourceId: proactive?.messageId?.toString(),
        text: content,
      );
    }
    if (content.isNotEmpty && _isTodayThought(proactive?.type)) {
      return HomePetSpeech(
        sourceType: HomeSpeechSourceType.todayThought,
        sourceId: proactive?.messageId?.toString(),
        text: content,
      );
    }
    return HomePetSpeech(
      sourceType: HomeSpeechSourceType.status,
      text: statusResolver.resolve(snapshot, now: now, care: care),
    );
  }

  String _environmentSummary(PetSnapshot snapshot, DateTime now) {
    final status = snapshot.outingStatus.trim().toUpperCase();
    final action = snapshot.source.action.trim().toUpperCase();
    final activity = switch (status) {
      'NORMAL_OUTING' => '散步中',
      'OUTING' || 'EXPLORING' => '故事外出中',
      'PREPARING_OUTING' => '等你回应',
      'RESTING' || 'SLEEPING' => '休息中',
      _ when action == 'SLEEP' => '休息中',
      _ => _timePeriod(snapshot.source.scene?.timePeriod, now.hour),
    };
    return '${snapshot.location} · $activity';
  }

  String _timePeriod(String? raw, int hour) => switch (raw?.toUpperCase()) {
    'MORNING' => '清晨',
    'DAY' => '白天',
    'SUNSET' => '黄昏',
    'NIGHT' => '夜晚',
    _ => hour < 6
        ? '深夜'
        : hour < 12
        ? '上午'
        : hour < 18
        ? '白天'
        : '夜晚',
  };

  String _headline(PetSnapshot snapshot, HomePrimaryContent? primary) {
    if (primary?.kind == HomePrimaryKind.pendingAdvice ||
        primary?.kind == HomePrimaryKind.eventResult) {
      return '${snapshot.petName}发现了一件事';
    }
    // The speech bubble explains the current action; the page title only
    // establishes the companion moment and does not repeat location or action.
    return '${snapshot.petName} 的此刻';
  }

  List<String> _questions(PetSnapshot snapshot, HomePrimaryContent? primary) {
    if (primary?.kind == HomePrimaryKind.pendingAdvice) {
      return const ['你为什么想这么做？', '你现在心情怎么样？'];
    }
    if (primary?.kind == HomePrimaryKind.eventResult) {
      return const ['刚才发生了什么？', '你现在心情怎么样？'];
    }
    if (snapshot.outingStatus == 'OUTING' ||
        snapshot.outingStatus == 'EXPLORING' ||
        snapshot.outingStatus == 'NORMAL_OUTING') {
      return ['你在${snapshot.location}看到了什么？', '你现在心情怎么样？'];
    }
    return ['你在${snapshot.location}做什么？', '你现在心情怎么样？'];
  }

  bool _isEventResult(String? value) {
    final type = value?.trim().toUpperCase() ?? '';
    return type.contains('EVENT_RETURN') ||
        type.contains('EVENT_RESULT') ||
        type.contains('OUTING_RETURN') ||
        type.endsWith('_COMPLETED');
  }

  bool _isTodayThought(String? value) {
    final type = value?.trim().toUpperCase() ?? '';
    return type.isEmpty ||
        type.contains('THOUGHT') ||
        type.contains('MEMORY') ||
        type.contains('DAILY');
  }

  String _greeting(int hour) {
    if (hour < 6) return '夜深了，慢慢来';
    if (hour < 12) return '早上好，今天也见到你了';
    if (hour < 18) return '下午好，回来看看我吧';
    return '晚上好，今天过得怎么样？';
  }
}
