import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/core/formatters/app_date_formatter.dart';

void main() {
  test('Chinese dates always use 24 hour product format', () {
    final value = DateTime(2026, 7, 17, 23, 41);

    expect(AppDateFormatter.full(value), '2026年7月17日 23:41');
    expect(
      AppDateFormatter.relative(value, now: DateTime(2026, 7, 17, 23, 50)),
      '今天 23:41',
    );
    expect(
      AppDateFormatter.relative(value, now: DateTime(2026, 7, 18, 8)),
      '昨天 23:41',
    );
    expect(AppDateFormatter.time24(DateTime(2026, 7, 18, 9, 6)), '09:06');
    expect(
      AppDateFormatter.relative(
        DateTime(2025, 12, 31, 18, 53),
        now: DateTime(2026, 7, 18),
      ),
      '2025年12月31日 18:53',
    );
  });

  test('expected return uses Chinese day periods instead of AM or PM', () {
    expect(
      AppDateFormatter.expectedReturn(
        DateTime(2026, 7, 24, 22, 30),
        now: DateTime(2026, 7, 24, 20),
      ),
      '预计今晚 22:30 回来',
    );
    expect(
      AppDateFormatter.expectedReturn(
        DateTime(2026, 7, 25, 8, 30),
        now: DateTime(2026, 7, 24, 20),
      ),
      '预计明天上午 8:30 回来',
    );
  });
}
