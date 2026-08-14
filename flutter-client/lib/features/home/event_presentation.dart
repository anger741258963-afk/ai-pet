import 'home_state.dart';

/// One presentation derivation for Home, Chat header and quick questions.
/// Server `pendingDecision` is the only source that can request user action.
enum EventPresentationState {
  none,
  waitingForUser,
  inProgress,
  completedUnread,
  completedRead,
}

class QuickQuestionPresentation {
  const QuickQuestionPresentation({
    required this.label,
    required this.sourceType,
    this.sourceId,
    this.eventRecordId,
    this.semanticKey,
  });

  final String label;
  final String sourceType;
  final String? sourceId;
  final int? eventRecordId;
  final String? semanticKey;
}

String eventQuestionSemanticKey(String raw) {
  final value = raw.toLowerCase().replaceAll(RegExp(r'[\s，。！？、,.!?]'), '');
  if (value.contains('安全吗') ||
      value.contains('安不安全') ||
      value.contains('是否安全') ||
      value.contains('有没有危险') ||
      value.contains('有危险吗') ||
      value.contains('会不会危险') ||
      value.contains('危险吗')) {
    return 'EVENT_SAFETY';
  }
  if ((value.contains('什么时候') ||
          value.contains('何时') ||
          value.contains('几点')) &&
      (value.contains('出发') || value.contains('去') || value.contains('走'))) {
    return 'EVENT_DEPARTURE_TIME';
  }
  if ((value.contains('为什么') || value.contains('什么原因')) &&
      (value.contains('去') ||
          value.contains('出发') ||
          value.contains('树林') ||
          value.contains('离开'))) {
    return 'EVENT_REASON';
  }
  return value;
}

class EventPresentation {
  const EventPresentation({
    required this.state,
    this.eventRecordId,
    this.content,
  });

  final EventPresentationState state;
  final int? eventRecordId;
  final String? content;

  bool get needsAdvice => state == EventPresentationState.waitingForUser;
  bool get hasUnreadResult => state == EventPresentationState.completedUnread;
}

class EventPresentationResolver {
  const EventPresentationResolver();

  EventPresentation resolve(PetSnapshot? snapshot) {
    if (snapshot == null) {
      return const EventPresentation(state: EventPresentationState.none);
    }
    final pending = snapshot.currentEvent;
    if (pending != null) {
      return EventPresentation(
        state: EventPresentationState.waitingForUser,
        eventRecordId: pending.eventRecordId,
        content: pending.content,
      );
    }
    final proactive = snapshot.source.proactiveMessage;
    if (_isCompletedEvent(proactive?.type)) {
      return EventPresentation(
        state: proactive?.eventResultReadAt == null
            ? EventPresentationState.completedUnread
            : EventPresentationState.completedRead,
        eventRecordId: proactive?.navigationTarget?.eventRecordId,
        content: proactive?.content,
      );
    }
    return const EventPresentation(state: EventPresentationState.none);
  }

  bool _isCompletedEvent(String? raw) {
    final type = raw?.trim().toUpperCase() ?? '';
    return type.contains('EVENT_RETURN') ||
        type.contains('EVENT_RESULT') ||
        type.contains('OUTING_RETURN') ||
        type.endsWith('_COMPLETED');
  }
}
