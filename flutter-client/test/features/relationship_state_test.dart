import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/features/relationship/relationship_state.dart';

import '../support/fake_pet_gateway.dart';

void main() {
  test(
    'relationship memories are server loaded and forgotten locally only after success',
    () async {
      final gateway = FakePetGateway();
      final state = RelationshipState(gateway);

      await state.loadMemories('PET_001');
      expect(state.memories, hasLength(1));
      await state.forget('PET_001', 91);

      expect(state.memories, isEmpty);
    },
  );

  test(
    'confirm, edit and important actions replace the server-confirmed memory',
    () async {
      final gateway = FakePetGateway();
      final state = RelationshipState(gateway);
      await state.loadMemories('PET_001');

      final original = state.memories.single;
      await state.update('PET_001', original, '你喜欢热闹的地方。');
      await state.important('PET_001', original.memoryId, true);

      expect(state.memories.single.content, '你喜欢热闹的地方。');
      expect(state.memories.single.important, isTrue);
    },
  );

  test(
    'touch request receives authoritative reaction and profile uses real regions',
    () async {
      final gateway = FakePetGateway();
      final state = RelationshipState(gateway);
      await state.loadTouchProfile('PET_001');
      final reaction = await state.touch(
        'PET_001',
        region: 'HEAD',
        gesture: 'STROKE',
        durationMs: 700,
      );

      expect(state.touchProfile!.regions.map((item) => item.region), [
        'HEAD',
        'CHEEK',
      ]);
      expect(reaction.accepted, isTrue);
      expect(reaction.animationState, 'HAPPY');
    },
  );
}
