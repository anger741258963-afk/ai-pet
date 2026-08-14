import 'dart:ui';

/// One audited geometry authority for the locked DOG V2 1024 canvas.
///
/// The values come from the alpha bounds of
/// `reference_full_character_1024.png` (284, 175, 767, 875). Product layout
/// must size the visible character rather than treating transparent canvas as
/// character pixels.
abstract final class DogVisibleBounds {
  static const double canvasExtent = 1024;
  static const Rect content = Rect.fromLTRB(
    284 / canvasExtent,
    175 / canvasExtent,
    767 / canvasExtent,
    875 / canvasExtent,
  );
  static const double baseline = 875 / canvasExtent;

  static double get visibleWidth => content.width;
  static double get visibleHeight => content.height;

  static double canvasExtentForVisibleHeight(double visibleHeight) =>
      visibleHeight / DogVisibleBounds.visibleHeight;

  /// CAT's audited alpha height is 1313 / 1600. This value is used only to
  /// normalize adoption-card layout; it does not change CAT rendering.
  static const double adoptionComparisonCatVisibleHeight = 1313 / 1600;

  static double get adoptionScale =>
      adoptionComparisonCatVisibleHeight / visibleHeight;
}
