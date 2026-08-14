import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart' show ScrollCacheExtent;
import 'package:provider/provider.dart';

import '../../core/theme/app_theme.dart';
import '../../core/widgets/app_components.dart';
import '../../models/pet_type.dart';
import '../../pet/animation/pet_animation_controller.dart';
import '../../pet/animation/pet_animation_state.dart';
import '../../pet/config/pet_visual_config_resolver.dart';
import 'scene_asset_registry.dart';

/// Debug-only calibration surface. It uses bundled native layer assets but never
/// reads or writes a pet, account, or database state.
class ScenePreviewPage extends StatefulWidget {
  const ScenePreviewPage({
    super.key,
    this.initialFamily = SceneFamily.lakeHouse,
    this.initialPeriod = SceneTimePeriod.day,
    this.initialBehavior = PetVisualState.idle,
    this.initialViewport = ScenePreviewViewport.phone,
    this.initialPetType = PetType.dog,
  });

  factory ScenePreviewPage.fromQuery(Map<String, String> query) =>
      ScenePreviewPage(
        initialFamily: SceneAssetRegistry.family(query['family']),
        initialPeriod: SceneAssetRegistry.timePeriod(query['timePeriod']),
        initialBehavior: _behaviorFromProtocol(query['behavior']),
        initialViewport: _viewportFromProtocol(query['viewport']),
        initialPetType: PetType.fromApiValue(query['petType']),
      );

  final SceneFamily initialFamily;
  final SceneTimePeriod initialPeriod;
  final PetVisualState initialBehavior;
  final ScenePreviewViewport initialViewport;
  final PetType initialPetType;

  @override
  State<ScenePreviewPage> createState() => _ScenePreviewPageState();
}

class _ScenePreviewPageState extends State<ScenePreviewPage> {
  late SceneFamily family = widget.initialFamily;
  late SceneTimePeriod period = widget.initialPeriod;
  late PetVisualState behavior = widget.initialBehavior;
  late ScenePreviewViewport viewport = widget.initialViewport;
  late PetType petType = widget.initialPetType;
  bool grid = true;

  @override
  Widget build(BuildContext context) {
    final spec = SceneAssetRegistry.resolve(family: family, timePeriod: period);
    return SecondaryPageScaffold(
      title: '场景校准',
      fallbackLocation: '/home',
      body: ListView(
        scrollCacheExtent: const ScrollCacheExtent.pixels(2000),
        padding: const EdgeInsets.all(AppSpacing.page),
        children: [
          _ChoiceRow<SceneFamily>(
            label: '场景家庭',
            values: SceneFamily.values,
            selected: family,
            labelFor: _familyLabel,
            onSelected: (value) => setState(() => family = value),
          ),
          const SizedBox(height: AppSpacing.sm),
          _ChoiceRow<SceneTimePeriod>(
            label: '时间段',
            values: SceneTimePeriod.values,
            selected: period,
            labelFor: _periodLabel,
            onSelected: (value) => setState(() => period = value),
          ),
          const SizedBox(height: AppSpacing.sm),
          _ChoiceRow<PetVisualState>(
            label: '宠物表现',
            values: const [
              PetVisualState.idle,
              PetVisualState.happy,
              PetVisualState.sad,
              PetVisualState.thinking,
              PetVisualState.talking,
              PetVisualState.sleeping,
              PetVisualState.outing,
            ],
            selected: behavior,
            labelFor: _behaviorLabel,
            onSelected: (value) => setState(() => behavior = value),
          ),
          const SizedBox(height: AppSpacing.sm),
          _ChoiceRow<ScenePreviewViewport>(
            label: '模拟宽度',
            values: ScenePreviewViewport.values,
            selected: viewport,
            labelFor: (value) => value.label,
            onSelected: (value) => setState(() => viewport = value),
          ),
          SwitchListTile(
            contentPadding: EdgeInsets.zero,
            title: const Text('显示 3×3 校准网格'),
            value: grid,
            onChanged: (value) => setState(() => grid = value),
          ),
          Center(
            child: SizedBox(
              width: viewport.width,
              child: Stack(
                children: [
                  PetHeroCard(
                    key: const Key('scene-preview-stage'),
                    speech: '我正在这里，想和你一起看看。',
                    environmentSummary: '校准地点 · ${_behaviorLabel(behavior)}',
                    onPetTap: () {},
                    backgroundAssetPath: spec.assetPath,
                    backgroundAlignment: spec.backgroundAlignment,
                    petAnchor: spec.petAnchor,
                    petWidthFactor: spec.petWidthFactor,
                    dogVisibleHeightFactor: spec.dogVisibleHeightFactor,
                    catVisibleHeightFactor: spec.catVisibleHeightFactor,
                    speechBubbleAnchor: spec.speechBubbleAnchor,
                    statusAnchor: spec.statusAnchor,
                    petVisualScale: spec.petVisualScale,
                    petVisualOffset: spec.petVisualOffset,
                    visualStateOverride: behavior,
                    petConfig: PetVisualConfigResolver.fromType(petType),
                    petType: petType,
                  ),
                  if (grid)
                    const Positioned.fill(
                      child: IgnorePointer(child: _SceneGrid()),
                    ),
                  _AnchorMarker(
                    alignment: spec.petAnchor,
                    icon: Icons.pets_outlined,
                    label: '宠物锚点',
                  ),
                  _AnchorMarker(
                    alignment: spec.speechBubbleAnchor,
                    icon: Icons.chat_bubble_outline,
                    label: '气泡锚点',
                  ),
                  _AnchorMarker(
                    alignment: spec.statusAnchor,
                    icon: Icons.location_on_outlined,
                    label: '状态锚点',
                  ),
                ],
              ),
            ),
          ),
          const SizedBox(height: AppSpacing.md),
          _ChoiceRow<PetType>(
            label: '宠物类型',
            values: PetType.values,
            selected: petType,
            labelFor: (value) => value.apiValue,
            onSelected: (value) => setState(() => petType = value),
          ),
          const SizedBox(height: AppSpacing.sm),
          Wrap(
            spacing: AppSpacing.xs,
            children: [
              OutlinedButton(
                onPressed: () => context.read<PetAnimationController>().blink(),
                child: const Text('Blink'),
              ),
              OutlinedButton(
                onPressed: () => context.read<PetAnimationController>().tap(),
                child: const Text('Tap'),
              ),
            ],
          ),
          const SizedBox(height: AppSpacing.md),
          SelectableText(
            'scene key: ${family.name}_${period.name}\n'
            'asset: ${spec.assetPath}\n'
            'petAnchor: ${spec.petAnchor}; width: ${spec.petWidthFactor}\n'
            'dog visible height: ${spec.dogVisibleHeightFactor}\n'
            'cat visible height: ${spec.catVisibleHeightFactor}\n'
            'petVisualScale: ${spec.petVisualScale}; offset: ${spec.petVisualOffset}\n'
            'bubble: ${spec.speechBubbleAnchor}; status: ${spec.statusAnchor}',
            key: const Key('scene-preview-spec'),
          ),
        ],
      ),
    );
  }
}

class _ChoiceRow<T> extends StatelessWidget {
  const _ChoiceRow({
    required this.label,
    required this.values,
    required this.selected,
    required this.labelFor,
    required this.onSelected,
  });

  final String label;
  final List<T> values;
  final T selected;
  final String Function(T value) labelFor;
  final ValueChanged<T> onSelected;

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.start,
    children: [
      Text(label, style: Theme.of(context).textTheme.labelLarge),
      const SizedBox(height: AppSpacing.xs),
      Wrap(
        spacing: AppSpacing.xs,
        runSpacing: AppSpacing.xs,
        children: values
            .map(
              (value) => ChoiceChip(
                label: Text(labelFor(value)),
                selected: selected == value,
                onSelected: (_) => onSelected(value),
              ),
            )
            .toList(),
      ),
    ],
  );
}

class _AnchorMarker extends StatelessWidget {
  const _AnchorMarker({
    required this.alignment,
    required this.icon,
    required this.label,
  });

  final Alignment alignment;
  final IconData icon;
  final String label;

  @override
  Widget build(BuildContext context) => Align(
    alignment: alignment,
    child: Semantics(
      label: label,
      child: Icon(
        icon,
        color: Colors.white,
        shadows: const [Shadow(blurRadius: 4)],
      ),
    ),
  );
}

class _SceneGrid extends StatelessWidget {
  const _SceneGrid();

  @override
  Widget build(BuildContext context) => CustomPaint(painter: _GridPainter());
}

class _GridPainter extends CustomPainter {
  @override
  void paint(Canvas canvas, Size size) {
    final paint = Paint()
      ..color = Colors.white54
      ..strokeWidth = 1;
    for (var i = 1; i < 3; i++) {
      canvas.drawLine(
        Offset(size.width * i / 3, 0),
        Offset(size.width * i / 3, size.height),
        paint,
      );
      canvas.drawLine(
        Offset(0, size.height * i / 3),
        Offset(size.width, size.height * i / 3),
        paint,
      );
    }
  }

  @override
  bool shouldRepaint(covariant CustomPainter oldDelegate) => false;
}

enum ScenePreviewViewport {
  compact(320, '小屏 320dp'),
  phone(390, '手机 390dp'),
  wide(430, '大屏 430dp');

  const ScenePreviewViewport(this.width, this.label);
  final double width;
  final String label;
}

String _familyLabel(SceneFamily value) => switch (value) {
  SceneFamily.lakeHouse => '湖边小屋',
  SceneFamily.mistForest => '薄雾树林',
  SceneFamily.sleepCorner => '睡觉角落',
};

String _periodLabel(SceneTimePeriod value) => switch (value) {
  SceneTimePeriod.morning => '清晨',
  SceneTimePeriod.day => '白天',
  SceneTimePeriod.sunset => '黄昏',
  SceneTimePeriod.night => '夜晚',
};

String _behaviorLabel(PetVisualState value) => switch (value) {
  PetVisualState.idle => '待着',
  PetVisualState.happy => '开心',
  PetVisualState.sad => '难过',
  PetVisualState.thinking => '思考',
  PetVisualState.talking => '说话',
  PetVisualState.sleeping => '睡觉',
  PetVisualState.outing => '外出',
  _ => value.name,
};

PetVisualState _behaviorFromProtocol(String? value) => switch (value) {
  'THINKING' => PetVisualState.thinking,
  'HAPPY' => PetVisualState.happy,
  'SAD' => PetVisualState.sad,
  'TALKING' => PetVisualState.talking,
  'SLEEPING' => PetVisualState.sleeping,
  'OUTING' => PetVisualState.outing,
  _ => PetVisualState.idle,
};

ScenePreviewViewport _viewportFromProtocol(String? value) => switch (value) {
  'COMPACT' => ScenePreviewViewport.compact,
  'WIDE' => ScenePreviewViewport.wide,
  _ => ScenePreviewViewport.phone,
};
