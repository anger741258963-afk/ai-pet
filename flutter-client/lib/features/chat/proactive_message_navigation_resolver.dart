import '../../models/api_models.dart';

enum ProactiveNavigationAction {
  event,
  diary,
  sharedMemory,
  chatMessage,
  interaction,
  petPreferences,
  relationshipGrowth,
  none,
}

class ProactiveNavigationResolution {
  const ProactiveNavigationResolution(this.action, {this.targetId});
  final ProactiveNavigationAction action;
  final int? targetId;
  bool get canNavigate => switch (action) {
    ProactiveNavigationAction.event ||
    ProactiveNavigationAction.diary ||
    ProactiveNavigationAction.sharedMemory => targetId != null,
    ProactiveNavigationAction.chatMessage ||
    ProactiveNavigationAction.interaction ||
    ProactiveNavigationAction.petPreferences ||
    ProactiveNavigationAction.relationshipGrowth => true,
    ProactiveNavigationAction.none => false,
  };
}

abstract final class ProactiveMessageNavigationResolver {
  static ProactiveNavigationResolution resolve(
    ProactiveNavigationTargetView? target,
  ) {
    if (target == null) {
      return const ProactiveNavigationResolution(
        ProactiveNavigationAction.none,
      );
    }
    return switch (target.type) {
      ProactiveNavigationType.currentEvent ||
      ProactiveNavigationType.historicalEvent =>
        target.eventRecordId == null
            ? const ProactiveNavigationResolution(
                ProactiveNavigationAction.none,
              )
            : ProactiveNavigationResolution(
                ProactiveNavigationAction.event,
                targetId: target.eventRecordId,
              ),
      ProactiveNavigationType.diary =>
        target.diaryId == null
            ? const ProactiveNavigationResolution(
                ProactiveNavigationAction.none,
              )
            : ProactiveNavigationResolution(
                ProactiveNavigationAction.diary,
                targetId: target.diaryId,
              ),
      ProactiveNavigationType.sharedMemory =>
        target.memoryId == null
            ? const ProactiveNavigationResolution(
                ProactiveNavigationAction.none,
              )
            : ProactiveNavigationResolution(
                ProactiveNavigationAction.sharedMemory,
                targetId: target.memoryId,
              ),
      ProactiveNavigationType.chatMessage =>
        const ProactiveNavigationResolution(
          ProactiveNavigationAction.chatMessage,
        ),
      ProactiveNavigationType.interaction =>
        const ProactiveNavigationResolution(
          ProactiveNavigationAction.interaction,
        ),
      ProactiveNavigationType.petPreferences =>
        const ProactiveNavigationResolution(
          ProactiveNavigationAction.petPreferences,
        ),
      ProactiveNavigationType.relationshipGrowth =>
        const ProactiveNavigationResolution(
          ProactiveNavigationAction.relationshipGrowth,
        ),
      ProactiveNavigationType.none => const ProactiveNavigationResolution(
        ProactiveNavigationAction.none,
      ),
    };
  }
}
