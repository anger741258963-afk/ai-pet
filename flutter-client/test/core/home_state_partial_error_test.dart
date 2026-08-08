import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/features/home/home_state.dart';

import '../support/fake_pet_gateway.dart';

void main() {
  test('home keeps core state when progress and quota modules fail', () async {
    final gateway = FakePetGateway()
      ..progressFailure = StateError('progress offline')
      ..aiStatusFailure = StateError('quota offline');
    final home = HomeState(gateway);

    await home.refresh('PET_001');

    expect(home.state, isNotNull);
    expect(home.error, isNull);
    expect(home.partialErrors, ['成长进度暂未更新', '聊天额度暂未更新']);
    home.dispose();
  });

  test(
    'home requires state for first render but uses user-facing error',
    () async {
      final gateway = FakePetGateway()..stateFailure = StateError('HTTP 500');
      final home = HomeState(gateway);

      await home.refresh('PET_001');

      expect(home.state, isNull);
      expect(home.error, '宠物状态暂时没有同步成功，请重试');
      expect(home.error, isNot(contains('500')));
      home.dispose();
    },
  );
}
