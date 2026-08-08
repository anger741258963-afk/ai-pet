import 'package:virtual_ai_pet/config/app_config.dart';
import 'package:virtual_ai_pet/core/storage/app_storage.dart';
import 'package:virtual_ai_pet/services/app_services.dart';

import 'fake_pet_gateway.dart';

Future<AppServices> authenticatedServices(
  FakePetGateway gateway, {
  bool withPet = true,
  bool renderAnimatedPet = false,
}) async {
  final token = MemoryTokenStorage()..value = 'test-token';
  final preferences = MemoryPreferences()
    ..values['virtual_pet_user_no'] = 'USR_001';
  if (withPet) preferences.values['virtual_pet_pet_no'] = 'PET_001';
  final services = AppServices.testing(
    config: const AppConfig(
      environment: 'test',
      apiBaseUrl: 'http://localhost/api',
    ),
    gateway: gateway,
    tokenStorage: token,
    preferences: preferences,
    renderAnimatedPet: renderAnimatedPet,
  );
  await services.auth.initialize();
  await services.onboarding.initialize(
    hasPet: withPet,
    userNo: services.auth.userNo,
  );
  if (withPet) {
    await Future.wait([
      services.pet.load('PET_001'),
      services.home.refresh('PET_001'),
      services.chat.load('PET_001'),
      services.chatPolicy.refresh('PET_001'),
      services.diary.load('PET_001'),
    ]);
  }
  services.bootstrap.completed = true;
  return services;
}
