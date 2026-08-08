import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/features/chat/chat_policy_state.dart';

import '../support/fake_pet_gateway.dart';

void main() {
  test('policy values are hydrated from the server response', () async {
    final gateway = FakePetGateway()
      ..maxMessageCodePoints = 73
      ..dailyLimit = 12
      ..dailyUsed = 4;
    final state = ChatPolicyState(gateway);
    addTearDown(state.dispose);

    expect(await state.refresh('PET_001'), isTrue);

    expect(state.maxMessageCodePoints, 73);
    expect(state.dailyRemaining, 8);
    expect(state.canSend, isTrue);
  });

  test('zero remaining policy disables sending', () async {
    final gateway = FakePetGateway()
      ..dailyLimit = 30
      ..dailyUsed = 30;
    final state = ChatPolicyState(gateway);
    addTearDown(state.dispose);

    await state.refresh('PET_001');

    expect(state.dailyRemaining, 0);
    expect(state.canSend, isFalse);
  });
}
