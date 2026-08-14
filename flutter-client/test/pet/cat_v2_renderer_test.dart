import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:provider/provider.dart';
import 'package:virtual_ai_pet/pet/animation/cat/cat_animation_presentation.dart';
import 'package:virtual_ai_pet/pet/animation/cat/cat_layered_view.dart';
import 'package:virtual_ai_pet/pet/animation/cat/cat_motion_profile.dart';
import 'package:virtual_ai_pet/pet/animation/cat/cat_visible_bounds.dart';
import 'package:virtual_ai_pet/pet/animation/pet_animation_controller.dart';
import 'package:virtual_ai_pet/pet/config/cat_visual_config.dart';
import 'package:virtual_ai_pet/pet/view/pet_animated_view.dart';
import 'package:virtual_ai_pet/pet/visual/cat_visual_state.dart';
import 'package:virtual_ai_pet/services/app_services.dart';

import '../support/fake_pet_gateway.dart';
import '../support/test_harness.dart';

void main() {
  test(
    'cat state resolver ignores story attention and maps real resting facts',
    () {
      expect(
        CatVisualStateResolver.resolve(
          behavior: 'RESTING',
          status: 'NORMAL',
          mood: 55,
        ),
        CatVisualState.sleepy,
      );
      expect(
        CatVisualStateResolver.resolve(
          behavior: 'NORMAL',
          status: 'NORMAL',
          mood: 85,
        ),
        CatVisualState.excited,
      );
    },
  );

  test('cat alpha visible bounds retain the measured reference ratio', () {
    expect(CatVisibleBounds.visibleHeight, closeTo(.666, .002));
    expect(
      CatVisibleBounds.canvasExtentForVisibleHeight(120),
      greaterThan(120),
    );
  });

  test(
    'cat motion remains restrained and curious tilt stays under four degrees',
    () {
      final curious = CatMotionProfile.sample(
        CatVisualState.curious,
        .5,
        CatReactionIntensity.fresh,
      );
      expect(curious.headRotation.abs(), lessThan(.071));
      final neutral = CatMotionProfile.sample(
        CatVisualState.neutral,
        .5,
        CatReactionIntensity.fresh,
      );
      expect(neutral.bodyScale.dy, closeTo(1.0035, .003));
    },
  );

  testWidgets('cat v2 renderer supports all formal state heads and fallback', (
    tester,
  ) async {
    for (final state in CatVisualState.values) {
      await tester.pumpWidget(
        MaterialApp(
          home: SizedBox(
            width: 240,
            height: 240,
            child: CatLayeredView(
              size: 240,
              presentation: CatAnimationPresentation(
                visualState: state,
                intensity: CatReactionIntensity.fresh,
                talking: state == CatVisualState.neutral,
                ambientTone: CatAmbientTone.day,
                persistentProgress: .3,
                blinkProgress: .2,
                talkingProgress: .3,
                tapProgress: .1,
              ),
            ),
          ),
        ),
      );
      await tester.pump();
      expect(find.byKey(const Key('cat-v2-renderer')), findsOneWidget);
      expect(tester.takeException(), isNull);
    }
  });

  testWidgets('small CAT uses V2 thumbnail rather than legacy layers', (
    tester,
  ) async {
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
          home: PetAnimatedView(config: CatVisualConfig.instance, size: 48),
        ),
      ),
    );
    await tester.pump();
    expect(find.byKey(const Key('pet-thumbnail-cat')), findsOneWidget);
    services.dispose();
  });
}
