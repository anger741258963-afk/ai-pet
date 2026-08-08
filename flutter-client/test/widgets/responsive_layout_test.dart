import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/app.dart';

import '../support/fake_pet_gateway.dart';
import '../support/test_harness.dart';

void main() {
  testWidgets('fixed homepage chat is visible on supported phone sizes', (
    tester,
  ) async {
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    tester.view.devicePixelRatio = 1;
    for (final size in const [Size(360, 800), Size(390, 844), Size(430, 932)]) {
      tester.view.physicalSize = size;
      final services = await authenticatedServices(FakePetGateway());
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pumpAndSettle();

      expect(
        find.byKey(const Key('home-chat-input')),
        findsOneWidget,
        reason: '$size input',
      );
      expect(
        tester.getBottomLeft(find.byKey(const Key('home-chat-input'))).dy,
        lessThan(
          tester.getTopLeft(find.byKey(const Key('primary-navigation-bar'))).dy,
        ),
        reason: '$size input is above navigation',
      );
      expect(tester.takeException(), isNull, reason: '$size has no overflow');
      await tester.pumpWidget(const SizedBox.shrink());
      services.dispose();
    }
  });
}
