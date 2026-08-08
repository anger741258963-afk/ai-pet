import 'package:flutter/foundation.dart';

import '../../core/api/pet_gateway.dart';
import '../../models/api_models.dart';

class TimelineState extends ChangeNotifier {
  TimelineState(this.gateway);
  final PetGateway gateway;
  List<TimelineItemView> items = const [];
  String? nextCursor;
  bool loading = false;
  bool loadingMore = false;
  String? error;
  String _type = 'ALL';
  bool _favorite = false;

  Future<void> load(
    String petNo, {
    required String type,
    required bool favorite,
  }) async {
    _type = type;
    _favorite = favorite;
    loading = true;
    error = null;
    notifyListeners();
    try {
      final value = await gateway.timeline(
        petNo,
        type: type,
        favorite: favorite,
      );
      items = value.items;
      nextCursor = value.nextCursor;
    } catch (failure) {
      error = failure.toString();
    } finally {
      loading = false;
      notifyListeners();
    }
  }

  Future<void> loadMore(String petNo) async {
    if (loadingMore || nextCursor == null) return;
    loadingMore = true;
    notifyListeners();
    try {
      final value = await gateway.timeline(
        petNo,
        type: _type,
        favorite: _favorite,
        beforeCursor: nextCursor,
      );
      // Pagination integrity belongs to the unified server timeline. Do not
      // hide duplicate pages locally: that would mask a cursor defect.
      items = [...items, ...value.items];
      nextCursor = value.nextCursor;
    } catch (failure) {
      error = failure.toString();
    } finally {
      loadingMore = false;
      notifyListeners();
    }
  }

  void reset() {
    items = const [];
    nextCursor = null;
    loading = false;
    loadingMore = false;
    error = null;
    notifyListeners();
  }
}
