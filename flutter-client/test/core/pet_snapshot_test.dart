import 'dart:async';

import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/features/home/home_state.dart';
import 'package:virtual_ai_pet/models/api_models.dart';

import '../support/fake_pet_gateway.dart';

void main() {
  test('home and chat facts come from one immutable pet snapshot', () async {
    final gateway = FakePetGateway();
    final controller = PetSnapshotController(gateway);
    controller.setPetIdentity(gateway.currentPet);

    await controller.refresh('PET_001');

    expect(controller.snapshot?.petName, '栗子');
    expect(controller.snapshot?.location, controller.state?.naturalLocation);
    expect(controller.snapshot?.activity, controller.state?.naturalAction);
    expect(controller.snapshot?.mood, controller.state?.naturalMood);
    expect(
      controller.snapshot?.currentEvent,
      controller.state?.pendingDecision,
    );
  });

  test('an older state request cannot overwrite a newer snapshot', () async {
    final gateway = FakePetGateway();
    final old = Completer<PetStateView>();
    final fresh = Completer<PetStateView>();
    gateway.stateResponses.addAll([old, fresh]);
    final controller = PetSnapshotController(gateway);

    final oldRequest = controller.refresh('PET_001');
    final newRequest = controller.refresh('PET_001');
    fresh.complete(_state(location: 'WIND_CHIME_LAKE', action: 'WALK'));
    await newRequest;
    old.complete(_state(location: 'LAKE_HOUSE', action: 'SLEEP'));
    await oldRequest;

    expect(controller.state?.location, 'WIND_CHIME_LAKE');
    expect(controller.state?.action, 'WALK');
  });
}

PetStateView _state({required String location, required String action}) =>
    PetStateView(
      petNo: 'PET_001',
      location: location,
      action: action,
      status: 'HOME_IDLE',
      energy: 70,
      mood: 65,
    );
