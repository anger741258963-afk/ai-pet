import 'package:flutter/material.dart';

import '../../pet/view/pet_animated_view.dart';
import '../theme/app_theme.dart';
import 'app_components.dart';

export '../../pet/animation/pet_animation_controller.dart';
export '../../pet/animation/pet_animation_state.dart';
export '../../pet/view/pet_animated_view.dart';
export 'app_components.dart';

class PageHeader extends StatelessWidget {
  const PageHeader({
    super.key,
    required this.title,
    required this.subtitle,
    this.trailing,
  });

  final String title;
  final String subtitle;
  final Widget? trailing;

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.fromLTRB(
      AppSpacing.page,
      AppSpacing.lg,
      AppSpacing.page,
      AppSpacing.md,
    ),
    child: Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const Text(
                'VIRTUAL AI PET',
                style: TextStyle(
                  color: AppColors.lavender,
                  fontSize: 12,
                  fontWeight: FontWeight.w700,
                  letterSpacing: 1.2,
                ),
              ),
              const SizedBox(height: AppSpacing.sm),
              Text(title, style: Theme.of(context).textTheme.headlineMedium),
              const SizedBox(height: AppSpacing.xs),
              Text(subtitle, style: Theme.of(context).textTheme.bodyMedium),
            ],
          ),
        ),
        ...trailing == null ? const <Widget>[] : <Widget>[trailing!],
      ],
    ),
  );
}

class WarmCard extends StatelessWidget {
  const WarmCard({
    super.key,
    required this.child,
    this.padding = const EdgeInsets.all(AppSpacing.lg),
  });

  final Widget child;
  final EdgeInsets padding;

  @override
  Widget build(BuildContext context) => AppCard(padding: padding, child: child);
}

class PetVisual extends StatelessWidget {
  const PetVisual({super.key, this.compact = false, this.onTap});

  final bool compact;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) => PetAnimatedView(
    size: compact ? 112 : 220,
    borderRadius: compact ? AppRadii.large : AppRadii.xlarge,
    onTap: onTap,
  );
}

class LoadingView extends StatelessWidget {
  const LoadingView({super.key, this.message = '正在点亮湖边小屋…'});

  final String message;

  @override
  Widget build(BuildContext context) => LoadingState(message: message);
}

class ErrorView extends StatelessWidget {
  const ErrorView({super.key, required this.message, required this.onRetry});

  final String message;
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) =>
      ErrorState(message: message, onRetry: onRetry);
}

class EmptyView extends StatelessWidget {
  const EmptyView({super.key, required this.title, required this.message});

  final String title;
  final String message;

  @override
  Widget build(BuildContext context) =>
      EmptyState(title: title, message: message);
}
