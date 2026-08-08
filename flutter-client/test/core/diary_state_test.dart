import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/features/diary/diary_state.dart';
import 'package:virtual_ai_pet/models/api_models.dart';

import '../support/fake_pet_gateway.dart';

void main() {
  test(
    'diary favorites are confirmed by server and sync across states',
    () async {
      final gateway = FakePetGateway();
      final first = DiaryState(gateway);
      await first.load('PET_001');
      expect(first.items.single.favorite, isFalse);

      expect(await first.setFavorite('PET_001', '1', true), isTrue);
      expect(first.items.single.favorite, isTrue);

      final restored = DiaryState(gateway);
      await restored.load('PET_001');
      await restored.loadFavorites('PET_001');
      expect(restored.favoriteItems, hasLength(1));
      expect(restored.favorites, contains('1'));

      await restored.loadDetail('PET_001', '1');
      expect(restored.items.single.read, isTrue);
      expect(restored.selected?.favorite, isTrue);

      expect(await restored.setFavorite('PET_001', '1', false), isTrue);
      expect(restored.favoriteItems, isEmpty);
      expect(restored.selected?.favorite, isFalse);

      first.dispose();
      restored.dispose();
    },
  );

  test('favorite failure preserves the last confirmed state', () async {
    final gateway = FakePetGateway()..favoriteFailure = StateError('offline');
    final state = DiaryState(gateway);
    await state.load('PET_001');

    expect(await state.setFavorite('PET_001', '1', true), isFalse);
    expect(state.items.single.favorite, isFalse);
    expect(state.favoriteError, contains('offline'));
  });

  test(
    'opening one diary persists its server read state without reading others',
    () async {
      final gateway = FakePetGateway()
        ..diaryItemsOverride = [
          DiarySummaryView(
            diaryId: 2,
            diaryDate: '2026-07-17',
            title: '更新的一天',
            preview: '摘要',
            hasPetEvent: false,
            hasUserEvent: false,
            createdAt: DateTime(2026, 7, 17, 20),
          ),
          DiarySummaryView(
            diaryId: 1,
            diaryDate: '2026-07-16',
            title: '更早的一天',
            preview: '摘要',
            hasPetEvent: false,
            hasUserEvent: false,
            createdAt: DateTime(2026, 7, 16, 20),
          ),
        ];
      final state = DiaryState(gateway);
      await state.load('PET_001');
      expect(state.items.map((item) => item.read), everyElement(isFalse));

      await state.loadDetail('PET_001', '2');
      expect(state.items.first.read, isTrue);
      expect(state.items.last.read, isFalse);

      final restored = DiaryState(gateway);
      await restored.load('PET_001');
      expect(restored.items.first.read, isTrue);
      expect(restored.items.last.read, isFalse);
    },
  );

  test('detail failure never marks a diary as read', () async {
    final gateway = FakePetGateway();
    final state = DiaryState(gateway);
    await state.load('PET_001');
    gateway.diaryFailure = StateError('offline');
    await state.loadDetail('PET_001', '2026-07-16');

    expect(state.items.single.read, isFalse);
    expect(gateway.readDiaryDates, isEmpty);
  });

  test('diaries sort stably by created time then diary id', () async {
    final gateway = FakePetGateway()
      ..diaryItemsOverride = [
        DiarySummaryView(
          diaryId: 1,
          diaryDate: '2026-07-16',
          title: '最早',
          preview: '',
          hasPetEvent: false,
          hasUserEvent: false,
          createdAt: DateTime(2026, 7, 16, 20),
        ),
        DiarySummaryView(
          diaryId: 2,
          diaryDate: '2026-07-17',
          title: '同一时间，较大 id',
          preview: '',
          hasPetEvent: false,
          hasUserEvent: false,
          createdAt: DateTime(2026, 7, 17, 20),
        ),
        DiarySummaryView(
          diaryId: 3,
          diaryDate: '2026-07-18',
          title: '同一时间，最大 id',
          preview: '',
          hasPetEvent: false,
          hasUserEvent: false,
          createdAt: DateTime(2026, 7, 17, 20),
        ),
      ];
    final state = DiaryState(gateway);
    await state.load('PET_001');
    expect(state.items.map((item) => item.diaryId), [3, 2, 1]);
  });
}
