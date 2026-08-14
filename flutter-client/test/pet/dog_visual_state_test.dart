import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:provider/provider.dart';
import 'package:virtual_ai_pet/models/api_models.dart';
import 'package:virtual_ai_pet/pet/animation/pet_animation_controller.dart';
import 'package:virtual_ai_pet/pet/config/dog_asset_registry.dart';
import 'package:virtual_ai_pet/pet/config/dog_visual_config.dart';
import 'package:virtual_ai_pet/pet/view/pet_animated_view.dart';
import 'package:virtual_ai_pet/pet/visual/dog_visual_state.dart';
import 'package:virtual_ai_pet/services/app_services.dart';

import '../support/fake_pet_gateway.dart';
import '../support/test_harness.dart';

void main() {
  group('DOG V2 state resolver', () {
    DogVisualState resolve({
      String behavior = 'IDLE',
      String status = 'NORMAL',
      int mood = 50,
      String? reactionAction,
      String? reactionCode,
      String? repeatStage,
      bool reactionEffective = true,
    }) => DogVisualStateResolver.resolve(
      behavior: behavior,
      status: status,
      mood: mood,
      reactionAction: reactionAction,
      reactionCode: reactionCode,
      repeatStage: repeatStage,
      reactionEffective: reactionEffective,
    );

    test('maps normal resting sleeping and active behavior facts', () {
      expect(resolve(), DogVisualState.neutral);
      expect(resolve(status: 'RESTING'), DogVisualState.sleepy);
      expect(resolve(status: 'SLEEPING'), DogVisualState.sleeping);
      expect(
        resolve(behavior: 'PLAY', status: 'RESTING'),
        DogVisualState.playing,
      );
      expect(resolve(behavior: 'EATING'), DogVisualState.eating);
      expect(resolve(behavior: 'WALK'), DogVisualState.walking);
      expect(resolve(behavior: 'OBSERVE'), DogVisualState.curious);
    });

    test('maps stable mood only after behavior priority', () {
      expect(resolve(mood: 72), DogVisualState.happy);
      expect(resolve(mood: 90), DogVisualState.excited);
      expect(resolve(mood: 32), DogVisualState.worried);
      expect(resolve(mood: 12), DogVisualState.sad);
      expect(resolve(status: 'RESTING', mood: 90), DogVisualState.sleepy);
    });

    test('temporary care reaction wins and refusal preserves base state', () {
      expect(
        resolve(
          status: 'RESTING',
          reactionAction: 'TOUCH_HEAD',
          reactionCode: 'ENJOYED',
        ),
        DogVisualState.headTouch,
      );
      expect(
        resolve(
          status: 'RESTING',
          reactionAction: 'TOUCH_CHEEK',
          reactionCode: 'ENJOYED',
        ),
        DogVisualState.cheekTouch,
      );
      expect(
        resolve(reactionAction: 'FEED', reactionCode: 'ENJOYED'),
        DogVisualState.eating,
      );
      expect(
        resolve(
          status: 'RESTING',
          reactionAction: 'KEEP_COMPANY',
          reactionCode: 'ENJOYED',
        ),
        DogVisualState.keepCompany,
      );
      expect(
        resolve(
          status: 'RESTING',
          reactionAction: 'PLAY',
          reactionCode: 'SATURATED',
        ),
        DogVisualState.sleepy,
      );
      expect(
        resolve(
          status: 'RESTING',
          reactionAction: 'TOUCH_HEAD',
          reactionCode: 'REFUSED',
        ),
        DogVisualState.sleepy,
      );
      expect(
        resolve(
          status: 'RESTING',
          reactionAction: 'TOUCH_HEAD',
          reactionCode: 'ENJOYED',
          reactionEffective: false,
        ),
        DogVisualState.sleepy,
      );
    });

    test('repeat stages have three stable visual intensities', () {
      expect(
        DogVisualStateResolver.intensity('FRESH'),
        DogReactionIntensity.fresh,
      );
      expect(
        DogVisualStateResolver.intensity('FAMILIAR'),
        DogReactionIntensity.familiar,
      );
      expect(
        DogVisualStateResolver.intensity('SATURATED'),
        DogReactionIntensity.saturated,
      );
    });

    test(
      'story waiting fact cannot override behavior because it is not input',
      () {
        const state = PetStateView(
          petNo: 'PET_001',
          location: 'LAKE_HOUSE',
          action: 'SIT',
          status: 'RESTING',
          energy: 70,
          mood: 50,
          pendingDecision: PendingDecisionView(
            type: 'EVENT',
            content: '有件事等你回应',
          ),
        );
        expect(
          resolve(
            behavior: state.action,
            status: state.status,
            mood: state.mood,
          ),
          DogVisualState.sleepy,
        );
      },
    );

    test('all avatar states resolve inside dog v2 and never old dog', () {
      for (final state in DogVisualState.values) {
        final path = DogAssetRegistry.avatarAsset(state);
        expect(path, startsWith('assets/pets/dog_v2/'));
        expect(path, isNot(startsWith('assets/pets/dog/')));
      }
    });
  });

  testWidgets('reaction fades and returns to the real resting state', (
    tester,
  ) async {
    final services = await authenticatedServices(FakePetGateway());
    final visualState = ValueNotifier(DogVisualState.sleepy);
    addTearDown(visualState.dispose);
    addTearDown(services.dispose);

    await tester.pumpWidget(
      MultiProvider(
        providers: [
          Provider<AppServices>.value(value: services),
          ChangeNotifierProvider<PetAnimationController>.value(
            value: services.petVisual,
          ),
        ],
        child: MaterialApp(
          home: Scaffold(
            body: ValueListenableBuilder<DogVisualState>(
              valueListenable: visualState,
              builder: (_, state, _) => PetAnimatedView(
                config: DogVisualConfig.instance,
                size: 240,
                showFrame: false,
                dogVisualState: state,
                showContactShadow: true,
              ),
            ),
          ),
        ),
      ),
    );
    await tester.pump(const Duration(milliseconds: 220));
    expect(find.byKey(const Key('dog-v2-state-sleepy')), findsOneWidget);
    expect(find.byKey(const Key('dog-v2-contact-shadow')), findsOneWidget);

    visualState.value = DogVisualState.headTouch;
    await tester.pump();
    expect(find.byKey(const Key('dog-v2-state-headTouch')), findsOneWidget);
    await tester.pump(const Duration(milliseconds: 220));

    visualState.value = DogVisualState.sleepy;
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 220));
    expect(find.byKey(const Key('dog-v2-state-sleepy')), findsOneWidget);
    expect(find.byKey(const Key('dog-v2-state-headTouch')), findsNothing);
    expect(tester.takeException(), isNull);
  });
}
