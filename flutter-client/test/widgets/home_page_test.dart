import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/app.dart';
import 'package:virtual_ai_pet/core/theme/app_theme.dart';
import 'package:virtual_ai_pet/core/widgets/app_components.dart';
import 'package:virtual_ai_pet/features/chat/chat_page.dart';
import 'package:virtual_ai_pet/models/api_models.dart';
import 'package:virtual_ai_pet/models/pet_type.dart';
import 'package:virtual_ai_pet/pet/animation/pet_animation_state.dart';

import '../support/fake_pet_gateway.dart';
import '../support/test_harness.dart';

void main() {
  testWidgets('home centers pet scene, persistent care and fixed chat', (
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
    expect(find.byKey(const Key('home-primary-card')), findsNothing);
    expect(find.byKey(const Key('pending-decision')), findsNothing);
    expect(find.byKey(const Key('home-care-actions')), findsOneWidget);
    expect(
      find.byKey(const Key('home-primary-experience-action')),
      findsNothing,
    );
    expect(find.byKey(const Key('home-care-action-FEED')), findsOneWidget);
    expect(find.byKey(const Key('home-care-action-TOUCH')), findsOneWidget);
    expect(find.byKey(const Key('home-care-action-PLAY')), findsOneWidget);
    expect(
      find.byKey(const Key('home-care-action-KEEP_COMPANY')),
      findsOneWidget,
    );
    expect(find.text('此刻陪在你身边'), findsNothing);
    expect(find.byKey(const Key('home-chat-input')), findsOneWidget);
    expect(find.byKey(const Key('home-fixed-chat-dock')), findsOneWidget);
    expect(find.byType(QuickQuestionChip), findsOneWidget);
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
    final page = tester.widget<ChatPage>(find.byType(ChatPage));
    expect(page.entrySourceType, 'EVENT_ADVICE');
    expect(page.entryEventRecordId, 11);
  });

  testWidgets('completed event bubble opens chat with result event source', (
    tester,
  ) async {
    final gateway = FakePetGateway()
      ..currentState = const PetStateView(
        petNo: 'PET_001',
        location: 'LAKE_HOUSE',
        action: 'IDLE',
        status: 'HOME_IDLE_AFTER_EVENT',
        energy: 70,
        mood: 65,
        proactiveMessage: ProactiveMessageView(
          type: 'EVENT_RETURN',
          content: '我把小翎带回来了，现在它正在安静休息。',
          navigationTarget: ProactiveNavigationTargetView(
            type: ProactiveNavigationType.historicalEvent,
            eventRecordId: 933,
          ),
        ),
      );
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();

    await tester.tap(find.byKey(const Key('home-pet-speech-bubble')));
    await tester.pumpAndSettle();

    final page = tester.widget<ChatPage>(find.byType(ChatPage));
    expect(page.entrySourceType, 'EVENT_QUICK_QUESTION');
    expect(page.entryEventRecordId, 933);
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
    expect(find.byKey(const Key('home-fixed-quick-questions')), findsOneWidget);
    expect(find.byType(QuickQuestionChip), findsNWidgets(2));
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
      expect(find.byKey(const Key('home-care-action-PLAY')), findsOneWidget);
      expect(
        find.byKey(const Key('home-care-action-KEEP_COMPANY')),
        findsOneWidget,
      );
    },
  );

  testWidgets(
    'waiting event keeps resting behavior and server-owned care availability',
    (tester) async {
      tester.view.physicalSize = const Size(390, 844);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);
      final gateway = FakePetGateway()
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
          availableActions: [
            'FEED',
            'TOUCH_HEAD',
            'TOUCH_CHEEK',
            'KEEP_COMPANY',
          ],
          recommendedActions: ['KEEP_COMPANY'],
          nextRefreshAt: null,
          careAvailable: true,
        );
      final services = await authenticatedServices(gateway);
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pumpAndSettle();

      expect(find.text('湖边小屋 · 正在休息'), findsOneWidget);
      expect(find.textContaining('想和你聊聊吗'), findsOneWidget);
      expect(find.textContaining('等你回应'), findsNothing);
      await tester.drag(
        find.byKey(const Key('home-scroll')),
        const Offset(0, -360),
      );
      await tester.pumpAndSettle();

      for (final action in ['FEED', 'TOUCH', 'PLAY', 'KEEP_COMPANY']) {
        expect(find.byKey(Key('home-care-action-$action')), findsOneWidget);
      }
      expect(
        tester
            .widget<OutlinedButton>(
              find.byKey(const Key('home-care-action-TOUCH')),
            )
            .onPressed,
        isNotNull,
      );
      expect(
        tester
            .widget<OutlinedButton>(
              find.byKey(const Key('home-care-action-KEEP_COMPANY')),
            )
            .onPressed,
        isNotNull,
      );
      expect(
        tester
            .widget<OutlinedButton>(
              find.byKey(const Key('home-care-action-PLAY')),
            )
            .onPressed,
        isNull,
      );

      await tester.tap(find.byKey(const Key('home-care-action-KEEP_COMPANY')));
      await tester.pump(const Duration(milliseconds: 2300));
      expect(gateway.careActionTypes, ['KEEP_COMPANY']);
      expect(gateway.chooseCalls, 0);
      expect(gateway.currentState.pendingDecision?.eventRecordId, 12);
      expect(tester.takeException(), isNull);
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
      expect(find.byKey(const Key('home-care-action-FEED')), findsOneWidget);
      expect(find.byKey(const Key('home-care-action-PLAY')), findsOneWidget);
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
      expect(find.byKey(const Key('home-care-action-FEED')), findsOneWidget);
      expect(
        tester
            .widget<OutlinedButton>(
              find.byKey(const Key('home-care-action-FEED')),
            )
            .onPressed,
        isNull,
      );

      await tester.tap(find.byKey(const Key('home-care-action-TOUCH')));
      await tester.pumpAndSettle();
      expect(find.byKey(const Key('care-touch-head')), findsOneWidget);
      expect(find.byKey(const Key('care-touch-cheek')), findsOneWidget);
      expect(find.text('摸摸头顶'), findsOneWidget);
      expect(find.text('轻碰脸颊'), findsOneWidget);
      await tester.tap(find.byKey(const Key('care-touch-head')));
      await tester.pumpAndSettle();
      expect(find.byKey(const Key('care-touch-head')), findsNothing);
      await tester.pump(const Duration(seconds: 2));
      expect(gateway.careActionCalls, 2);
      expect(gateway.careActionTypes.last, 'TOUCH_HEAD');
      expect(find.byKey(const Key('interaction-page')), findsNothing);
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
      expect(gateway.stateResponses, isEmpty);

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
    'care reaction remains until latest authoritative state is ready',
    (tester) async {
      final latestState = Completer<PetStateView>();
      final gateway = FakePetGateway()
        ..currentPet = const PetView(
          petNo: 'PET_001',
          petType: PetType.dog,
          name: '二白',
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
      gateway.stateResponses.add(latestState);

      await tester.tap(find.byKey(const Key('home-care-action-KEEP_COMPANY')));
      const resolvedState = PetStateView(
        petNo: 'PET_001',
        location: 'LAKE_HOUSE',
        action: 'RESTING',
        status: 'RESTING',
        energy: 66,
        mood: 65,
      );
      gateway.currentState = resolvedState;
      await tester.pump(const Duration(milliseconds: 2300));
      expect(find.byKey(const Key('dog-v2-state-keepCompany')), findsOneWidget);
      expect(
        find.byKey(const Key('home-care-loading-KEEP_COMPANY')),
        findsOneWidget,
      );

      latestState.complete(resolvedState);
      await tester.pump(const Duration(milliseconds: 1));
      await tester.pump(const Duration(milliseconds: 500));
      expect(services.home.snapshot?.source.status, 'RESTING');
      expect(find.byKey(const Key('dog-v2-state-sleepy')), findsOneWidget);
      expect(find.byKey(const Key('dog-v2-state-keepCompany')), findsNothing);
      expect(
        find.byKey(const Key('home-care-loading-KEEP_COMPANY')),
        findsNothing,
      );
      expect(tester.takeException(), isNull);

      services.dispose();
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

  testWidgets('home keeps four actions and only highlights recommendations', (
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
    expect(find.text('推荐'), findsOneWidget);
    expect(find.byKey(const Key('home-care-action-FEED')), findsOneWidget);
    expect(find.byKey(const Key('home-care-action-TOUCH')), findsOneWidget);
    expect(find.byKey(const Key('home-care-action-PLAY')), findsOneWidget);
    expect(
      find.byKey(const Key('home-care-recommended-KEEP_COMPANY')),
      findsOneWidget,
    );
  });

  testWidgets('unavailable care keeps all actions visible and disabled', (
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

    expect(find.text('想陪它做点什么？'), findsOneWidget);
    expect(find.text('稍后再试'), findsNothing);
    expect(find.byKey(const Key('home-care-actions')), findsOneWidget);
    for (final action in ['FEED', 'TOUCH', 'PLAY', 'KEEP_COMPANY']) {
      final button = tester.widget<OutlinedButton>(
        find.byKey(Key('home-care-action-$action')),
      );
      expect(button.onPressed, isNull);
    }
    final tapRevision = services.petVisual.tapRevision;
    await tester.ensureVisible(find.byKey(const Key('home-pet-visual')));
    await tester.pumpAndSettle();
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
      expect(find.textContaining('正在休息'), findsOneWidget);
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
      expect(find.byKey(const Key('home-normal-outing-card')), findsNothing);
      expect(find.byKey(const Key('home-care-actions')), findsOneWidget);
      expect(find.byKey(const Key('home-care-status-message')), findsOneWidget);
      expect(tester.takeException(), isNull);
      await tester.pumpWidget(const SizedBox.shrink());
      outingServices.dispose();
    }
  });

  testWidgets(
    'outing shows an estimated return and four disabled care actions',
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

      expect(find.byKey(const Key('home-outing-care-card')), findsNothing);
      expect(find.byKey(const Key('home-care-actions')), findsOneWidget);
      expect(find.textContaining('预计'), findsOneWidget);
      expect(find.textContaining('PM'), findsNothing);
      expect(find.textContaining('当前状态：'), findsNothing);
      expect(find.textContaining('心情：'), findsNothing);
      for (final action in ['FEED', 'TOUCH', 'PLAY', 'KEEP_COMPANY']) {
        expect(
          tester
              .widget<OutlinedButton>(
                find.byKey(Key('home-care-action-$action')),
              )
              .onPressed,
          isNull,
        );
      }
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

      expect(find.text('它正在外出，回来后就可以继续陪它了。'), findsOneWidget);
      expect(find.byKey(const Key('home-outing-care-card')), findsNothing);
      expect(find.byKey(const Key('home-care-actions')), findsOneWidget);
    },
  );

  testWidgets('normal outing hides pet and keeps four disabled care actions', (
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
    expect(find.byKey(const Key('home-normal-outing-card')), findsNothing);
    expect(find.byKey(const Key('home-outing-recall-button')), findsNothing);
    expect(find.byKey(const Key('home-care-actions')), findsOneWidget);
    expect(find.byKey(const Key('home-chat-input')), findsOneWidget);
    expect(gateway.recallOutingCalls, 0);
    for (final action in ['FEED', 'TOUCH', 'PLAY', 'KEEP_COMPANY']) {
      expect(
        tester
            .widget<OutlinedButton>(find.byKey(Key('home-care-action-$action')))
            .onPressed,
        isNull,
      );
    }
  });

  testWidgets('normal outing exposes no competing recall CTA', (tester) async {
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

    expect(find.byKey(const Key('home-outing-recall-button')), findsNothing);
    expect(gateway.recallOutingCalls, 0);
    expect(find.byKey(const Key('home-care-actions')), findsOneWidget);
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

  testWidgets('sleeping visibility follows server available actions', (
    tester,
  ) async {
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
        availableActions: ['TOUCH_HEAD', 'TOUCH_CHEEK', 'KEEP_COMPANY'],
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
    expect(find.byKey(const Key('home-care-action-FEED')), findsOneWidget);
    expect(find.byKey(const Key('home-care-action-PLAY')), findsOneWidget);
    expect(
      tester
          .widget<OutlinedButton>(
            find.byKey(const Key('home-care-action-FEED')),
          )
          .onPressed,
      isNull,
    );
    expect(
      tester
          .widget<OutlinedButton>(
            find.byKey(const Key('home-care-action-PLAY')),
          )
          .onPressed,
      isNull,
    );
    expect(
      tester
          .widget<OutlinedButton>(
            find.byKey(const Key('home-care-action-TOUCH')),
          )
          .onPressed,
      isNotNull,
    );
    expect(
      find.byKey(const Key('home-care-recommended-KEEP_COMPANY')),
      findsOneWidget,
    );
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

  testWidgets('event quick question opens chat with exact source and draft', (
    tester,
  ) async {
    final gateway = FakePetGateway();
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();

    await tester.tap(find.byType(QuickQuestionChip).first);
    await tester.pumpAndSettle();
    final page = tester.widget<ChatPage>(find.byType(ChatPage));
    expect(page.entrySourceType, 'EVENT_QUICK_QUESTION');
    expect(page.entryEventRecordId, 11);
    expect(page.initialDraft, isNotEmpty);
    expect(find.byKey(const Key('chat-history-list')), findsOneWidget);
    expect(gateway.replyCommands, isEmpty);
  });

  testWidgets('returning home reloads consumed event questions from server', (
    tester,
  ) async {
    final gateway = FakePetGateway();
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();

    expect(find.text('那道蓝色微光安全吗？'), findsOneWidget);
    await tester.tap(find.text('那道蓝色微光安全吗？'));
    await tester.pumpAndSettle();
    final callsBeforeReturn = gateway.stateCalls;
    gateway.currentState = const PetStateView(
      petNo: 'PET_001',
      location: 'LAKE_HOUSE',
      action: 'IDLE',
      status: 'RESTING',
      energy: 70,
      mood: 50,
      pendingDecision: PendingDecisionView(
        eventRecordId: 11,
        eventId: 'D01_FOREST_BLUE_LIGHT',
        content: '我想去树林附近看看，你觉得呢？',
        consumedQuestionKeys: ['EVENT_SAFETY'],
      ),
    );

    await tester.tap(find.text('首页'));
    await tester.pumpAndSettle();

    expect(gateway.stateCalls, greaterThan(callsBeforeReturn));
    expect(find.text('那道蓝色微光安全吗？'), findsNothing);
    expect(find.textContaining('想和你聊聊吗'), findsOneWidget);
    expect(find.byKey(const Key('home-fixed-chat-composer')), findsOneWidget);
  });

  testWidgets('a restored static home bubble never starts talking', (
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
        proactiveMessage: ProactiveMessageView(
          type: 'MEMORY_RECALL',
          content: '和你玩了一会儿，我又精神了一点。',
        ),
      );
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pump(const Duration(seconds: 10));

    expect(services.petVisual.talking, isFalse);
    expect(services.petVisual.state, isNot(PetVisualState.talking));
  });

  testWidgets(
    'a stable new home bubble talks once and a newer bubble talks again',
    (tester) async {
      final firstCreatedAt = DateTime(2026, 8, 9, 10);
      final gateway = FakePetGateway()
        ..currentState = PetStateView(
          petNo: 'PET_001',
          location: 'LAKE_HOUSE',
          action: 'SIT',
          status: 'RESTING',
          energy: 70,
          mood: 65,
          proactiveMessage: ProactiveMessageView(
            messageId: 91,
            type: 'MEMORY_RECALL',
            content: '刚才你出门了，我在家等你。',
            createdAt: firstCreatedAt,
          ),
        );
      final services = await authenticatedServices(gateway);
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pump();

      expect(services.petVisual.talking, isTrue);
      await tester.pump(const Duration(seconds: 3));
      expect(services.petVisual.talking, isFalse);
      expect(find.text('刚才你出门了，我在家等你。'), findsOneWidget);

      await services.home.refresh('PET_001');
      await tester.pump();
      expect(services.petVisual.talking, isFalse);

      gateway.currentState = PetStateView(
        petNo: 'PET_001',
        location: 'LAKE_HOUSE',
        action: 'SIT',
        status: 'RESTING',
        energy: 70,
        mood: 65,
        proactiveMessage: ProactiveMessageView(
          messageId: 92,
          type: 'MEMORY_RECALL',
          content: '你回来啦，我想和你待一会儿。',
          createdAt: firstCreatedAt.add(const Duration(minutes: 1)),
        ),
      );
      await services.home.refresh('PET_001');
      await tester.pump();
      expect(services.petVisual.talking, isTrue);
      await tester.pump(const Duration(seconds: 3));
      expect(services.petVisual.talking, isFalse);
    },
  );

  testWidgets('a new stable bubble never talks while truly sleeping', (
    tester,
  ) async {
    final gateway = FakePetGateway()
      ..currentState = PetStateView(
        petNo: 'PET_001',
        location: 'LAKE_HOUSE',
        action: 'SLEEP',
        status: 'SLEEPING',
        energy: 70,
        mood: 65,
        proactiveMessage: ProactiveMessageView(
          messageId: 101,
          type: 'MEMORY_RECALL',
          content: '睡醒后再和你说。',
          createdAt: DateTime(2026, 8, 9, 10),
        ),
      );
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pump();

    expect(services.petVisual.talking, isFalse);
    await tester.pump(const Duration(seconds: 3));
    expect(services.petVisual.talking, isFalse);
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
    await tester.drag(
      find.byKey(const Key('home-scroll')),
      const Offset(0, -260),
    );
    await tester.pumpAndSettle();

    expect(find.text('最近的回忆'), findsNothing);
    expect(find.text('门外的蓝色微光'), findsNothing);
    expect(find.byKey(const Key('home-primary-card')), findsNothing);
    expect(find.byKey(const Key('home-care-actions')), findsOneWidget);
  });

  testWidgets(
    'event result stays only in the bubble and long names truncate safely',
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
      await tester.drag(
        find.byKey(const Key('home-scroll')),
        const Offset(0, -260),
      );
      await tester.pumpAndSettle();

      expect(find.text('今天的经历'), findsNothing);
      expect(find.text('刚刚发生的事'), findsNothing);
      expect(find.byKey(const Key('home-primary-card')), findsNothing);
      expect(
        find.byKey(const Key('home-primary-experience-action')),
        findsNothing,
      );
      expect(find.text('我回来啦。刚才的事情有结果了，想跟你说说。'), findsOneWidget);
      expect(find.byKey(const Key('home-care-actions')), findsOneWidget);
      expect(find.text('最近的回忆'), findsNothing);
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets('completed unread event uses bubble while care remains visible', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(390, 844);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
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
        status: 'HOME_IDLE_AFTER_EVENT',
        energy: 70,
        mood: 65,
        proactiveMessage: ProactiveMessageView(
          type: 'EVENT_RETURN',
          content:
              '我回来了。\n\n我慢慢靠近以后，小翎没有再躲得那么厉害。'
              '我把它带回来了，现在它正在安静休息。',
          navigationTarget: ProactiveNavigationTargetView(
            type: ProactiveNavigationType.historicalEvent,
            eventRecordId: 933,
          ),
        ),
      )
      ..careStateValue = const CareStateView(
        currentNeed: 'HUNGRY',
        availableActions: ['FEED', 'TOUCH_HEAD'],
        recommendedActions: ['FEED'],
        nextRefreshAt: null,
        careAvailable: true,
      );
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();

    expect(find.text('小灰的此刻'), findsOneWidget);
    expect(find.text('小灰发现了一件事'), findsNothing);
    expect(find.text('刚刚发生的事'), findsNothing);
    expect(find.text('受伤的小翎'), findsNothing);
    expect(find.text('我回来啦。刚才的事情有结果了，想跟你说说。'), findsOneWidget);
    expect(find.text('小翎现在怎么样了？'), findsOneWidget);
    expect(find.text('后来怎么样了？'), findsNothing);
    expect(find.byKey(const Key('home-care-action-FEED')), findsOneWidget);
    expect(find.byKey(const Key('home-care-action-TOUCH')), findsOneWidget);
    expect(find.byKey(const Key('home-care-action-PLAY')), findsOneWidget);
    expect(
      find.byKey(const Key('home-care-action-KEEP_COMPANY')),
      findsOneWidget,
    );
    expect(find.byKey(const Key('home-care-actions')), findsOneWidget);
    expect(
      find.byKey(const Key('home-primary-experience-action')),
      findsNothing,
    );
    expect(find.byKey(const Key('home-primary-card')), findsNothing);
    expect(
      tester.getBottomLeft(find.byKey(const Key('home-chat-input'))).dy,
      lessThan(
        tester.getTopLeft(find.byKey(const Key('primary-navigation-bar'))).dy,
      ),
    );
  });

  testWidgets('completed read event yields primary care instead of reminder', (
    tester,
  ) async {
    final gateway = FakePetGateway()
      ..currentState = PetStateView(
        petNo: 'PET_001',
        location: 'LAKE_HOUSE',
        action: 'IDLE',
        status: 'HOME_IDLE_AFTER_EVENT',
        energy: 70,
        mood: 65,
        proactiveMessage: ProactiveMessageView(
          type: 'EVENT_RETURN',
          content: '我把小翎带回来了，现在它正在安静休息。',
          navigationTarget: const ProactiveNavigationTargetView(
            type: ProactiveNavigationType.historicalEvent,
            eventRecordId: 933,
          ),
          eventResultReadAt: DateTime(2026, 8, 9, 12),
        ),
      )
      ..careStateValue = const CareStateView(
        currentNeed: 'HUNGRY',
        availableActions: ['FEED', 'TOUCH_HEAD'],
        recommendedActions: ['FEED'],
        nextRefreshAt: null,
        careAvailable: true,
      );
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.drag(
      find.byKey(const Key('home-scroll')),
      const Offset(0, -260),
    );
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('home-primary-card')), findsNothing);
    expect(find.text('受伤的小翎'), findsNothing);
    expect(find.byKey(const Key('home-care-action-FEED')), findsOneWidget);
    expect(
      find.byKey(const Key('home-primary-experience-action')),
      findsNothing,
    );
    expect(find.text('我回来啦。刚才的事情有结果了，想跟你说说。'), findsNothing);
  });

  testWidgets('home omits insight region when server has no unseen insight', (
    tester,
  ) async {
    final services = await authenticatedServices(FakePetGateway());
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('home-latest-insight')), findsNothing);
  });

  testWidgets(
    'preference insight stays light, preserves care and is seen once',
    (tester) async {
      final gateway = FakePetGateway()
        ..currentState = const PetStateView(
          petNo: 'PET_001',
          location: 'LAKE_HOUSE',
          action: 'IDLE',
          status: 'HOME_IDLE',
          energy: 70,
          mood: 65,
          latestInsight: HomeInsightView(
            id: 81,
            type: 'PET_PREFERENCE',
            title: '关于栗子的新发现',
            text: '它好像越来越喜欢和你一起玩了。',
            targetType: 'PET_PREFERENCES',
            targetId: 81,
          ),
        );
      final services = await authenticatedServices(gateway);
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pumpAndSettle();
      await tester.scrollUntilVisible(
        find.byKey(const Key('home-latest-insight')),
        180,
        scrollable: find
            .descendant(
              of: find.byKey(const Key('home-scroll')),
              matching: find.byType(Scrollable),
            )
            .first,
      );

      expect(find.byKey(const Key('home-latest-insight')), findsOneWidget);
      expect(find.text('关于栗子的新发现'), findsOneWidget);
      expect(find.text('它好像越来越喜欢和你一起玩了。'), findsOneWidget);
      expect(find.byKey(const Key('home-care-action-PLAY')), findsOneWidget);
      expect(
        find.byKey(const Key('home-fixed-quick-questions')),
        findsOneWidget,
      );
      expect(gateway.markInsightSeenCalls, 1);

      await tester.pump();
      expect(gateway.markInsightSeenCalls, 1);
    },
  );

  testWidgets('relationship insight uses its server target and natural copy', (
    tester,
  ) async {
    final gateway = FakePetGateway()
      ..currentState = const PetStateView(
        petNo: 'PET_001',
        location: 'LAKE_HOUSE',
        action: 'IDLE',
        status: 'HOME_IDLE',
        energy: 70,
        mood: 65,
        latestInsight: HomeInsightView(
          id: 82,
          type: 'RELATIONSHIP_CHANGE',
          title: '你们之间有了点变化',
          text: '栗子现在比刚认识时，更愿意主动靠近你了。',
          targetType: 'RELATIONSHIP_GROWTH',
          targetId: 82,
        ),
      );
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.byKey(const Key('home-latest-insight')),
      180,
      scrollable: find
          .descendant(
            of: find.byKey(const Key('home-scroll')),
            matching: find.byType(Scrollable),
          )
          .first,
    );

    expect(find.text('你们之间有了点变化'), findsOneWidget);
    expect(find.textContaining('+'), findsNothing);
    expect(find.textContaining('关系值'), findsNothing);
  });

  testWidgets('preference insight opens the pet preferences page', (
    tester,
  ) async {
    final gateway = FakePetGateway()
      ..currentState = const PetStateView(
        petNo: 'PET_001',
        location: 'LAKE_HOUSE',
        action: 'IDLE',
        status: 'HOME_IDLE',
        energy: 70,
        mood: 65,
        latestInsight: HomeInsightView(
          id: 83,
          type: 'PET_PREFERENCE',
          title: '关于栗子的新发现',
          text: '它越来越习惯你安静陪在旁边。',
          targetType: 'PET_PREFERENCES',
        ),
      );
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.byKey(const Key('home-latest-insight')),
      180,
      scrollable: find
          .descendant(
            of: find.byKey(const Key('home-scroll')),
            matching: find.byType(Scrollable),
          )
          .first,
    );

    await tester.tap(find.byKey(const Key('home-latest-insight')));
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('pet-preferences-page')), findsOneWidget);
  });

  testWidgets('relationship insight opens the existing growth timeline', (
    tester,
  ) async {
    final gateway = FakePetGateway()
      ..currentState = const PetStateView(
        petNo: 'PET_001',
        location: 'LAKE_HOUSE',
        action: 'IDLE',
        status: 'HOME_IDLE',
        energy: 70,
        mood: 65,
        latestInsight: HomeInsightView(
          id: 84,
          type: 'RELATIONSHIP_CHANGE',
          title: '你们之间有了点变化',
          text: '你们已经一起生活 7 天了。',
          targetType: 'RELATIONSHIP_GROWTH',
        ),
      );
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.byKey(const Key('home-latest-insight')),
      180,
      scrollable: find
          .descendant(
            of: find.byKey(const Key('home-scroll')),
            matching: find.byType(Scrollable),
          )
          .first,
    );

    await tester.tap(find.byKey(const Key('home-latest-insight')));
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('diary-list')), findsOneWidget);
    expect(find.text('成长足迹'), findsWidgets);
  });

  testWidgets('insight row truncates safely on a small screen', (tester) async {
    tester.view.physicalSize = const Size(320, 568);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final gateway = FakePetGateway()
      ..currentState = const PetStateView(
        petNo: 'PET_001',
        location: 'LAKE_HOUSE',
        action: 'IDLE',
        status: 'HOME_IDLE',
        energy: 70,
        mood: 65,
        latestInsight: HomeInsightView(
          id: 85,
          type: 'PET_PREFERENCE',
          title: '关于名字很长很长的宠物的一项新发现',
          text: '它好像越来越喜欢和你一起玩，也越来越愿意安静地陪在你旁边了。',
          targetType: 'PET_PREFERENCES',
        ),
      );
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.byKey(const Key('home-latest-insight')),
      180,
      scrollable: find
          .descendant(
            of: find.byKey(const Key('home-scroll')),
            matching: find.byType(Scrollable),
          )
          .first,
    );
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('home-latest-insight')), findsOneWidget);
    expect(tester.takeException(), isNull);
  });
}
