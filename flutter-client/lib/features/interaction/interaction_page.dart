import 'dart:async';

import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../../core/theme/app_theme.dart';
import '../../core/widgets/common_widgets.dart';
import '../../pet/visual/dog_visual_state.dart';
import '../../pet/visual/cat_visual_state.dart';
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
  String feedback = '轻轻摸摸它的头顶或脸颊，看看它会有什么反应。';
  bool submitting = false;
  Offset? panStart;
  DogVisualState? _dogReactionState;
  DogReactionIntensity _dogReactionIntensity = DogReactionIntensity.fresh;
  CatVisualState? _catReactionState;
  CatReactionIntensity _catReactionIntensity = CatReactionIntensity.fresh;
  Timer? _reactionTimer;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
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
        _showDogReaction(
          region,
          accepted: result.effective,
          repeatStage: result.repeatStage,
        );
        setState(() => feedback = result.responseText);
        await Future.wait<void>([
          context.read<HomeState>().refresh(petNo),
          context.read<RelationshipState>().loadTouchProfile(petNo),
        ]);
        return;
      }
      final result = await context.read<RelationshipState>().touch(
        petNo,
        region: region,
        gesture: gesture,
        durationMs: durationMs,
      );
      if (!mounted) return;
      _showDogReaction(
        region,
        accepted: result.accepted,
        curious: result.animationState == 'WATCHING',
      );
      setState(() => feedback = result.reactionText);
      await context.read<RelationshipState>().loadTouchProfile(petNo);
    } catch (_) {
      if (mounted) setState(() => feedback = '这次触碰没有送到，它没有把它算进习惯里。');
    } finally {
      if (mounted) setState(() => submitting = false);
    }
  }

  void _showDogReaction(
    String region, {
    required bool accepted,
    String? repeatStage,
    bool curious = false,
  }) {
    _reactionTimer?.cancel();
    setState(() {
      _dogReactionIntensity = DogVisualStateResolver.intensity(repeatStage);
      _catReactionIntensity = CatVisualStateResolver.intensity(repeatStage);
      _dogReactionState = accepted
          ? region == 'CHEEK'
                ? DogVisualState.cheekTouch
                : DogVisualState.headTouch
          : curious
          ? DogVisualState.curious
          : null;
      _catReactionState = accepted
          ? region == 'CHEEK'
                ? CatVisualState.cheekTouch
                : CatVisualState.headTouch
          : curious
          ? CatVisualState.curious
          : null;
    });
    _reactionTimer = Timer(const Duration(milliseconds: 1200), () {
      if (!mounted) return;
      setState(() {
        _dogReactionState = null;
        _catReactionState = null;
      });
    });
  }

  @override
  void dispose() {
    _reactionTimer?.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final petName = context.watch<PetState>().pet?.name ?? '它';
    final profile = context.watch<RelationshipState>().touchProfile;
    final petState = context.watch<HomeState>().snapshot?.source;
    final baseDogState = petState == null
        ? DogVisualState.neutral
        : DogVisualStateResolver.resolve(
            behavior: petState.action,
            status: petState.status,
            mood: petState.mood,
          );
    final baseCatState = petState == null
        ? CatVisualState.neutral
        : CatVisualStateResolver.resolve(
            behavior: petState.action,
            status: petState.status,
            mood: petState.mood,
          );
    final supported =
        profile?.regions.map((item) => item.region).toSet() ??
        const {'HEAD', 'CHEEK'};
    return SecondaryPageScaffold(
      title: '和$petName互动',
      fallbackLocation: '/home',
      body: LayoutBuilder(
        builder: (context, constraints) {
          final petSize = (constraints.maxWidth - AppSpacing.page * 2)
              .clamp(240.0, 330.0)
              .toDouble();
          final canvasSize = Size.square(petSize);
          return SingleChildScrollView(
            key: const Key('interaction-page'),
            padding: const EdgeInsets.fromLTRB(
              AppSpacing.page,
              AppSpacing.md,
              AppSpacing.page,
              AppSpacing.lg,
            ),
            child: Column(
              children: [
                Container(
                  width: double.infinity,
                  padding: const EdgeInsets.all(AppSpacing.sm),
                  decoration: BoxDecoration(
                    color: AppColors.lavender.withValues(alpha: .10),
                    borderRadius: BorderRadius.circular(AppRadii.medium),
                  ),
                  child: Row(
                    children: [
                      const Icon(
                        Icons.touch_app_outlined,
                        size: AppSizes.statusIcon,
                        color: AppColors.lavenderDark,
                      ),
                      const SizedBox(width: AppSpacing.xs),
                      Expanded(child: Text(feedback)),
                    ],
                  ),
                ),
                const SizedBox(height: AppSpacing.sm),
                SizedBox(
                  width: petSize,
                  height: petSize,
                  child: Stack(
                    alignment: Alignment.center,
                    children: [
                      Positioned.fill(
                        child: GestureDetector(
                          behavior: HitTestBehavior.translucent,
                          onTapUp: (details) {
                            final region = interactionHitRegionForPoint(
                              details.localPosition,
                              canvasSize,
                            );
                            if (region != null) _touch(region, 'TAP');
                          },
                          onLongPressStart: (details) {
                            final region = interactionHitRegionForPoint(
                              details.localPosition,
                              canvasSize,
                            );
                            if (region != null) {
                              _touch(region, 'LONG_PRESS', durationMs: 900);
                            }
                          },
                          onPanStart: (details) =>
                              panStart = details.localPosition,
                          onPanEnd: (details) {
                            final start = panStart;
                            panStart = null;
                            if (start == null ||
                                details.velocity.pixelsPerSecond.distance <
                                    24) {
                              return;
                            }
                            final region = interactionHitRegionForPoint(
                              start,
                              canvasSize,
                            );
                            if (region != null) {
                              _touch(region, 'STROKE', durationMs: 700);
                            }
                          },
                          child: PetAnimatedView(
                            size: petSize,
                            showFrame: false,
                            dogVisualState: _dogReactionState ?? baseDogState,
                            dogReactionIntensity: _dogReactionIntensity,
                            catVisualState: _catReactionState ?? baseCatState,
                            catReactionIntensity: _catReactionIntensity,
                            showContactShadow: true,
                          ),
                        ),
                      ),
                      if (submitting)
                        const Center(child: CircularProgressIndicator()),
                    ],
                  ),
                ),
                const SizedBox(height: AppSpacing.sm),
                Wrap(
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
              ],
            ),
          );
        },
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
