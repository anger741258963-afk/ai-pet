import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/app.dart';
import 'package:virtual_ai_pet/models/api_models.dart';
import 'package:virtual_ai_pet/models/pet_type.dart';

import '../support/fake_pet_gateway.dart';
import '../support/test_harness.dart';

void main() {
  testWidgets('profile keeps only the cleaned product menu', (tester) async {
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
    expect(find.text('它正在记住你的习惯，也慢慢形成自己的生活节奏。'), findsOneWidget);
    expect(find.text('湖边旅人'), findsNothing);
    expect(find.text('会员中心'), findsNothing);
    expect(find.text('宠物商店'), findsNothing);
    expect(find.text('语音聊天预览'), findsNothing);
    expect(find.text('历史记录'), findsNothing);
    expect(find.textContaining('免费版'), findsNothing);
    expect(find.text('我们的时光'), findsOneWidget);
    expect(find.text('它记得的事'), findsOneWidget);
    expect(find.text('资料与设置'), findsOneWidget);
    expect(find.text('宠物资料'), findsOneWidget);
    expect(find.text('成长记录'), findsNothing);
    expect(find.text('共同回忆'), findsNothing);
    expect(find.text('宠物记忆'), findsNothing);
    expect(find.text('我的收藏'), findsNothing);
    expect(find.text('消息与通知'), findsNothing);
    await tester.scrollUntilVisible(
      find.text('账号与安全'),
      180,
      scrollable: find.descendant(
        of: find.byKey(const Key('profile-page')),
        matching: find.byType(Scrollable),
      ),
    );
    expect(find.text('数据与隐私'), findsNothing);
    expect(find.text('账号与安全'), findsOneWidget);
    expect(find.text('关于 Virtual AI Pet'), findsOneWidget);
    expect(find.textContaining('USR_001'), findsNothing);

    final relationshipTop = tester
        .getTopLeft(find.byKey(const Key('profile-relationship-overview')))
        .dy;
    final settingsTop = tester.getTopLeft(find.text('资料与设置')).dy;
    expect(relationshipTop, lessThan(settingsTop));
  });

  testWidgets('editing pet name updates profile and home', (tester) async {
    final gateway = FakePetGateway();
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();

    await tester.tap(find.text('我的'));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.byKey(const Key('edit-pet-entry')),
      160,
      scrollable: find.descendant(
        of: find.byKey(const Key('profile-page')),
        matching: find.byType(Scrollable),
      ),
    );
    await tester.tap(find.byKey(const Key('edit-pet-entry')));
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('secondary-back-button')), findsOneWidget);
    expect(find.byType(NavigationBar), findsNothing);

    await tester.enterText(find.byKey(const Key('edit-pet-name')), '豆包');
    await tester.tap(find.text('保存'));
    await tester.pumpAndSettle();
    await tester.fling(
      find.descendant(
        of: find.byKey(const Key('profile-page')),
        matching: find.byType(Scrollable),
      ),
      const Offset(0, 800),
      1200,
    );
    await tester.pumpAndSettle();
    expect(find.text('我和豆包'), findsOneWidget);

    await tester.tap(find.text('首页'));
    await tester.pumpAndSettle();
    expect(find.text('豆包发现了一件事'), findsOneWidget);

    await tester.tap(find.text('聊天'));
    await tester.pumpAndSettle();
    expect(find.text('豆包'), findsOneWidget);
  });

  testWidgets('small profile screen can scroll above bottom navigation', (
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
      find.text('退出登录'),
      250,
      scrollable: find.descendant(
        of: find.byKey(const Key('profile-page')),
        matching: find.byType(Scrollable),
      ),
    );
    await tester.pumpAndSettle();

    final logoutBottom = tester.getBottomRight(find.text('退出登录')).dy;
    final navigationTop = tester.getTopLeft(find.byType(NavigationBar)).dy;
    expect(logoutBottom, lessThan(navigationTop));
    expect(tester.takeException(), isNull);
  });
}
