import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../../core/theme/app_theme.dart';
import '../../core/widgets/common_widgets.dart';
import '../auth/auth_state.dart';
import '../home/pet_state.dart';
import '../home/home_state.dart';
import '../relationship/relationship_state.dart';

/// Coordinates are relative to the fitted 330×330 pet canvas, not to the full
/// page. This deliberately leaves the canvas's outer padding untouchable.
String? interactionHitRegionForPoint(Offset point, Size size) {
  if (size.width <= 0 || size.height <= 0) return null;
  final x = point.dx / size.width;
  final y = point.dy / size.height;
  if (x < .28 || x > .72) return null;
  if (y >= .18 && y <= .42) return 'HEAD';
  if (y > .42 && y <= .66) return 'CHEEK';
  return null;
}

class InteractionPage extends StatefulWidget {
  const InteractionPage({super.key, this.careMode = false});
  final bool careMode;

  @override
  State<InteractionPage> createState() => _InteractionPageState();
}

class _InteractionPageState extends State<InteractionPage> {
  String feedback = '轻轻摸摸它的头顶或脸颊，它会告诉你感受。';
  PetAnimationController? visualController;
  bool submitting = false;
  Offset? panStart;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    visualController ??= context.read<PetAnimationController>();
    final petNo = context.read<AuthState>().petNo;
    final relation = context.read<RelationshipState>();
    if (petNo != null &&
        relation.touchProfile == null &&
        !relation.loadingTouchProfile) {
      Future<void>.microtask(() => relation.loadTouchProfile(petNo));
    }
  }

  Future<void> _touch(
    String region,
    String gesture, {
    int durationMs = 0,
  }) async {
    if (!mounted || submitting) return;
    final petNo = context.read<AuthState>().petNo;
    if (petNo == null) return;
    setState(() {
      submitting = true;
      feedback = '它注意到你的触碰…';
    });
    try {
      if (widget.careMode) {
        final result = await context.read<HomeState>().gateway.careAction(
          petNo,
          requestId: 'care-touch-${DateTime.now().microsecondsSinceEpoch}',
          actionType: 'TOUCH_$region',
        );
        if (!mounted) return;
        _play(result.effective ? 'HAPPY' : 'IDLE');
        setState(() => feedback = result.responseText);
        await context.read<RelationshipState>().loadTouchProfile(petNo);
        return;
      }
      final result = await context.read<RelationshipState>().touch(
        petNo,
        region: region,
        gesture: gesture,
        durationMs: durationMs,
      );
      if (!mounted) return;
      _play(result.animationState);
      setState(() => feedback = result.reactionText);
      await context.read<RelationshipState>().loadTouchProfile(petNo);
    } catch (_) {
      if (mounted) setState(() => feedback = '这次触碰没有送到，它没有把它算进习惯里。');
    } finally {
      if (mounted) setState(() => submitting = false);
    }
  }

  void _play(String state) {
    switch (state) {
      case 'HAPPY':
        visualController?.showHappy();
      case 'WATCHING':
        visualController?.showWatchingUser();
      default:
        visualController?.showIdle();
    }
  }

  @override
  void dispose() {
    visualController?.showIdle();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final petName = context.watch<PetState>().pet?.name ?? '它';
    final profile = context.watch<RelationshipState>().touchProfile;
    final supported =
        profile?.regions.map((item) => item.region).toSet() ??
        const {'HEAD', 'CHEEK'};
    return SecondaryPageScaffold(
      title: '和$petName互动',
      fallbackLocation: '/home',
      body: Column(
        key: const Key('interaction-page'),
        children: [
          Expanded(
            child: Stack(
              alignment: Alignment.center,
              children: [
                const Positioned.fill(
                  child: DecoratedBox(
                    decoration: BoxDecoration(
                      gradient: LinearGradient(
                        begin: Alignment.topCenter,
                        end: Alignment.bottomCenter,
                        colors: [AppColors.lilac, AppColors.cream],
                      ),
                    ),
                  ),
                ),
                SizedBox(
                  width: 330,
                  height: 330,
                  child: GestureDetector(
                    behavior: HitTestBehavior.translucent,
                    onTapUp: (details) {
                      final region = interactionHitRegionForPoint(
                        details.localPosition,
                        const Size(330, 330),
                      );
                      if (region != null) {
                        _touch(region, 'TAP');
                      }
                    },
                    onLongPressStart: (details) {
                      final region = interactionHitRegionForPoint(
                        details.localPosition,
                        const Size(330, 330),
                      );
                      if (region != null) {
                        _touch(region, 'LONG_PRESS', durationMs: 900);
                      }
                    },
                    onPanStart: (details) => panStart = details.localPosition,
                    onPanEnd: (details) {
                      final start = panStart;
                      panStart = null;
                      if (start == null ||
                          details.velocity.pixelsPerSecond.distance < 24) {
                        return;
                      }
                      final region = interactionHitRegionForPoint(
                        start,
                        const Size(330, 330),
                      );
                      if (region != null) {
                        _touch(region, 'STROKE', durationMs: 700);
                      }
                    },
                    child: const PetAnimatedView(size: 330, showFrame: false),
                  ),
                ),
                Positioned(
                  top: AppSpacing.lg,
                  left: AppSpacing.page,
                  right: AppSpacing.page,
                  child: PetStatusChip(
                    label: feedback,
                    icon: Icons.touch_app_outlined,
                  ),
                ),
                if (submitting)
                  const Center(child: CircularProgressIndicator()),
              ],
            ),
          ),
          Container(
            color: AppColors.paper,
            padding: const EdgeInsets.fromLTRB(
              AppSpacing.page,
              AppSpacing.md,
              AppSpacing.page,
              AppSpacing.lg,
            ),
            child: SafeArea(
              top: false,
              child: Wrap(
                alignment: WrapAlignment.center,
                spacing: AppSpacing.sm,
                runSpacing: AppSpacing.sm,
                children: [
                  if (supported.contains('HEAD'))
                    _Action(
                      label: '摸摸头顶',
                      icon: Icons.touch_app_outlined,
                      onTap: submitting
                          ? null
                          : () => _touch('HEAD', 'STROKE', durationMs: 700),
                    ),
                  if (supported.contains('CHEEK'))
                    _Action(
                      label: '轻碰脸颊',
                      icon: Icons.favorite_outline,
                      onTap: submitting ? null : () => _touch('CHEEK', 'TAP'),
                    ),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _Action extends StatelessWidget {
  const _Action({required this.label, required this.icon, this.onTap});
  final String label;
  final IconData icon;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) => ActionChip(
    avatar: Icon(icon, size: AppSizes.actionIcon),
    label: Text(label),
    onPressed: onTap,
  );
}
