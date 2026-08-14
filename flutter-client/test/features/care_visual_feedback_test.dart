import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/features/home/home_page.dart';
import 'package:virtual_ai_pet/models/api_models.dart';

CareActionView _result({
  required String action,
  required String reaction,
  required String stage,
}) => CareActionView(
  actionType: action,
  resultCode: reaction == 'SATURATED' ? 'SATURATED' : 'NEED_MATCHED',
  reactionCode: reaction,
  repeatStage: stage,
  responseText: '服务端自然反馈',
  needBefore: 'WANTS_COMPANY',
  needAfter: 'NONE',
  emotionAfter: 'CALM',
  effective:
      reaction == 'ENJOYED' ||
      reaction == 'SATISFIED' ||
      reaction == 'PLAYFUL' ||
      reaction == 'RELAXED',
  cooldownUntil: null,
);

Future<void> _pumpFeedback(
  WidgetTester tester,
  CareVisualFeedback feedback,
) async {
  await tester.pumpWidget(
    MaterialApp(
      home: Scaffold(
        body: SizedBox.expand(
          child: CareSceneOverlay(
            feedback: feedback,
            petAnchor: const Alignment(-.45, -.08),
          ),
        ),
      ),
    ),
  );
  await tester.pump(const Duration(milliseconds: 120));
}

void main() {
  test('maps semantic API responses without asset names', () {
    final head = CareVisualFeedback.fromResult(
      _result(action: 'TOUCH_HEAD', reaction: 'ENJOYED', stage: 'FRESH'),
    );
    final familiar = CareVisualFeedback.fromResult(
      _result(action: 'TOUCH_HEAD', reaction: 'ENJOYED', stage: 'FAMILIAR'),
    );
    final saturated = CareVisualFeedback.fromResult(
      _result(action: 'TOUCH_CHEEK', reaction: 'SATURATED', stage: 'SATURATED'),
    );
    final feedFresh = CareVisualFeedback.fromResult(
      _result(action: 'FEED', reaction: 'SATISFIED', stage: 'FRESH'),
    );
    final feedFamiliar = CareVisualFeedback.fromResult(
      _result(action: 'FEED', reaction: 'SATISFIED', stage: 'FAMILIAR'),
    );

    expect(head.isFreshTouch, isTrue);
    expect(familiar.isFreshTouch, isFalse);
    expect(familiar.isSoft, isTrue);
    expect(familiar.petScale, greaterThan(head.petScale));
    expect(feedFamiliar.petScale, lessThan(feedFresh.petScale));
    expect(feedFamiliar.petScale, greaterThan(1));
    expect(saturated.isRefusal, isTrue);
    expect(saturated.petOffset.dx, lessThan(0));
  });

  testWidgets('shows a food bowl for feed success and refusal', (tester) async {
    await _pumpFeedback(
      tester,
      CareVisualFeedback.fromResult(
        _result(action: 'FEED', reaction: 'SATISFIED', stage: 'FRESH'),
      ),
    );
    expect(
      find.byKey(const Key('care-feedback-FEED-SATISFIED')),
      findsOneWidget,
    );
    expect(find.byKey(const Key('care-feedback-feed-icon')), findsOneWidget);

    await _pumpFeedback(
      tester,
      CareVisualFeedback.fromResult(
        _result(
          action: 'FEED',
          reaction: 'ALREADY_SATISFIED',
          stage: 'FAMILIAR',
        ),
      ),
    );
    expect(
      find.byKey(const Key('care-feedback-FEED-ALREADY_SATISFIED')),
      findsOneWidget,
    );
    expect(find.byKey(const Key('care-feedback-feed-icon')), findsOneWidget);
  });

  testWidgets('distinguishes fresh and saturated touch visuals', (
    tester,
  ) async {
    await _pumpFeedback(
      tester,
      CareVisualFeedback.fromResult(
        _result(action: 'TOUCH_HEAD', reaction: 'ENJOYED', stage: 'FRESH'),
      ),
    );
    expect(
      find.byKey(const Key('care-feedback-heart-primary')),
      findsOneWidget,
    );
    expect(
      find.byKey(const Key('care-feedback-heart-secondary')),
      findsOneWidget,
    );

    await _pumpFeedback(
      tester,
      CareVisualFeedback.fromResult(
        _result(
          action: 'TOUCH_CHEEK',
          reaction: 'SATURATED',
          stage: 'SATURATED',
        ),
      ),
    );
    expect(find.byKey(const Key('care-feedback-heart-primary')), findsNothing);
    expect(find.byKey(const Key('care-feedback-rest-icon')), findsOneWidget);
  });

  testWidgets('shows local play and companionship feedback', (tester) async {
    await _pumpFeedback(
      tester,
      CareVisualFeedback.fromResult(
        _result(action: 'PLAY', reaction: 'PLAYFUL', stage: 'FRESH'),
      ),
    );
    expect(find.byKey(const Key('care-feedback-play-icon')), findsOneWidget);

    await _pumpFeedback(
      tester,
      CareVisualFeedback.fromResult(
        _result(action: 'PLAY', reaction: 'TIRED', stage: 'FAMILIAR'),
      ),
    );
    expect(find.byIcon(Icons.bedtime_outlined), findsOneWidget);

    await _pumpFeedback(
      tester,
      CareVisualFeedback.fromResult(
        _result(action: 'KEEP_COMPANY', reaction: 'RELAXED', stage: 'FRESH'),
      ),
    );
    expect(find.byKey(const Key('care-feedback-company-dim')), findsOneWidget);
    expect(find.byKey(const Key('care-feedback-company-glow')), findsOneWidget);

    await _pumpFeedback(
      tester,
      CareVisualFeedback.fromResult(
        _result(
          action: 'KEEP_COMPANY',
          reaction: 'SATURATED',
          stage: 'SATURATED',
        ),
      ),
    );
    expect(find.byKey(const Key('care-feedback-company-glow')), findsNothing);
    expect(find.byKey(const Key('care-feedback-rest-icon')), findsOneWidget);
  });

  testWidgets('explicit REFUSED never renders positive care visuals', (
    tester,
  ) async {
    final touch = CareVisualFeedback.fromResult(
      _result(action: 'TOUCH_HEAD', reaction: 'REFUSED', stage: 'FRESH'),
    );
    expect(touch.accepted, isFalse);
    expect(touch.isRefusal, isTrue);
    await _pumpFeedback(tester, touch);
    expect(find.byKey(const Key('care-feedback-heart-primary')), findsNothing);
    expect(find.byKey(const Key('care-feedback-rest-icon')), findsOneWidget);

    final company = CareVisualFeedback.fromResult(
      _result(action: 'KEEP_COMPANY', reaction: 'REFUSED', stage: 'FRESH'),
    );
    await _pumpFeedback(tester, company);
    expect(find.byKey(const Key('care-feedback-company-glow')), findsNothing);
  });
}
