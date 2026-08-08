import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/core/widgets/common_widgets.dart';

void main() {
  testWidgets('loading and retry states remain inside SafeArea', (
    tester,
  ) async {
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: SafeArea(
            child: ErrorView(message: '网络不可用', onRetry: () {}),
          ),
        ),
      ),
    );
    expect(find.byType(SafeArea), findsOneWidget);
    expect(find.text('再试一次'), findsOneWidget);

    await tester.pumpWidget(
      const MaterialApp(
        home: Scaffold(body: SafeArea(child: LoadingView())),
      ),
    );
    expect(find.text('正在点亮湖边小屋…'), findsOneWidget);
  });
}
