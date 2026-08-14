import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/app.dart';
import 'package:virtual_ai_pet/core/api/api_failure.dart';
import 'package:virtual_ai_pet/core/widgets/app_components.dart';
import 'package:virtual_ai_pet/models/api_models.dart';
import 'package:virtual_ai_pet/models/pet_type.dart';

import '../support/fake_pet_gateway.dart';
import '../support/test_harness.dart';

void main() {
  testWidgets(
    'blocked chat renders a separate safety panel and supports review feedback',
    (tester) async {
      final gateway = FakePetGateway()
        ..replyOverride = const ReplyView(
          reply: '',
          remainingReplies: 30,
          memoryCreated: false,
          safetyDecision: 'BLOCK',
          safetyMessage: '这段内容无法发送。',
          safetyReasonCode: 'OTHER_UNSAFE',
          safetyFeedbackToken: 'widget-token',
        );
      final services = await authenticatedServices(gateway);
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pumpAndSettle();
      await tester.tap(find.text('聊天'));
      await tester.pumpAndSettle();

      await tester.enterText(find.byKey(const Key('chat-input')), '不安全测试内容');
      await tester.pump();
      await tester.tap(find.byKey(const Key('chat-send-button')));
      await tester.pumpAndSettle();

      expect(gateway.replyCommands, hasLength(1));
      expect(services.chat.safetyNotice, isNotNull);
      expect(find.byKey(const Key('chat-safety-notice')), findsOneWidget);
      expect(find.text('这段内容无法发送。'), findsOneWidget);
      expect(find.text('不安全测试内容'), findsOneWidget);
      await tester.tap(find.text('判断有误'));
      await tester.pumpAndSettle();
      expect(gateway.safetyFeedbackTokens, ['widget-token']);
      expect(find.text('已提交复核'), findsOneWidget);
      expect(find.text('已经记录，谢谢你的反馈。'), findsOneWidget);
      await tester.tap(find.byKey(const Key('chat-safety-dismiss')));
      await tester.pumpAndSettle();
      expect(find.byKey(const Key('chat-safety-notice')), findsNothing);
    },
  );

  testWidgets(
    'failed safety feedback stays in safety panel without chat error',
    (tester) async {
      final gateway = FakePetGateway()
        ..safetyFeedbackFailure = StateError('feedback offline')
        ..replyOverride = const ReplyView(
          reply: '',
          remainingReplies: 30,
          memoryCreated: false,
          safetyDecision: 'BLOCK',
          safetyMessage: '这段内容无法发送。',
          safetyAuditId: 'SAF_WIDGET_FAILURE',
          requestId: 'REQ_WIDGET_FAILURE',
        );
      final services = await authenticatedServices(gateway);
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pumpAndSettle();
      await tester.tap(find.text('聊天'));
      await tester.pumpAndSettle();

      await tester.enterText(find.byKey(const Key('chat-input')), '拦截测试');
      await tester.pump();
      await tester.tap(find.byKey(const Key('chat-send-button')));
      await tester.pumpAndSettle();
      await tester.tap(find.text('判断有误'));
      await tester.pumpAndSettle();

      expect(find.text('反馈暂时没有提交成功，请稍后再试。'), findsOneWidget);
      expect(services.chat.error, isNull);
      expect(services.chat.safetyNotice, isNotNull);
      expect(gateway.dailyUsed, 0);
    },
  );

  testWidgets(
    'composer counts Unicode code points and disables over limit send',
    (tester) async {
      final services = await authenticatedServices(FakePetGateway());
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pumpAndSettle();
      await tester.tap(find.text('聊天'));
      await tester.pumpAndSettle();

      await tester.enterText(
        find.byKey(const Key('chat-input')),
        List.filled(101, '😀').join(),
      );
      await tester.pump();

      expect(find.text('已超出 1 字'), findsOneWidget);
      final button = tester.widget<IconButton>(
        find.byKey(const Key('chat-send-button')),
      );
      expect(button.onPressed, isNull);
    },
  );

  testWidgets('chat history places user and pet messages on separate bubbles', (
    tester,
  ) async {
    final services = await authenticatedServices(FakePetGateway());
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();

    await tester.tap(find.text('聊天'));
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('chat-history-list')), findsOneWidget);
    expect(find.text('发送中'), findsNothing);
    await tester.drag(
      find.byKey(const Key('chat-history-list')),
      const Offset(0, 500),
    );
    await tester.pumpAndSettle();
    expect(find.text('今天过得很好。'), findsOneWidget);
    expect(find.text('那我们晚一点一起看看湖边吧。'), findsOneWidget);
    await tester.drag(
      find.byKey(const Key('chat-history-list')),
      const Offset(0, -500),
    );
    await tester.pumpAndSettle();
    expect(find.text('它想告诉你'), findsOneWidget);
  });

  testWidgets('re-entering chat refreshes the latest server message', (
    tester,
  ) async {
    final gateway = FakePetGateway();
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();

    await tester.tap(find.text('聊天'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('首页'));
    await tester.pumpAndSettle();

    gateway.serverMessages.add(
      ChatMessageView(
        messageId: 99,
        role: ChatRole.pet,
        content: '这是重新进入聊天页后同步到的最新消息。',
        messageType: 'PROACTIVE',
        createdAt: DateTime(2026, 7, 19, 18),
      ),
    );

    await tester.tap(find.text('聊天'));
    await tester.pumpAndSettle();

    expect(find.text('这是重新进入聊天页后同步到的最新消息。'), findsOneWidget);
  });

  testWidgets('only structured story messages use EventCard semantics', (
    tester,
  ) async {
    final gateway = FakePetGateway();
    gateway.serverMessages
      ..clear()
      ..addAll([
        ChatMessageView(
          messageId: 201,
          role: ChatRole.pet,
          content: '我好像开始喜欢你摸摸我的头顶啦。',
          messageType: 'PET_PREFERENCE',
          insightType: 'PET_PREFERENCE',
          createdAt: DateTime(2026, 8, 11, 10),
        ),
        ChatMessageView(
          messageId: 202,
          role: ChatRole.pet,
          content: '你最近常常摸摸我的头顶，我已经慢慢习惯啦。',
          messageType: 'INTERACTION_HABIT',
          insightType: 'INTERACTION_HABIT',
          createdAt: DateTime(2026, 8, 11, 10, 1),
        ),
        ChatMessageView(
          messageId: 203,
          role: ChatRole.pet,
          content: '我们好像比刚认识的时候更熟悉彼此了。',
          messageType: 'RELATIONSHIP_CHANGE',
          insightType: 'RELATIONSHIP_CHANGE',
          createdAt: DateTime(2026, 8, 11, 10, 2),
        ),
        ChatMessageView(
          messageId: 204,
          role: ChatRole.pet,
          content: '树林里的经历已经有结果了。',
          messageType: 'STORY_EVENT',
          insightType: 'STORY_EVENT',
          navigationTarget: const ProactiveNavigationTargetView(
            type: ProactiveNavigationType.historicalEvent,
            eventRecordId: 11,
          ),
          createdAt: DateTime(2026, 8, 11, 10, 3),
        ),
      ]);
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.tap(find.text('聊天'));
    await tester.pumpAndSettle();

    expect(find.byType(EventCard), findsOneWidget);
    expect(find.text('已完成'), findsOneWidget);
    expect(find.text('它形成了新的喜好'), findsOneWidget);
    expect(find.text('你们形成了新的互动习惯'), findsOneWidget);
    expect(find.text('你们之间有了点变化'), findsOneWidget);
    expect(
      find.byWidgetPredicate(
        (widget) =>
            widget is MessageBubble &&
            widget.content == '你最近常常摸摸我的头顶，我已经慢慢习惯啦。',
      ),
      findsOneWidget,
    );
    expect(tester.takeException(), isNull);
  });

  testWidgets('preference insight metadata opens existing preferences', (
    tester,
  ) async {
    final gateway = FakePetGateway();
    gateway.serverMessages
      ..clear()
      ..add(
        ChatMessageView(
          messageId: 205,
          role: ChatRole.pet,
          content: '我好像开始喜欢你摸摸我的头顶啦。',
          messageType: 'PET_PREFERENCE',
          insightType: 'PET_PREFERENCE',
          navigationTarget: const ProactiveNavigationTargetView(
            type: ProactiveNavigationType.petPreferences,
          ),
          createdAt: DateTime(2026, 8, 11, 10),
        ),
      );
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.tap(find.text('聊天'));
    await tester.pumpAndSettle();

    await tester.tap(find.text('它形成了新的喜好'));
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('pet-preferences-page')), findsOneWidget);
  });

  testWidgets(
    'chat composer uses send action and submits one committed message',
    (tester) async {
      final gateway = FakePetGateway();
      final services = await authenticatedServices(gateway);
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pumpAndSettle();
      await tester.tap(find.text('聊天'));
      await tester.pumpAndSettle();

      final input = find.byKey(const Key('chat-input'));
      expect(
        tester.widget<TextField>(input).textInputAction,
        TextInputAction.send,
      );
      await tester.enterText(input, '通过发送 action 发送');
      await tester.pump();
      tester.widget<TextField>(input).onSubmitted!('通过发送 action 发送');
      await tester.pumpAndSettle();

      expect(gateway.replyCommands, hasLength(1));
      expect(gateway.replyCommands.single.content, '通过发送 action 发送');
      expect(tester.widget<TextField>(input).controller!.text, isEmpty);
    },
  );

  testWidgets('chat composer does not submit empty or composing text', (
    tester,
  ) async {
    final gateway = FakePetGateway();
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.tap(find.text('聊天'));
    await tester.pumpAndSettle();

    final input = find.byKey(const Key('chat-input'));
    tester.widget<TextField>(input).onSubmitted!('');
    expect(gateway.replyCommands, isEmpty);

    final controller = tester.widget<TextField>(input).controller!;
    controller.value = const TextEditingValue(
      text: '正在确认中文候选词',
      composing: TextRange(start: 0, end: 8),
    );
    await tester.pump();
    tester.widget<TextField>(input).onSubmitted!('正在确认中文候选词');
    await tester.pumpAndSettle();

    expect(gateway.replyCommands, isEmpty);
    expect(controller.text, '正在确认中文候选词');
  });

  testWidgets(
    'gender proposal shows confirm card and sends a confirm command',
    (tester) async {
      final gateway = FakePetGateway()
        ..replyOverride = const ReplyView(
          reply: '好呀，那以后我就是弟弟啦。要这样记下来吗？',
          remainingReplies: 30,
          memoryCreated: false,
          suggestedAction: 'PROFILE_GENDER_CONFIRM:MALE',
        );
      final services = await authenticatedServices(gateway);
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pumpAndSettle();
      await tester.tap(find.text('聊天'));
      await tester.pumpAndSettle();

      services.chat.pendingGenderCandidate = 'MALE';
      services.chat.notifyListeners();
      await tester.pump();

      expect(find.byKey(const Key('chat-gender-candidate')), findsOneWidget);
      await tester.tap(find.byKey(const Key('chat-gender-confirm')));
      await tester.pumpAndSettle();
      expect(gateway.replyCommands.last.content, '确认设置为弟弟');
      expect(gateway.replyCommands.last.source, 'PROFILE_GENDER_CONFIRM');
    },
  );

  testWidgets('role alone controls user, pet and system message placement', (
    tester,
  ) async {
    final gateway = FakePetGateway();
    gateway.serverMessages
      ..clear()
      ..addAll([
        ChatMessageView(
          messageId: 101,
          role: ChatRole.user,
          content: '你喜欢做什么？',
          messageType: 'NORMAL',
          createdAt: DateTime(2026, 7, 18, 10),
        ),
        ChatMessageView(
          messageId: 102,
          role: ChatRole.pet,
          content: '我喜欢陪你聊真实发生的事。',
          messageType: 'NORMAL',
          createdAt: DateTime(2026, 7, 18, 10, 1),
        ),
        ChatMessageView(
          messageId: 103,
          role: ChatRole.system,
          content: '历史角色无法识别时安全展示',
          messageType: 'NORMAL',
          createdAt: DateTime(2026, 7, 18, 10, 2),
        ),
      ]);
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.tap(find.text('聊天'));
    await tester.pumpAndSettle();

    final userBubble = find.byWidgetPredicate(
      (widget) => widget is MessageBubble && widget.content == '你喜欢做什么？',
    );
    final petBubble = find.byWidgetPredicate(
      (widget) => widget is MessageBubble && widget.content == '我喜欢陪你聊真实发生的事。',
    );
    expect(tester.widget<MessageBubble>(userBubble).isUser, isTrue);
    expect(tester.widget<MessageBubble>(petBubble).isUser, isFalse);
    final userMessage = find.descendant(
      of: userBubble,
      matching: find.text('你喜欢做什么？'),
    );
    final petMessage = find.descendant(
      of: petBubble,
      matching: find.text('我喜欢陪你聊真实发生的事。'),
    );
    final userX = tester.getCenter(userMessage).dx;
    final petX = tester.getCenter(petMessage).dx;
    final systemX = tester.getCenter(find.text('历史角色无法识别时安全展示')).dx;
    final screenCenter =
        tester.view.physicalSize.width / tester.view.devicePixelRatio / 2;

    expect(userX, greaterThan(petX));
    expect(systemX, closeTo(screenCenter, 30));
    expect(find.byKey(const ValueKey('system-id:103')), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  testWidgets(
    'event quick questions refresh and send their own complete text',
    (tester) async {
      final gateway = FakePetGateway();
      final services = await authenticatedServices(gateway);
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pumpAndSettle();
      await tester.tap(find.text('聊天'));
      await tester.pumpAndSettle();

      for (final question in const ['为什么想去树林附近？', '你准备什么时候出发？']) {
        await tester.ensureVisible(find.text(question));
        await tester.tap(find.text(question));
        await tester.pumpAndSettle();
      }

      expect(
        gateway.replyCommands.map((item) => item.content),
        containsAllInOrder(['为什么想去树林附近？', '你准备什么时候出发？']),
      );
      expect(
        gateway.replyCommands.map((item) => item.clientRequestId).toSet(),
        hasLength(2),
      );
      expect(gateway.replyCommands.map((item) => item.source).toSet(), {
        'EVENT_QUICK_QUESTION',
      });
      expect(gateway.replyCommands.map((item) => item.eventRecordId).toSet(), {
        11,
      });
    },
  );

  testWidgets('quick question rail never exposes more than two prompts', (
    tester,
  ) async {
    final services = await authenticatedServices(FakePetGateway());
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.tap(find.text('聊天'));
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('chat-quick-questions')), findsOneWidget);
    expect(find.byType(QuickQuestionChip), findsNWidgets(2));
  });

  testWidgets('normal quota stays hidden and low quota becomes visible', (
    tester,
  ) async {
    final normal = FakePetGateway()..dailyUsed = 4;
    var services = await authenticatedServices(normal);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.tap(find.text('聊天'));
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('chat-daily-remaining')), findsNothing);
    services.dispose();

    final low = FakePetGateway()..dailyUsed = 25;
    services = await authenticatedServices(low);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.tap(find.text('聊天'));
    await tester.pumpAndSettle();
    expect(find.text('今天还能聊 5 次'), findsOneWidget);
    services.dispose();
  });

  testWidgets('zero quota explains that chatting returns tomorrow', (
    tester,
  ) async {
    final gateway = FakePetGateway()..dailyUsed = 30;
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.tap(find.text('聊天'));
    await tester.pumpAndSettle();

    expect(find.text('今天聊完啦 · 明天恢复'), findsOneWidget);
  });

  testWidgets('header uses compact fact state and lightweight event marker', (
    tester,
  ) async {
    final services = await authenticatedServices(FakePetGateway());
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.tap(find.text('聊天'));
    await tester.pumpAndSettle();

    expect(find.text('湖边小屋 · 正在休息'), findsOneWidget);
    expect(find.text('● 有件事等你回应'), findsOneWidget);
    expect(find.textContaining('考虑要不要外出'), findsNothing);
  });

  testWidgets('completed event header shows a result, never pending advice', (
    tester,
  ) async {
    final gateway = FakePetGateway()
      ..currentState = const PetStateView(
        petNo: 'PET_001',
        location: 'LAKE_HOUSE',
        action: 'SIT',
        status: 'HOME_IDLE',
        energy: 76,
        mood: 72,
        proactiveMessage: ProactiveMessageView(
          messageId: 31,
          type: 'EVENT_RETURN',
          content: '我从树林回来了，想把结果告诉你。',
          navigationTarget: ProactiveNavigationTargetView(
            type: ProactiveNavigationType.historicalEvent,
            eventRecordId: 11,
          ),
        ),
      );
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.tap(find.text('聊天'));
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('chat-pending-event')), findsNothing);
    expect(find.text('● 有件事等你回应'), findsNothing);
    expect(find.byKey(const Key('chat-completed-event')), findsOneWidget);
    expect(find.text('● 有件事想告诉你'), findsOneWidget);
    expect(find.text('你准备什么时候出发？'), findsNothing);
  });

  testWidgets(
    'event presentation updates from waiting to completed without restart',
    (tester) async {
      final gateway = FakePetGateway();
      final services = await authenticatedServices(gateway);
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pumpAndSettle();
      await tester.tap(find.text('聊天'));
      await tester.pumpAndSettle();
      expect(find.byKey(const Key('chat-pending-event')), findsOneWidget);

      gateway.currentState = const PetStateView(
        petNo: 'PET_001',
        location: 'LAKE_HOUSE',
        action: 'SIT',
        status: 'HOME_IDLE',
        energy: 76,
        mood: 72,
        proactiveMessage: ProactiveMessageView(
          type: 'EVENT_RETURN',
          content: '事件已经完成。',
          navigationTarget: ProactiveNavigationTargetView(
            type: ProactiveNavigationType.historicalEvent,
            eventRecordId: 11,
          ),
        ),
      );
      await services.home.refresh('PET_001');
      await tester.pumpAndSettle();

      expect(find.byKey(const Key('chat-pending-event')), findsNothing);
      expect(find.byKey(const Key('chat-completed-event')), findsOneWidget);
    },
  );

  testWidgets('consecutive pet messages share a group and one avatar', (
    tester,
  ) async {
    final gateway = FakePetGateway();
    gateway.serverMessages
      ..clear()
      ..addAll([
        ChatMessageView(
          messageId: 1,
          role: ChatRole.pet,
          content: '第一句',
          messageType: 'NORMAL',
          createdAt: DateTime(2026, 7, 18, 10),
        ),
        ChatMessageView(
          messageId: 2,
          role: ChatRole.pet,
          content: '第二句',
          messageType: 'NORMAL',
          createdAt: DateTime(2026, 7, 18, 10, 2),
        ),
      ]);
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.tap(find.text('聊天'));
    await tester.pumpAndSettle();

    final bubbles = tester
        .widgetList<MessageBubble>(find.byType(MessageBubble))
        .where((bubble) => !bubble.isUser)
        .toList();
    expect(bubbles, hasLength(2));
    expect(bubbles.first.showAvatar, isTrue);
    expect(bubbles.first.endsGroup, isFalse);
    expect(bubbles.last.showAvatar, isFalse);
    expect(bubbles.last.startsGroup, isFalse);
  });

  testWidgets('short history sits next to contextual questions', (
    tester,
  ) async {
    final gateway = FakePetGateway();
    gateway.serverMessages
      ..clear()
      ..add(
        ChatMessageView(
          messageId: 1,
          role: ChatRole.pet,
          content: '我在这里。',
          messageType: 'NORMAL',
          createdAt: DateTime(2026, 7, 18, 10),
        ),
      );
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.tap(find.text('聊天'));
    await tester.pumpAndSettle();

    final messageBottom = tester.getBottomLeft(find.text('我在这里。')).dy;
    final questionsTop = tester
        .getTopLeft(find.byKey(const Key('chat-quick-questions')))
        .dy;
    expect(questionsTop - messageBottom, lessThan(80));
  });

  testWidgets('long history scrolls and initially shows the latest message', (
    tester,
  ) async {
    final gateway = FakePetGateway();
    gateway.serverMessages
      ..clear()
      ..addAll(
        List.generate(
          20,
          (index) => ChatMessageView(
            messageId: index + 1,
            role: index.isEven ? ChatRole.user : ChatRole.pet,
            content: '长历史 ${index + 1}',
            messageType: 'NORMAL',
            createdAt: DateTime(2026, 7, 18, 9).add(Duration(minutes: index)),
          ),
        ),
      );
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.tap(find.text('聊天'));
    await tester.pumpAndSettle();

    expect(find.text('长历史 20'), findsOneWidget);
    final scrollable = tester.state<ScrollableState>(
      find.descendant(
        of: find.byKey(const Key('chat-history-list')),
        matching: find.byType(Scrollable),
      ),
    );
    expect(scrollable.position.maxScrollExtent, greaterThan(0));
    expect(
      scrollable.position.pixels,
      closeTo(scrollable.position.maxScrollExtent, 1),
    );
  });

  testWidgets('keyboard hides contextual questions and input uses pet name', (
    tester,
  ) async {
    addTearDown(tester.view.resetViewInsets);
    final services = await authenticatedServices(FakePetGateway());
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.tap(find.text('聊天'));
    await tester.pumpAndSettle();

    final field = tester.widget<TextField>(find.byKey(const Key('chat-input')));
    expect(field.decoration?.hintText, '和栗子说点什么……');
    expect(field.maxLines, 4);
    expect(
      tester
          .widget<IconButton>(find.byKey(const Key('chat-send-button')))
          .onPressed,
      isNull,
    );

    await tester.tap(find.byKey(const Key('chat-input')));
    tester.view.viewInsets = const FakeViewPadding(bottom: 300);
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('chat-quick-questions')), findsNothing);
    await tester.enterText(find.byKey(const Key('chat-input')), '想和你聊聊');
    await tester.pump();
    expect(
      tester
          .widget<IconButton>(find.byKey(const Key('chat-send-button')))
          .onPressed,
      isNotNull,
    );
  });

  testWidgets('sending shows local message and pet thinking state', (
    tester,
  ) async {
    final gateway = FakePetGateway()..replyGate = Completer<void>();
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.tap(find.text('聊天'));
    await tester.pumpAndSettle();

    await tester.enterText(find.byKey(const Key('chat-input')), '陪我一会儿');
    await tester.pump();
    await tester.tap(find.byKey(const Key('chat-send-button')));
    await tester.pump();

    expect(find.text('陪我一会儿'), findsOneWidget);
    expect(find.byType(CircularProgressIndicator), findsWidgets);
    expect(find.text('发送中'), findsNothing);
    expect(find.byKey(const Key('chat-thinking')), findsOneWidget);
    expect(find.text('栗子正在想……'), findsOneWidget);

    gateway.replyGate!.complete();
    await tester.pumpAndSettle();
  });

  testWidgets('new pet reply streams once and can be revealed immediately', (
    tester,
  ) async {
    final gateway = FakePetGateway();
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.tap(find.text('聊天'));
    await tester.pumpAndSettle();

    await tester.enterText(find.byKey(const Key('chat-input')), '讲长一点');
    await tester.pump();
    await tester.tap(find.byKey(const Key('chat-send-button')));
    await tester.pump();
    await tester.pump();
    expect(services.petVisual.talking, isTrue);
    expect(find.text('显示完整回复'), findsOneWidget);

    await tester.ensureVisible(find.text('显示完整回复'));
    await tester.pump();
    await tester.tap(find.text('显示完整回复'));
    await tester.pump();
    expect(find.text('我听见了“讲长一点”，也想听你多说一点。'), findsOneWidget);
    expect(find.text('显示完整回复'), findsNothing);
    expect(services.petVisual.talking, isFalse);
  });

  testWidgets('historical replies never replay typewriter animation', (
    tester,
  ) async {
    final services = await authenticatedServices(FakePetGateway());
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.tap(find.text('聊天'));
    await tester.pump();

    expect(find.text('显示完整回复'), findsNothing);
    expect(find.text('正在说…'), findsNothing);
  });

  testWidgets('failed message stays in place and retry does not duplicate it', (
    tester,
  ) async {
    final gateway = FakePetGateway()..replyFailure = StateError('offline');
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.tap(find.text('聊天'));
    await tester.pumpAndSettle();

    await tester.enterText(find.byKey(const Key('chat-input')), '别忘了我');
    await tester.pump();
    await tester.tap(find.byKey(const Key('chat-send-button')));
    await tester.pumpAndSettle();
    final retry = find.byKey(const Key('chat-message-retry'));
    expect(retry, findsOneWidget);
    expect(find.text('发送失败 · 重试'), findsNothing);
    expect(find.text('这句话暂时没送到'), findsNothing);
    expect(find.byType(SnackBar), findsNothing);

    final stateCallsBeforeRetry = gateway.stateCalls;
    final policyCallsBeforeRetry = gateway.chatPolicyCalls;
    gateway.currentState = const PetStateView(
      petNo: 'PET_001',
      location: 'LAKE_HOUSE',
      action: 'SIT',
      status: 'HOME_IDLE',
      energy: 76,
      mood: 72,
    );
    gateway.replyFailure = null;
    await tester.tap(retry);
    await tester.pumpAndSettle();
    expect(find.text('别忘了我'), findsOneWidget);
    expect(
      gateway.replyCommands.where((command) => command.content == '别忘了我'),
      hasLength(2),
    );
    expect(
      gateway.replyCommands.map((command) => command.clientRequestId).toSet(),
      hasLength(1),
    );
    expect(gateway.stateCalls, stateCallsBeforeRetry);
    expect(gateway.chatPolicyCalls, policyCallsBeforeRetry);
    expect(find.text('湖边小屋 · 正在休息'), findsOneWidget);
  });

  testWidgets('non-retryable content failure returns text for editing', (
    tester,
  ) async {
    final gateway = FakePetGateway()
      ..replyFailure = const ApiFailure(
        '消息过长',
        statusCode: 400,
        code: 'CHAT_MESSAGE_TOO_LONG',
        retryable: false,
      );
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.tap(find.text('聊天'));
    await tester.pumpAndSettle();

    await tester.enterText(find.byKey(const Key('chat-input')), '需要缩短的话');
    await tester.pump();
    await tester.tap(find.byKey(const Key('chat-send-button')));
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('chat-message-retry')), findsNothing);
    expect(find.text('这句话有点长，缩短一些再发送吧。'), findsOneWidget);
    expect(
      tester
          .widget<TextField>(find.byKey(const Key('chat-input')))
          .controller
          ?.text,
      '需要缩短的话',
    );
  });

  testWidgets('message time is hidden until the bubble is tapped', (
    tester,
  ) async {
    final services = await authenticatedServices(FakePetGateway());
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.tap(find.text('聊天'));
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('chat-message-time')), findsNothing);
    await tester.tap(find.text('今天过得很好。'));
    await tester.pump();
    expect(find.byKey(const Key('chat-message-time')), findsOneWidget);
  });

  testWidgets(
    'message group times are sparse, centered, and use 24 hour time',
    (tester) async {
      final gateway = FakePetGateway();
      gateway.serverMessages
        ..clear()
        ..addAll([
          ChatMessageView(
            messageId: 1,
            role: ChatRole.user,
            content: '第一条',
            messageType: 'NORMAL',
            createdAt: DateTime(2026, 7, 18, 9, 6),
          ),
          ChatMessageView(
            messageId: 2,
            role: ChatRole.pet,
            content: '马上回复',
            messageType: 'NORMAL',
            createdAt: DateTime(2026, 7, 18, 9, 7),
          ),
          ChatMessageView(
            messageId: 3,
            role: ChatRole.user,
            content: '隔了一会儿',
            messageType: 'NORMAL',
            createdAt: DateTime(2026, 7, 18, 9, 13),
          ),
        ]);
      final services = await authenticatedServices(gateway);
      await tester.pumpWidget(VirtualPetApp(services: services));
      await tester.pumpAndSettle();
      await tester.tap(find.text('聊天'));
      await tester.pumpAndSettle();

      expect(find.text('09:06'), findsOneWidget);
      expect(find.text('09:07'), findsNothing);
      expect(find.text('09:13'), findsOneWidget);
      final firstLabel = find.byKey(const ValueKey('group-time-id:1'));
      final screenCenter =
          tester.view.physicalSize.width / tester.view.devicePixelRatio / 2;
      expect(tester.getCenter(firstLabel).dx, closeTo(screenCenter, 1));
      expect(find.textContaining('AM'), findsNothing);
      expect(find.textContaining('PM'), findsNothing);
    },
  );

  testWidgets('long pet name and small iPhone layout do not overflow', (
    tester,
  ) async {
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = const Size(360, 800);
    final gateway = FakePetGateway()
      ..currentPet = const PetView(
        petNo: 'PET_001',
        petType: PetType.dog,
        name: '一只名字非常非常长的机器人宠物伙伴',
        growthStage: 'CHILD',
        chapterId: 'CHAPTER_01',
        chapterCycle: 1,
      );
    final services = await authenticatedServices(gateway);
    await tester.pumpWidget(VirtualPetApp(services: services));
    await tester.pumpAndSettle();
    await tester.tap(find.text('聊天'));
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('chat-pet-name')), findsOneWidget);
    expect(tester.takeException(), isNull);
  });
}
