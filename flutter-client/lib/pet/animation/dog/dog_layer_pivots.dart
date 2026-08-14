import 'package:flutter/material.dart';

abstract final class DogLayerPivots {
  /// Verified against the V2 1024 canvas. These belong to the new layer pack,
  /// not the legacy Rive rig.
  static const headNeck = Offset(.46, .56);
  static const tailRoot = Offset(.57, .64);
  static const leftEarBase = Offset(.36, .31);
  static const rightEarBase = Offset(.58, .40);
  static const frontPawLeft = Offset(.42, .76);
  static const frontPawRight = Offset(.55, .76);
}

/// Applies normalized-canvas transforms around an explicit pivot.
class DogLayerTransform extends StatelessWidget {
  const DogLayerTransform({
    super.key,
    required this.child,
    this.transformKey,
    this.pivot = const Offset(.5, .5),
    this.translate = Offset.zero,
    this.scale = const Offset(1, 1),
    this.rotation = 0,
  });

  final Widget child;
  final Key? transformKey;
  final Offset pivot;
  final Offset translate;
  final Offset scale;
  final double rotation;

  @override
  Widget build(BuildContext context) => LayoutBuilder(
    builder: (context, constraints) {
      final width = constraints.maxWidth;
      final height = constraints.maxHeight;
      final pivotPx = Offset(pivot.dx * width, pivot.dy * height);
      final matrix = Matrix4.identity()
        ..translateByDouble(translate.dx * width, translate.dy * height, 0, 1)
        ..translateByDouble(pivotPx.dx, pivotPx.dy, 0, 1)
        ..rotateZ(rotation)
        ..scaleByDouble(scale.dx, scale.dy, 1, 1)
        ..translateByDouble(-pivotPx.dx, -pivotPx.dy, 0, 1);
      return Transform(key: transformKey, transform: matrix, child: child);
    },
  );
}
