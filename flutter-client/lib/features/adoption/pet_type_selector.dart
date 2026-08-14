import 'package:flutter/material.dart';

import '../../core/theme/app_theme.dart';
import '../../models/pet_type.dart';
import '../../pet/animation/pet_animation_controller.dart';
import '../../pet/animation/dog/dog_visible_bounds.dart';
import '../../pet/animation/cat/cat_visible_bounds.dart';
import '../../pet/config/pet_visual_config_resolver.dart';
import '../../pet/view/pet_animated_view.dart';

/// Formal adoption choice. Each preview owns its animation controller so it
/// stays independent from the home/chat pet animation lifecycle.
class PetTypeSelector extends StatefulWidget {
  const PetTypeSelector({
    super.key,
    required this.selected,
    required this.onChanged,
  });

  final PetType? selected;
  final ValueChanged<PetType> onChanged;

  @override
  State<PetTypeSelector> createState() => _PetTypeSelectorState();
}

class _PetTypeSelectorState extends State<PetTypeSelector> {
  final _dogController = PetAnimationController();
  final _catController = PetAnimationController();

  @override
  void dispose() {
    _dogController.dispose();
    _catController.dispose();
    super.dispose();
  }

  void _select(PetType type) {
    (type == PetType.dog ? _dogController : _catController).showHappy();
    widget.onChanged(type);
  }

  @override
  Widget build(BuildContext context) => LayoutBuilder(
    builder: (context, constraints) {
      final cardWidth = (constraints.maxWidth - AppSpacing.sm) / 2;
      return Row(
        children: [
          Expanded(
            child: _PetTypeCard(
              key: const Key('pet-type-dog-card'),
              type: PetType.dog,
              selected: widget.selected == PetType.dog,
              controller: _dogController,
              width: cardWidth,
              onTap: () => _select(PetType.dog),
            ),
          ),
          const SizedBox(width: AppSpacing.sm),
          Expanded(
            child: _PetTypeCard(
              key: const Key('pet-type-cat-card'),
              type: PetType.cat,
              selected: widget.selected == PetType.cat,
              controller: _catController,
              width: cardWidth,
              onTap: () => _select(PetType.cat),
            ),
          ),
        ],
      );
    },
  );
}

class _PetTypeCard extends StatelessWidget {
  const _PetTypeCard({
    super.key,
    required this.type,
    required this.selected,
    required this.controller,
    required this.width,
    required this.onTap,
  });

  final PetType type;
  final bool selected;
  final PetAnimationController controller;
  final double width;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final previewSize = width.clamp(108.0, 144.0).toDouble();
    return Semantics(
      button: true,
      selected: selected,
      label: selected ? '已选择${type.label}' : '选择${type.label}',
      onTap: onTap,
      child: Material(
        color: Colors.transparent,
        borderRadius: BorderRadius.circular(AppRadii.large),
        child: InkWell(
          onTap: onTap,
          borderRadius: BorderRadius.circular(AppRadii.large),
          child: AnimatedContainer(
            duration: AppMotion.fast,
            padding: const EdgeInsets.all(AppSpacing.sm),
            decoration: BoxDecoration(
              color: selected ? AppColors.lilac : AppColors.paper,
              borderRadius: BorderRadius.circular(AppRadii.large),
              border: Border.all(
                color: selected ? AppColors.lavender : AppColors.border,
                width: selected ? 2 : 1,
              ),
            ),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                SizedBox(
                  height: previewSize,
                  child: PetAnimatedView(
                    config: PetVisualConfigResolver.fromType(type),
                    controller: controller,
                    size: previewSize,
                    visualScale: type == PetType.dog
                        ? DogVisibleBounds.adoptionScale
                        : CatVisibleBounds.adoptionScale,
                    showFrame: false,
                    onTap: onTap,
                  ),
                ),
                const SizedBox(height: AppSpacing.xs),
                Row(
                  mainAxisAlignment: MainAxisAlignment.center,
                  children: [
                    Text(
                      type.label,
                      style: Theme.of(context).textTheme.titleMedium,
                    ),
                    if (selected) ...[
                      const SizedBox(width: 4),
                      const Icon(
                        Icons.check_circle,
                        size: 18,
                        color: AppColors.lavender,
                      ),
                    ],
                  ],
                ),
                const SizedBox(height: 2),
                Text(
                  type == PetType.dog ? '热情陪伴，喜欢探索' : '灵动好奇，安静陪伴',
                  textAlign: TextAlign.center,
                  style: Theme.of(context).textTheme.bodySmall,
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
