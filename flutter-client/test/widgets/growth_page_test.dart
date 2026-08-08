import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:virtual_ai_pet/app.dart';
import 'package:virtual_ai_pet/models/api_models.dart';

import '../support/fake_pet_gateway.dart';
import '../support/test_harness.dart';

void main() {
  testWidgets(
    'legacy growth route opens the unified timeline with growth selected',
    (tester) async {
      final gateway = FakePetGateway()
        ..timelineItemsOverride = [
          TimelineItemView(
            id: 'GROWTH_MILESTONE:1',
            timelineType: 'GROWTH_MILESTONE',
            subType: 'INTERACTION_HABIT',
            occurredAt: DateTime(2026, 7, 19, 10),
            title: '它形成了新的互动习惯',
            summary: '它开始喜欢被摸头。',
            sourceLabel: '互动习惯',
            targetType: 'GROWTH_MILESTONE',
            targetId: 1,
            favorite: false,
          ),
        ];
      final services = await authenticatedServices(gateway);
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pumpAndSettle();

      GoRouter.of(tester.element(find.byType(Scaffold).first)).go('/growth');
      await tester.pumpAndSettle();

      expect(find.text('我们的时光'), findsOneWidget);
      expect(find.byKey(const Key('memory-filter-growth')), findsOneWidget);
      expect(find.text('它形成了新的互动习惯'), findsOneWidget);
    },
  );
}
