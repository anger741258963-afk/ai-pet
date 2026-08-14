import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:integration_test/integration_test.dart';
import 'package:provider/provider.dart';
import 'package:virtual_ai_pet/app.dart';
import 'package:virtual_ai_pet/models/api_models.dart';
import 'package:virtual_ai_pet/models/pet_type.dart';
import 'package:virtual_ai_pet/pet/animation/pet_animation_controller.dart';
import 'package:virtual_ai_pet/pet/config/dog_visual_config.dart';
import 'package:virtual_ai_pet/pet/view/pet_animated_view.dart';
import 'package:virtual_ai_pet/pet/visual/dog_visual_state.dart';
import 'package:virtual_ai_pet/services/app_services.dart';

import '../test/support/fake_pet_gateway.dart';
import '../test/support/test_harness.dart';

const _mode = String.fromEnvironment(
  'DOG_VIDEO_MODE',
  defaultValue: 'SHOWCASE',
);

void main() {
  IntegrationTestWidgetsFlutterBinding.ensureInitialized();

  testWidgets('DOG V2 commercial video capture $_mode', (tester) async {
    if (_mode == 'SHOWCASE') {
      await _showcase(tester);
    } else {
      await _scene(tester, _mode);
    }
  });
}

Future<void> _showcase(WidgetTester tester) async {
  final services = await authenticatedServices(
    FakePetGateway(),
    renderAnimatedPet: true,
  );
  addTearDown(services.dispose);
  const states = <DogVisualState>[
    DogVisualState.neutral,
    DogVisualState.happy,
    DogVisualState.excited,
    DogVisualState.curious,
    DogVisualState.worried,
    DogVisualState.sad,
    DogVisualState.headTouch,
    DogVisualState.playing,
    DogVisualState.eating,
    DogVisualState.sleepy,
  ];

  await _readyForCapture();
  for (final state in states) {
    await tester.pumpWidget(
      MultiProvider(
        providers: [
          Provider<AppServices>.value(value: services),
          ChangeNotifierProvider<PetAnimationController>.value(
            value: services.petVisual,
          ),
        ],
        child: MaterialApp(
          debugShowCheckedModeBanner: false,
          home: Scaffold(
            backgroundColor: const Color(0xFFF4F0EA),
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
    await _hold(tester, const Duration(seconds: 2));
  }
}

Future<void> _scene(WidgetTester tester, String mode) async {
  final scene = switch (mode) {
    'LAKE' => ('LAKE_HOUSE', 'SIT', 'LAKE_HOUSE', 'DAY', 'NORMAL'),
    'FOREST' => ('MIST_FOREST', 'OBSERVE', 'MIST_FOREST', 'SUNSET', 'NORMAL'),
    'SLEEP' => ('LAKE_HOUSE', 'SLEEP', 'SLEEP_CORNER', 'NIGHT', 'RESTING'),
    _ => throw ArgumentError.value(mode, 'DOG_VIDEO_MODE'),
  };
  final gateway = FakePetGateway()
    ..currentPet = const PetView(
      petNo: 'PET_001',
      petType: PetType.dog,
      name: '二白',
      growthStage: 'CHILD',
      chapterId: 'CHAPTER_01',
      chapterCycle: 1,
      personality: '温柔',
    )
    ..currentState = PetStateView(
      petNo: 'PET_001',
      location: scene.$1,
      action: scene.$2,
      status: scene.$5,
      energy: 72,
      mood: 70,
      scene: PetSceneView(family: scene.$3, timePeriod: scene.$4, version: 1),
    );
  final services = await authenticatedServices(gateway);
  addTearDown(services.dispose);
  await tester.pumpWidget(VirtualPetApp(services: services));
  await tester.pumpAndSettle();
  await _readyForCapture();
  await _hold(tester, const Duration(seconds: 10));
}

Future<void> _readyForCapture() async {
  debugPrint('DOG_VIDEO_READY=$_mode');
  // Gives the external simulator recorder enough time to start after seeing
  // the ready marker; this lead-in is trimmed from the delivered evidence.
  await Future<void>.delayed(const Duration(seconds: 6));
}

Future<void> _hold(WidgetTester tester, Duration duration) async {
  const step = Duration(milliseconds: 50);
  final frames = duration.inMilliseconds ~/ step.inMilliseconds;
  for (var index = 0; index < frames; index += 1) {
    await tester.pump(step);
    await Future<void>.delayed(step);
  }
}
