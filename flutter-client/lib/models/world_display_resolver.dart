import 'package:flutter/foundation.dart';

/// Converts persisted world codes to product copy. UI must never expose a
/// storage or story-engine code when a display field is absent.
abstract final class WorldDisplayResolver {
  static String? location(String? raw) {
    final value = raw?.trim();
    if (value == null || value.isEmpty) return null;
    final normalized = value.toUpperCase();
    final mapped = switch (normalized) {
      'LAKE_HOUSE' => '湖边小屋',
      'LAKE_HOUSE_OUTSIDE' => '湖边小屋外',
      'MIST_FOREST' || 'FOREST' => '薄雾树林',
      'MIST_FOREST_EDGE' || 'FOREST_EDGE' => '薄雾树林边缘',
      'MIST_FOREST_INNER_PATH' => '薄雾树林深处的小路',
      'NEIGHBORHOOD' => '小屋附近',
      'FOREST_EDGE_BRANCH_CLUSTER' => '林边枝叶聚集处',
      'WIND_CHIME_LAKE' => '风铃湖',
      'OLD_MARKET' => '旧集市',
      'UNKNOWN' => null,
      _ => null,
    };
    if (mapped != null) return mapped;
    if (!_looksLikeInternalCode(value)) return value;
    if (kDebugMode) {
      debugPrint('[WorldDisplay] Unknown location code "$value"; hiding it.');
    }
    return null;
  }

  static String safeLocation(String? raw, {String fallback = '附近'}) =>
      location(raw) ?? fallback;

  static bool _looksLikeInternalCode(String value) =>
      RegExp(r'^[A-Z][A-Z0-9_]*$').hasMatch(value);
}
