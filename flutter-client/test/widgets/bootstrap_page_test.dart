import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/app.dart';
import 'package:virtual_ai_pet/config/app_config.dart';
import 'package:virtual_ai_pet/core/api/api_failure.dart';
import 'package:virtual_ai_pet/core/storage/app_storage.dart';
import 'package:virtual_ai_pet/models/api_models.dart';
import 'package:virtual_ai_pet/services/app_services.dart';

import '../support/fake_pet_gateway.dart';

void main() {
  testWidgets('retry visibly starts a new bootstrap request and recovers', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(390, 844);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final gateway = FakePetGateway()
      ..currentPetFailure = const ApiFailure('无法连接湖边小屋');
    final services = AppServices.testing(
      config: const AppConfig(
        environment: 'test',
        apiBaseUrl: 'http://localhost/api',
      ),
      gateway: gateway,
      tokenStorage: MemoryTokenStorage()..value = 'test-token',
      preferences: MemoryPreferences()
        ..values['virtual_pet_user_no'] = 'USR_001'
        ..values['virtual_pet_pet_no'] = 'PET_001',
    );
    addTearDown(services.dispose);

    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    expect(find.text('无法连接湖边小屋'), findsOneWidget);
    expect(gateway.currentPetCalls, 1);

    gateway
      ..currentPetFailure = null
      ..currentPetGate = Completer<CurrentPetView>();
    await tester.tap(find.widgetWithText(OutlinedButton, '再试一次'));
    await tester.pump();

    expect(find.byType(CircularProgressIndicator), findsOneWidget);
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
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('home-scroll')), findsOneWidget);
  });
}
