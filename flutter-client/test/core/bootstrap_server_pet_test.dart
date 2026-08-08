import 'dart:async';

import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/config/app_config.dart';
import 'package:virtual_ai_pet/core/api/api_failure.dart';
import 'package:virtual_ai_pet/core/storage/app_storage.dart';
import 'package:virtual_ai_pet/features/onboarding/onboarding_state.dart';
import 'package:virtual_ai_pet/models/api_models.dart';
import 'package:virtual_ai_pet/services/app_services.dart';

import '../support/fake_pet_gateway.dart';

void main() {
  AppServices buildServices(FakePetGateway gateway, {String? localPetNo}) {
    final preferences = MemoryPreferences()
      ..values['virtual_pet_user_no'] = 'USR_001';
    if (localPetNo != null) {
      preferences.values['virtual_pet_pet_no'] = localPetNo;
    }
    return AppServices.testing(
      config: const AppConfig(
        environment: 'test',
        apiBaseUrl: 'http://localhost/api',
      ),
      gateway: gateway,
      tokenStorage: MemoryTokenStorage()..value = 'test-token',
      preferences: preferences,
    );
  }

  test(
    'server pet restores home even when local pet progress is absent',
    () async {
      final gateway = FakePetGateway()..serverHasPet = true;
      final services = buildServices(gateway);
      addTearDown(services.dispose);

      await services.bootstrap.initialize();

      expect(gateway.currentPetCalls, 1);
      expect(services.bootstrap.completed, isTrue);
      expect(services.auth.petNo, 'PET_001');
      expect(services.onboarding.step, OnboardingStep.complete);
      expect(gateway.chatPolicyCalls, greaterThanOrEqualTo(1));
    },
  );

  test(
    'server no-pet fact clears stale local completion and opens adoption',
    () async {
      final gateway = FakePetGateway()..serverHasPet = false;
      final services = buildServices(gateway, localPetNo: 'PET_STALE');
      addTearDown(services.dispose);

      await services.bootstrap.initialize();

      expect(services.bootstrap.completed, isTrue);
      expect(services.auth.petNo, isNull);
      expect(services.onboarding.step, OnboardingStep.pet);
    },
  );

  test(
    'current-pet query failure stays on retry gate instead of onboarding',
    () async {
      final gateway = FakePetGateway()
        ..currentPetFailure = const ApiFailure('宠物状态暂时不可用');
      final services = buildServices(gateway, localPetNo: 'PET_LOCAL');
      addTearDown(services.dispose);

      await services.bootstrap.initialize();

      expect(services.bootstrap.completed, isFalse);
      expect(services.bootstrap.error, contains('宠物状态暂时不可用'));
      expect(services.onboarding.initialized, isFalse);
      expect(services.auth.petNo, 'PET_LOCAL');
    },
  );

  test('retry starts a fresh bootstrap pass after a failed request', () async {
    final gateway = FakePetGateway()
      ..currentPetFailure = const ApiFailure('后端暂时不可用');
    final services = buildServices(gateway, localPetNo: 'PET_LOCAL');
    addTearDown(services.dispose);

    await services.bootstrap.initialize();
    expect(gateway.currentPetCalls, 1);
    expect(services.bootstrap.error, contains('后端暂时不可用'));

    gateway
      ..currentPetFailure = null
      ..currentPetGate = Completer<CurrentPetView>();
    final retry = services.bootstrap.retry();
    expect(services.bootstrap.loading, isTrue);
    expect(services.bootstrap.error, isNull);
    expect(gateway.currentPetCalls, 2);

    gateway.currentPetGate!.complete(
      CurrentPetView(
        hasPet: true,
        onboardingRequired: false,
        petNo: gateway.currentPet.petNo,
        petStatus: gateway.currentState.status,
        pet: gateway.currentPet,
      ),
    );
    await retry;

    expect(services.bootstrap.completed, isTrue);
    expect(services.bootstrap.error, isNull);
    expect(services.auth.petNo, 'PET_001');
  });
}
