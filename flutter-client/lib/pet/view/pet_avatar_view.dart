import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../../core/theme/app_theme.dart';
import '../../models/pet_type.dart';
import '../../services/app_services.dart';
import '../config/dog_asset_registry.dart';
import '../animation/cat/cat_asset_registry_v2.dart';
import '../visual/dog_visual_state.dart';
import '../visual/cat_visual_state.dart';

/// Unified V2 avatar renderer. Avatars use the approved expression images so
/// small chat/profile surfaces never decode the source-only raw layers.
class PetAvatarView extends StatelessWidget {
  const PetAvatarView({
    super.key,
    this.size = 46,
    this.dogVisualState = DogVisualState.neutral,
    this.catVisualState = CatVisualState.neutral,
    this.borderRadius,
    this.backgroundColor = AppColors.lilac,
  });

  final double size;
  final DogVisualState dogVisualState;
  final CatVisualState catVisualState;
  final double? borderRadius;
  final Color backgroundColor;

  @override
  Widget build(BuildContext context) {
    final petType = context.read<AppServices>().pet.pet?.petType ?? PetType.dog;
    final radius = borderRadius ?? size / 2;
    final cacheWidth = (size * MediaQuery.devicePixelRatioOf(context))
        .round()
        .clamp(1, 512);
    return Semantics(
      label: '宠物头像',
      image: true,
      child: ClipRRect(
        borderRadius: BorderRadius.circular(radius),
        child: ColoredBox(
          color: backgroundColor,
          child: SizedBox.square(
            dimension: size,
            child: AnimatedSwitcher(
              duration: const Duration(milliseconds: 200),
              switchInCurve: Curves.easeOutCubic,
              switchOutCurve: Curves.easeInCubic,
              child: Image(
                key: ValueKey(
                  petType == PetType.dog
                      ? 'dog-v2-avatar-${dogVisualState.name}'
                      : 'cat-v2-avatar-${catVisualState.name}',
                ),
                image: ResizeImage(
                  AssetImage(
                    petType == PetType.dog
                        ? DogAssetRegistry.avatarAsset(dogVisualState)
                        : CatAssetRegistryV2.avatarFor(catVisualState),
                  ),
                  width: cacheWidth,
                ),
                fit: BoxFit.cover,
                alignment: Alignment.topCenter,
                filterQuality: FilterQuality.medium,
                gaplessPlayback: true,
                errorBuilder: (_, _, _) => Image(
                  key: Key('${petType.name}-v2-avatar-fallback'),
                  image: ResizeImage(
                    AssetImage(
                      petType == PetType.dog
                          ? DogAssetRegistry.reference
                          : CatAssetRegistryV2.reference,
                    ),
                    width: cacheWidth,
                  ),
                  fit: BoxFit.cover,
                  alignment: Alignment.topCenter,
                  filterQuality: FilterQuality.medium,
                  errorBuilder: (_, _, _) => Center(
                    child: Icon(
                      Icons.pets,
                      key: Key('${petType.name}-v2-avatar-generic-fallback'),
                      color: AppColors.textSubtle,
                    ),
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}
