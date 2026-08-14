import '../../models/api_models.dart';
import 'event_presentation.dart';
import 'home_experience.dart';
import 'home_state.dart';

enum HomeSpeechSourceType {
  chatReply,
  eventResult,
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
    this.eventRecordId,
    this.contentVersion,
  });

  final HomeSpeechSourceType sourceType;
  final String text;
  final String? sourceId;
  final int? eventRecordId;
  final String? contentVersion;

  String? get presentationKey {
    if (sourceId == null || sourceId!.isEmpty) return null;
    return '${sourceType.name}:$sourceId:${contentVersion ?? '1'}';
  }
}

class HomeViewModel {
  const HomeViewModel({
    required this.mode,
    required this.greeting,
    required this.headline,
    required this.petSpeech,
    required this.environmentSummary,
    required this.priority,
  });

  final HomeExperienceMode mode;
  final String greeting;
  final String headline;
  final HomePetSpeech petSpeech;
  final String environmentSummary;
  final HomePriorityContent priority;

  List<QuickQuestionPresentation> get questionItems =>
      priority.quickQuestions.take(2).toList(growable: false);

  List<String> get questions =>
      questionItems.map((item) => item.label).toList(growable: false);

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
      _ => hour >= 18 || hour < 6 ? '今晚想安静一点，和你待在一起就好。' : '这会儿没什么急事，想和你待在一起。',
    };
  }

  String _resting(int hour) =>
      hour >= 18 || hour < 6 ? '今晚有点懒，想安静睡一会。' : '有点困了，想安静歇一会。';
}

/// Produces the whole homepage from one current snapshot plus explicitly
/// supplied, server-confirmed memory and one transient chat reply.
class HomeContentResolver {
  const HomeContentResolver({
    this.statusResolver = const HomePetStatusResolver(),
    this.eventPresentationResolver = const EventPresentationResolver(),
  });

  final HomePetStatusResolver statusResolver;
  final EventPresentationResolver eventPresentationResolver;

  HomeViewModel resolve(
    PetSnapshot snapshot, {
    required DateTime now,
    HomePetSpeech? latestChatReply,
    CareStateView? care,
  }) {
    final event = eventPresentationResolver.resolve(snapshot);
    final mode = _mode(snapshot, event);
    final eventCopy = _eventCopy(snapshot, event);
    final priority = _priority(snapshot, event, eventCopy, mode: mode);
    final effectiveTimePeriod = _effectiveTimePeriod(snapshot);
    return HomeViewModel(
      mode: mode,
      greeting: _greeting(effectiveTimePeriod),
      headline: '${snapshot.petName}的此刻',
      petSpeech: _speech(
        snapshot,
        event,
        mode,
        latestChatReply,
        now: now,
        care: care,
      ),
      environmentSummary: _environmentSummary(snapshot, effectiveTimePeriod),
      priority: priority,
    );
  }

  HomeExperienceMode _mode(PetSnapshot snapshot, EventPresentation event) {
    if (event.state == EventPresentationState.waitingForUser) {
      return HomeExperienceMode.eventWaitingForUser;
    }
    if (event.state == EventPresentationState.completedUnread) {
      return HomeExperienceMode.eventCompletedUnread;
    }
    final proactive = snapshot.source.proactiveMessage;
    final content = proactive?.content.trim() ?? '';
    if (content.isNotEmpty &&
        !_isEventResult(proactive?.type) &&
        !_isTodayThought(proactive?.type)) {
      return HomeExperienceMode.proactiveMessage;
    }
    final status = snapshot.outingStatus.trim().toUpperCase();
    if (status == 'OUTING' || status == 'EXPLORING') {
      return HomeExperienceMode.storyOuting;
    }
    if (status == 'NORMAL_OUTING') return HomeExperienceMode.normalOuting;
    final action = snapshot.source.action.trim().toUpperCase();
    if (status == 'RESTING' ||
        status == 'SLEEPING' ||
        action == 'SLEEP' ||
        action == 'SLEEPING') {
      return HomeExperienceMode.sleeping;
    }
    if (event.state == EventPresentationState.completedRead) {
      return HomeExperienceMode.eventCompletedRead;
    }
    return HomeExperienceMode.normalHome;
  }

  HomePriorityContent _priority(
    PetSnapshot snapshot,
    EventPresentation event,
    _EventTeaserCopy eventCopy, {
    required HomeExperienceMode mode,
  }) {
    final questions = _questionItems(snapshot, event, eventCopy, mode);
    final eventId = event.eventRecordId;
    if (mode == HomeExperienceMode.eventWaitingForUser) {
      return HomePriorityContent(
        kind: HomePriorityKind.eventAdvice,
        title: '',
        summary: '',
        sourceType: 'EVENT',
        sourceId: eventId?.toString(),
        navigationAction: HomePriorityAction(
          kind: HomePriorityActionKind.chat,
          label: '和${snapshot.petName}聊聊',
          sourceType: 'EVENT',
          sourceId: eventId?.toString(),
        ),
        quickQuestions: questions,
      );
    }
    if (mode == HomeExperienceMode.eventCompletedUnread) {
      return HomePriorityContent(
        kind: HomePriorityKind.eventTeaser,
        title: '',
        summary: '',
        sourceType: 'EVENT',
        sourceId: eventId?.toString(),
        navigationAction: HomePriorityAction(
          kind: HomePriorityActionKind.chat,
          label: '和${snapshot.petName}聊聊',
          sourceType: 'EVENT',
          sourceId: eventId?.toString(),
        ),
        quickQuestions: questions,
      );
    }
    if (mode == HomeExperienceMode.proactiveMessage) {
      return _proactivePriority(snapshot, questions);
    }
    if (mode == HomeExperienceMode.normalOuting) {
      return HomePriorityContent(
        kind: HomePriorityKind.normalOuting,
        title: '',
        summary: '',
        sourceType: 'OUTING',
        sourceId: snapshot.petNo,
        quickQuestions: questions,
      );
    }
    if (mode == HomeExperienceMode.storyOuting) {
      return HomePriorityContent(
        kind: HomePriorityKind.storyOuting,
        title: '',
        summary: '',
        sourceType: 'STORY_OUTING',
        sourceId: snapshot.petNo,
        quickQuestions: questions,
      );
    }
    return HomePriorityContent(
      kind: mode == HomeExperienceMode.sleeping
          ? HomePriorityKind.sleeping
          : HomePriorityKind.quietCompanion,
      title: '',
      summary: '',
      sourceType: 'PET_STATE',
      sourceId: snapshot.petNo,
      quickQuestions: questions,
    );
  }

  HomePriorityContent _proactivePriority(
    PetSnapshot snapshot,
    List<QuickQuestionPresentation> questions,
  ) {
    final proactive = snapshot.source.proactiveMessage!;
    return HomePriorityContent(
      kind: HomePriorityKind.proactiveMessage,
      title: '',
      summary: '',
      sourceType: 'PROACTIVE_MESSAGE',
      sourceId: proactive.messageId?.toString(),
      navigationAction: HomePriorityAction(
        kind: HomePriorityActionKind.chat,
        label: '和${snapshot.petName}聊聊',
        sourceType: 'PROACTIVE_MESSAGE',
        sourceId: proactive.messageId?.toString(),
      ),
      quickQuestions: questions,
    );
  }

  HomePetSpeech _speech(
    PetSnapshot snapshot,
    EventPresentation event,
    HomeExperienceMode mode,
    HomePetSpeech? latestChatReply, {
    required DateTime now,
    CareStateView? care,
  }) {
    if (latestChatReply != null && latestChatReply.text.trim().isNotEmpty) {
      return latestChatReply;
    }
    if (event.needsAdvice) {
      final content = event.content?.trim() ?? '';
      return HomePetSpeech(
        sourceType: HomeSpeechSourceType.pendingAdvice,
        sourceId: event.eventRecordId?.toString(),
        eventRecordId: event.eventRecordId,
        text: content.contains('树林')
            ? '树林里的那件事，我有点拿不定主意。想和你聊聊吗？'
            : '这件事我有点拿不定主意。想和你聊聊吗？',
      );
    }
    final proactive = snapshot.source.proactiveMessage;
    final content = proactive?.content.trim() ?? '';
    if (event.hasUnreadResult && content.isNotEmpty) {
      return HomePetSpeech(
        sourceType: HomeSpeechSourceType.eventResult,
        sourceId:
            event.eventRecordId?.toString() ?? proactive?.messageId?.toString(),
        eventRecordId: event.eventRecordId,
        contentVersion: proactive?.createdAt?.toIso8601String(),
        text: '我回来啦。刚才的事情有结果了，想跟你说说。',
      );
    }
    if (mode == HomeExperienceMode.proactiveMessage &&
        content.isNotEmpty &&
        !_isEventResult(proactive?.type) &&
        !_isTodayThought(proactive?.type)) {
      return HomePetSpeech(
        sourceType: HomeSpeechSourceType.proactiveMessage,
        sourceId: proactive?.messageId?.toString(),
        contentVersion: proactive?.createdAt?.toIso8601String(),
        text: content,
      );
    }
    if (content.isNotEmpty && _isTodayThought(proactive?.type)) {
      return HomePetSpeech(
        sourceType: HomeSpeechSourceType.todayThought,
        sourceId: proactive?.messageId?.toString(),
        contentVersion: proactive?.createdAt?.toIso8601String(),
        text: content,
      );
    }
    return HomePetSpeech(
      sourceType: HomeSpeechSourceType.status,
      text: statusResolver.resolve(snapshot, now: now, care: care),
    );
  }

  String _environmentSummary(PetSnapshot snapshot, String effectiveTimePeriod) {
    final status = snapshot.outingStatus.trim().toUpperCase();
    final action = snapshot.source.action.trim().toUpperCase();
    final activity = switch (status) {
      'NORMAL_OUTING' => '散步中',
      'OUTING' || 'EXPLORING' => '故事外出中',
      'PREPARING_OUTING' || 'RESTING' || 'SLEEPING' => '正在休息',
      _ when action == 'SLEEP' => '正在休息',
      _ => _timePeriod(effectiveTimePeriod),
    };
    return '${snapshot.location} · $activity';
  }

  String _timePeriod(String raw) => switch (raw) {
    'MORNING' => '清晨',
    'DAY' => '白天',
    'SUNSET' => '黄昏',
    'NIGHT' => '夜晚',
    _ => '白天',
  };

  String _effectiveTimePeriod(PetSnapshot snapshot) {
    final scene = snapshot.source.scene;
    if (scene?.version != 1) return 'DAY';
    return switch (scene?.timePeriod.trim().toUpperCase()) {
      'MORNING' => 'MORNING',
      'SUNSET' => 'SUNSET',
      'NIGHT' => 'NIGHT',
      _ => 'DAY',
    };
  }

  List<QuickQuestionPresentation> _questionItems(
    PetSnapshot snapshot,
    EventPresentation event,
    _EventTeaserCopy eventCopy,
    HomeExperienceMode mode,
  ) {
    QuickQuestionPresentation plain(String label) => QuickQuestionPresentation(
      label: label,
      sourceType: 'HOME_QUICK_QUESTION',
    );
    if (mode == HomeExperienceMode.eventWaitingForUser ||
        mode == HomeExperienceMode.eventCompletedUnread) {
      final label = mode == HomeExperienceMode.eventWaitingForUser
          ? eventCopy.adviceQuestion
          : eventCopy.followUpQuestion;
      final semanticKey = eventQuestionSemanticKey(label);
      if (snapshot.currentEvent?.consumedQuestionKeys.contains(semanticKey) ==
          true) {
        return const [];
      }
      return [
        QuickQuestionPresentation(
          label: label,
          sourceType: 'EVENT_QUICK_QUESTION',
          sourceId: event.eventRecordId?.toString(),
          eventRecordId: event.eventRecordId,
          semanticKey: semanticKey,
        ),
      ];
    }
    if (mode == HomeExperienceMode.storyOuting ||
        mode == HomeExperienceMode.normalOuting) {
      return [plain('你在${snapshot.location}看到了什么？'), plain('你现在心情怎么样？')];
    }
    if (mode == HomeExperienceMode.sleeping) {
      return [plain('你想安静休息一会吗？')];
    }
    if (mode == HomeExperienceMode.proactiveMessage) {
      return [plain('你想和我说说这件事吗？')];
    }
    return [plain('你现在在做什么？'), plain('你现在心情怎么样？')];
  }

  bool _isTodayThought(String? value) {
    final type = value?.trim().toUpperCase() ?? '';
    return type.isEmpty ||
        type.contains('THOUGHT') ||
        type.contains('MEMORY') ||
        type.contains('DAILY');
  }

  _EventTeaserCopy _eventCopy(PetSnapshot snapshot, EventPresentation event) {
    final raw = event.content?.trim() ?? '';
    final title = _eventTitle(snapshot.currentEvent?.eventId, raw);
    return _EventTeaserCopy(
      title: title,
      followUpQuestion: _eventFollowUpQuestion(title),
      adviceQuestion: _eventAdviceQuestion(title),
    );
  }

  String _eventTitle(String? eventId, String raw) {
    final code = eventId?.trim().toUpperCase() ?? '';
    if (code == 'D01_FOREST_BLUE_LIGHT') return '门外的蓝色微光';
    if (code == 'D02_INJURED_XIAOLING') return '受伤的小翎';
    if (code == 'D03_XIAOLING_DEPARTURE') return '小翎要走了';
    if (code == 'D04_BLUE_THREAD_INVESTIGATION') return '林边的淡蓝线索';
    if (code == 'D05_MISUNDERSTANDING') return '没有说出口的话';
    if (code == 'D06_WIND_CHIME_LAKE') return '风铃湖的薄雾';
    if (code == 'D07_SAFE_RETURN') return '回到灯火里';
    if (raw.contains('小翎')) {
      if (raw.contains('要走') || raw.contains('离开') || raw.contains('回到树林')) {
        return '小翎要走了';
      }
      return '受伤的小翎';
    }
    if (raw.contains('蓝色微光') || raw.contains('蓝色的光')) {
      return '门外的蓝色微光';
    }
    if (raw.contains('淡蓝') || raw.contains('细线') || raw.contains('线索')) {
      return '林边的淡蓝线索';
    }
    if (raw.contains('风铃湖')) return '风铃湖的薄雾';
    return '今天的经历';
  }

  String _eventFollowUpQuestion(String title) => switch (title) {
    '受伤的小翎' => '小翎现在怎么样了？',
    '小翎要走了' => '小翎现在在哪里？',
    '门外的蓝色微光' => '那道蓝色微光现在怎么样了？',
    '林边的淡蓝线索' => '那条淡蓝线索现在怎么样了？',
    '风铃湖的薄雾' => '风铃湖现在怎么样了？',
    _ => '这段经历现在怎么样了？',
  };

  String _eventAdviceQuestion(String title) => switch (title) {
    '受伤的小翎' => '小翎伤得严重吗？',
    '小翎要走了' => '小翎为什么想离开？',
    '门外的蓝色微光' => '那道蓝色微光安全吗？',
    '林边的淡蓝线索' => '那条淡蓝线索安全吗？',
    _ => '这件事现在是什么情况？',
  };

  bool _isEventResult(String? value) {
    final type = value?.trim().toUpperCase() ?? '';
    return type.contains('EVENT_RETURN') ||
        type.contains('EVENT_RESULT') ||
        type.contains('OUTING_RETURN') ||
        type.endsWith('_COMPLETED');
  }

  String _greeting(String effectiveTimePeriod) => switch (effectiveTimePeriod) {
    'MORNING' => '早上好，今天也见到你了',
    'SUNSET' => '傍晚好，回来看看我吧',
    'NIGHT' => '晚上好，今天过得怎么样？',
    _ => '下午好，回来看看我吧',
  };
}

class _EventTeaserCopy {
  const _EventTeaserCopy({
    required this.title,
    required this.followUpQuestion,
    required this.adviceQuestion,
  });

  final String title;
  final String followUpQuestion;
  final String adviceQuestion;
}
