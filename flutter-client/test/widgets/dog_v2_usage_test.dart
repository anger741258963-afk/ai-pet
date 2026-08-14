import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:virtual_ai_pet/app.dart';
import 'package:virtual_ai_pet/models/api_models.dart';
import 'package:virtual_ai_pet/models/pet_type.dart';
import 'package:virtual_ai_pet/pet/animation/pet_animation_state.dart';

import '../support/fake_pet_gateway.dart';
import '../support/test_harness.dart';

void main() {
  testWidgets('adoption previews use DOG V2 and CAT V2 renderers', (
    tester,
  ) async {
    final services = await authenticatedServices(
      FakePetGateway(),
      withPet: false,
    );
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('pet-reference-dog')), findsOneWidget);
    expect(find.byKey(const Key('pet-reference-cat')), findsOneWidget);
    expect(find.byKey(const Key('cat-v2-renderer')), findsOneWidget);
    final dogPreview = find.descendant(
      of: find.byKey(const Key('pet-type-dog-card')),
      matching: find.byKey(const Key('pet-animated-model')),
    );
    final catPreview = find.descendant(
      of: find.byKey(const Key('pet-type-cat-card')),
      matching: find.byKey(const Key('pet-animated-model')),
    );
    expect(tester.getSize(dogPreview), tester.getSize(catPreview));
    expect(tester.takeException(), isNull);

    await tester.pumpWidget(const SizedBox.shrink());
    services.dispose();
  });

  testWidgets('dog v2 is shared by home chat profile touch and event pages', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(320, 568);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);

    final gateway = FakePetGateway()
      ..currentPet = PetView(
        petNo: 'PET_001',
        petType: PetType.dog,
        name: '二白',
        growthStage: 'CHILD',
        chapterId: 'CHAPTER_01',
        chapterCycle: 1,
        personality: '温柔',
        createdAt: DateTime(2026, 8, 1),
      );
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('pet-reference-dog')), findsOneWidget);
    final scene = tester.getRect(
      find.byKey(const Key('home-pet-scene-content')),
    );
    final pet = tester.getRect(find.byKey(const Key('home-pet-visual')));
    expect(pet.left, greaterThanOrEqualTo(scene.left - 1));
    expect(pet.right, lessThanOrEqualTo(scene.right + 1));
    expect(pet.top, greaterThanOrEqualTo(scene.top - 1));
    expect(pet.bottom, lessThanOrEqualTo(scene.bottom + 1));
    expect(tester.takeException(), isNull);

    final router = GoRouter.of(tester.element(find.byType(Scaffold).first));
    router.go('/chat');
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('dog-v2-avatar-neutral')), findsWidgets);

    router.go('/profile');
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('dog-v2-avatar-neutral')), findsOneWidget);

    router.go('/profile/pet/edit');
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('dog-v2-avatar-neutral')), findsOneWidget);

    router.go('/interaction');
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('pet-reference-dog')), findsOneWidget);

    services.petVisual.setMood(PetMood.happy);
    router.go('/events/11');
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('pet-reference-dog')), findsOneWidget);
    expect(find.byKey(const Key('dog-v2-state-neutral')), findsOneWidget);
    expect(find.byKey(const Key('dog-v2-state-happy')), findsNothing);
    expect(tester.takeException(), isNull);

    await tester.pumpWidget(const SizedBox.shrink());
    services.dispose();
  });

  for (final viewport in const <(String, Size)>[
    ('iPhone Pro', Size(390, 844)),
    ('iPhone Pro Max', Size(430, 932)),
    ('Android common', Size(360, 800)),
  ]) {
    testWidgets('dog v2 scene stays contained on ${viewport.$1}', (
      tester,
    ) async {
      tester.view.physicalSize = viewport.$2;
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);

      final gateway = FakePetGateway()
        ..currentPet = const PetView(
          petNo: 'PET_001',
          petType: PetType.dog,
          name: '二白',
          growthStage: 'CHILD',
          chapterId: 'CHAPTER_01',
          chapterCycle: 1,
        );
      final services = await authenticatedServices(gateway);
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pumpAndSettle();

      final scene = tester.getRect(
        find.byKey(const Key('home-pet-scene-content')),
      );
      final pet = tester.getRect(find.byKey(const Key('home-pet-visual')));
      expect(pet.left, greaterThanOrEqualTo(scene.left - 1));
      expect(pet.right, lessThanOrEqualTo(scene.right + 1));
      expect(pet.top, greaterThanOrEqualTo(scene.top - 1));
      expect(pet.bottom, lessThanOrEqualTo(scene.bottom + 1));
      expect(find.byKey(const Key('pet-reference-dog')), findsOneWidget);
      expect(tester.takeException(), isNull);

      await tester.pumpWidget(const SizedBox.shrink());
      services.dispose();
    });
  }
}
