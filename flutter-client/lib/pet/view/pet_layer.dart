import 'package:flutter/material.dart';

class PetLayer extends StatelessWidget {
  const PetLayer({
    super.key,
    this.assetPath,
    this.child,
    this.opacity = 1,
    this.offset = Offset.zero,
    this.rotation = 0,
    this.pivot = const Offset(.5, .5),
  });

  final String? assetPath;
  final Widget? child;
  final double opacity;
  final Offset offset;
  final double rotation;
  final Offset pivot;

  @override
  Widget build(BuildContext context) => Positioned.fill(
    child: Transform.translate(
      offset: offset,
      child: Transform.rotate(
        angle: rotation,
        alignment: Alignment(pivot.dx * 2 - 1, pivot.dy * 2 - 1),
        child: Opacity(
          opacity: opacity.clamp(0.0, 1.0),
          child:
              child ??
              Image.asset(
                assetPath!,
                fit: BoxFit.contain,
                gaplessPlayback: true,
                filterQuality: FilterQuality.medium,
              ),
        ),
      ),
    ),
  );
}
