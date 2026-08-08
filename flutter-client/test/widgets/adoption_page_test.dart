import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/app.dart';
import 'package:virtual_ai_pet/pet/view/pet_animated_view.dart';

import '../support/fake_pet_gateway.dart';
import '../support/test_harness.dart';

void main() {
  testWidgets('onboarding requires an explicit pet type before its profile', (
    tester,
  ) async {
    final services = await authenticatedServices(
      FakePetGateway(),
      withPet: false,
    );
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('onboarding-pet-step')), findsOneWidget);
    expect(find.byKey(const Key('pet-type-dog-card')), findsOneWidget);
    expect(find.byKey(const Key('pet-type-cat-card')), findsOneWidget);
    expect(find.text('小狗'), findsOneWidget);
    expect(find.text('小猫'), findsOneWidget);
    expect(find.byType(PetAnimatedView), findsNWidgets(2));
    await tester.tap(find.byKey(const Key('onboarding-pet-next')));
    await tester.pump();
    expect(find.byKey(const Key('onboarding-pet-step')), findsOneWidget);

    await tester.tap(find.byKey(const Key('pet-type-dog-card')));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const Key('onboarding-pet-next')));
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('onboarding-profile-step')), findsOneWidget);

    await tester.drag(find.byType(Scrollable).last, const Offset(0, -900));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const Key('onboarding-adopt-button')));
    await tester.pump();
    expect(find.byKey(const Key('onboarding-profile-step')), findsOneWidget);
    await tester.drag(find.byType(Scrollable).last, const Offset(0, 900));
    await tester.pumpAndSettle();
    await tester.enterText(
      find.byKey(const Key('onboarding-name-input')),
      '来福',
    );
    await tester.pump();
    expect(find.text('黏人'), findsOneWidget);
    expect(find.text('独立'), findsOneWidget);
    expect(find.text('温柔'), findsOneWidget);
  });

  testWidgets('onboarding loads the bundled native layered pet', (
    tester,
  ) async {
    final services = await authenticatedServices(
      FakePetGateway(),
      withPet: false,
      renderAnimatedPet: true,
    );
    await tester.pumpWidget(VirtualPetApp(services: services));

    await tester.pump(const Duration(milliseconds: 100));
    expect(find.byType(PetAnimatedView), findsNWidgets(2));
    expect(find.byKey(const Key('pet-animated-model')), findsNWidgets(2));
    expect(tester.takeException(), isNull);
    await tester.pumpWidget(const SizedBox.shrink());
    services.dispose();
  });
}
