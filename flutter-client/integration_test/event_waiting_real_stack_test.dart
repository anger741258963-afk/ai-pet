import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:integration_test/integration_test.dart';
import 'package:virtual_ai_pet/app.dart';
import 'package:virtual_ai_pet/config/app_config.dart';
import 'package:virtual_ai_pet/core/api/api_client.dart';
import 'package:virtual_ai_pet/core/api/pet_api.dart';
import 'package:virtual_ai_pet/core/storage/app_storage.dart';
import 'package:virtual_ai_pet/features/auth/auth_state.dart';
import 'package:virtual_ai_pet/services/app_services.dart';

void main() {
  final binding = IntegrationTestWidgetsFlutterBinding.ensureInitialized();

  testWidgets('real waiting event keeps care and consumes safety question', (
    tester,
  ) async {
    const tokenValue = String.fromEnvironment('QA_TOKEN');
    const userNo = String.fromEnvironment('QA_USER_NO');
    const petNo = String.fromEnvironment('QA_PET_NO');
    expect(tokenValue, isNotEmpty);
    expect(userNo, isNotEmpty);
    expect(petNo, isNotEmpty);

    const config = AppConfig(
      environment: 'test',
      apiBaseUrl: 'http://127.0.0.1:8080/api',
    );
    final token = MemoryTokenStorage()..value = tokenValue;
    final preferences = MemoryPreferences()
      ..values['virtual_pet_user_no'] = userNo
      ..values['virtual_pet_pet_no'] = petNo;
    final apiAuth = AuthState(tokenStorage: token, preferences: preferences);
    await apiAuth.initialize();
    final services = AppServices.testing(
      config: config,
      gateway: PetApi(ApiClient(config, apiAuth)),
      tokenStorage: token,
      preferences: preferences,
    );
    addTearDown(() {
      services.dispose();
      apiAuth.dispose();
    });
    await services.auth.initialize();
    await services.onboarding.initialize(hasPet: true, userNo: userNo);
    await Future.wait([
      services.pet.load(petNo),
      services.home.refresh(petNo),
      services.chat.load(petNo),
      services.chatPolicy.refresh(petNo),
      services.diary.load(petNo),
    ]);
    services.bootstrap.completed = true;

    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    expect(find.text('湖边小屋 · 正在休息'), findsOneWidget);
    expect(find.text('那道蓝色微光安全吗？'), findsOneWidget);
    expect(find.textContaining('想和你聊聊吗'), findsOneWidget);
    await binding.takeScreenshot('real_home_waiting_safety');

    await tester.scrollUntilVisible(
      find.byKey(const Key('home-care-action-KEEP_COMPANY')),
      180,
      scrollable: find
          .descendant(
            of: find.byKey(const Key('home-scroll')),
            matching: find.byType(Scrollable),
          )
          .first,
    );
    expect(
      tester
          .widget<OutlinedButton>(
            find.byKey(const Key('home-care-action-TOUCH')),
          )
          .onPressed,
      isNotNull,
    );
    expect(
      tester
          .widget<OutlinedButton>(
            find.byKey(const Key('home-care-action-KEEP_COMPANY')),
          )
          .onPressed,
      isNotNull,
    );

    await tester.tap(find.text('那道蓝色微光安全吗？'));
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('chat-input')), findsOneWidget);
    expect(find.text('● 有件事等你回应'), findsOneWidget);
    await tester.tap(find.byKey(const Key('chat-send-button')));
    await tester.pumpAndSettle();
    expect(find.textContaining('不能确定'), findsOneWidget);
    expect(find.text('● 有件事等你回应'), findsOneWidget);
    await binding.takeScreenshot('real_chat_safety_fact');

    await tester.tap(find.text('首页'));
    await tester.pumpAndSettle();
    expect(find.text('湖边小屋 · 正在休息'), findsOneWidget);
    expect(find.text('那道蓝色微光安全吗？'), findsNothing);
    expect(find.textContaining('想和你聊聊吗'), findsOneWidget);
    await binding.takeScreenshot('real_home_safety_consumed');
  });
}
