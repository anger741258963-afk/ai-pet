import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:virtual_ai_pet/app.dart';
import 'package:virtual_ai_pet/models/api_models.dart';

import '../support/fake_pet_gateway.dart';
import '../support/test_harness.dart';

void main() {
  testWidgets(
    'remembered-things page renders real memory and forget removes it',
    (tester) async {
      final services = await authenticatedServices(FakePetGateway());
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pumpAndSettle();

      GoRouter.of(
        tester.element(find.byType(Scaffold).first),
      ).go('/profile/remembered');
      await tester.pumpAndSettle();
      expect(find.byKey(const Key('relationship-memory-page')), findsOneWidget);
      expect(find.text('你喜欢安静的地方。'), findsOneWidget);

      await tester.tap(find.text('忘记这件事'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('忘记这件事').last);
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 300));
      expect(find.text('它还没有确认要长期记住的事。'), findsOneWidget);
    },
  );

  testWidgets('editing a memory keeps its text controller alive through pop', (
    tester,
  ) async {
    final services = await authenticatedServices(FakePetGateway());
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();

    GoRouter.of(
      tester.element(find.byType(Scaffold).first),
    ).go('/profile/remembered');
    await tester.pumpAndSettle();

    await tester.tap(find.text('修改'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextField), '你喜欢慢慢散步。');
    await tester.tap(find.text('保存'));
    // `showDialog` completes before its reverse transition.  Pump both phases
    // to guard against a disposed controller still being listened to.
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 300));

    expect(find.text('你喜欢慢慢散步。'), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  testWidgets(
    'candidate memory stays in confirmation flow and confirmed memory has a distinct status',
    (tester) async {
      final gateway = FakePetGateway()
        ..relationshipMemoryItems = const [
          RelationshipMemoryView(
            memoryId: 10,
            group: '待你确认',
            content: '你最近有些累。',
            status: 'ACTIVE',
            confirmed: false,
            important: false,
            version: 1,
          ),
          RelationshipMemoryView(
            memoryId: 11,
            group: '关于我们',
            content: '你曾鼓励我继续试试看。',
            status: 'ACTIVE',
            confirmed: true,
            important: true,
            version: 1,
          ),
        ];
      final services = await authenticatedServices(gateway);
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pumpAndSettle();

      GoRouter.of(
        tester.element(find.byType(Scaffold).first),
      ).go('/profile/remembered');
      await tester.pumpAndSettle();

      expect(find.text('待你确认'), findsAtLeastNWidgets(2));
      expect(find.text('已记住 · 重要'), findsOneWidget);
      expect(find.text('确认记住'), findsOneWidget);
      expect(find.text('不记住'), findsOneWidget);
      expect(find.text('标记重要'), findsNothing);

      await tester.tap(find.text('确认记住'));
      await tester.pumpAndSettle();
      expect(
        find.byKey(const Key('relationship-memory-status-10')),
        findsOneWidget,
      );
      expect(find.text('已记住'), findsOneWidget);
    },
  );
}
