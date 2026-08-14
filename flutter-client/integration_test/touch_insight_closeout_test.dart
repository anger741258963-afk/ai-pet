import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:integration_test/integration_test.dart';
import 'package:virtual_ai_pet/app.dart';
import 'package:virtual_ai_pet/core/widgets/app_components.dart';
import 'package:virtual_ai_pet/models/api_models.dart';

import '../test/support/fake_pet_gateway.dart';
import '../test/support/test_harness.dart';

void main() {
  final binding = IntegrationTestWidgetsFlutterBinding.ensureInitialized();

  testWidgets('home touch and structured chat insight visual closeout', (
    tester,
  ) async {
    final gateway = FakePetGateway()
      ..currentState = const PetStateView(
        petNo: 'PET_001',
        location: 'LAKE_HOUSE',
        action: 'SIT',
        status: 'HOME_IDLE',
        energy: 70,
        mood: 65,
        latestInsight: HomeInsightView(
          id: 301,
          type: 'PET_PREFERENCE',
          sourceType: 'PET_TOUCH_PREFERENCE',
          sourceId: 1,
          title: '关于栗子的新发现',
          text: '它好像开始喜欢你摸摸它的头顶了。',
          targetType: 'PET_PREFERENCES',
          targetId: 301,
        ),
      );
    gateway.serverMessages
      ..clear()
      ..addAll([
        ChatMessageView(
          messageId: 301,
          role: ChatRole.pet,
          content: '我好像已经慢慢喜欢上你摸摸我的头顶了。',
          messageType: 'PET_PREFERENCE',
          insightType: 'PET_PREFERENCE',
          insightSourceType: 'PET_TOUCH_PREFERENCE',
          insightSourceId: 1,
          navigationTarget: const ProactiveNavigationTargetView(
            type: ProactiveNavigationType.petPreferences,
          ),
          createdAt: DateTime(2026, 8, 11, 10),
        ),
        ChatMessageView(
          messageId: 302,
          role: ChatRole.pet,
          content: '你最近常常摸摸我的头顶，我已经慢慢习惯啦。',
          messageType: 'INTERACTION_HABIT',
          insightType: 'INTERACTION_HABIT',
          insightSourceType: 'PET_MEMORY',
          insightSourceId: 2,
          navigationTarget: const ProactiveNavigationTargetView(
            type: ProactiveNavigationType.petPreferences,
          ),
          createdAt: DateTime(2026, 8, 11, 10, 1),
        ),
        ChatMessageView(
          messageId: 303,
          role: ChatRole.pet,
          content: '我们好像比刚认识的时候更熟悉彼此了。',
          messageType: 'RELATIONSHIP_CHANGE',
          insightType: 'RELATIONSHIP_CHANGE',
          insightSourceType: 'PET_RELATIONSHIP_STATE',
          insightSourceId: 1,
          navigationTarget: const ProactiveNavigationTargetView(
            type: ProactiveNavigationType.relationshipGrowth,
          ),
          createdAt: DateTime(2026, 8, 11, 10, 2),
        ),
      ]);
    gateway.careActionOverride = CareActionView(
      actionType: 'TOUCH_HEAD',
      resultCode: 'NEED_MATCHED',
      reactionCode: 'ENJOYED',
      repeatStage: 'FAMILIAR',
      responseText: '栗子舒服地眯起眼睛。',
      needBefore: 'WANTS_COMPANY',
      needAfter: 'NONE',
      emotionAfter: 'HAPPY',
      effective: true,
      cooldownUntil: null,
    );
    final services = await authenticatedServices(gateway);

    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.byKey(const Key('home-care-action-TOUCH')),
      180,
      scrollable: find
          .descendant(
            of: find.byKey(const Key('home-scroll')),
            matching: find.byType(Scrollable),
          )
          .first,
    );
    await tester.tap(find.byKey(const Key('home-care-action-TOUCH')));
    await tester.pumpAndSettle();
    await _saveScreenshot(binding, 'after_home_touch_sheet');

    await tester.tap(find.byKey(const Key('care-touch-head')));
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('care-touch-head')), findsNothing);
    await tester.pump(const Duration(milliseconds: 2300));
    expect(find.text('栗子舒服地眯起眼睛。'), findsOneWidget);
    await _saveScreenshot(binding, 'after_home_touch_feedback');

    await tester.tap(find.text('聊天'));
    await tester.pumpAndSettle();
    expect(find.byType(EventCard), findsNothing);
    expect(find.text('已完成'), findsNothing);
    expect(find.text('今天有没有什么想告诉我的？'), findsNothing);
    await _saveScreenshot(binding, 'after_chat_insight_semantics');
  });
}

Future<void> _saveScreenshot(
  IntegrationTestWidgetsFlutterBinding binding,
  String name,
) async {
  await binding.takeScreenshot(name);
}
