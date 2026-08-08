import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/core/storage/app_storage.dart';
import 'package:virtual_ai_pet/features/onboarding/onboarding_state.dart';
import 'package:virtual_ai_pet/models/pet_type.dart';

void main() {
  test(
    'server pet fact overrides stale onboarding progress after recreation',
    () async {
      final preferences = MemoryPreferences();
      final first = OnboardingState(preferences);
      await first.initialize(hasPet: false);
      await first.choosePersonality(PetPersonalityChoice.independent);
      await first.choosePetType(PetType.cat);
      await first.moveTo(OnboardingStep.firstMemory);

      final restored = OnboardingState(preferences);
      await restored.initialize(hasPet: true);

      expect(restored.step, OnboardingStep.complete);
      expect(restored.personality, PetPersonalityChoice.independent);
      expect(first.petType, PetType.cat);

      first.dispose();
      restored.dispose();
    },
  );

  test('onboarding progress is scoped by account', () async {
    final preferences = MemoryPreferences();
    final firstAccount = OnboardingState(preferences);
    await firstAccount.initialize(hasPet: false, userNo: 'USR_A');
    await firstAccount.choosePersonality(PetPersonalityChoice.independent);
    await firstAccount.choosePetType(PetType.dog);
    await firstAccount.moveTo(OnboardingStep.firstChat);

    final secondAccount = OnboardingState(preferences);
    await secondAccount.initialize(hasPet: false, userNo: 'USR_B');
    expect(secondAccount.step, OnboardingStep.pet);
    expect(secondAccount.personality, PetPersonalityChoice.gentle);
    expect(secondAccount.petType, isNull);

    final restoredFirstAccount = OnboardingState(preferences);
    await restoredFirstAccount.initialize(hasPet: false, userNo: 'USR_A');
    expect(restoredFirstAccount.step, OnboardingStep.firstChat);
    expect(restoredFirstAccount.personality, PetPersonalityChoice.independent);
    expect(restoredFirstAccount.petType, PetType.dog);

    firstAccount.dispose();
    secondAccount.dispose();
    restoredFirstAccount.dispose();
  });
}
