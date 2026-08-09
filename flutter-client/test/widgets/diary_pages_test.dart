import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:virtual_ai_pet/app.dart';
import 'package:virtual_ai_pet/core/widgets/common_widgets.dart';
import 'package:virtual_ai_pet/models/api_models.dart';

import '../support/fake_pet_gateway.dart';
import '../support/test_harness.dart';

void main() {
  testWidgets('diary list opens a scrollable detail', (tester) async {
    final services = await authenticatedServices(FakePetGateway());
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();

    await _openMemories(tester);
    expect(find.byKey(const Key('diary-list')), findsOneWidget);
    expect(find.text('湖边的一点蓝光'), findsOneWidget);

    await tester.tap(find.byKey(const Key('memory-1')));
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('diary-detail')), findsOneWidget);
    expect(find.textContaining('傍晚的湖面很安静'), findsOneWidget);
    expect(find.text('安定'), findsOneWidget);
    expect(find.text('那天发生了什么'), findsOneWidget);
    expect(find.byKey(const Key('diary-favorite-button')), findsOneWidget);
    expect(find.byIcon(Icons.ios_share_outlined), findsNothing);
    expect(find.text('当日已确认记录'), findsNothing);
    expect(find.text('服务端事实快照'), findsNothing);
    expect(find.text('新增事实'), findsNothing);
    await tester.drag(
      find.byKey(const Key('diary-detail')),
      const Offset(0, -700),
    );
    await tester.pumpAndSettle();
    expect(find.text('你当时说'), findsOneWidget);
    expect(find.text('把小翎带回小屋照顾'), findsOneWidget);
    expect(find.text('后来'), findsOneWidget);
    expect(find.text('事件结果 · 小翎被带回湖边小屋安静休息。'), findsNothing);
    expect(find.text('小翎被带回湖边小屋安静休息。'), findsOneWidget);
    expect(find.text('关系变化 · +30'), findsNothing);
    expect(find.text('确认小翎的一边翅膀看起来受伤'), findsOneWidget);
  });

  testWidgets('empty diary response shows no fabricated diary', (tester) async {
    final gateway = FakePetGateway()..diaryItemsOverride = const [];
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();

    await _openMemories(tester);
    expect(find.text('你们的时光还没有留下记录。'), findsOneWidget);
    expect(find.widgetWithText(OutlinedButton, '去聊天'), findsOneWidget);
    expect(find.text('一起经历事情、照顾它或陪它聊聊天后，这里会慢慢丰富起来。'), findsOneWidget);
    expect(find.text('我们认识的第一天'), findsNothing);
    expect(find.byType(DiaryCard), findsNothing);
  });

  testWidgets(
    'unified timeline filters server supplied shared and growth items',
    (tester) async {
      final gateway = FakePetGateway()
        ..timelineItemsOverride = [
          _timeline(1, '事件', 'SHARED_MEMORY', 'EVENT'),
          _timeline(2, '日常', 'SHARED_MEMORY', 'COMPANION'),
          _timeline(3, '摸头习惯', 'GROWTH_MILESTONE', 'INTERACTION_HABIT'),
        ];
      final services = await authenticatedServices(gateway);
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pumpAndSettle();

      await _openMemories(tester);
      expect(find.text('全部'), findsOneWidget);
      expect(find.text('共同回忆'), findsAtLeastNWidgets(1));
      expect(find.text('成长足迹'), findsAtLeastNWidgets(1));
      expect(find.text('已收藏'), findsOneWidget);
      expect(find.text('事件', skipOffstage: false), findsOneWidget);
      expect(find.text('日常', skipOffstage: false), findsOneWidget);
      expect(find.text('摸头习惯', skipOffstage: false), findsOneWidget);

      await tester.tap(find.byKey(const Key('memory-filter-shared')));
      await tester.pumpAndSettle();
      expect(find.text('事件'), findsOneWidget);
      expect(find.text('日常'), findsOneWidget);
      expect(find.text('摸头习惯'), findsNothing);

      await tester.tap(find.byKey(const Key('memory-filter-growth')));
      await tester.pumpAndSettle();
      expect(find.text('事件'), findsNothing);
      expect(find.text('日常'), findsNothing);
      expect(find.text('摸头习惯'), findsOneWidget);
    },
  );

  testWidgets(
    'favorite filter and growth target use the server timeline route',
    (tester) async {
      final gateway = FakePetGateway()
        ..timelineItemsOverride = [
          _timeline(1, '被收藏的事件', 'SHARED_MEMORY', 'EVENT', favorite: true),
          _timeline(2, '它形成了新的互动习惯', 'GROWTH_MILESTONE', 'INTERACTION_HABIT'),
        ];
      final services = await authenticatedServices(gateway);
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pumpAndSettle();

      await _openMemories(tester);
      expect(gateway.timelineCalls, 1);
      await tester.tap(find.byKey(const Key('memory-filter-favorite')));
      await tester.pumpAndSettle();
      expect(find.text('被收藏的事件'), findsOneWidget);
      expect(find.text('它形成了新的互动习惯'), findsNothing);

      await tester.tap(find.byKey(const Key('memory-filter-growth')));
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const Key('memory-2')));
      await tester.pumpAndSettle();
      expect(find.byKey(const Key('timeline-growth-detail')), findsOneWidget);
      expect(find.text('它形成了新的互动习惯'), findsOneWidget);
    },
  );

  testWidgets('category empty states state the real production rules', (
    tester,
  ) async {
    final gateway = FakePetGateway()..diaryItemsOverride = const [];
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await _openMemories(tester);

    await tester.tap(find.byKey(const Key('memory-filter-shared')));
    await tester.pumpAndSettle();
    expect(find.text('还没有共同回忆。'), findsOneWidget);
    expect(find.text('一起经历事件，或在聊天中让它把一件事写下来。'), findsOneWidget);
    expect(find.text('查看今日事件'), findsOneWidget);

    await tester.tap(find.byKey(const Key('memory-filter-growth')));
    await tester.pumpAndSettle();
    expect(find.text('还没有成长足迹。'), findsOneWidget);
    expect(find.text('随着相处和互动，这里会记录真正重要的变化。'), findsOneWidget);
    expect(find.text('去陪陪它'), findsOneWidget);

    await tester.tap(find.byKey(const Key('memory-filter-favorite')));
    await tester.pumpAndSettle();
    expect(find.text('还没有收藏内容。'), findsOneWidget);
    expect(find.text('查看全部时光'), findsOneWidget);
    await tester.tap(find.text('查看全部时光'));
    await tester.pumpAndSettle();
    expect(find.text('你们的时光还没有留下记录。'), findsOneWidget);
  });

  testWidgets('shared memory filters fit a narrow screen', (tester) async {
    await tester.binding.setSurfaceSize(const Size(320, 568));
    addTearDown(() => tester.binding.setSurfaceSize(null));
    final services = await authenticatedServices(FakePetGateway());
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();

    await _openMemories(tester);
    expect(find.byKey(const Key('memory-filter-all')), findsOneWidget);
    expect(find.byKey(const Key('memory-filter-shared')), findsOneWidget);
    expect(find.byKey(const Key('memory-filter-growth')), findsOneWidget);
    expect(find.byKey(const Key('memory-filter-favorite')), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  testWidgets(
    'opening a shared-memory timeline item keeps its existing detail route',
    (tester) async {
      final gateway = FakePetGateway()
        ..diaryItemsOverride = [
          DiarySummaryView(
            diaryId: 2,
            diaryDate: '2026-07-17',
            title: '新的一篇',
            preview: '摘要',
            hasPetEvent: false,
            hasUserEvent: false,
            createdAt: DateTime(2026, 7, 17, 22),
          ),
          DiarySummaryView(
            diaryId: 1,
            diaryDate: '2026-07-16',
            title: '旧的一篇',
            preview: '摘要',
            hasPetEvent: false,
            hasUserEvent: false,
            createdAt: DateTime(2026, 7, 16, 22),
          ),
        ];
      final services = await authenticatedServices(gateway);
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pumpAndSettle();
      await _openMemories(tester);
      await tester.tap(find.byKey(const Key('memory-2')));
      await tester.pumpAndSettle();
      expect(find.byKey(const Key('diary-detail')), findsOneWidget);
      expect(gateway.readDiaryDates, contains('2'));
    },
  );

  testWidgets('detail with no presentation event hides the event section', (
    tester,
  ) async {
    final gateway = FakePetGateway()
      ..diaryDetailOverride = const DiaryDetailView(
        diaryDate: '2026-07-16',
        title: '安静的一天',
        content: '今天在窗边坐了一会儿。',
        events: [DiaryEventDetailView(title: '没有可展示内容')],
      );
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await _openMemories(tester);
    await tester.tap(find.byKey(const Key('memory-1')));
    await tester.pumpAndSettle();

    expect(find.text('那天发生的事'), findsNothing);
    expect(find.text('没有可展示内容'), findsNothing);
  });

  testWidgets('favorite page is secondary and only shows server favorites', (
    tester,
  ) async {
    final gateway = FakePetGateway()..favoriteDates.add('1');
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();

    final router = GoRouter.of(tester.element(find.byType(Scaffold).first));
    router.go('/profile/favorites');
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('secondary-back-button')), findsOneWidget);
    expect(find.byType(NavigationBar), findsNothing);
    expect(find.byKey(const Key('favorite-memory-1')), findsOneWidget);
  });

  testWidgets('favorite detail action syncs with the favorite list', (
    tester,
  ) async {
    final gateway = FakePetGateway();
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();

    await _openMemories(tester);
    await tester.tap(find.byKey(const Key('memory-1')));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const Key('diary-favorite-button')));
    await tester.pumpAndSettle();
    expect(gateway.favoriteCalls, 1);
    expect(gateway.favoriteDates, contains('1'));

    GoRouter.of(
      tester.element(find.byType(Scaffold).first),
    ).go('/profile/favorites');
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('favorite-memory-1')), findsOneWidget);
  });

  testWidgets('favorite page has a truthful empty state', (tester) async {
    final gateway = FakePetGateway();
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();

    GoRouter.of(
      tester.element(find.byType(Scaffold).first),
    ).go('/profile/favorites');
    await tester.pumpAndSettle();
    expect(find.text('还没有收藏的共同回忆。'), findsOneWidget);
    expect(find.text('查看全部回忆'), findsOneWidget);
    expect(find.text('我们认识的第一天'), findsNothing);
  });
}

TimelineItemView _timeline(
  int id,
  String title,
  String timelineType,
  String subType, {
  bool favorite = false,
}) => TimelineItemView(
  id: '$timelineType:$id',
  timelineType: timelineType,
  subType: subType,
  occurredAt: DateTime(2026, 7, 15 + id),
  title: title,
  summary: '$title摘要',
  sourceLabel: timelineType == 'SHARED_MEMORY' ? '来自一次事件' : '互动习惯',
  targetType: timelineType,
  targetId: id,
  favorite: favorite,
);

Future<void> _openMemories(WidgetTester tester) async {
  GoRouter.of(tester.element(find.byType(Scaffold).first)).go('/memories');
  await tester.pumpAndSettle();
}
