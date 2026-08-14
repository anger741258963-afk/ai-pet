import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';
import 'package:virtual_ai_pet/app.dart';
import 'package:virtual_ai_pet/core/widgets/app_components.dart';
import 'package:virtual_ai_pet/features/home/home_page.dart';
import 'package:virtual_ai_pet/features/home/scene_preview_page.dart';
import 'package:virtual_ai_pet/pet/animation/pet_animation_controller.dart';

import '../support/fake_pet_gateway.dart';
import '../support/test_harness.dart';

void main() {
  testWidgets(
    'scene stage is exactly 3:2 and its bubble is outside pet center',
    (tester) async {
      tester.view.physicalSize = const Size(390, 844);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);
      final services = await authenticatedServices(FakePetGateway());
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pumpAndSettle();

      final stage = tester.getSize(
        find.byKey(const Key('home-pet-scene-content')),
      );
      expect(stage.width / stage.height, closeTo(1.5, .01));

      final stageRect = tester.getRect(
        find.byKey(const Key('home-pet-scene-content')),
      );
      final pet = tester.getRect(find.byKey(const Key('home-pet-visual')));
      final bubble = tester.getRect(
        find.byKey(const Key('home-pet-speech-bubble')),
      );
      expect(pet.width / stage.width, greaterThanOrEqualTo(.5));
      expect(stageRect.overlaps(pet), isTrue);
      expect(pet.contains(bubble.center), isFalse);
      final dogFace = Rect.fromLTRB(
        pet.left + pet.width * .28,
        pet.top + pet.height * .17,
        pet.left + pet.width * .67,
        pet.top + pet.height * .55,
      );
      expect(bubble.overlaps(dogFace), isFalse);
      expect(find.byKey(const Key('home-environment-summary')), findsOneWidget);
      expect(find.byKey(const Key('home-action-tag')), findsNothing);
      final petContainer = tester.widget<Container>(
        find.byKey(const Key('pet-animated-model')),
      );
      expect(petContainer.decoration, isNull);
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets(
    'large screens constrain the rendered scene and small screens do not overflow',
    (tester) async {
      for (final width in [320.0, 1280.0]) {
        tester.view.physicalSize = Size(width, 1000);
        tester.view.devicePixelRatio = 1;
        final services = await authenticatedServices(FakePetGateway());
        await tester.pumpWidget(VirtualPetApp(services: services));
        await tester.pumpAndSettle();

        final stage = tester.getSize(
          find.byKey(const Key('home-pet-scene-content')),
        );
        expect(stage.width, lessThanOrEqualTo(720));
        expect(tester.takeException(), isNull);
        services.dispose();
      }
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);
    },
  );

  testWidgets(
    'missing scene asset stays inside a stable fallback instead of throwing',
    (tester) async {
      final services = await authenticatedServices(FakePetGateway());
      await tester.pumpWidget(
        MultiProvider(
          providers: [
            Provider.value(value: services),
            ChangeNotifierProvider<PetAnimationController>.value(
              value: services.petVisual,
            ),
          ],
          child: const MaterialApp(
            home: Scaffold(
              body: PetHeroCard(
                speech: '我还在这里。',
                environmentSummary: '湖边小屋 · 白天',
                onPetTap: _ignore,
                backgroundAssetPath:
                    'assets/backgrounds/scenes/not-present.webp',
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      expect(find.byKey(const Key('home-pet-scene-card')), findsOneWidget);
      expect(tester.takeException(), isNull);
      services.dispose();
    },
  );

  testWidgets(
    'debug scene preview has 12 selectable scenes, behavior and width controls',
    (tester) async {
      final services = await authenticatedServices(FakePetGateway());
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pumpAndSettle();

      final context = tester.element(find.byType(HomePage));
      GoRouter.of(context).go('/dev/scene-preview');
      await tester.pumpAndSettle();

      expect(find.byType(ScenePreviewPage), findsOneWidget);
      expect(find.byKey(const Key('scene-preview-stage')), findsOneWidget);
      expect(find.text('睡觉'), findsOneWidget);
      expect(find.text('小屏 320dp'), findsOneWidget);
      await tester.tap(find.text('睡觉角落'));
      await tester.tap(find.text('睡觉'));
      await tester.tap(find.text('夜晚'));
      await tester.pumpAndSettle();
      await tester.scrollUntilVisible(
        find.byKey(const Key('scene-preview-spec')),
        120,
        scrollable: find.byType(Scrollable),
      );
      expect(
        tester
            .widget<SelectableText>(find.byKey(const Key('scene-preview-spec')))
            .data,
        contains('sleep_corner_night'),
      );
      expect(tester.takeException(), isNull);
      services.dispose();
    },
  );
}

void _ignore() {}
