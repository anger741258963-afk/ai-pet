import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:provider/provider.dart';
import 'package:virtual_ai_pet/models/pet_type.dart';
import 'package:virtual_ai_pet/pet/animation/pet_animation_controller.dart';
import 'package:virtual_ai_pet/pet/animation/pet_animation_state.dart';
import 'package:virtual_ai_pet/pet/config/cat_visual_config.dart';
import 'package:virtual_ai_pet/pet/config/dog_visual_config.dart';
import 'package:virtual_ai_pet/pet/config/pet_visual_config.dart';
import 'package:virtual_ai_pet/pet/view/pet_animated_view.dart';
import 'package:virtual_ai_pet/services/app_services.dart';

import '../support/fake_pet_gateway.dart';
import '../support/test_harness.dart';

void main() {
  testWidgets(
    'cat v2 sad stays on the formal renderer and dispose cancels timers',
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
      expect(find.byKey(const Key('pet-reference-cat')), findsOneWidget);
      expect(CatVisualConfig.instance.hasSadMouth, isFalse);
      expect(tester.takeException(), isNull);

      await tester.pumpWidget(const SizedBox.shrink());
      services.dispose();
      await tester.pump(const Duration(seconds: 7));
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets('dog v2 reference preserves every business animation state', (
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

    expect(find.byKey(const Key('pet-reference-dog')), findsOneWidget);
    expect(DogVisualConfig.instance.alignedLayerCanvas, isFalse);

    controller.setMood(PetMood.happy);
    await tester.pump();
    controller.setMood(PetMood.sad);
    await tester.pump();

    controller.setSleeping(true);
    await tester.pump();

    controller
      ..setSleeping(false)
      ..setTalking(true);
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 150));

    controller.setTalking(false);
    controller.blink();
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 200));
    expect(find.byKey(const Key('pet-reference-dog')), findsOneWidget);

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

  testWidgets('dog v2 compact avatar uses the official neutral thumbnail', (
    tester,
  ) async {
    final services = await authenticatedServices(FakePetGateway());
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
              config: DogVisualConfig.instance,
              size: 72,
              showFrame: false,
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('pet-thumbnail-dog')), findsOneWidget);
    final image = tester.widget<Image>(
      find.byKey(const Key('pet-thumbnail-dog')),
    );
    expect(image.fit, BoxFit.contain);
    expect(image.alignment, Alignment.bottomCenter);
    expect(tester.takeException(), isNull);

    await tester.pumpWidget(const SizedBox.shrink());
    services.dispose();
  });

  testWidgets('dog v2 thumbnail failure falls back to its full reference', (
    tester,
  ) async {
    final services = await authenticatedServices(FakePetGateway());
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
              config: _MissingThumbnailDogConfig(),
              size: 72,
              showFrame: false,
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('pet-reference-fallback-dog')), findsOneWidget);
    expect(tester.takeException(), isNull);

    await tester.pumpWidget(const SizedBox.shrink());
    services.dispose();
  });

  testWidgets(
    'reduce motion freezes ambient loops but preserves state changes',
    (tester) async {
      final services = await authenticatedServices(
        FakePetGateway(),
        renderAnimatedPet: true,
      );
      await tester.pumpWidget(
        MultiProvider(
          providers: [
            Provider<AppServices>.value(value: services),
            ChangeNotifierProvider<PetAnimationController>.value(
              value: services.petVisual,
            ),
          ],
          child: const MaterialApp(
            home: MediaQuery(
              data: MediaQueryData(disableAnimations: true),
              child: Scaffold(
                body: PetAnimatedView(
                  config: DogVisualConfig.instance,
                  size: 240,
                ),
              ),
            ),
          ),
        ),
      );
      await tester.pump();
      final before = tester
          .widget<Transform>(find.byKey(const Key('pet-body-transform')))
          .transform
          .storage
          .toList();

      await tester.pump(const Duration(seconds: 15));
      final after = tester
          .widget<Transform>(find.byKey(const Key('pet-body-transform')))
          .transform
          .storage
          .toList();
      expect(after, orderedEquals(before));

      services.petVisual.setMood(PetMood.happy);
      await tester.pump();
      expect(find.byKey(const Key('dog-v2-state-happy')), findsOneWidget);
      expect(tester.takeException(), isNull);

      await tester.pumpWidget(const SizedBox.shrink());
      services.dispose();
      await tester.pump(const Duration(seconds: 15));
      expect(tester.takeException(), isNull);
    },
  );
}

class _MissingThumbnailDogConfig extends PetVisualConfig {
  const _MissingThumbnailDogConfig()
    : super(
        petType: PetType.dog,
        referenceAsset: 'assets/pets/dog_v2/reference_full_character.png',
        thumbnailAsset: 'assets/pets/dog_v2/missing-thumbnail.png',
        layers: const {},
        headPivot: Offset.zero,
        leftEarPivot: Offset.zero,
        rightEarPivot: Offset.zero,
        tailPivot: Offset.zero,
        leftPawPivot: Offset.zero,
        rightPawPivot: Offset.zero,
        independentPawsEnabled: false,
        alignedLayerCanvas: false,
      );
}
