import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:virtual_ai_pet/app.dart';
import 'package:virtual_ai_pet/models/api_models.dart';
import 'package:virtual_ai_pet/models/pet_type.dart';

import '../support/fake_pet_gateway.dart';
import '../support/test_harness.dart';

void main() {
  testWidgets('profile is a relationship archive with three primary sections', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(390, 1400);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final gateway = FakePetGateway()
      ..currentPet = PetView(
        petNo: 'PET_001',
        petType: PetType.cat,
        name: '栗子',
        growthStage: 'CHILD',
        chapterId: 'CHAPTER_01',
        chapterCycle: 1,
        personality: '温柔',
        createdAt: DateTime.now().subtract(const Duration(days: 2)),
      );
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();

    await tester.tap(find.text('我的'));
    await tester.pumpAndSettle();

    expect(find.text('栗子'), findsOneWidget);
    expect(find.text('我和栗子'), findsOneWidget);
    expect(find.text('我们认识第 3 天'), findsOneWidget);
    expect(find.textContaining('关系阶段：'), findsNothing);
    expect(find.text('正在慢慢熟悉彼此'), findsOneWidget);
    expect(find.text('1 段共同回忆 · 1 件记忆'), findsOneWidget);
    expect(find.text('树林边缘的小翎'), findsOneWidget);
    expect(find.text('你和栗子把受伤的小翎带回了湖边小屋。'), findsOneWidget);
    expect(find.textContaining('《受伤的小翎》'), findsNothing);
    final previewSummary = tester.widget<Text>(
      find.byKey(const Key('profile-shared-memory-summary')),
    );
    expect(previewSummary.maxLines, 2);
    expect(find.text('查看这段时光'), findsNothing);
    expect(find.text('关于栗子'), findsOneWidget);
    expect(find.text('它记得的事'), findsOneWidget);
    expect(find.text('记住了关于你的 1 件事'), findsOneWidget);
    expect(find.text('它的喜好'), findsOneWidget);
    expect(find.text('相处久一点会慢慢发现'), findsOneWidget);
    expect(find.text('“你喜欢安静的地方。”'), findsNothing);
    expect(find.text('湖边旅人'), findsNothing);
    expect(find.text('会员中心'), findsNothing);
    expect(find.text('宠物商店'), findsNothing);
    expect(find.text('语音聊天预览'), findsNothing);
    expect(find.text('历史记录'), findsNothing);
    expect(find.textContaining('免费版'), findsNothing);
    expect(find.text('我们的时光'), findsOneWidget);
    expect(find.text('全部'), findsOneWidget);
    expect(find.text('资料与设置'), findsNothing);
    expect(find.text('宠物资料'), findsNothing);
    expect(find.text('账号与安全'), findsNothing);
    expect(find.text('关于 Virtual AI Pet'), findsNothing);
    expect(find.text('退出登录'), findsNothing);
    expect(find.byKey(const Key('profile-settings-entry')), findsOneWidget);
    expect(find.text('成长记录'), findsNothing);
    expect(find.text('共同回忆'), findsNothing);
    expect(find.text('宠物记忆'), findsNothing);
    expect(find.text('我的收藏'), findsNothing);
    expect(find.text('消息与通知'), findsNothing);
    expect(find.text('数据与隐私'), findsNothing);
    expect(find.textContaining('USR_001'), findsNothing);

    final relationshipTop = tester
        .getTopLeft(find.byKey(const Key('profile-relationship-overview')))
        .dy;
    final aboutTop = tester.getTopLeft(find.text('关于栗子')).dy;
    expect(relationshipTop, lessThan(aboutTop));
  });

  testWidgets('day seven keeps the real lowest relationship stage natural', (
    tester,
  ) async {
    final gateway = FakePetGateway();
    final current = gateway.profileOverviewValue;
    gateway.profileOverviewValue = ProfileOverviewView(
      pet: const ProfilePetOverviewView(
        petNo: 'PET_001',
        name: '栗子',
        personalityDisplayName: '温柔',
        personalityDescription: '认真听你说话。',
        companionDays: 7,
        relationshipStageDisplayName: '还在慢慢认识彼此',
        relationshipStageDescription: '你们正在一点点认识彼此。',
      ),
      growth: current.growth,
      latestSharedMemory: current.latestSharedMemory,
      milestones: const [],
    );
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.tap(find.text('我的'));
    await tester.pumpAndSettle();

    expect(find.text('我们认识第 7 天'), findsOneWidget);
    expect(find.text('还在慢慢认识彼此'), findsOneWidget);
    expect(find.text('刚刚认识'), findsNothing);
    expect(find.textContaining('NEW_COMPANION'), findsNothing);
    expect(find.text('1 段共同回忆 · 1 件记忆'), findsOneWidget);
  });

  testWidgets('settings entry owns pet account legal and logout actions', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(390, 1100);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final services = await authenticatedServices(FakePetGateway());
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.tap(find.text('我的'));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const Key('profile-settings-entry')));
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('settings-page')), findsOneWidget);
    expect(find.text('宠物'), findsOneWidget);
    expect(find.text('宠物资料'), findsOneWidget);
    expect(find.text('账号'), findsOneWidget);
    expect(find.text('账号与安全'), findsOneWidget);
    expect(find.text('数据与隐私'), findsOneWidget);
    expect(find.text('其他'), findsOneWidget);
    expect(find.text('用户协议'), findsOneWidget);
    expect(find.text('隐私政策'), findsOneWidget);
    expect(find.text('关于 Virtual AI Pet'), findsOneWidget);
    await tester.scrollUntilVisible(
      find.byKey(const Key('settings-logout')),
      180,
      scrollable: find
          .descendant(
            of: find.byKey(const Key('settings-page')),
            matching: find.byType(Scrollable),
          )
          .first,
    );
    expect(find.text('退出登录'), findsOneWidget);
  });

  testWidgets('relationship archive cards navigate without internal CTAs', (
    tester,
  ) async {
    final services = await authenticatedServices(FakePetGateway());
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.tap(find.text('我的'));
    await tester.pumpAndSettle();

    expect(find.text('查看这段时光'), findsNothing);
    expect(find.text('查看全部'), findsNothing);
    await tester.tap(find.byKey(const Key('profile-latest-shared-memory')));
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('diary-detail')), findsOneWidget);

    final router = GoRouter.of(tester.element(find.byType(Scaffold).first));
    router.go('/profile');
    await tester.pumpAndSettle();
    await tester.tap(find.text('全部'));
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('diary-list')), findsOneWidget);

    router.go('/profile');
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.byKey(const Key('profile-remembered-entry')),
      160,
      scrollable: find.descendant(
        of: find.byKey(const Key('profile-page')),
        matching: find.byType(Scrollable),
      ),
    );
    await tester.tap(find.byKey(const Key('profile-remembered-entry')));
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('relationship-memory-page')), findsOneWidget);

    router.go('/profile');
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.byKey(const Key('profile-preferences-entry')),
      160,
      scrollable: find.descendant(
        of: find.byKey(const Key('profile-page')),
        matching: find.byType(Scrollable),
      ),
    );
    await tester.tap(find.byKey(const Key('profile-preferences-entry')));
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('pet-preferences-page')), findsOneWidget);
  });

  testWidgets('editing pet name updates profile and home', (tester) async {
    final gateway = FakePetGateway();
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();

    await tester.tap(find.text('我的'));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const Key('profile-settings-entry')));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const Key('settings-pet-profile-entry')));
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('secondary-back-button')), findsOneWidget);
    expect(find.byType(NavigationBar), findsNothing);
    expect(find.text('宠物资料'), findsOneWidget);
    expect(find.text('小猫'), findsOneWidget);
    await tester.tap(find.byKey(const Key('edit-pet-name-action')));
    await tester.pumpAndSettle();

    final unchangedSave = tester.widget<ElevatedButton>(
      find.descendant(
        of: find.byKey(const Key('save-pet-name')),
        matching: find.byType(ElevatedButton),
      ),
    );
    expect(unchangedSave.onPressed, isNull);

    await tester.enterText(find.byKey(const Key('edit-pet-name')), '豆包');
    await tester.pump();
    final changedSave = tester.widget<ElevatedButton>(
      find.descendant(
        of: find.byKey(const Key('save-pet-name')),
        matching: find.byType(ElevatedButton),
      ),
    );
    expect(changedSave.onPressed, isNotNull);
    await tester.tap(find.byKey(const Key('save-pet-name')));
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('settings-page')), findsOneWidget);
    await tester.tap(find.byKey(const Key('secondary-back-button')));
    await tester.pumpAndSettle();
    expect(find.text('我和豆包'), findsOneWidget);

    await tester.tap(find.text('首页'));
    await tester.pumpAndSettle();
    expect(find.text('豆包的此刻'), findsOneWidget);

    await tester.tap(find.text('聊天'));
    await tester.pumpAndSettle();
    expect(find.text('豆包'), findsOneWidget);
  });

  testWidgets('profile uses natural empty relationship evidence states', (
    tester,
  ) async {
    final gateway = FakePetGateway();
    gateway.profileOverviewValue = ProfileOverviewView(
      pet: gateway.profileOverviewValue.pet,
      growth: const ProfileGrowthOverviewView(
        sharedMemoryCount: 0,
        confirmedMemoryCount: 0,
        completedExperienceCount: 0,
      ),
      milestones: const [],
    );
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.tap(find.text('我的'));
    await tester.pumpAndSettle();

    expect(find.text('0 段共同回忆 · 0 件记忆'), findsOneWidget);
    expect(find.text('你们还没有留下共同回忆。'), findsOneWidget);
    expect(find.text('发生一些值得记住的事后，它会慢慢出现在这里。'), findsOneWidget);
    expect(find.text('还在慢慢了解你'), findsOneWidget);
  });

  testWidgets('profile never renders an unavailable sensitive memory preview', (
    tester,
  ) async {
    final gateway = FakePetGateway();
    gateway.profileOverviewValue = ProfileOverviewView(
      pet: gateway.profileOverviewValue.pet,
      growth: const ProfileGrowthOverviewView(
        sharedMemoryCount: 0,
        confirmedMemoryCount: 3,
        completedExperienceCount: 0,
      ),
      milestones: const [],
    );
    gateway.relationshipMemoryItems = const [
      RelationshipMemoryView(
        memoryId: 99,
        group: '关于你',
        content: '这是一条不适合首页展示的敏感内容。',
        status: 'ACTIVE',
        confirmed: true,
        important: false,
        version: 1,
      ),
    ];
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.tap(find.text('我的'));
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('profile-about-pet')), findsOneWidget);
    expect(find.text('记住了关于你的 3 件事'), findsOneWidget);
    expect(find.textContaining('敏感内容'), findsNothing);
  });

  for (final petType in PetType.values) {
    testWidgets('pet profile shows real ${petType.apiValue} type', (
      tester,
    ) async {
      final gateway = FakePetGateway()
        ..currentPet = PetView(
          petNo: 'PET_001',
          petType: petType,
          name: '团子',
          growthStage: 'CHILD',
          chapterId: 'CHAPTER_01',
          chapterCycle: 1,
          personality: '温柔',
        );
      final services = await authenticatedServices(gateway);
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pumpAndSettle();
      final router = GoRouter.of(tester.element(find.byType(Scaffold).first));
      router.go('/profile/pet/edit');
      await tester.pumpAndSettle();

      expect(find.text(petType.label), findsOneWidget);
      expect(find.text(petType.apiValue), findsNothing);
    });
  }

  testWidgets('small profile screen ends with about pet above navigation', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(320, 568);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);

    final services = await authenticatedServices(FakePetGateway());
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.tap(find.text('我的'));
    await tester.pumpAndSettle();

    await tester.scrollUntilVisible(
      find.byKey(const Key('profile-preferences-entry')),
      250,
      scrollable: find.descendant(
        of: find.byKey(const Key('profile-page')),
        matching: find.byType(Scrollable),
      ),
    );
    await tester.pumpAndSettle();

    final contentBottom = tester
        .getBottomRight(find.byKey(const Key('profile-preferences-entry')))
        .dy;
    final navigationTop = tester.getTopLeft(find.byType(NavigationBar)).dy;
    expect(contentBottom, lessThan(navigationTop));
    expect(find.text('退出登录'), findsNothing);
    expect(tester.takeException(), isNull);
  });

  testWidgets('pro max profile keeps the three sections readable', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(430, 932);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);

    final services = await authenticatedServices(FakePetGateway());
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.tap(find.text('我的'));
    await tester.pumpAndSettle();

    expect(find.text('我们的关系'), findsOneWidget);
    expect(find.text('我们的时光'), findsOneWidget);
    expect(find.text('关于栗子'), findsOneWidget);
    expect(find.byType(NavigationBar), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  testWidgets('profile preference page shows only natural revealed facts', (
    tester,
  ) async {
    final gateway = FakePetGateway();
    gateway.profileOverviewValue = ProfileOverviewView(
      pet: gateway.profileOverviewValue.pet,
      growth: gateway.profileOverviewValue.growth,
      milestones: const [],
      preferences: const [
        PetPreferenceView(id: 1, level: 'LIKE', text: '被摸脸颊'),
        PetPreferenceView(id: 2, level: 'LIKE', text: '和你一起玩'),
        PetPreferenceView(id: 3, level: 'LIKE', text: '安静地陪伴'),
      ],
    );
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    final router = GoRouter.of(tester.element(find.byType(Scaffold).first));
    router.go('/profile');
    await tester.pumpAndSettle();
    expect(find.text('喜欢被摸脸颊 · 喜欢和你一起玩'), findsOneWidget);
    final preferenceSummary = tester.widget<Text>(
      find.byKey(const Key('profile-preference-summary')),
    );
    expect(preferenceSummary.maxLines, 1);
    expect(preferenceSummary.overflow, TextOverflow.ellipsis);
    expect(find.textContaining('安静地陪伴'), findsNothing);
    expect(find.textContaining('LIKE'), findsNothing);
    expect(find.textContaining('score'), findsNothing);

    router.go('/profile/pet/preferences');
    await tester.pumpAndSettle();

    expect(find.text('它喜欢'), findsOneWidget);
    expect(find.text('被摸脸颊'), findsOneWidget);
    expect(find.text('和你一起玩'), findsOneWidget);
    expect(find.text('安静地陪伴'), findsOneWidget);
    expect(find.textContaining('TOUCH'), findsNothing);
    expect(find.textContaining('PLAY'), findsNothing);
    expect(find.textContaining('score'), findsNothing);
    expect(find.textContaining('82'), findsNothing);
  });

  testWidgets('profile preference page has an honest empty state', (
    tester,
  ) async {
    final gateway = FakePetGateway();
    gateway.profileOverviewValue = ProfileOverviewView(
      pet: gateway.profileOverviewValue.pet,
      growth: gateway.profileOverviewValue.growth,
      milestones: const [],
    );
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    final router = GoRouter.of(tester.element(find.byType(Scaffold).first));
    router.go('/profile/pet/preferences');
    await tester.pumpAndSettle();

    expect(find.text('相处久一点，你会慢慢发现它喜欢什么。'), findsOneWidget);
    expect(find.text('它喜欢'), findsNothing);
  });

  testWidgets('future dislike facts use a separate natural section', (
    tester,
  ) async {
    final gateway = FakePetGateway();
    gateway.profileOverviewValue = ProfileOverviewView(
      pet: gateway.profileOverviewValue.pet,
      growth: gateway.profileOverviewValue.growth,
      milestones: const [],
      preferences: const [PetPreferenceView(level: 'DISLIKE', text: '过于急促的触碰')],
    );
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    final router = GoRouter.of(tester.element(find.byType(Scaffold).first));
    router.go('/profile/pet/preferences');
    await tester.pumpAndSettle();

    expect(find.text('它不太喜欢'), findsOneWidget);
    expect(find.text('过于急促的触碰'), findsOneWidget);
    expect(find.text('DISLIKE'), findsNothing);
  });
}
