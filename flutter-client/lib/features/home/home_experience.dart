import 'event_presentation.dart';

/// Presentation-only modes for deciding what Home should emphasize.
///
/// These values do not replace server pet/event state. They only collapse the
/// current snapshot into one visual hierarchy.
enum HomeExperienceMode {
  normalHome,
  eventWaitingForUser,
  eventCompletedUnread,
  eventCompletedRead,
  normalOuting,
  storyOuting,
  sleeping,
  proactiveMessage,
  errorSync,
}

enum HomePriorityKind {
  eventAdvice,
  eventTeaser,
  proactiveMessage,
  care,
  normalOuting,
  storyOuting,
  sleeping,
  quietCompanion,
}

enum HomePriorityActionKind {
  eventDetail,
  care,
  recall,
  chat,
  interaction,
  sharedMemory,
}

class HomePriorityAction {
  const HomePriorityAction({
    required this.kind,
    required this.label,
    required this.sourceType,
    this.sourceId,
    this.careActionType,
    this.sharedMemoryId,
  });

  final HomePriorityActionKind kind;
  final String label;
  final String sourceType;
  final String? sourceId;
  final String? careActionType;
  final int? sharedMemoryId;
}

/// The one Home experience allowed to carry primary visual weight.
class HomePriorityContent {
  const HomePriorityContent({
    required this.kind,
    required this.title,
    required this.summary,
    required this.sourceType,
    this.sourceId,
    this.primaryAction,
    this.secondaryAction,
    this.navigationAction,
    this.quickQuestions = const [],
  });

  final HomePriorityKind kind;
  final String title;
  final String summary;
  final String sourceType;
  final String? sourceId;
  final HomePriorityAction? primaryAction;
  final HomePriorityAction? secondaryAction;
  final HomePriorityAction? navigationAction;
  final List<QuickQuestionPresentation> quickQuestions;

  bool get needsAttention => kind == HomePriorityKind.eventAdvice;

  int get primaryActionCount => primaryAction == null ? 0 : 1;
}
