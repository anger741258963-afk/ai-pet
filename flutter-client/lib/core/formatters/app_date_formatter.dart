import 'package:intl/intl.dart';

abstract final class AppDateFormatter {
  static String full(DateTime value) =>
      DateFormat('yyyy年M月d日 HH:mm').format(value.toLocal());

  static String monthDay(DateTime value) =>
      DateFormat('M月d日').format(value.toLocal());

  static String time24(DateTime value) =>
      DateFormat('HH:mm').format(value.toLocal());

  /// Formats an expected return in the pet owner's local calendar. The value
  /// supplied here is already a wall-clock value in that timezone.
  static String expectedReturn(DateTime value, {DateTime? now}) {
    final reference = now ?? DateTime.now();
    final day = DateTime(value.year, value.month, value.day);
    final today = DateTime(reference.year, reference.month, reference.day);
    final tomorrow = today.add(const Duration(days: 1));
    final time = DateFormat('H:mm').format(value);
    final period = value.hour < 6
        ? '凌晨'
        : value.hour < 12
        ? '上午'
        : value.hour < 18
        ? '下午'
        : day == today
        ? '今晚'
        : '晚上';
    if (day == today) return '预计$period $time 回来';
    if (day == tomorrow) return '预计明天$period $time 回来';
    return '预计${value.month}月${value.day}日$period $time 回来';
  }

  static String dayLabel(DateTime value, {DateTime? now}) {
    final local = value.toLocal();
    final reference = (now ?? DateTime.now()).toLocal();
    final day = DateTime(local.year, local.month, local.day);
    final today = DateTime(reference.year, reference.month, reference.day);
    if (day == today) return '今天';
    if (day == today.subtract(const Duration(days: 1))) return '昨天';
    return local.year == reference.year
        ? DateFormat('M月d日').format(local)
        : DateFormat('yyyy年M月d日').format(local);
  }

  static String relative(DateTime value, {DateTime? now}) {
    final local = value.toLocal();
    final reference = (now ?? DateTime.now()).toLocal();
    return '${dayLabel(local, now: reference)} ${time24(local)}';
  }

  static String dateFromIso(String value) {
    final parsed = DateTime.tryParse(value);
    return parsed == null ? value : DateFormat('yyyy年M月d日').format(parsed);
  }
}
