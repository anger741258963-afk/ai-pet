import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:virtual_ai_pet/app.dart';
import 'package:virtual_ai_pet/models/api_models.dart';

import '../support/fake_pet_gateway.dart';
import '../support/test_harness.dart';

void main() {
  testWidgets('all active secondary pages are routed and render', (
    tester,
  ) async {
    final services = await authenticatedServices(FakePetGateway());
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('home-status')), findsOneWidget);

    final routes = <String, Key>{
      '/growth': const Key('diary-list'),
      '/profile': const Key('profile-page'),
      '/interaction': const Key('interaction-page'),
      '/events/notification/11': const Key('event-notification-page'),
      '/events/11': const Key('event-detail-page'),
      '/profile/favorites': const Key('favorite-diary-list'),
      '/profile/pet/edit': const Key('edit-pet-page'),
      '/profile/privacy': const Key('privacy-data-page'),
      '/profile/account': const Key('account-settings-page'),
      '/profile/about': const Key('about-page'),
      '/settings': const Key('settings-page'),
    };

    for (final entry in routes.entries) {
      final context = tester.element(find.byType(Scaffold).first);
      GoRouter.of(context).go(entry.key);
      await tester.pumpAndSettle();
      expect(find.byKey(entry.value), findsOneWidget, reason: entry.key);
    }
  });

  testWidgets('four-tab shell preserves home state', (tester) async {
    final services = await authenticatedServices(FakePetGateway());
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();

    await tester.drag(
      find.byKey(const Key('home-scroll')),
      const Offset(0, -420),
    );
    final before = tester
        .state<ScrollableState>(find.byType(Scrollable).first)
        .position
        .pixels;
    await tester.tap(find.text('聊天'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('首页'));
    await tester.pumpAndSettle();
    final after = tester
        .state<ScrollableState>(find.byType(Scrollable).first)
        .position
        .pixels;
    expect(after, closeTo(before, 1));
  });

  testWidgets('legacy interaction route keeps full prompt without overflow', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(320, 568);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final services = await authenticatedServices(FakePetGateway());
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();

    GoRouter.of(tester.element(find.byType(Scaffold).first)).go('/interaction');
    await tester.pumpAndSettle();

    expect(find.text('轻轻摸摸它的头顶或脸颊，看看它会有什么反应。'), findsOneWidget);
    expect(find.text('摸摸头顶'), findsOneWidget);
    expect(find.text('轻碰脸颊'), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  testWidgets('event detail renders confirmed relationship and facts', (
    tester,
  ) async {
    final gateway = FakePetGateway()
      ..currentEvent = const EventView(
        recordId: 11,
        dayIndex: 2,
        title: '受伤的小翎',
        description: '它在林边发现了需要帮助的小翎。',
        status: 'COMPLETED',
        options: [],
        userChoice: '把小翎带回小屋照顾',
        petDecision: 'RESCUE_HOME',
        resultText: '小翎被带回湖边小屋安静休息。',
        context: EventContextView(
          currentStage: '这段经历已完成',
          location: '薄雾树林边缘',
          npcName: '小翎',
          npcStatus: '正在湖边小屋休息恢复',
          npcLocation: '湖边小屋',
          relationshipDelta: 30,
          newFacts: ['小翎愿意接受帮助'],
        ),
      );
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();

    final context = tester.element(find.byType(Scaffold).first);
    GoRouter.of(context).go('/events/11');
    await tester.pumpAndSettle();
    await tester.drag(
      find.byKey(const Key('event-detail-page')),
      const Offset(0, -650),
    );
    await tester.pumpAndSettle();

    expect(find.text('关系变化 · +30'), findsOneWidget);
    expect(find.text('小翎愿意接受帮助'), findsOneWidget);
    expect(find.text('状态 · 正在湖边小屋休息恢复'), findsOneWidget);
  });

  testWidgets(
    'opening a completed result persists read state and clears event attention',
    (tester) async {
      final gateway = FakePetGateway()
        ..currentEvent = const EventView(
          recordId: 11,
          dayIndex: 1,
          title: '门外的蓝色微光',
          description: '它从树林回来了。',
          status: 'COMPLETED',
          options: [],
          resultText: '它记下了这段经历。',
        )
        ..currentState = const PetStateView(
          petNo: 'PET_001',
          location: 'LAKE_HOUSE',
          action: 'SIT',
          status: 'HOME_IDLE',
          energy: 70,
          mood: 65,
          proactiveMessage: ProactiveMessageView(
            type: 'EVENT_RETURN',
            content: '我从树林回来了。',
            navigationTarget: ProactiveNavigationTargetView(
              type: ProactiveNavigationType.historicalEvent,
              eventRecordId: 11,
            ),
          ),
        );
      final services = await authenticatedServices(gateway);
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pumpAndSettle();
      await tester.tap(find.text('聊天'));
      await tester.pumpAndSettle();
      expect(find.byKey(const Key('chat-completed-event')), findsOneWidget);

      GoRouter.of(tester.element(find.byType(Scaffold).first)).go('/events/11');
      await tester.pumpAndSettle();
      expect(gateway.markEventReadCalls, 1);

      GoRouter.of(tester.element(find.byType(Scaffold).first)).go('/chat');
      await tester.pumpAndSettle();
      expect(find.byKey(const Key('chat-completed-event')), findsNothing);
    },
  );

  testWidgets('failed result read stays unread and retries once on resume', (
    tester,
  ) async {
    final gateway = FakePetGateway()
      ..markEventReadFailure = StateError('network')
      ..currentEvent = const EventView(
        recordId: 11,
        dayIndex: 2,
        title: '受伤的小翎',
        description: '它照顾了小翎。',
        status: 'COMPLETED',
        options: [],
        petDecision: 'STAY',
        resultText: '它记下了这段经历。',
      )
      ..currentState = const PetStateView(
        petNo: 'PET_001',
        location: 'LAKE_HOUSE',
        action: 'SIT',
        status: 'HOME_IDLE',
        energy: 70,
        mood: 65,
        proactiveMessage: ProactiveMessageView(
          type: 'EVENT_RETURN',
          content: '我从树林回来了。',
          navigationTarget: ProactiveNavigationTargetView(
            type: ProactiveNavigationType.historicalEvent,
            eventRecordId: 11,
          ),
        ),
      );
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();

    GoRouter.of(tester.element(find.byType(Scaffold).first)).go('/events/11');
    await tester.pumpAndSettle();
    expect(gateway.markEventReadCalls, 1);
    expect(services.event.readSyncError, isNotNull);
    expect(gateway.currentEvent.isResultRead, isFalse);

    gateway.markEventReadFailure = null;
    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.paused);
    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
    await tester.pumpAndSettle();
    expect(gateway.markEventReadCalls, 2);
    expect(services.event.readSyncError, isNull);
    expect(gateway.currentEvent.isResultRead, isTrue);
  });

  testWidgets(
    'event advice shows loading, submits once and refreshes snapshot',
    (tester) async {
      final gateway = FakePetGateway()..chooseGate = Completer<void>();
      final services = await authenticatedServices(gateway);
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pumpAndSettle();
      final initialStateCalls = gateway.stateCalls;

      GoRouter.of(tester.element(find.byType(Scaffold).first)).go('/events/11');
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const Key('event-option-CAREFUL')));
      await tester.pump();

      expect(gateway.chooseCalls, 1);
      expect(find.byType(CircularProgressIndicator), findsOneWidget);
      expect(gateway.choiceCommands.single.adviceCode, 'CAREFUL');
      expect(gateway.choiceCommands.single.eventRecordId, 11);
      final blocked = tester.widget<OutlinedButton>(
        find.byKey(const Key('event-option-STAY')),
      );
      expect(blocked.onPressed, isNull);
      expect(gateway.chooseCalls, 1);

      gateway.chooseGate!.complete();
      await tester.pumpAndSettle();
      expect(find.text('它已经收到你的建议'), findsOneWidget);
      expect(find.text('已告诉它你的想法'), findsOneWidget);
      expect(gateway.stateCalls, greaterThan(initialStateCalls));
    },
  );

  testWidgets('failed event advice stays selected and can retry', (
    tester,
  ) async {
    final gateway = FakePetGateway()..chooseFailure = StateError('网络暂时不可用');
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();

    GoRouter.of(tester.element(find.byType(Scaffold).first)).go('/events/11');
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const Key('event-option-CAREFUL')));
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('event-submit-error')), findsOneWidget);
    final firstId = gateway.choiceCommands.single.clientRequestId;
    gateway.chooseFailure = null;
    await tester.scrollUntilVisible(
      find.byKey(const Key('event-retry-button')),
      250,
      scrollable: find.byType(Scrollable).last,
    );
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const Key('event-retry-button')));
    await tester.pumpAndSettle();
    expect(gateway.choiceCommands.last.clientRequestId, firstId);
    expect(find.text('它已经收到你的建议'), findsOneWidget);
  });

  testWidgets(
    'event without a server-actionable choice never renders advice buttons',
    (tester) async {
      final gateway = FakePetGateway()
        ..currentEvent = const EventView(
          recordId: 11,
          dayIndex: 2,
          title: '受伤的小翎',
          description: '它正在照顾小翎。',
          status: 'EXECUTING',
          options: [EventOption(optionId: 'TAKE_HOME', text: '把它带回来照顾')],
        );
      final services = await authenticatedServices(gateway);
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pumpAndSettle();

      GoRouter.of(tester.element(find.byType(Scaffold).first)).go('/events/11');
      await tester.pumpAndSettle();

      expect(find.text('这段经历正在继续'), findsOneWidget);
      expect(find.byKey(const Key('event-option-TAKE_HOME')), findsNothing);
      expect(gateway.chooseCalls, 0);
    },
  );

  testWidgets('secondary pages have dark status bar and safe fallback back', (
    tester,
  ) async {
    final services = await authenticatedServices(FakePetGateway());
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();

    GoRouter.of(tester.element(find.byType(Scaffold).first)).go('/events/11');
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('secondary-back-button')), findsOneWidget);
    final regions = tester.widgetList<AnnotatedRegion<SystemUiOverlayStyle>>(
      find.byType(AnnotatedRegion<SystemUiOverlayStyle>),
    );
    expect(
      regions.any(
        (item) => item.value.statusBarIconBrightness == Brightness.dark,
      ),
      isTrue,
    );
    await tester.tap(find.byKey(const Key('secondary-back-button')));
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('home-status')), findsOneWidget);
    expect(find.byKey(const Key('secondary-back-button')), findsNothing);
  });

  testWidgets('every secondary route has back while primary routes do not', (
    tester,
  ) async {
    final services = await authenticatedServices(FakePetGateway());
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();

    final router = GoRouter.of(tester.element(find.byType(Scaffold).first));
    const secondaryRoutes = [
      '/memories/2026-07-16',
      '/growth',
      '/interaction',
      '/events/notification/11',
      '/events/11',
      '/today',
      '/settings',
      '/legal/privacy',
      '/legal/terms',
      '/profile/favorites',
      '/profile/pet/edit',
      '/profile/memories',
      '/profile/privacy',
      '/profile/account',
      '/profile/about',
    ];
    for (final route in secondaryRoutes) {
      router.go(route);
      await tester.pumpAndSettle();
      expect(
        find.byKey(const Key('secondary-back-button')),
        findsOneWidget,
        reason: route,
      );
      expect(find.byType(NavigationBar), findsNothing, reason: route);
    }

    for (final route in const ['/home', '/chat', '/profile']) {
      router.go(route);
      await tester.pumpAndSettle();
      expect(
        find.byKey(const Key('secondary-back-button')),
        findsNothing,
        reason: route,
      );
      expect(find.byType(NavigationBar), findsOneWidget, reason: route);
    }
  });

  testWidgets('design system smoke covers primary and required detail pages', (
    tester,
  ) async {
    final services = await authenticatedServices(FakePetGateway());
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();

    final router = GoRouter.of(tester.element(find.byType(Scaffold).first));
    const routes = <String, Key>{
      '/home': Key('home-status'),
      '/chat': Key('chat-history-list'),
      '/memories': Key('diary-list'),
      '/profile': Key('profile-page'),
      '/events/11': Key('event-detail-page'),
      '/memories/2026-07-16': Key('diary-detail'),
      '/profile/favorites': Key('favorite-diary-list'),
      '/growth': Key('diary-list'),
    };
    for (final entry in routes.entries) {
      router.go(entry.key);
      await tester.pumpAndSettle();
      expect(find.byKey(entry.value), findsOneWidget, reason: entry.key);
      expect(tester.takeException(), isNull, reason: entry.key);
    }
  });
}
