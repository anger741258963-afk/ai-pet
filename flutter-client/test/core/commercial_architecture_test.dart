import 'dart:async';

import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/app/router/app_route_guard.dart';
import 'package:virtual_ai_pet/features/events/event_state.dart';
import 'package:virtual_ai_pet/features/growth/relationship_stage.dart';
import 'package:virtual_ai_pet/features/onboarding/onboarding_state.dart';
import 'package:virtual_ai_pet/pet/animation/pet_animation_controller.dart';
import 'package:virtual_ai_pet/pet/animation/pet_animation_state.dart';

import '../support/fake_pet_gateway.dart';

void main() {
  group('commercial route guard', () {
    test(
      'routes startup, auth, onboarding and main shell deterministically',
      () {
        expect(
          appRouteRedirect(
            path: '/events/11',
            bootstrapCompleted: false,
            authenticated: false,
            hasPet: false,
            onboardingStep: OnboardingStep.pet,
          ),
          '/splash?target=%2Fevents%2F11',
        );
        expect(
          appRouteRedirect(
            path: '/chat',
            bootstrapCompleted: true,
            authenticated: false,
            hasPet: false,
            onboardingStep: OnboardingStep.pet,
          ),
          '/auth?from=%2Fchat',
        );
        expect(
          appRouteRedirect(
            path: '/home',
            bootstrapCompleted: true,
            authenticated: true,
            hasPet: false,
            onboardingStep: OnboardingStep.pet,
          ),
          '/onboarding/pet',
        );
        expect(
          appRouteRedirect(
            path: '/home',
            bootstrapCompleted: true,
            authenticated: true,
            hasPet: true,
            onboardingStep: OnboardingStep.complete,
          ),
          isNull,
        );
      },
    );
  });

  test('relationship mapper is centralized across all five stages', () {
    expect(
      RelationshipStageMapper.from(
        growthStage: 'NEWBORN',
        completedDays: 0,
        totalDays: 7,
      ).name,
      '刚认识',
    );
    expect(
      RelationshipStageMapper.from(
        growthStage: 'CHILD',
        completedDays: 1,
        totalDays: 7,
      ).name,
      '开始熟悉',
    );
    expect(
      RelationshipStageMapper.from(
        growthStage: 'YOUTH',
        completedDays: 3,
        totalDays: 7,
      ).name,
      '信任你',
    );
    expect(
      RelationshipStageMapper.from(
        growthStage: 'ADULT',
        completedDays: 5,
        totalDays: 7,
      ).name,
      '依赖你',
    );
    expect(
      RelationshipStageMapper.from(
        growthStage: 'MATURE',
        completedDays: 7,
        totalDays: 7,
      ).name,
      '最重要的人',
    );
  });

  test('business presentation states map to the native animation contract', () {
    final controller = PetAnimationController();
    controller.showThinking();
    expect(controller.state, PetVisualState.thinking);
    controller.showSad();
    expect(controller.mood, PetMood.sad);
    controller.showTalking();
    expect(controller.talking, isTrue);
    controller.showHappy();
    expect(controller.mood, PetMood.happy);
  });

  test(
    'event advice ignores a duplicate submit while first request is pending',
    () async {
      final gateway = FakePetGateway()..chooseGate = Completer<void>();
      final state = EventState(gateway);
      await state.load('PET_001');
      final first = state.choose('PET_001', 'CAREFUL');
      final duplicate = await state.choose('PET_001', 'STAY');
      expect(duplicate, isNull);
      expect(gateway.chooseCalls, 1);
      expect(gateway.choiceCommands.single.eventRecordId, 11);
      expect(gateway.choiceCommands.single.adviceCode, 'CAREFUL');
      gateway.chooseGate!.complete();
      await first;
    },
  );

  test('failed event advice can retry with the same idempotency id', () async {
    final gateway = FakePetGateway()..chooseFailure = StateError('offline');
    final state = EventState(gateway);
    await state.load('PET_001');

    expect(await state.choose('PET_001', 'CAREFUL'), isNull);
    final requestId = gateway.choiceCommands.single.clientRequestId;
    expect(state.selectedOptionId, 'CAREFUL');
    gateway.chooseFailure = null;

    expect(await state.choose('PET_001', 'CAREFUL'), isNotNull);
    expect(gateway.choiceCommands.last.clientRequestId, requestId);
    expect(state.event?.isCompleted, isTrue);
  });
}
