import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/core/theme/app_theme.dart';
import 'package:virtual_ai_pet/core/widgets/app_components.dart';
import 'package:virtual_ai_pet/models/api_models.dart';

void main() {
  testWidgets('USER sending displays sending state', (tester) async {
    await _pumpBubble(
      tester,
      role: ChatRole.user,
      state: MessageDeliveryState.sending,
    );

    expect(find.byType(CircularProgressIndicator), findsOneWidget);
    expect(find.bySemanticsLabel('消息发送中'), findsOneWidget);
    expect(find.text('发送中'), findsNothing);
    expect(find.textContaining('已发送'), findsNothing);
  });

  testWidgets('USER failed displays retry and invokes it', (tester) async {
    var retries = 0;
    await _pumpBubble(
      tester,
      role: ChatRole.user,
      state: MessageDeliveryState.failed,
      onRetry: () => retries++,
    );

    final retry = find.byKey(const Key('chat-message-retry'));
    expect(retry, findsOneWidget);
    expect(find.bySemanticsLabel('消息发送失败，点击重试'), findsWidgets);
    expect(tester.getSize(retry), const Size.square(44));
    expect(
      tester.getCenter(retry).dx,
      lessThan(tester.getCenter(find.text('测试消息')).dx),
    );
    await tester.tap(retry);
    expect(retries, 1);
  });

  testWidgets('USER sent does not permanently display sent text', (
    tester,
  ) async {
    await _pumpBubble(
      tester,
      role: ChatRole.user,
      state: MessageDeliveryState.sent,
    );

    expect(find.textContaining('已发送'), findsNothing);
  });

  testWidgets('PET never displays user delivery state', (tester) async {
    await _pumpBubble(
      tester,
      role: ChatRole.pet,
      state: MessageDeliveryState.sent,
    );

    expect(find.textContaining('已发送'), findsNothing);
    expect(find.textContaining('发送中'), findsNothing);
    expect(find.byKey(const Key('chat-message-retry')), findsNothing);
  });

  testWidgets('PET failed state never displays user retry control', (
    tester,
  ) async {
    await _pumpBubble(
      tester,
      role: ChatRole.pet,
      state: MessageDeliveryState.failed,
    );

    expect(find.byKey(const Key('chat-message-retry')), findsNothing);
    expect(find.byIcon(Icons.error_outline_rounded), findsNothing);
  });

  testWidgets('legacy ASSISTANT role parses as PET without sent text', (
    tester,
  ) async {
    final role = ChatMessageView.fromJson({
      'role': 'ASSISTANT',
      'content': '我在这里。',
      'messageType': 'NORMAL',
      'createdAt': '2026-07-18T18:53:00+08:00',
    }).role;
    await _pumpBubble(tester, role: role, state: MessageDeliveryState.sent);

    expect(role, ChatRole.pet);
    expect(find.textContaining('已发送'), findsNothing);
  });

  testWidgets('SYSTEM never displays delivery state', (tester) async {
    await _pumpBubble(
      tester,
      role: ChatRole.system,
      state: MessageDeliveryState.sent,
    );

    expect(find.textContaining('已发送'), findsNothing);
    expect(find.textContaining('发送中'), findsNothing);
  });
}

Future<void> _pumpBubble(
  WidgetTester tester, {
  required ChatRole role,
  required MessageDeliveryState state,
  VoidCallback? onRetry,
}) => tester.pumpWidget(
  MaterialApp(
    theme: buildAppTheme(),
    home: Scaffold(
      body: MessageBubble(
        content: '测试消息',
        role: role,
        state: state,
        onRetry: onRetry,
      ),
    ),
  ),
);
