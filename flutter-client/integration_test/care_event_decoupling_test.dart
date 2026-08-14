import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:integration_test/integration_test.dart';
import 'package:virtual_ai_pet/app.dart';
import 'package:virtual_ai_pet/models/api_models.dart';
import 'package:virtual_ai_pet/models/pet_type.dart';

import '../test/support/fake_pet_gateway.dart';
import '../test/support/test_harness.dart';

void main() {
  final binding = IntegrationTestWidgetsFlutterBinding.ensureInitialized();

  testWidgets('resting pet keeps care while one event awaits advice', (
    tester,
  ) async {
    final gateway = FakePetGateway()
      ..currentPet = const PetView(
        petNo: 'PET_001',
        petType: PetType.dog,
        name: '小灰',
        growthStage: 'CHILD',
        chapterId: 'CHAPTER_01',
        chapterCycle: 1,
      )
      ..currentState = const PetStateView(
        petNo: 'PET_001',
        location: 'LAKE_HOUSE',
        action: 'IDLE',
        status: 'RESTING',
        energy: 70,
        mood: 50,
        displayState: DisplayStateView(
          title: '正在等你的建议',
          description: '有件事正在等你回应。',
          expectedReturnText: '等你的建议',
        ),
        pendingDecision: PendingDecisionView(
          eventRecordId: 12,
          eventId: 'D01_FOREST_BLUE_LIGHT',
          content: '树林边有一道蓝光，你觉得我该怎么办？',
        ),
      )
      ..diaryItemsOverride = const []
      ..careStateValue = const CareStateView(
        currentNeed: 'TIRED',
        availableActions: ['FEED', 'TOUCH_HEAD', 'TOUCH_CHEEK', 'KEEP_COMPANY'],
        recommendedActions: ['KEEP_COMPANY'],
        nextRefreshAt: null,
        careAvailable: true,
      );
    final services = await authenticatedServices(gateway);

    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    expect(find.text('湖边小屋 · 正在休息'), findsOneWidget);
    expect(find.textContaining('想和你聊聊吗'), findsOneWidget);
    await binding.takeScreenshot('home_event_resting');

    await tester.scrollUntilVisible(
      find.byKey(const Key('home-care-action-KEEP_COMPANY')),
      180,
      scrollable: find
          .descendant(
            of: find.byKey(const Key('home-scroll')),
            matching: find.byType(Scrollable),
          )
          .first,
    );
    expect(find.byKey(const Key('home-care-action-FEED')), findsOneWidget);
    expect(find.byKey(const Key('home-care-action-TOUCH')), findsOneWidget);
    expect(find.byKey(const Key('home-care-action-PLAY')), findsOneWidget);
    expect(
      find.byKey(const Key('home-care-action-KEEP_COMPANY')),
      findsOneWidget,
    );
    await binding.takeScreenshot('home_care_available');

    await tester.tap(find.byKey(const Key('home-care-action-KEEP_COMPANY')));
    await tester.pump(const Duration(milliseconds: 2300));
    expect(gateway.careActionTypes, ['KEEP_COMPANY']);
    expect(gateway.chooseCalls, 0);

    await tester.tap(find.text('聊天'));
    await tester.pumpAndSettle();
    expect(find.text('湖边小屋 · 正在休息'), findsOneWidget);
    expect(find.text('● 有件事等你回应'), findsOneWidget);
    await binding.takeScreenshot('chat_event_badge');
  });
}
