import 'package:flutter/material.dart';

import '../../core/theme/app_theme.dart';
import '../../pet/animation/dog/dog_animation_presentation.dart';
import '../../pet/animation/dog/dog_asset_registry_v2.dart';
import '../../pet/animation/dog/dog_layered_view.dart';
import '../../pet/animation/dog/dog_motion_profile.dart';
import '../../pet/animation/dog/dog_visible_bounds.dart';
import '../../pet/visual/dog_visual_state.dart';

/// Debug-only commercial animation acceptance surface. It is registered only
/// behind kDebugMode and never appears in production navigation.
class DogAnimationShowcasePage extends StatefulWidget {
  const DogAnimationShowcasePage({super.key, this.initialKey = 'neutral'});

  factory DogAnimationShowcasePage.fromQuery(Map<String, String> query) =>
      DogAnimationShowcasePage(initialKey: query['state'] ?? 'neutral');

  final String initialKey;

  @override
  State<DogAnimationShowcasePage> createState() =>
      _DogAnimationShowcasePageState();
}

class _DogAnimationShowcasePageState extends State<DogAnimationShowcasePage>
    with TickerProviderStateMixin {
  late final AnimationController _motion = AnimationController(vsync: this);
  late final AnimationController _talking = AnimationController(
    vsync: this,
    duration: const Duration(seconds: 1),
  );
  late final AnimationController _blink = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 333),
  );
  late final AnimationController _tap = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 480),
  );
  late _ShowcaseItem _selected;
  bool _playing = true;
  double _speed = 1;

  static const _items = <_ShowcaseItem>[
    _ShowcaseItem('neutral', '安静', DogVisualState.neutral),
    _ShowcaseItem('happy', '开心', DogVisualState.happy),
    _ShowcaseItem('excited', '兴奋', DogVisualState.excited),
    _ShowcaseItem('worried', '担心', DogVisualState.worried),
    _ShowcaseItem('sad', '难过', DogVisualState.sad),
    _ShowcaseItem('curious', '好奇', DogVisualState.curious),
    _ShowcaseItem('resting', '休息', DogVisualState.sleepy),
    _ShowcaseItem('sleeping', '打盹', DogVisualState.sleeping),
    _ShowcaseItem('playing', '陪玩', DogVisualState.playing),
    _ShowcaseItem('eating', '吃东西', DogVisualState.eating),
    _ShowcaseItem('touch_head', '摸头', DogVisualState.headTouch),
    _ShowcaseItem('touch_cheek', '摸脸', DogVisualState.cheekTouch),
    _ShowcaseItem('company', '陪伴', DogVisualState.keepCompany),
    _ShowcaseItem('talking', '说话', DogVisualState.neutral, talking: true),
    _ShowcaseItem('blink', '眨眼', DogVisualState.neutral, blinking: true),
    _ShowcaseItem('tap', '轻点', DogVisualState.neutral, tapping: true),
    _ShowcaseItem('refused', '拒绝', DogVisualState.neutral, refused: true),
  ];

  @override
  void initState() {
    super.initState();
    _selected = _items.firstWhere(
      (item) => item.key == widget.initialKey,
      orElse: () => _items.first,
    );
    _start();
  }

  void _start() {
    final profile = DogMotionProfile.forState(_selected.state);
    _motion.duration = _atSpeed(profile.sequence.duration);
    _talking.duration = _atSpeed(const Duration(seconds: 1));
    _blink.duration = _atSpeed(const Duration(milliseconds: 300));
    _tap.duration = _atSpeed(const Duration(milliseconds: 420));
    _motion.repeat();
    if (_selected.talking) _talking.repeat();
    if (_selected.blinking) _blink.repeat(period: const Duration(seconds: 2));
    if (_selected.tapping) _tap.repeat(period: const Duration(seconds: 2));
  }

  Duration _atSpeed(Duration duration) =>
      Duration(microseconds: (duration.inMicroseconds / _speed).round());

  void _setSpeed(double value) {
    _stopSignals();
    setState(() => _speed = value);
    if (_playing) _start();
  }

  void _stopSignals() {
    _motion.stop();
    _talking.stop();
    _blink.stop();
    _tap.stop();
  }

  void _select(_ShowcaseItem item) {
    _stopSignals();
    setState(() => _selected = item);
    if (_playing) _start();
  }

  void _play() {
    if (_playing) return;
    setState(() => _playing = true);
    _start();
  }

  void _pause() {
    if (!_playing) return;
    setState(() => _playing = false);
    _stopSignals();
  }

  void _replay() {
    _stopSignals();
    _motion.value = 0;
    _talking.value = 0;
    _blink.value = 0;
    _tap.value = 0;
    setState(() => _playing = true);
    _start();
  }

  @override
  void dispose() {
    _motion.dispose();
    _talking.dispose();
    _blink.dispose();
    _tap.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('DOG V2 Animation Showcase')),
    body: SafeArea(
      child: AnimatedBuilder(
        animation: Listenable.merge([_motion, _talking, _blink, _tap]),
        builder: (context, _) {
          final profile = DogMotionProfile.forState(_selected.state);
          final presentation = DogAnimationPresentation(
            visualState: _selected.state,
            intensity: _selected.refused
                ? DogReactionIntensity.saturated
                : DogReactionIntensity.fresh,
            talking: _selected.talking,
            ambientTone: DogAmbientTone.day,
            persistentProgress: _motion.value,
            blinkProgress: _selected.blinking ? _blink.value : 0,
            talkingProgress: _talking.value,
            tapProgress: _selected.tapping ? _tap.value : 0,
          );
          return ListView(
            key: const Key('dog-animation-showcase'),
            padding: const EdgeInsets.all(AppSpacing.page),
            children: [
              Container(
                height: 360,
                decoration: BoxDecoration(
                  gradient: const LinearGradient(
                    begin: Alignment.topCenter,
                    end: Alignment.bottomCenter,
                    colors: [Color(0xFFF4F0FA), Color(0xFFE7E1F2)],
                  ),
                  borderRadius: BorderRadius.circular(AppRadii.xlarge),
                ),
                child: Center(
                  child: SizedBox.square(
                    dimension: 330,
                    child: DogLayeredView(
                      presentation: presentation,
                      size: 330,
                      showContactShadow: true,
                    ),
                  ),
                ),
              ),
              const SizedBox(height: AppSpacing.md),
              Wrap(
                spacing: AppSpacing.xs,
                runSpacing: AppSpacing.xs,
                children: [
                  for (final item in _items)
                    ChoiceChip(
                      key: Key('dog-showcase-${item.key}'),
                      label: Text(item.label),
                      selected: item == _selected,
                      onSelected: (_) => _select(item),
                    ),
                ],
              ),
              const SizedBox(height: AppSpacing.md),
              Row(
                children: [
                  Expanded(
                    child: OutlinedButton.icon(
                      onPressed: _playing ? _pause : _play,
                      icon: Icon(_playing ? Icons.pause : Icons.play_arrow),
                      label: Text(_playing ? '暂停' : '播放'),
                    ),
                  ),
                  const SizedBox(width: AppSpacing.sm),
                  Expanded(
                    child: OutlinedButton.icon(
                      onPressed: _replay,
                      icon: const Icon(Icons.replay),
                      label: const Text('重播'),
                    ),
                  ),
                ],
              ),
              const SizedBox(height: AppSpacing.sm),
              SegmentedButton<double>(
                segments: const [
                  ButtonSegment(value: .5, label: Text('慢速 0.5×')),
                  ButtonSegment(value: 1, label: Text('正常 1×')),
                ],
                selected: {_speed},
                onSelectionChanged: (value) => _setSpeed(value.single),
              ),
              const SizedBox(height: AppSpacing.md),
              Text('state: ${_selected.state.name}'),
              Text(
                'head: ${DogAssetRegistryV2.headFor(_selected.state).split('/').last}',
              ),
              Text(
                'motion: ${profile.sequence.duration.inMilliseconds}ms · '
                '${profile.sequence.loop ? 'loop' : 'once'}',
              ),
              Text(
                'intensity: ${_selected.refused ? 'saturated / no positive visual' : 'fresh'}',
              ),
              Text(
                'visible bounds: '
                '${DogVisibleBounds.content.left.toStringAsFixed(3)}, '
                '${DogVisibleBounds.content.top.toStringAsFixed(3)} → '
                '${DogVisibleBounds.content.right.toStringAsFixed(3)}, '
                '${DogVisibleBounds.content.bottom.toStringAsFixed(3)}',
              ),
              Text(
                'visible: ${(DogVisibleBounds.visibleWidth * 330).toStringAsFixed(1)} × '
                '${(DogVisibleBounds.visibleHeight * 330).toStringAsFixed(1)}dp · '
                'scene scale: 1.0 · speed: $_speed×',
              ),
              if (_selected.state == DogVisualState.sleeping)
                const Text('SLEEPING_PRESENTATION = DOZING_V1'),
            ],
          );
        },
      ),
    ),
  );
}

class _ShowcaseItem {
  const _ShowcaseItem(
    this.key,
    this.label,
    this.state, {
    this.talking = false,
    this.blinking = false,
    this.tapping = false,
    this.refused = false,
  });

  final String key;
  final String label;
  final DogVisualState state;
  final bool talking;
  final bool blinking;
  final bool tapping;
  final bool refused;
}
