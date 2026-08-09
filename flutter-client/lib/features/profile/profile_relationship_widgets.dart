import 'package:flutter/material.dart';

import '../../core/formatters/app_date_formatter.dart';
import '../../core/theme/app_theme.dart';
import '../../core/widgets/common_widgets.dart';
import '../../models/api_models.dart';

class RelationshipHero extends StatelessWidget {
  const RelationshipHero({
    super.key,
    required this.loading,
    required this.error,
    required this.pet,
    required this.growth,
    required this.onRetry,
  });

  final bool loading;
  final String? error;
  final ProfilePetOverviewView? pet;
  final ProfileGrowthOverviewView? growth;
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    if (pet == null) {
      return AppCard(
        child: loading
            ? const Text('正在读取你们的相处记录…')
            : Row(
                children: [
                  Expanded(child: Text(error ?? '暂时没有加载到你们的相处记录。')),
                  TextButton(onPressed: onRetry, child: const Text('重试')),
                ],
              ),
      );
    }
    final value = pet!;
    return AppCard(
      key: const Key('profile-relationship-overview'),
      color: AppColors.lilac,
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.center,
        children: [
          const ClipOval(
            child: PetAnimatedView(
              size: 84,
              showFrame: false,
              tapEnabled: false,
            ),
          ),
          const SizedBox(width: AppSpacing.md),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  value.name,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.titleLarge,
                ),
                const SizedBox(height: AppSpacing.xxs),
                Text(
                  '我们认识第 ${value.companionDays} 天',
                  style: Theme.of(context).textTheme.titleSmall,
                ),
                const SizedBox(height: AppSpacing.xxs),
                Text(
                  value.relationshipStageDisplayName,
                  key: const Key('relationship-stage'),
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.bodyMedium?.copyWith(
                    color: AppColors.secondaryText,
                  ),
                ),
                const SizedBox(height: AppSpacing.xs),
                Text(
                  relationshipEvidence(value, growth),
                  key: const Key('relationship-evidence-summary'),
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(
                    context,
                  ).textTheme.bodySmall?.copyWith(color: AppColors.subtleText),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

String relationshipEvidence(
  ProfilePetOverviewView pet,
  ProfileGrowthOverviewView? growth,
) {
  final shared = growth?.sharedMemoryCount;
  final remembered = growth?.confirmedMemoryCount;
  if (shared == null || remembered == null) {
    return pet.relationshipStageDescription.isEmpty
        ? '你们的故事正在慢慢积累。'
        : pet.relationshipStageDescription;
  }
  return '$shared 段共同回忆 · $remembered 件记忆';
}

class LatestSharedMemoryPreview extends StatelessWidget {
  const LatestSharedMemoryPreview({
    super.key,
    required this.memory,
    required this.onOpen,
  });

  final ProfileSharedMemoryPreviewView? memory;
  final VoidCallback onOpen;

  @override
  Widget build(BuildContext context) {
    final value = memory;
    if (value == null) {
      return const _RelationshipEmptyPreview(
        key: Key('profile-shared-memory-empty'),
        icon: Icons.auto_awesome_outlined,
        title: '你们还没有留下共同回忆。',
        message: '发生一些值得记住的事后，它会慢慢出现在这里。',
      );
    }
    return AppCard(
      key: const Key('profile-latest-shared-memory'),
      padding: EdgeInsets.zero,
      child: InkWell(
        borderRadius: BorderRadius.circular(AppRadii.large),
        onTap: onOpen,
        child: Padding(
          padding: const EdgeInsets.all(AppSpacing.md),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  const Icon(
                    Icons.auto_awesome_outlined,
                    color: AppColors.lavender,
                  ),
                  const Spacer(),
                  if (value.occurredAt != null)
                    Text(
                      AppDateFormatter.monthDay(value.occurredAt!),
                      style: Theme.of(context).textTheme.bodySmall,
                    ),
                ],
              ),
              const SizedBox(height: AppSpacing.xs),
              Row(
                children: [
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          value.title,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: Theme.of(context).textTheme.titleMedium,
                        ),
                        if (value.displaySummary.isNotEmpty) ...[
                          const SizedBox(height: AppSpacing.xxs),
                          Text(
                            value.displaySummary,
                            key: const Key('profile-shared-memory-summary'),
                            maxLines: 2,
                            overflow: TextOverflow.ellipsis,
                            style: Theme.of(context).textTheme.bodyMedium,
                          ),
                        ],
                      ],
                    ),
                  ),
                  const SizedBox(width: AppSpacing.sm),
                  const Icon(Icons.chevron_right_rounded),
                ],
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class AboutPetOverview extends StatelessWidget {
  const AboutPetOverview({
    super.key,
    required this.rememberedCount,
    required this.preferences,
    required this.onOpenMemories,
    required this.onOpenPreferences,
  });

  final int? rememberedCount;
  final List<PetPreferenceView> preferences;
  final VoidCallback onOpenMemories;
  final VoidCallback onOpenPreferences;

  @override
  Widget build(BuildContext context) {
    final preferenceSummary = preferences
        .map(preferencePreviewText)
        .where((value) => value.isNotEmpty)
        .take(2)
        .join(' · ');
    return Material(
      key: const Key('profile-about-pet'),
      color: Theme.of(context).colorScheme.surface.withValues(alpha: .62),
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(AppRadii.large),
        side: BorderSide(color: AppColors.border.withValues(alpha: .7)),
      ),
      clipBehavior: Clip.antiAlias,
      child: Column(
        children: [
          _AboutPetEntry(
            key: const Key('profile-remembered-entry'),
            icon: Icons.psychology_alt_outlined,
            title: '它记得的事',
            subtitle: rememberedCount == null
                ? '正在整理你们确认过的记忆'
                : rememberedCount! <= 0
                ? '还在慢慢了解你'
                : '记住了关于你的 $rememberedCount 件事',
            onTap: onOpenMemories,
          ),
          const Divider(height: 1),
          _AboutPetEntry(
            key: const Key('profile-preferences-entry'),
            icon: Icons.favorite_outline_rounded,
            title: '它的喜好',
            subtitle: preferenceSummary.isEmpty
                ? '相处久一点会慢慢发现'
                : preferenceSummary,
            subtitleKey: const Key('profile-preference-summary'),
            onTap: onOpenPreferences,
          ),
        ],
      ),
    );
  }
}

String preferencePreviewText(PetPreferenceView preference) {
  final text = preference.text.trim();
  if (text.isEmpty || text.startsWith('喜欢') || text.startsWith('不太喜欢')) {
    return text;
  }
  return preference.level == 'DISLIKE' ? '不太喜欢$text' : '喜欢$text';
}

class _AboutPetEntry extends StatelessWidget {
  const _AboutPetEntry({
    super.key,
    required this.icon,
    required this.title,
    required this.subtitle,
    required this.onTap,
    this.subtitleKey,
  });

  final IconData icon;
  final String title;
  final String subtitle;
  final VoidCallback onTap;
  final Key? subtitleKey;

  @override
  Widget build(BuildContext context) => Semantics(
    button: true,
    label: '$title，$subtitle',
    child: ListTile(
      leading: Icon(icon, color: AppColors.lavenderDark),
      title: Text(title),
      subtitle: Text(
        subtitle,
        key: subtitleKey,
        maxLines: 1,
        overflow: TextOverflow.ellipsis,
      ),
      trailing: const Icon(Icons.chevron_right_rounded),
      onTap: onTap,
    ),
  );
}

class _RelationshipEmptyPreview extends StatelessWidget {
  const _RelationshipEmptyPreview({
    super.key,
    required this.icon,
    required this.title,
    required this.message,
  });

  final IconData icon;
  final String title;
  final String message;

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.symmetric(vertical: AppSpacing.sm),
    child: Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Icon(icon, color: AppColors.lavender),
        const SizedBox(width: AppSpacing.md),
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(title, style: Theme.of(context).textTheme.titleSmall),
              const SizedBox(height: AppSpacing.xxs),
              Text(message, style: Theme.of(context).textTheme.bodySmall),
            ],
          ),
        ),
      ],
    ),
  );
}
