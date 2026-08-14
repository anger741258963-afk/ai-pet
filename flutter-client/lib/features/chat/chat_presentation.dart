import '../../core/formatters/app_date_formatter.dart';
import '../../models/api_models.dart';
import '../home/event_presentation.dart';
import '../home/home_state.dart';

class ChatHeaderPresentation {
  const ChatHeaderPresentation({
    required this.statusLine,
    required this.hasPendingEvent,
    required this.hasCompletedEventResult,
    this.eventRecordId,
  });

  final String statusLine;
  final bool hasPendingEvent;
  final bool hasCompletedEventResult;
  final int? eventRecordId;
}

class ChatMessageGroupInfo {
  const ChatMessageGroupInfo({
    required this.startsGroup,
    required this.endsGroup,
  });

  final bool startsGroup;
  final bool endsGroup;
}

class ChatPresentationResolver {
  const ChatPresentationResolver({
    this.eventPresentationResolver = const EventPresentationResolver(),
  });

  final EventPresentationResolver eventPresentationResolver;

  ChatHeaderPresentation header(PetSnapshot? snapshot) {
    if (snapshot == null) {
      return const ChatHeaderPresentation(
        statusLine: '湖边小屋 · 正在休息',
        hasPendingEvent: false,
        hasCompletedEventResult: false,
      );
    }
    final event = eventPresentationResolver.resolve(snapshot);
    return ChatHeaderPresentation(
      statusLine: '${snapshot.location} · ${_compactAction(snapshot.source)}',
      hasPendingEvent: event.needsAdvice,
      hasCompletedEventResult: event.hasUnreadResult,
      eventRecordId: event.eventRecordId,
    );
  }

  List<String> questions(
    PetSnapshot? snapshot,
    List<ChatMessageView> messages,
  ) => questionItems(snapshot, messages).map((item) => item.label).toList();

  List<QuickQuestionPresentation> questionItems(
    PetSnapshot? snapshot,
    List<ChatMessageView> messages,
  ) {
    final candidates = _candidateItems(snapshot);
    final askedKeys = messages
        .where((message) => message.isUser)
        .map((message) => _semanticKey(message.content))
        .toSet();
    askedKeys.addAll(snapshot?.currentEvent?.consumedQuestionKeys ?? const []);
    final result = <QuickQuestionPresentation>[];
    final resultKeys = <String>{};
    for (final candidate in candidates) {
      final key = candidate.semanticKey ?? _semanticKey(candidate.label);
      if (!askedKeys.contains(key) && resultKeys.add(key)) {
        result.add(candidate);
      }
      if (result.length == 2) break;
    }
    return result;
  }

  ChatMessageGroupInfo groupAt(List<ChatMessageView> messages, int index) {
    final message = messages[index];
    final previous = index == 0 ? null : messages[index - 1];
    final next = index + 1 >= messages.length ? null : messages[index + 1];
    return ChatMessageGroupInfo(
      startsGroup: !_sameGroup(previous, message),
      endsGroup: !_sameGroup(message, next),
    );
  }

  String dateLabel(DateTime value, {DateTime? now}) {
    return AppDateFormatter.dayLabel(value, now: now);
  }

  bool shouldShowGroupTime(List<ChatMessageView> messages, int index) {
    final current = messages[index];
    final currentAt = current.createdAt;
    if (currentAt == null) return false;
    if (index == 0) return true;
    final previousAt = messages[index - 1].createdAt;
    if (previousAt == null) return true;
    final currentLocal = currentAt.toLocal();
    final previousLocal = previousAt.toLocal();
    if (currentLocal.year != previousLocal.year ||
        currentLocal.month != previousLocal.month ||
        currentLocal.day != previousLocal.day) {
      return true;
    }
    return currentAt.difference(previousAt).abs() > const Duration(minutes: 5);
  }

  List<QuickQuestionPresentation> _candidateItems(PetSnapshot? snapshot) {
    final event = eventPresentationResolver.resolve(snapshot);
    QuickQuestionPresentation plain(String label) => QuickQuestionPresentation(
      label: label,
      sourceType: 'CHAT_QUICK_QUESTION',
    );
    if (event.needsAdvice) {
      final target = _eventTarget(event.content);
      return [
        QuickQuestionPresentation(
          label: '为什么想去$target？',
          sourceType: 'EVENT_QUICK_QUESTION',
          sourceId: event.eventRecordId?.toString(),
          eventRecordId: event.eventRecordId,
          semanticKey: 'EVENT_REASON',
        ),
        QuickQuestionPresentation(
          label: '你准备什么时候出发？',
          sourceType: 'EVENT_QUICK_QUESTION',
          sourceId: event.eventRecordId?.toString(),
          eventRecordId: event.eventRecordId,
          semanticKey: 'EVENT_DEPARTURE_TIME',
        ),
      ];
    }
    if (event.hasUnreadResult) {
      return [
        QuickQuestionPresentation(
          label: '后来怎么样了？',
          sourceType: 'EVENT_QUICK_QUESTION',
          sourceId: event.eventRecordId?.toString(),
          eventRecordId: event.eventRecordId,
        ),
        plain('你现在心情怎么样？'),
      ];
    }
    List<QuickQuestionPresentation> plainList(List<String> labels) =>
        labels.map(plain).toList();
    if (snapshot?.source.latestInsight != null ||
        snapshot?.source.proactiveMessage != null) {
      return plainList(['你现在心情怎么样？']);
    }
    if (snapshot != null &&
        const {'OUTING', 'EXPLORING'}.contains(snapshot.outingStatus)) {
      return plainList(['你在${snapshot.location}看到了什么？', '你准备什么时候回来？']);
    }
    if (snapshot != null && snapshot.source.mood < 40) {
      return plainList(['想让我陪你安静一会儿吗？']);
    }
    return plainList(switch (snapshot?.source.action) {
      'WALK' => ['散步时有什么小发现？', '走累了吗？'],
      'OBSERVE' => ['刚才在看什么？'],
      'SLEEP' => ['醒来想做什么？'],
      _ => ['今天有没有什么想告诉我的？'],
    });
  }

  String _compactAction(PetStateView state) {
    return switch (state.action) {
      'WALK' => '正在散步',
      'OBSERVE' => '正在观察',
      'SLEEP' => '正在休息',
      _ => '正在休息',
    };
  }

  String _eventTarget(String? content) {
    final value = content ?? '';
    if (value.contains('树林')) return '树林附近';
    if (value.contains('集市')) return '旧集市';
    if (value.contains('风铃湖')) return '风铃湖';
    return '外面';
  }

  bool _sameGroup(ChatMessageView? left, ChatMessageView? right) {
    if (left == null || right == null) return false;
    if (left.role != right.role || left.messageType != right.messageType) {
      return false;
    }
    if (left.isSystem || right.isSystem) return false;
    final leftAt = left.createdAt;
    final rightAt = right.createdAt;
    if (leftAt == null || rightAt == null) return false;
    return rightAt.difference(leftAt).abs() <= const Duration(minutes: 5);
  }

  String _semanticKey(String raw) {
    final eventKey = eventQuestionSemanticKey(raw);
    if (eventKey.startsWith('EVENT_')) return eventKey;
    final value = eventKey;
    if (value.contains('哪里') || value.contains('在哪') || value.contains('位置')) {
      return 'LOCATION';
    }
    if (value.contains('心情') || value.contains('开心')) return 'MOOD';
    if (value.contains('最近') || value.contains('发生')) return 'RECENT';
    if (value.contains('什么时候') && value.contains('出发')) {
      return 'EVENT_DEPARTURE_TIME';
    }
    if (value.contains('决定') || value.contains('建议')) {
      return 'EVENT_ADVICE';
    }
    if (value.contains('为什么') && value.contains('去')) {
      return 'EVENT_REASON';
    }
    return value;
  }
}
