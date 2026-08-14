import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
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

void main() {
  final binding = IntegrationTestWidgetsFlutterBinding.ensureInitialized();

  testWidgets('dog v2 visual state acceptance', (tester) async {
    final services = await authenticatedServices(
      FakePetGateway(),
      renderAnimatedPet: true,
    );
    final controller = services.petVisual;
    addTearDown(services.dispose);
    const states = <(String, DogVisualState, DogReactionIntensity)>[
      ('dog_anim_neutral', DogVisualState.neutral, DogReactionIntensity.fresh),
      ('dog_anim_happy', DogVisualState.happy, DogReactionIntensity.fresh),
      ('dog_anim_excited', DogVisualState.excited, DogReactionIntensity.fresh),
      ('dog_anim_worried', DogVisualState.worried, DogReactionIntensity.fresh),
      ('dog_anim_sad', DogVisualState.sad, DogReactionIntensity.fresh),
      ('dog_anim_curious', DogVisualState.curious, DogReactionIntensity.fresh),
      ('dog_anim_resting', DogVisualState.sleepy, DogReactionIntensity.fresh),
      (
        'dog_anim_sleeping',
        DogVisualState.sleeping,
        DogReactionIntensity.fresh,
      ),
      (
        'dog_anim_touch_head_peak',
        DogVisualState.headTouch,
        DogReactionIntensity.fresh,
      ),
      (
        'dog_anim_touch_cheek_peak',
        DogVisualState.cheekTouch,
        DogReactionIntensity.fresh,
      ),
      (
        'dog_anim_play_peak',
        DogVisualState.playing,
        DogReactionIntensity.fresh,
      ),
      ('dog_anim_feed_peak', DogVisualState.eating, DogReactionIntensity.fresh),
      (
        'dog_anim_company_peak',
        DogVisualState.keepCompany,
        DogReactionIntensity.familiar,
      ),
    ];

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
                  size: 300,
                  showFrame: false,
                  tapEnabled: false,
                  dogVisualState: state.$2,
                  dogReactionIntensity: state.$3,
                  showContactShadow: true,
                ),
              ),
            ),
          ),
        ),
      );
      await tester.pump(const Duration(milliseconds: 260));
      expect(find.byKey(Key('dog-v2-state-${state.$2.name}')), findsOneWidget);
      await binding.takeScreenshot(state.$1);
    }

    await tester.pumpWidget(
      MultiProvider(
        providers: [
          Provider<AppServices>.value(value: services),
          ChangeNotifierProvider<PetAnimationController>.value(
            value: controller,
          ),
        ],
        child: const MaterialApp(
          debugShowCheckedModeBanner: false,
          home: Scaffold(
            backgroundColor: Color(0xFFF4F0EA),
            body: Center(
              child: PetAnimatedView(
                config: DogVisualConfig.instance,
                size: 300,
                showFrame: false,
                tapEnabled: false,
                dogVisualState: DogVisualState.neutral,
                showContactShadow: true,
              ),
            ),
          ),
        ),
      ),
    );
    await tester.pump(const Duration(milliseconds: 260));
    await binding.takeScreenshot('dog_anim_touch_head_before');

    await tester.pumpWidget(
      MultiProvider(
        providers: [
          Provider<AppServices>.value(value: services),
          ChangeNotifierProvider<PetAnimationController>.value(
            value: controller,
          ),
        ],
        child: const MaterialApp(
          debugShowCheckedModeBanner: false,
          home: Scaffold(
            backgroundColor: Color(0xFFF4F0EA),
            body: Center(
              child: PetAnimatedView(
                config: DogVisualConfig.instance,
                size: 300,
                showFrame: false,
                tapEnabled: false,
                dogVisualState: DogVisualState.headTouch,
                showContactShadow: true,
              ),
            ),
          ),
        ),
      ),
    );
    await tester.pump(const Duration(milliseconds: 35));
    await binding.takeScreenshot('dog_anim_touch_head_start');
    await tester.pump(const Duration(milliseconds: 240));
    await binding.takeScreenshot('dog_anim_touch_head_peak');
    await tester.pump(const Duration(milliseconds: 760));
    await binding.takeScreenshot('dog_anim_touch_head_settle');

    await tester.pumpWidget(
      MultiProvider(
        providers: [
          Provider<AppServices>.value(value: services),
          ChangeNotifierProvider<PetAnimationController>.value(
            value: controller,
          ),
        ],
        child: const MaterialApp(
          debugShowCheckedModeBanner: false,
          home: Scaffold(
            backgroundColor: Color(0xFFF4F0EA),
            body: Center(
              child: PetAnimatedView(
                config: DogVisualConfig.instance,
                size: 300,
                showFrame: false,
                tapEnabled: false,
                dogVisualState: DogVisualState.neutral,
                showContactShadow: true,
              ),
            ),
          ),
        ),
      ),
    );

    controller.setTalking(false);
    await tester.pump(const Duration(milliseconds: 40));
    await binding.takeScreenshot('dog_anim_talking_closed');
    controller.setTalking(true);
    await tester.pump(const Duration(milliseconds: 120));
    await binding.takeScreenshot('dog_anim_talking_open');
    controller.setTalking(false);

    await tester.pump(const Duration(milliseconds: 40));
    await binding.takeScreenshot('dog_anim_blink_open');
    controller.blink();
    await tester.pump(const Duration(milliseconds: 170));
    await binding.takeScreenshot('dog_anim_blink_closed');

    await tester.pumpWidget(
      MultiProvider(
        providers: [
          Provider<AppServices>.value(value: services),
          ChangeNotifierProvider<PetAnimationController>.value(
            value: controller,
          ),
        ],
        child: const MaterialApp(
          debugShowCheckedModeBanner: false,
          home: Scaffold(
            backgroundColor: Color(0xFFF4F0EA),
            body: Center(
              child: PetAnimatedView(
                config: DogVisualConfig.instance,
                size: 300,
                showFrame: false,
                tapEnabled: false,
                dogVisualState: DogVisualState.neutral,
                dogReactionIntensity: DogReactionIntensity.saturated,
                showContactShadow: true,
              ),
            ),
          ),
        ),
      ),
    );
    await tester.pump(const Duration(milliseconds: 260));
    await binding.takeScreenshot('dog_anim_refused');

    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('dog v2 adoption visual', (tester) async {
    final services = await authenticatedServices(
      FakePetGateway(),
      withPet: false,
    );
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('pet-reference-dog')), findsOneWidget);
    expect(find.byKey(const ValueKey('pet-layer-body')), findsOneWidget);
    await binding.takeScreenshot('dog_v2_adoption');

    await tester.pumpWidget(const SizedBox.shrink());
    services.dispose();
  });

  testWidgets('dog v2 scenes chat and profile visual', (tester) async {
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
      ..currentState = _state(
        location: 'LAKE_HOUSE',
        action: 'SIT',
        family: 'LAKE_HOUSE',
        period: 'NIGHT',
        status: 'NORMAL',
      );
    final previous = gateway.profileOverviewValue;
    gateway.profileOverviewValue = ProfileOverviewView(
      pet: const ProfilePetOverviewView(
        petNo: 'PET_001',
        name: '二白',
        personalityDisplayName: '温柔',
        personalityDescription: '它更习惯温和地回应，也愿意认真听你说话。',
        companionDays: 3,
        relationshipStageDisplayName: '正在慢慢熟悉彼此',
        relationshipStageDescription: '你们正在了解彼此的习惯和节奏。',
      ),
      growth: previous.growth,
      latestSharedMemory: previous.latestSharedMemory,
      latestRelationshipMemory: previous.latestRelationshipMemory,
      milestones: previous.milestones,
    );
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.pump(const Duration(milliseconds: 700));

    expect(find.byKey(const Key('pet-reference-dog')), findsOneWidget);
    gateway.currentState = _state(
      location: 'LAKE_HOUSE',
      action: 'SIT',
      family: 'LAKE_HOUSE',
      period: 'DAY',
      status: 'NORMAL',
    );
    await services.home.refresh('PET_001');
    await tester.pumpAndSettle();
    await tester.pump(const Duration(milliseconds: 700));
    await binding.takeScreenshot('dog_final_lake_day');

    gateway.currentState = _state(
      location: 'LAKE_HOUSE',
      action: 'SIT',
      family: 'LAKE_HOUSE',
      period: 'NIGHT',
      status: 'NORMAL',
    );
    await services.home.refresh('PET_001');
    await tester.pumpAndSettle();
    await tester.pump(const Duration(milliseconds: 700));
    await binding.takeScreenshot('dog_anim_lake_night');
    await binding.takeScreenshot('dog_final_lake_night');

    gateway.currentState = _state(
      location: 'MIST_FOREST',
      action: 'OBSERVE',
      family: 'MIST_FOREST',
      period: 'DAY',
      status: 'NORMAL',
    );
    await services.home.refresh('PET_001');
    await tester.pumpAndSettle();
    await tester.pump(const Duration(milliseconds: 700));
    await binding.takeScreenshot('dog_final_forest_day');

    gateway.currentState = _state(
      location: 'MIST_FOREST',
      action: 'OBSERVE',
      family: 'MIST_FOREST',
      period: 'SUNSET',
      status: 'NORMAL',
    );
    await services.home.refresh('PET_001');
    await tester.pumpAndSettle();
    await tester.pump(const Duration(milliseconds: 700));
    expect(find.byKey(const Key('pet-reference-dog')), findsOneWidget);
    await binding.takeScreenshot('dog_anim_forest_sunset');
    await binding.takeScreenshot('dog_final_forest_sunset');

    gateway.currentState = _state(
      location: 'LAKE_HOUSE',
      action: 'SLEEP',
      family: 'SLEEP_CORNER',
      period: 'NIGHT',
    );
    await services.home.refresh('PET_001');
    await tester.pumpAndSettle();
    await tester.pump(const Duration(milliseconds: 700));
    expect(find.byKey(const Key('pet-reference-dog')), findsOneWidget);
    await binding.takeScreenshot('dog_anim_sleep_corner_night');
    await binding.takeScreenshot('dog_final_sleep_corner_night');

    final router = GoRouter.of(tester.element(find.byType(Scaffold).first));
    router.go('/chat');
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('dog-v2-avatar-neutral')), findsWidgets);
    await binding.takeScreenshot('dog_v2_chat');

    router.go('/profile');
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('dog-v2-avatar-neutral')), findsOneWidget);
    await binding.takeScreenshot('dog_v2_profile');

    await tester.pumpWidget(const SizedBox.shrink());
    services.dispose();
  });
}

PetStateView _state({
  required String location,
  required String action,
  required String family,
  String period = 'DAY',
  String status = 'RESTING',
}) => PetStateView(
  petNo: 'PET_001',
  location: location,
  action: action,
  status: status,
  energy: 72,
  mood: 70,
  scene: PetSceneView(family: family, timePeriod: period, version: 1),
);
