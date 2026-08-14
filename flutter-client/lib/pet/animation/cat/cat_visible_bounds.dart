import 'dart:ui';

/// Bounds measured from CAT V2's 1024px transparent reference alpha: content
/// is x=235..790 and y=201..883 (right/bottom are exclusive).
abstract final class CatVisibleBounds {
  static const canvasSize = 1024.0;
  static const content = Rect.fromLTRB(
    235 / canvasSize,
    201 / canvasSize,
    790 / canvasSize,
    883 / canvasSize,
  );
  static const visibleHeight = 682 / canvasSize;
  static const visibleWidth = 555 / canvasSize;
  static const adoptionScale = 1.026;

  static double canvasExtentForVisibleHeight(double requestedHeight) =>
      requestedHeight / visibleHeight;
}
