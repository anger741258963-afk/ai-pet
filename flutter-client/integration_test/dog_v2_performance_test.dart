import 'dart:ui';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:integration_test/integration_test.dart';
import 'package:provider/provider.dart';
import 'package:virtual_ai_pet/pet/animation/pet_animation_controller.dart';
import 'package:virtual_ai_pet/pet/config/dog_visual_config.dart';
import 'package:virtual_ai_pet/pet/view/pet_animated_view.dart';
import 'package:virtual_ai_pet/pet/visual/dog_visual_state.dart';
import 'package:virtual_ai_pet/services/app_services.dart';

import '../test/support/fake_pet_gateway.dart';
import '../test/support/test_harness.dart';

void main() {
  IntegrationTestWidgetsFlutterBinding.ensureInitialized();

  testWidgets('DOG V2 renderer sustains the 60fps frame budget', (
    tester,
  ) async {
    final timings = <FrameTiming>[];
    void capture(List<FrameTiming> batch) => timings.addAll(batch);
    WidgetsBinding.instance.addTimingsCallback(capture);
    addTearDown(() => WidgetsBinding.instance.removeTimingsCallback(capture));

    final services = await authenticatedServices(
      FakePetGateway(),
      renderAnimatedPet: true,
    );
    addTearDown(services.dispose);
    for (final state in const <DogVisualState>[
      DogVisualState.neutral,
      DogVisualState.happy,
      DogVisualState.worried,
      DogVisualState.headTouch,
      DogVisualState.playing,
      DogVisualState.sleepy,
    ]) {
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
              body: Center(
                child: PetAnimatedView(
                  config: DogVisualConfig.instance,
                  size: 350,
                  showFrame: false,
                  dogVisualState: state,
                  showContactShadow: true,
                  tapEnabled: false,
                ),
              ),
            ),
          ),
        ),
      );
      for (var frame = 0; frame < 60; frame += 1) {
        await tester.pump(const Duration(milliseconds: 16));
      }
    }
    await tester.pump(const Duration(milliseconds: 100));

    expect(timings.length, greaterThan(30));
    final frameMicros =
        timings.map((timing) => timing.totalSpan.inMicroseconds).toList()
          ..sort();
    final p95 = frameMicros[((frameMicros.length - 1) * .95).round()] / 1000;
    final worst = frameMicros.last / 1000;
    debugPrint(
      'DOG_V2_FRAME_TIMING count=${frameMicros.length} '
      'p95=${p95.toStringAsFixed(2)}ms worst=${worst.toStringAsFixed(2)}ms',
    );
    expect(p95, lessThanOrEqualTo(16.7));
  });
}
