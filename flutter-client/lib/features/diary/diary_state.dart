import 'package:flutter/foundation.dart';

import '../../core/api/pet_gateway.dart';
import '../../models/api_models.dart';

class DiaryState extends ChangeNotifier {
  DiaryState(this.gateway);

  final PetGateway gateway;

  List<DiarySummaryView> items = const [];
  List<DiarySummaryView> favoriteItems = const [];
  DiaryDetailView? selected;
  bool loading = false;
  bool favoritesLoading = false;
  bool detailLoading = false;
  bool loadingMore = false;
  bool hasMore = true;
  String? error;
  String? favoriteError;
  final Set<String> favoriteSubmitting = <String>{};
  int _requestVersion = 0;
  int _favoritesVersion = 0;
  int _detailRequestVersion = 0;

  Set<String> get favorites => {
    ...items.where((item) => item.favorite).map(_key),
    ...favoriteItems.map(_key),
    if (selected?.favorite ?? false) _detailKey(selected!),
  };

  bool isFavorite(String date) => favorites.contains(date);
  bool isFavoriteSubmitting(String date) => favoriteSubmitting.contains(date);

  Future<void> load(String petNo) async {
    final version = ++_requestVersion;
    loading = true;
    error = null;
    notifyListeners();
    try {
      final value = await gateway.diaries(petNo);
      if (version != _requestVersion) return;
      items = _sort(value.items);
      hasMore = value.items.length >= 20;
    } catch (failure) {
      if (version != _requestVersion) return;
      error = failure.toString();
    } finally {
      if (version == _requestVersion) {
        loading = false;
        notifyListeners();
      }
    }
  }

  Future<void> loadFavorites(String petNo) async {
    final version = ++_favoritesVersion;
    favoritesLoading = true;
    favoriteError = null;
    notifyListeners();
    try {
      final value = await gateway.favoriteDiaries(petNo);
      if (version != _favoritesVersion) return;
      favoriteItems = _sort(
        value.items.where((item) => item.favorite).toList(),
      );
      _applyFavoriteFlags();
    } catch (failure) {
      if (version != _favoritesVersion) return;
      favoriteError = failure.toString();
    } finally {
      if (version == _favoritesVersion) {
        favoritesLoading = false;
        notifyListeners();
      }
    }
  }

  Future<void> loadMore(String petNo) async {
    if (loadingMore || !hasMore || items.isEmpty) return;
    loadingMore = true;
    error = null;
    notifyListeners();
    try {
      final value = await gateway.diaries(
        petNo,
        beforeDiaryId: items.last.diaryId,
        beforeDate: items.last.diaryDate,
      );
      final dates = items.map(_key).toSet();
      items = _sort([
        ...items,
        ...value.items.where((item) => dates.add(_key(item))),
      ]);
      hasMore = value.items.length >= 20;
      _applyFavoriteFlags();
    } catch (failure) {
      error = failure.toString();
    } finally {
      loadingMore = false;
      notifyListeners();
    }
  }

  Future<bool> setFavorite(String petNo, String date, bool desired) async {
    if (!favoriteSubmitting.add(date)) return false;
    favoriteError = null;
    notifyListeners();
    try {
      final result = await gateway.setDiaryFavorite(petNo, date, desired);
      final confirmed = result.favorite;
      items = items
          .map(
            (item) =>
                _key(item) == date ? item.copyWith(favorite: confirmed) : item,
          )
          .toList();
      if (selected != null && _detailKey(selected!) == date) {
        selected = selected!.copyWith(favorite: confirmed);
      }
      if (!confirmed) {
        favoriteItems = favoriteItems
            .where((item) => _key(item) != date)
            .toList();
      } else {
        final summary = items.where((item) => _key(item) == date).firstOrNull;
        if (summary != null &&
            !favoriteItems.any((item) => _key(item) == date)) {
          favoriteItems = [summary.copyWith(favorite: true), ...favoriteItems];
        } else if (summary == null) {
          await loadFavorites(petNo);
        }
      }
      return confirmed == desired;
    } catch (failure) {
      favoriteError = failure.toString();
      return false;
    } finally {
      favoriteSubmitting.remove(date);
      notifyListeners();
    }
  }

  Future<void> loadDetail(String petNo, String date) async {
    final version = ++_detailRequestVersion;
    detailLoading = true;
    error = null;
    selected = null;
    notifyListeners();
    try {
      final value = await gateway.diary(petNo, date);
      if (version != _detailRequestVersion) return;
      selected = value;
      items = items
          .map(
            (item) => _key(item) == date
                ? item.copyWith(read: true, favorite: value.favorite)
                : item,
          )
          .toList();
      _applyFavoriteFlags();
    } catch (failure) {
      if (version != _detailRequestVersion) return;
      error = failure.toString();
    } finally {
      if (version == _detailRequestVersion) {
        detailLoading = false;
        notifyListeners();
      }
    }
  }

  void _applyFavoriteFlags() {
    final dates = favoriteItems.map(_key).toSet();
    items = items
        .map(
          (item) => item.copyWith(
            favorite: item.favorite || dates.contains(_key(item)),
          ),
        )
        .toList();
  }

  List<DiarySummaryView> _sort(Iterable<DiarySummaryView> values) {
    final sorted = values.toList();
    sorted.sort((left, right) {
      final leftTime = left.createdAt ?? DateTime.tryParse(left.diaryDate);
      final rightTime = right.createdAt ?? DateTime.tryParse(right.diaryDate);
      final byTime = (rightTime ?? DateTime.fromMillisecondsSinceEpoch(0))
          .compareTo(leftTime ?? DateTime.fromMillisecondsSinceEpoch(0));
      if (byTime != 0) return byTime;
      return (right.diaryId ?? -1).compareTo(left.diaryId ?? -1);
    });
    return sorted;
  }

  String _key(DiarySummaryView value) =>
      value.diaryId?.toString() ?? value.diaryDate;
  String _detailKey(DiaryDetailView value) =>
      value.diaryId?.toString() ?? value.diaryDate;

  void reset() {
    _requestVersion++;
    _favoritesVersion++;
    _detailRequestVersion++;
    items = const [];
    favoriteItems = const [];
    selected = null;
    loading = false;
    favoritesLoading = false;
    detailLoading = false;
    loadingMore = false;
    hasMore = true;
    error = null;
    favoriteError = null;
    favoriteSubmitting.clear();
    notifyListeners();
  }
}
