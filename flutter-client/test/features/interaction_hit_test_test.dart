import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/features/interaction/interaction_page.dart';

void main() {
  test('only the fitted pet body exposes the two audited touch regions', () {
    const size = Size(330, 330);
    expect(interactionHitRegionForPoint(const Offset(165, 90), size), 'HEAD');
    expect(interactionHitRegionForPoint(const Offset(165, 180), size), 'CHEEK');
    expect(interactionHitRegionForPoint(const Offset(20, 90), size), isNull);
    expect(interactionHitRegionForPoint(const Offset(165, 280), size), isNull);
  });

  test('region mapping scales with the fitted native pet container', () {
    expect(
      interactionHitRegionForPoint(
        const Offset(82.5, 45),
        const Size(165, 165),
      ),
      'HEAD',
    );
    expect(
      interactionHitRegionForPoint(
        const Offset(82.5, 90),
        const Size(165, 165),
      ),
      'CHEEK',
    );
  });
}
