import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../../core/theme/app_theme.dart';
import '../../core/widgets/common_widgets.dart';
import 'bootstrap_state.dart';

class BootstrapPage extends StatefulWidget {
  const BootstrapPage({super.key});

  @override
  State<BootstrapPage> createState() => _BootstrapPageState();
}

class _BootstrapPageState extends State<BootstrapPage> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      context.read<PetAnimationController>().showWatchingUser();
      context.read<BootstrapState>().initialize();
    });
  }

  Future<void> _retry() => context.read<BootstrapState>().retry();

  @override
  Widget build(BuildContext context) {
    final state = context.watch<BootstrapState>();
    return AppScaffold(
      body: Padding(
        padding: const EdgeInsets.fromLTRB(
          AppSpacing.page,
          AppSpacing.xl,
          AppSpacing.page,
          AppSpacing.lg,
        ),
        child: Column(
          children: [
            const Spacer(),
            Text(
              'VirtualAIPet',
              key: const Key('splash-title'),
              style: Theme.of(context).textTheme.displaySmall,
            ),
            const SizedBox(height: AppSpacing.xs),
            Text(
              '一只会主动找你、记得你的 AI 宠物',
              textAlign: TextAlign.center,
              style: Theme.of(context).textTheme.bodyLarge,
            ),
            const SizedBox(height: AppSpacing.xl),
            const PetAnimatedView(size: 278, borderRadius: AppRadii.xlarge),
            const Spacer(),
            if (state.error == null) ...[
              const CircularProgressIndicator(strokeWidth: 3),
              const SizedBox(height: AppSpacing.sm),
              Text(
                state.loading ? '正在回到它身边…' : '准备好了',
                style: Theme.of(context).textTheme.bodyMedium,
              ),
            ] else
              ErrorState(message: state.error!, onRetry: _retry),
            const SizedBox(height: AppSpacing.xl),
          ],
        ),
      ),
    );
  }
}
