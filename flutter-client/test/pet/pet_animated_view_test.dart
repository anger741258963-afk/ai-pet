import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:provider/provider.dart';
import 'package:virtual_ai_pet/pet/animation/pet_animation_controller.dart';
import 'package:virtual_ai_pet/pet/animation/pet_animation_state.dart';
import 'package:virtual_ai_pet/pet/config/cat_visual_config.dart';
import 'package:virtual_ai_pet/pet/config/dog_visual_config.dart';
import 'package:virtual_ai_pet/pet/view/pet_animated_view.dart';
import 'package:virtual_ai_pet/services/app_services.dart';

import '../support/fake_pet_gateway.dart';
import '../support/test_harness.dart';

void main() {
  testWidgets(
    'cat sad falls back without a missing mouth and dispose cancels timers',
    (tester) async {
      final services = await authenticatedServices(
        FakePetGateway(),
        renderAnimatedPet: true,
      );
      services.petVisual.setMood(PetMood.sad);

      await tester.pumpWidget(
        MultiProvider(
          providers: [
            Provider<AppServices>.value(value: services),
            ChangeNotifierProvider<PetAnimationController>.value(
              value: services.petVisual,
            ),
          ],
          child: const MaterialApp(
            home: Scaffold(
              body: PetAnimatedView(
                config: CatVisualConfig.instance,
                size: 240,
              ),
            ),
          ),
        ),
      );
      await tester.pump(const Duration(milliseconds: 250));

      expect(find.byKey(const Key('pet-animated-model')), findsOneWidget);
      expect(CatVisualConfig.instance.hasSadMouth, isFalse);
      expect(tester.takeException(), isNull);

      await tester.pumpWidget(const SizedBox.shrink());
      services.dispose();
      await tester.pump(const Duration(seconds: 7));
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets('dog overlays render every business animation state', (
    tester,
  ) async {
    final services = await authenticatedServices(
      FakePetGateway(),
      renderAnimatedPet: true,
    );
    final controller = services.petVisual;
    await tester.pumpWidget(
      MultiProvider(
        providers: [
          Provider<AppServices>.value(value: services),
          ChangeNotifierProvider<PetAnimationController>.value(
            value: controller,
          ),
        ],
        child: const MaterialApp(
          home: Scaffold(
            body: PetAnimatedView(config: DogVisualConfig.instance, size: 240),
          ),
        ),
      ),
    );
    await tester.pump(const Duration(milliseconds: 1));

    controller.setMood(PetMood.happy);
    await tester.pump();
    expect(_layerOpacity(tester, 'happyMouth'), 1);

    controller.setMood(PetMood.sad);
    await tester.pump();
    expect(_layerOpacity(tester, 'sadMouth'), 1);

    controller.setSleeping(true);
    await tester.pump();
    expect(_layerOpacity(tester, 'leftEyelid'), 1);

    controller
      ..setSleeping(false)
      ..setTalking(true);
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 150));
    expect(_layerOpacity(tester, 'openMouth'), 1);

    controller.setTalking(false);
    controller.blink();
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 200));
    expect(_layerOpacity(tester, 'leftEyelid'), greaterThan(.9));

    controller.tap();
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 250));
    final body = tester.widget<Transform>(
      find.byKey(const Key('pet-body-transform')),
    );
    expect(body.transform.getTranslation().y.abs(), greaterThan(.5));
    expect(tester.takeException(), isNull);

    await tester.pumpWidget(const SizedBox.shrink());
    services.dispose();
  });
}

double _layerOpacity(WidgetTester tester, String layer) {
  final finder = find.descendant(
    of: find.byKey(ValueKey('pet-layer-$layer')),
    matching: find.byType(Opacity),
  );
  return tester.widget<Opacity>(finder).opacity;
}
