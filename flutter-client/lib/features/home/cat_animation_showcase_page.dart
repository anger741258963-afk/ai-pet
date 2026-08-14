import 'package:flutter/material.dart';

import '../../core/theme/app_theme.dart';
import '../../pet/animation/cat/cat_animation_presentation.dart';
import '../../pet/animation/cat/cat_layered_view.dart';
import '../../pet/visual/cat_visual_state.dart';

/// Debug-only CAT V2 acceptance surface; it is never part of product routing.
class CatAnimationShowcasePage extends StatefulWidget {
  const CatAnimationShowcasePage({super.key, this.initialKey = 'neutral'});
  factory CatAnimationShowcasePage.fromQuery(Map<String, String> query) =>
      CatAnimationShowcasePage(initialKey: query['state'] ?? 'neutral');
  final String initialKey;
  @override
  State<CatAnimationShowcasePage> createState() =>
      _CatAnimationShowcasePageState();
}

class _CatAnimationShowcasePageState extends State<CatAnimationShowcasePage>
    with TickerProviderStateMixin {
  late final AnimationController _motion = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 4800),
  )..repeat();
  late final AnimationController _blink = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 700),
  );
  late final AnimationController _talking = AnimationController(
    vsync: this,
    duration: const Duration(seconds: 1),
  );
  late CatVisualState _state = CatVisualState.neutral;
  bool _talkingMode = false;
  bool _blinkMode = false;
  @override
  void initState() {
    super.initState();
    _state = CatVisualState.values.firstWhere(
      (value) => value.name == widget.initialKey,
      orElse: () => CatVisualState.neutral,
    );
  }

  void _select(CatVisualState state) => setState(() {
    _state = state;
    _talkingMode = false;
    _blinkMode = false;
  });
  @override
  void dispose() {
    _motion.dispose();
    _blink.dispose();
    _talking.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('CAT V2 Animation Showcase')),
    body: SafeArea(
      child: AnimatedBuilder(
        animation: Listenable.merge([_motion, _blink, _talking]),
        builder: (_, _) => ListView(
          key: const Key('cat-animation-showcase'),
          padding: const EdgeInsets.all(AppSpacing.page),
          children: [
            Container(
              height: 360,
              decoration: BoxDecoration(
                color: AppColors.lilac,
                borderRadius: BorderRadius.circular(AppRadii.xlarge),
              ),
              child: Center(
                child: SizedBox.square(
                  dimension: 330,
                  child: CatLayeredView(
                    size: 330,
                    showContactShadow: true,
                    presentation: CatAnimationPresentation(
                      visualState: _state,
                      intensity: CatReactionIntensity.fresh,
                      talking: _talkingMode,
                      ambientTone: CatAmbientTone.day,
                      persistentProgress: _motion.value,
                      blinkProgress: _blinkMode ? _blink.value : 0,
                      talkingProgress: _talking.value,
                      tapProgress: 0,
                      slowBlink: _blinkMode,
                    ),
                  ),
                ),
              ),
            ),
            const SizedBox(height: AppSpacing.md),
            Wrap(
              spacing: AppSpacing.xs,
              runSpacing: AppSpacing.xs,
              children: [
                for (final state in CatVisualState.values)
                  ChoiceChip(
                    key: Key('cat-showcase-${state.name}'),
                    label: Text(state.name),
                    selected: state == _state,
                    onSelected: (_) => _select(state),
                  ),
                ChoiceChip(
                  key: const Key('cat-showcase-talking'),
                  label: const Text('talking'),
                  selected: _talkingMode,
                  onSelected: (value) {
                    setState(() {
                      _talkingMode = value;
                      if (value) {
                        _talking.repeat();
                      } else {
                        _talking.stop();
                      }
                    });
                  },
                ),
                ChoiceChip(
                  key: const Key('cat-showcase-blink'),
                  label: const Text('slow blink'),
                  selected: _blinkMode,
                  onSelected: (value) {
                    setState(() {
                      _blinkMode = value;
                      if (value) {
                        _blink.repeat(period: const Duration(seconds: 3));
                      } else {
                        _blink.stop();
                      }
                    });
                  },
                ),
              ],
            ),
            if (_state == CatVisualState.sleeping)
              const Padding(
                padding: EdgeInsets.only(top: AppSpacing.md),
                child: Text(
                  'SLEEPING_PRESENTATION = DOZING_V1 · TRUE_SLEEPING_BODY_POSE_MISSING',
                ),
              ),
          ],
        ),
      ),
    ),
  );
}
