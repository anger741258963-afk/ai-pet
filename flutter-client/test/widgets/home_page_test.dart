import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/app.dart';
import 'package:virtual_ai_pet/core/theme/app_theme.dart';
import 'package:virtual_ai_pet/core/widgets/app_components.dart';
import 'package:virtual_ai_pet/models/api_models.dart';
import 'package:virtual_ai_pet/models/pet_type.dart';
import 'package:virtual_ai_pet/pet/animation/pet_animation_state.dart';

import '../support/fake_pet_gateway.dart';
import '../support/test_harness.dart';

void main() {
  testWidgets('home centers one pet scene, one primary event and fixed chat', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(390, 844);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final services = await authenticatedServices(FakePetGateway());
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('home-pet-scene-card')), findsOneWidget);
    expect(find.byKey(const Key('home-pet-speech-bubble')), findsOneWidget);
    expect(find.byKey(const Key('home-primary-card')), findsOneWidget);
    expect(find.byKey(const Key('pending-decision')), findsOneWidget);
    expect(find.text('此刻陪在你身边'), findsNothing);
    expect(find.byKey(const Key('home-chat-input')), findsOneWidget);
    expect(find.byKey(const Key('home-fixed-chat-dock')), findsOneWidget);
    expect(find.byType(QuickQuestionChip), findsNWidgets(2));
    expect(
      tester.getSize(find.byKey(const Key('home-pet-scene-card'))).height,
      lessThan(270),
    );
    expect(
      tester.getBottomLeft(find.byKey(const Key('home-chat-input'))).dy,
      lessThan(
        tester.getTopLeft(find.byKey(const Key('primary-navigation-bar'))).dy,
      ),
    );
  });

  testWidgets('speech belongs to the scene and opens the complete chat', (
    tester,
  ) async {
    final services = await authenticatedServices(FakePetGateway());
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();

    expect(
      find.descendant(
        of: find.byKey(const Key('home-pet-scene-card')),
        matching: find.byKey(const Key('home-pet-speech-bubble')),
      ),
      findsOneWidget,
    );
    await tester.tap(find.byKey(const Key('home-pet-speech-bubble')));
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('chat-history-list')), findsOneWidget);
  });

  testWidgets('quiet home uses a 3:2 pet scene card', (tester) async {
    tester.view.physicalSize = const Size(390, 844);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final gateway = FakePetGateway()
      ..currentState = const PetStateView(
        petNo: 'PET_001',
        location: 'LAKE_HOUSE',
        action: 'SIT',
        status: 'HOME_IDLE',
        energy: 70,
        mood: 65,
      )
      ..diaryItemsOverride = const [];
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('home-primary-card')), findsNothing);
    expect(
      tester.getSize(find.byKey(const Key('home-pet-scene-card'))).height,
      greaterThan(AppSizes.homeSceneHeight),
    );
    expect(
      tester.getBottomLeft(find.byKey(const Key('home-pet-scene-card'))).dy,
      lessThanOrEqualTo(
        tester.getTopLeft(find.byKey(const Key('home-care-actions'))).dy,
      ),
    );
    expect(find.byKey(const Key('home-fixed-quick-questions')), findsNothing);
    expect(find.byKey(const Key('home-inline-quick-questions')), findsNothing);
  });

  testWidgets(
    'care remains discoverable from available actions when need is none',
    (tester) async {
      final gateway = FakePetGateway()
        ..currentState = const PetStateView(
          petNo: 'PET_001',
          location: 'LAKE_HOUSE',
          action: 'SIT',
          status: 'HOME_IDLE',
          energy: 70,
          mood: 65,
        )
        ..diaryItemsOverride = const []
        ..careStateValue = const CareStateView(
          currentNeed: 'NONE',
          availableActions: [
            'FEED',
            'TOUCH_HEAD',
            'TOUCH_CHEEK',
            'PLAY',
            'KEEP_COMPANY',
          ],
          recommendedActions: [],
          nextRefreshAt: null,
          careAvailable: true,
        );
      final services = await authenticatedServices(gateway);
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pumpAndSettle();
      await tester.drag(
        find.byKey(const Key('home-scroll')),
        const Offset(0, -360),
      );
      await tester.pumpAndSettle();
      expect(find.text('日常状态'), findsNothing);
      expect(find.textContaining('当前状态：'), findsNothing);
      expect(find.textContaining('当前需要：'), findsNothing);
      expect(find.byKey(const Key('home-care-action-FEED')), findsOneWidget);
      expect(find.byKey(const Key('home-care-action-TOUCH')), findsOneWidget);
      expect(find.byKey(const Key('home-care-action-PLAY')), findsNothing);
      expect(
        find.byKey(const Key('home-care-action-KEEP_COMPANY')),
        findsNothing,
      );
    },
  );

  testWidgets('dog and cat home both render the simplified companion layout', (
    tester,
  ) async {
    for (final type in PetType.values) {
      final gateway = FakePetGateway()
        ..currentPet = PetView(
          petNo: 'PET_001',
          petType: type,
          name: type == PetType.dog ? '小灰' : '团子',
          growthStage: 'CHILD',
          chapterId: 'CHAPTER_01',
          chapterCycle: 1,
        )
        ..currentState = const PetStateView(
          petNo: 'PET_001',
          location: 'LAKE_HOUSE',
          action: 'SIT',
          status: 'HOME_IDLE',
          energy: 70,
          mood: 65,
        )
        ..diaryItemsOverride = const [];
      final services = await authenticatedServices(gateway);
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pumpAndSettle();

      await tester.drag(
        find.byKey(const Key('home-scroll')),
        const Offset(0, -360),
      );
      await tester.pumpAndSettle();

      expect(find.text('日常状态'), findsNothing);
      expect(find.byKey(const Key('home-environment-summary')), findsOneWidget);
      expect(
        find.byKey(const Key('home-care-action-KEEP_COMPANY')),
        findsOneWidget,
      );
      expect(find.byKey(const Key('home-care-action-TOUCH')), findsOneWidget);
      expect(find.byKey(const Key('home-care-action-FEED')), findsNothing);
      expect(find.byKey(const Key('home-care-action-PLAY')), findsNothing);
      expect(tester.takeException(), isNull);
      await tester.pumpWidget(const SizedBox.shrink());
      services.dispose();
    }
  });

  testWidgets(
    'care feedback uses the pet bubble and touch keeps only its region choice',
    (tester) async {
      final gateway = FakePetGateway()
        ..currentState = const PetStateView(
          petNo: 'PET_001',
          location: 'LAKE_HOUSE',
          action: 'SIT',
          status: 'HOME_IDLE',
          energy: 70,
          mood: 65,
        )
        ..diaryItemsOverride = const []
        ..careStateValue = const CareStateView(
          currentNeed: 'HUNGRY',
          availableActions: ['FEED', 'TOUCH_HEAD', 'TOUCH_CHEEK'],
          recommendedActions: ['FEED'],
          nextRefreshAt: null,
          careAvailable: true,
        );
      final services = await authenticatedServices(gateway);
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pumpAndSettle();
      await tester.drag(
        find.byKey(const Key('home-scroll')),
        const Offset(0, -360),
      );
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const Key('home-care-action-FEED')));
      await tester.pump();
      await tester.pump(const Duration(seconds: 2));
      await tester.pump(const Duration(milliseconds: 300));
      expect(gateway.careActionCalls, 1);
      expect(find.byKey(const Key('home-pet-speech')), findsOneWidget);
      expect(find.text('你坐在旁边后，它慢慢放松下来了。'), findsOneWidget);
      expect(find.text('这次没有改变它当前的需要。'), findsNothing);
      expect(find.text('我知道了'), findsNothing);
      expect(find.byKey(const Key('home-care-cooldown-FEED')), findsNothing);
      expect(find.text('稍后再试'), findsNothing);
      expect(find.byKey(const Key('home-care-action-FEED')), findsNothing);

      await tester.tap(find.byKey(const Key('home-care-action-TOUCH')));
      await tester.pumpAndSettle();
      expect(find.byKey(const Key('care-touch-head')), findsOneWidget);
      expect(find.byKey(const Key('care-touch-cheek')), findsOneWidget);
      await tester.tap(find.byKey(const Key('care-touch-head')));
      await tester.pumpAndSettle();
      expect(find.byKey(const Key('care-touch-head')), findsNothing);
      await tester.pump(const Duration(seconds: 2));
      expect(gateway.careActionCalls, 2);
      expect(find.text('你坐在旁边后，它慢慢放松下来了。'), findsOneWidget);
    },
  );

  testWidgets(
    'only the submitted care action shows loading and repeated taps submit once',
    (tester) async {
      final gate = Completer<CareActionView>();
      final gateway = FakePetGateway()
        ..currentState = const PetStateView(
          petNo: 'PET_001',
          location: 'LAKE_HOUSE',
          action: 'SIT',
          status: 'HOME_IDLE',
          energy: 70,
          mood: 65,
        )
        ..diaryItemsOverride = const []
        ..careActionGate = gate;
      final services = await authenticatedServices(gateway);
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pumpAndSettle();
      await tester.drag(
        find.byKey(const Key('home-scroll')),
        const Offset(0, -360),
      );
      await tester.pumpAndSettle();

      await tester.tap(find.byKey(const Key('home-care-action-KEEP_COMPANY')));
      await tester.pump();
      await tester.tap(find.byKey(const Key('home-care-action-KEEP_COMPANY')));
      await tester.pump();
      expect(gateway.careActionCalls, 1);
      expect(
        find.byKey(const Key('home-care-loading-KEEP_COMPANY')),
        findsOneWidget,
      );

      gate.complete(
        CareActionView(
          actionType: 'KEEP_COMPANY',
          resultCode: 'NEED_MATCHED',
          reactionCode: 'RELAXED',
          repeatStage: 'FRESH',
          responseText: '服务端的陪伴回应。',
          needBefore: 'WANTS_COMPANY',
          needAfter: 'NONE',
          emotionAfter: 'CALM',
          effective: true,
          cooldownUntil: null,
        ),
      );
      await tester.pump(const Duration(milliseconds: 2300));
      expect(
        find.byKey(const Key('home-care-loading-KEEP_COMPANY')),
        findsNothing,
      );
    },
  );

  testWidgets(
    'new care bubble replaces the old timer then restores ambient speech',
    (tester) async {
      final gateway = FakePetGateway()
        ..currentState = const PetStateView(
          petNo: 'PET_001',
          location: 'LAKE_HOUSE',
          action: 'SIT',
          status: 'HOME_IDLE',
          energy: 70,
          mood: 65,
        )
        ..diaryItemsOverride = const []
        ..careActionResponses.addAll([
          CareActionView(
            actionType: 'KEEP_COMPANY',
            resultCode: 'NEED_MATCHED',
            reactionCode: 'RELAXED',
            repeatStage: 'FRESH',
            responseText: '第一条服务端反馈。',
            needBefore: 'WANTS_COMPANY',
            needAfter: 'NONE',
            emotionAfter: 'CALM',
            effective: true,
            cooldownUntil: null,
          ),
          CareActionView(
            actionType: 'TOUCH_HEAD',
            resultCode: 'NEED_MATCHED',
            reactionCode: 'ENJOYED',
            repeatStage: 'FAMILIAR',
            responseText: '第二条服务端反馈。',
            needBefore: 'WANTS_COMPANY',
            needAfter: 'NONE',
            emotionAfter: 'CALM',
            effective: true,
            cooldownUntil: null,
          ),
        ]);
      final services = await authenticatedServices(gateway);
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pumpAndSettle();
      await tester.drag(
        find.byKey(const Key('home-scroll')),
        const Offset(0, -360),
      );
      await tester.pumpAndSettle();

      await tester.tap(find.byKey(const Key('home-care-action-KEEP_COMPANY')));
      await tester.pump(const Duration(milliseconds: 2300));
      expect(find.text('第一条服务端反馈。'), findsOneWidget);
      await tester.tap(find.byKey(const Key('home-care-action-TOUCH')));
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const Key('care-touch-head')));
      await tester.pump(const Duration(milliseconds: 1200));
      expect(find.text('第二条服务端反馈。'), findsOneWidget);

      await tester.pump(const Duration(seconds: 3));
      expect(find.text('第二条服务端反馈。'), findsOneWidget);
      await tester.pump(const Duration(seconds: 2));
      expect(find.text('第二条服务端反馈。'), findsNothing);
      expect(find.textContaining('想离你近一点'), findsOneWidget);
    },
  );

  testWidgets(
    'disposing during a care bubble does not leave a timer setState',
    (tester) async {
      final gateway = FakePetGateway()
        ..currentState = const PetStateView(
          petNo: 'PET_001',
          location: 'LAKE_HOUSE',
          action: 'SIT',
          status: 'HOME_IDLE',
          energy: 70,
          mood: 65,
        )
        ..diaryItemsOverride = const [];
      final services = await authenticatedServices(gateway);
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pumpAndSettle();
      await tester.drag(
        find.byKey(const Key('home-scroll')),
        const Offset(0, -360),
      );
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const Key('home-care-action-KEEP_COMPANY')));
      await tester.pump(const Duration(milliseconds: 2300));
      expect(find.text('你坐在旁边后，它慢慢放松下来了。'), findsOneWidget);
      await tester.pumpWidget(const SizedBox());
      await tester.pump(const Duration(seconds: 5));
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets('home keeps one recommended action and one secondary action', (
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
      )
      ..diaryItemsOverride = const []
      ..careStateValue = const CareStateView(
        currentNeed: 'WANTS_COMPANY',
        availableActions: [
          'FEED',
          'TOUCH_HEAD',
          'TOUCH_CHEEK',
          'PLAY',
          'KEEP_COMPANY',
        ],
        recommendedActions: ['KEEP_COMPANY'],
        nextRefreshAt: null,
        careAvailable: true,
      );
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.drag(
      find.byKey(const Key('home-scroll')),
      const Offset(0, -360),
    );
    await tester.pumpAndSettle();

    expect(find.text('推荐你：'), findsNothing);
    expect(find.text('推荐'), findsNothing);
    expect(find.byKey(const Key('home-care-action-FEED')), findsOneWidget);
    expect(find.byKey(const Key('home-care-action-TOUCH')), findsNothing);
    expect(find.byKey(const Key('home-care-action-PLAY')), findsNothing);
    expect(
      tester
          .getTopLeft(find.byKey(const Key('home-care-action-KEEP_COMPANY')))
          .dy,
      lessThan(
        tester.getTopLeft(find.byKey(const Key('home-care-action-FEED'))).dy,
      ),
    );
  });

  testWidgets('unavailable care explains why and does not offer actions', (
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
      )
      ..diaryItemsOverride = const []
      ..careStateValue = const CareStateView(
        currentNeed: 'NONE',
        availableActions: [],
        recommendedActions: [],
        nextRefreshAt: null,
        careAvailable: false,
        unavailableReason: 'JUST_ATE',
      );
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.drag(
      find.byKey(const Key('home-scroll')),
      const Offset(0, -360),
    );
    await tester.pumpAndSettle();

    expect(find.text('栗子刚吃饱啦。'), findsOneWidget);
    expect(find.text('稍后再试'), findsNothing);
    expect(find.byKey(const Key('home-care-actions')), findsNothing);
    final tapRevision = services.petVisual.tapRevision;
    await tester.tap(find.byKey(const Key('home-pet-visual')));
    await tester.pumpAndSettle();
    expect(services.petVisual.tapRevision, tapRevision);
    expect(find.byKey(const Key('care-touch-head')), findsNothing);
  });

  testWidgets('dog and cat share the same sleep and normal outing gates', (
    tester,
  ) async {
    for (final type in PetType.values) {
      final sleepingGateway = FakePetGateway()
        ..currentPet = PetView(
          petNo: 'PET_001',
          petType: type,
          name: type == PetType.dog ? '小灰' : '团子',
          growthStage: 'CHILD',
          chapterId: 'CHAPTER_01',
          chapterCycle: 1,
        )
        ..currentState = const PetStateView(
          petNo: 'PET_001',
          location: 'LAKE_HOUSE',
          action: 'SLEEP',
          status: 'RESTING',
          energy: 70,
          mood: 65,
        )
        ..diaryItemsOverride = const [];
      final sleepingServices = await authenticatedServices(sleepingGateway);
      await tester.pumpWidget(VirtualPetApp(services: sleepingServices));
      await tester.pumpAndSettle();
      expect(find.byKey(const Key('home-pet-visual')), findsOneWidget);
      expect(find.textContaining('休息中'), findsOneWidget);
      expect(tester.takeException(), isNull);
      await tester.pumpWidget(const SizedBox.shrink());
      sleepingServices.dispose();

      final outingGateway = FakePetGateway()
        ..currentPet = PetView(
          petNo: 'PET_001',
          petType: type,
          name: type == PetType.dog ? '小灰' : '团子',
          growthStage: 'CHILD',
          chapterId: 'CHAPTER_01',
          chapterCycle: 1,
        )
        ..currentState = PetStateView(
          petNo: 'PET_001',
          location: 'NEIGHBORHOOD',
          action: 'WALK',
          status: 'NORMAL_OUTING',
          energy: 70,
          mood: 65,
          stateExpectedEndAt: DateTime.now().add(const Duration(seconds: 60)),
        )
        ..diaryItemsOverride = const []
        ..careStateValue = CareStateView(
          currentNeed: 'NONE',
          availableActions: const [],
          recommendedActions: const [],
          nextRefreshAt: null,
          careAvailable: false,
          unavailableReason: 'PET_OUTING',
          expectedReturnAt: DateTime.now().add(const Duration(seconds: 60)),
          returnTimeStatus: 'ESTIMATED',
        );
      final outingServices = await authenticatedServices(outingGateway);
      await tester.pumpWidget(VirtualPetApp(services: outingServices));
      await tester.pumpAndSettle();
      expect(find.byKey(const Key('home-pet-visual')), findsNothing);
      await tester.drag(
        find.byKey(const Key('home-scroll')),
        const Offset(0, -360),
      );
      await tester.pumpAndSettle();
      expect(find.byKey(const Key('home-normal-outing-card')), findsOneWidget);
      expect(
        find.byKey(const Key('home-outing-recall-button')),
        findsOneWidget,
      );
      expect(tester.takeException(), isNull);
      await tester.pumpWidget(const SizedBox.shrink());
      outingServices.dispose();
    }
  });

  testWidgets(
    'outing shows an estimated return, hides care and keeps location chat shortcuts',
    (tester) async {
      final gateway = FakePetGateway()
        ..currentState = const PetStateView(
          petNo: 'PET_001',
          location: 'MIST_FOREST',
          action: 'WALK',
          status: 'OUTING',
          energy: 70,
          mood: 65,
        )
        ..diaryItemsOverride = const []
        ..careStateValue = CareStateView(
          currentNeed: 'NONE',
          availableActions: [],
          recommendedActions: [],
          nextRefreshAt: null,
          careAvailable: false,
          unavailableReason: 'PET_OUTING',
          expectedReturnAt: DateTime.now().add(const Duration(hours: 1)),
          returnTimeStatus: 'ESTIMATED',
        );
      final services = await authenticatedServices(gateway);
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pumpAndSettle();
      await tester.drag(
        find.byKey(const Key('home-scroll')),
        const Offset(0, -360),
      );
      await tester.pumpAndSettle();

      expect(find.byKey(const Key('home-outing-care-card')), findsOneWidget);
      expect(find.byKey(const Key('home-care-panel')), findsNothing);
      expect(find.text('故事还在继续'), findsOneWidget);
      expect(find.textContaining('预计'), findsOneWidget);
      expect(find.textContaining('PM'), findsNothing);
      expect(find.text('等它带着新的消息回来。'), findsOneWidget);
      expect(find.textContaining('当前状态：'), findsNothing);
      expect(find.textContaining('心情：'), findsNothing);
      expect(find.byKey(const Key('home-care-actions')), findsNothing);
      expect(
        find.byKey(const Key('home-inline-quick-questions')),
        findsNothing,
      );
    },
  );

  testWidgets(
    'outing without a reliable return time explains that it is unknown',
    (tester) async {
      final gateway = FakePetGateway()
        ..currentState = const PetStateView(
          petNo: 'PET_001',
          location: 'MIST_FOREST',
          action: 'WALK',
          status: 'OUTING',
          energy: 70,
          mood: 65,
        )
        ..diaryItemsOverride = const []
        ..careStateValue = const CareStateView(
          currentNeed: 'NONE',
          availableActions: [],
          recommendedActions: [],
          nextRefreshAt: null,
          careAvailable: false,
          unavailableReason: 'PET_OUTING',
          returnTimeStatus: 'UNKNOWN',
        );
      final services = await authenticatedServices(gateway);
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pumpAndSettle();
      await tester.drag(
        find.byKey(const Key('home-scroll')),
        const Offset(0, -360),
      );
      await tester.pumpAndSettle();

      expect(find.text('它还没有确定什么时候回来，有计划后会告诉你。'), findsOneWidget);
      expect(find.byKey(const Key('home-outing-care-card')), findsOneWidget);
      expect(find.byKey(const Key('home-care-actions')), findsNothing);
    },
  );

  testWidgets(
    'normal outing has a local countdown, hides the pet and can be recalled',
    (tester) async {
      final gateway = FakePetGateway()
        ..currentState = PetStateView(
          petNo: 'PET_001',
          location: 'NEIGHBORHOOD',
          action: 'WALK',
          status: 'NORMAL_OUTING',
          energy: 70,
          mood: 65,
          stateExpectedEndAt: DateTime.now().add(const Duration(seconds: 60)),
        )
        ..diaryItemsOverride = const []
        ..careStateValue = CareStateView(
          currentNeed: 'NONE',
          availableActions: const [],
          recommendedActions: const [],
          nextRefreshAt: null,
          careAvailable: false,
          unavailableReason: 'PET_OUTING',
          expectedReturnAt: DateTime.now().add(const Duration(seconds: 60)),
          returnTimeStatus: 'ESTIMATED',
        );
      final services = await authenticatedServices(gateway);
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pumpAndSettle();

      expect(find.byKey(const Key('home-pet-visual')), findsNothing);
      await tester.drag(
        find.byKey(const Key('home-scroll')),
        const Offset(0, -360),
      );
      await tester.pumpAndSettle();
      expect(find.byKey(const Key('home-normal-outing-card')), findsOneWidget);
      expect(
        find.byKey(const Key('home-normal-outing-countdown')),
        findsOneWidget,
      );
      expect(
        find.byKey(const Key('home-outing-recall-button')),
        findsOneWidget,
      );

      await tester.tap(find.byKey(const Key('home-outing-recall-button')));
      await tester.pumpAndSettle();

      expect(gateway.recallOutingCalls, 1);
      expect(find.byKey(const Key('home-normal-outing-card')), findsNothing);
      expect(find.byKey(const Key('home-pet-visual')), findsOneWidget);
      expect(find.byKey(const Key('home-chat-input')), findsOneWidget);
      expect(find.byKey(const Key('home-care-action-TOUCH')), findsOneWidget);
    },
  );

  testWidgets('normal outing recall failure keeps the outgoing state visible', (
    tester,
  ) async {
    final gateway = FakePetGateway()
      ..currentState = PetStateView(
        petNo: 'PET_001',
        location: 'NEIGHBORHOOD',
        action: 'WALK',
        status: 'NORMAL_OUTING',
        energy: 70,
        mood: 65,
        stateExpectedEndAt: DateTime.now().add(const Duration(seconds: 60)),
      )
      ..diaryItemsOverride = const []
      ..recallOutingFailure = StateError('network')
      ..careStateValue = const CareStateView(
        currentNeed: 'NONE',
        availableActions: [],
        recommendedActions: [],
        nextRefreshAt: null,
        careAvailable: false,
        unavailableReason: 'PET_OUTING',
        returnTimeStatus: 'ESTIMATED',
      );
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.drag(
      find.byKey(const Key('home-scroll')),
      const Offset(0, -360),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.byKey(const Key('home-outing-recall-button')));
    await tester.pump();

    expect(gateway.recallOutingCalls, 1);
    expect(find.byKey(const Key('home-normal-outing-card')), findsOneWidget);
    expect(find.byKey(const Key('home-pet-visual')), findsNothing);
  });

  testWidgets(
    'resuming refreshes normal outing state from the server deadline',
    (tester) async {
      final gateway = FakePetGateway()
        ..currentState = PetStateView(
          petNo: 'PET_001',
          location: 'NEIGHBORHOOD',
          action: 'WALK',
          status: 'NORMAL_OUTING',
          energy: 70,
          mood: 65,
          stateExpectedEndAt: DateTime.now().add(const Duration(seconds: 20)),
        )
        ..diaryItemsOverride = const []
        ..careStateValue = CareStateView(
          currentNeed: 'NONE',
          availableActions: const [],
          recommendedActions: const [],
          nextRefreshAt: null,
          careAvailable: false,
          unavailableReason: 'PET_OUTING',
          expectedReturnAt: DateTime.now().add(const Duration(seconds: 20)),
          returnTimeStatus: 'ESTIMATED',
        );
      final services = await authenticatedServices(gateway);
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pumpAndSettle();
      expect(find.byKey(const Key('home-pet-visual')), findsNothing);

      gateway.currentState = const PetStateView(
        petNo: 'PET_001',
        location: 'LAKE_HOUSE',
        action: 'IDLE',
        status: 'HOME_IDLE',
        energy: 70,
        mood: 65,
      );
      tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.paused);
      tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.hidden);
      tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.inactive);
      tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
      await tester.pumpAndSettle();

      expect(find.byKey(const Key('home-normal-outing-card')), findsNothing);
      expect(find.byKey(const Key('home-pet-visual')), findsOneWidget);
    },
  );

  testWidgets('sleeping only offers touch and quiet company', (tester) async {
    final gateway = FakePetGateway()
      ..currentState = const PetStateView(
        petNo: 'PET_001',
        location: 'LAKE_HOUSE',
        action: 'SLEEP',
        status: 'RESTING',
        energy: 70,
        mood: 65,
      )
      ..diaryItemsOverride = const []
      ..careStateValue = const CareStateView(
        currentNeed: 'TIRED',
        availableActions: [
          'FEED',
          'TOUCH_HEAD',
          'TOUCH_CHEEK',
          'PLAY',
          'KEEP_COMPANY',
        ],
        recommendedActions: ['KEEP_COMPANY'],
        nextRefreshAt: null,
        careAvailable: true,
      );
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.drag(
      find.byKey(const Key('home-scroll')),
      const Offset(0, -360),
    );
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('home-care-action-TOUCH')), findsOneWidget);
    expect(
      find.byKey(const Key('home-care-action-KEEP_COMPANY')),
      findsOneWidget,
    );
    expect(find.byKey(const Key('home-care-action-FEED')), findsNothing);
    expect(find.byKey(const Key('home-care-action-PLAY')), findsNothing);
  });

  testWidgets('fixed composer remains visible while homepage scrolls', (
    tester,
  ) async {
    final services = await authenticatedServices(FakePetGateway());
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    final before = tester
        .getTopLeft(find.byKey(const Key('home-chat-input')))
        .dy;

    await tester.drag(
      find.byKey(const Key('home-scroll')),
      const Offset(0, -500),
    );
    await tester.pumpAndSettle();

    expect(
      tester.getTopLeft(find.byKey(const Key('home-chat-input'))).dy,
      before,
    );
  });

  testWidgets('keyboard hides questions but keeps the composer above it', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(390, 844);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    addTearDown(tester.view.resetViewInsets);
    final services = await authenticatedServices(FakePetGateway());
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();

    await tester.tap(find.byKey(const Key('home-chat-input')));
    tester.view.viewInsets = const FakeViewPadding(bottom: 300);
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('home-fixed-quick-questions')), findsNothing);
    expect(
      tester.getBottomLeft(find.byKey(const Key('home-chat-input'))).dy,
      lessThanOrEqualTo(544),
    );
  });

  testWidgets('quick reply updates only the pet speech bubble', (tester) async {
    final gateway = FakePetGateway()..replyGate = Completer<void>();
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();

    await tester.tap(find.byType(QuickQuestionChip).first);
    await tester.pump();
    expect(find.text('我正在认真想怎么回答你…'), findsOneWidget);
    expect(services.petVisual.state, PetVisualState.thinking);
    expect(gateway.replyCommands, hasLength(1));

    gateway.replyGate!.complete();
    await tester.pump();
    expect(services.petVisual.state, PetVisualState.talking);
    await tester.pumpAndSettle();
    final reply = services.chat.latestReply!.reply;
    expect(find.byKey(const Key('home-pet-speech')), findsOneWidget);
    expect(find.text(reply), findsOneWidget);
    expect(find.byKey(const Key('home-chat-reply-feedback')), findsNothing);
    expect(gateway.replyCommands, hasLength(1));
    expect(services.petVisual.state, PetVisualState.happy);
  });

  testWidgets('a diary item never renders as a homepage primary card', (
    tester,
  ) async {
    final gateway = FakePetGateway()
      ..diaryItemsOverride = [
        const DiarySummaryView(
          diaryDate: '2026-07-18',
          title: '门外的蓝色微光',
          preview: '我在门口看见了一点蓝色的光。',
          hasPetEvent: true,
          hasUserEvent: false,
        ),
      ];
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();

    await tester.scrollUntilVisible(
      find.text('想听听你的建议'),
      120,
      scrollable: find.descendant(
        of: find.byKey(const Key('home-scroll')),
        matching: find.byType(Scrollable),
      ),
    );
    expect(find.text('最近的回忆'), findsNothing);
    expect(find.text('想听听你的建议'), findsOneWidget);
  });

  testWidgets(
    'event result is the only main content and long names truncate safely',
    (tester) async {
      final gateway = FakePetGateway()
        ..currentPet = const PetView(
          petNo: 'PET_001',
          petType: PetType.dog,
          name: '一只名字稍微有点长的宠物',
          growthStage: 'CHILD',
          chapterId: 'CHAPTER_01',
          chapterCycle: 1,
        )
        ..currentState = const PetStateView(
          petNo: 'PET_001',
          location: 'MIST_FOREST',
          action: 'WALK',
          status: 'HOME_IDLE_AFTER_EVENT',
          energy: 70,
          mood: 65,
          proactiveMessage: ProactiveMessageView(
            type: 'EVENT_RETURN',
            content: '我从树林回来了，还带回一片叶子。',
          ),
        );
      final services = await authenticatedServices(gateway);
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pumpAndSettle();

      await tester.scrollUntilVisible(
        find.text('刚刚发生的事'),
        120,
        scrollable: find.descendant(
          of: find.byKey(const Key('home-scroll')),
          matching: find.byType(Scrollable),
        ),
      );
      expect(find.text('刚刚发生的事'), findsOneWidget);
      expect(find.byKey(const Key('home-primary-card')), findsOneWidget);
      expect(find.text('最近的回忆'), findsNothing);
      expect(tester.takeException(), isNull);
    },
  );
}
