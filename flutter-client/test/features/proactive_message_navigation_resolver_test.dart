import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/features/chat/proactive_message_navigation_resolver.dart';
import 'package:virtual_ai_pet/models/api_models.dart';

void main() {
  test('historical proactive message keeps its own event record target', () {
    final result = ProactiveMessageNavigationResolver.resolve(
      const ProactiveNavigationTargetView(
        type: ProactiveNavigationType.historicalEvent,
        eventRecordId: 42,
      ),
    );
    expect(result.action, ProactiveNavigationAction.event);
    expect(result.targetId, 42);
  });

  test('missing target is deliberately non-interactive', () {
    final result = ProactiveMessageNavigationResolver.resolve(null);
    expect(result.canNavigate, isFalse);
  });

  test('touch habit proactive message routes to the interaction page', () {
    final result = ProactiveMessageNavigationResolver.resolve(
      const ProactiveNavigationTargetView(
        type: ProactiveNavigationType.interaction,
      ),
    );
    expect(result.action, ProactiveNavigationAction.interaction);
    expect(result.canNavigate, isTrue);
  });

  test(
    'first-week recap proactive message opens its persisted shared memory',
    () {
      final result = ProactiveMessageNavigationResolver.resolve(
        const ProactiveNavigationTargetView(
          type: ProactiveNavigationType.sharedMemory,
          memoryId: 73,
        ),
      );
      expect(result.action, ProactiveNavigationAction.sharedMemory);
      expect(result.targetId, 73);
      expect(result.canNavigate, isTrue);
    },
  );
}
