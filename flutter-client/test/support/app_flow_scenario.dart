import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/app.dart';
import 'package:virtual_ai_pet/config/app_config.dart';
import 'package:virtual_ai_pet/services/app_services.dart';
import 'package:go_router/go_router.dart';

import 'fake_pet_gateway.dart';

Future<void> runAppFlowScenario(WidgetTester tester) async {
  final gateway = FakePetGateway()..serverHasPet = false;
  final services = AppServices.testing(
    config: const AppConfig(
      environment: 'test',
      apiBaseUrl: 'http://localhost/api',
    ),
    gateway: gateway,
  );

  await tester.pumpWidget(VirtualPetApp(services: services));
  await tester.pumpAndSettle();
  expect(find.byKey(const Key('auth-title')), findsOneWidget);

  await tester.drag(find.byType(Scrollable).first, const Offset(0, -600));
  await tester.pumpAndSettle();
  await _tapVisible(tester, find.byKey(const Key('agreement-checkbox')));
  await tester.pump();
  await _tapVisible(tester, find.byKey(const Key('device-login-button')));
  await tester.pumpAndSettle();
  expect(find.byKey(const Key('onboarding-pet-step')), findsOneWidget);

  await tester.tap(find.byKey(const Key('pet-type-dog-card')));
  await tester.pumpAndSettle();
  await tester.tap(find.byKey(const Key('onboarding-pet-next')));
  await tester.pumpAndSettle();
  await tester.enterText(find.byKey(const Key('onboarding-name-input')), '来福');
  FocusManager.instance.primaryFocus?.unfocus();
  await tester.pump();
  await tester.drag(find.byType(Scrollable).last, const Offset(0, -900));
  await tester.pumpAndSettle();
  await _tapVisible(tester, find.byKey(const Key('onboarding-adopt-button')));
  expect(find.byKey(const Key('onboarding-first-chat-step')), findsOneWidget);

  await tester.enterText(
    find.byKey(const Key('onboarding-chat-input')),
    '今天也辛苦啦',
  );
  await tester.tap(find.byKey(const Key('onboarding-chat-send')));
  await tester.pumpAndSettle();
  final onboardingReply = find.byKey(const Key('onboarding-typewriter-reply'));
  expect(onboardingReply, findsOneWidget);
  await tester.tap(onboardingReply);
  await tester.pump();
  expect(find.textContaining('今天也辛苦啦'), findsOneWidget);
  await _tapVisible(tester, find.text('看看第一份共同回忆'));
  expect(find.byKey(const Key('onboarding-first-memory-step')), findsOneWidget);
  await _tapVisible(tester, find.text('进入它的小世界'));

  expect(find.byKey(const Key('home-status')), findsOneWidget);
  expect(find.text('来福的此刻'), findsOneWidget);

  await tester.tap(find.text('聊天'));
  await tester.pumpAndSettle();
  expect(find.byKey(const Key('chat-history-list')), findsOneWidget);
  expect(find.text('今天也辛苦啦'), findsOneWidget);

  GoRouter.of(tester.element(find.byType(Scaffold).first)).go('/memories');
  await tester.pumpAndSettle();
  expect(find.byKey(const Key('diary-list')), findsOneWidget);
  await _tapVisible(tester, find.byKey(const Key('memory-1')));
  expect(find.byKey(const Key('diary-detail')), findsOneWidget);

  await _tapVisible(tester, find.byKey(const Key('secondary-back-button')));
  GoRouter.of(tester.element(find.byType(Scaffold).first)).go('/home');
  await tester.pumpAndSettle();
  await _tapVisible(tester, find.byKey(const Key('home-pet-speech-bubble')));
  expect(find.byKey(const Key('chat-history-list')), findsOneWidget);
  await _tapVisible(tester, find.byKey(const Key('chat-pending-event')));
  expect(find.byKey(const Key('event-detail-page')), findsOneWidget);
  await _tapVisible(tester, find.text('可以去，但要小心'));
  expect(find.text('它已经收到你的建议'), findsOneWidget);
}

Future<void> _tapVisible(WidgetTester tester, Finder finder) async {
  await tester.ensureVisible(finder);
  await tester.pumpAndSettle();
  await tester.tap(finder);
  await tester.pumpAndSettle();
}
