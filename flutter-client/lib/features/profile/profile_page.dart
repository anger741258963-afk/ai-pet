import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';

import '../../core/theme/app_theme.dart';
import '../../core/widgets/common_widgets.dart';
import '../auth/auth_state.dart';
import '../home/pet_state.dart';
import 'profile_overview_state.dart';
import 'profile_relationship_widgets.dart';

const _profileSectionSpacing = AppSpacing.lg;

class ProfilePage extends StatefulWidget {
  const ProfilePage({super.key});

  @override
  State<ProfilePage> createState() => _ProfilePageState();
}

class _ProfilePageState extends State<ProfilePage> {
  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    final auth = context.read<AuthState>();
    final overview = context.read<ProfileOverviewState>();
    if (auth.petNo != null && overview.overview == null && !overview.loading) {
      Future<void>.microtask(() => overview.load(auth.petNo!));
    }
  }

  Future<void> _refresh(BuildContext context) async {
    final petNo = context.read<AuthState>().petNo;
    if (petNo != null) await context.read<ProfileOverviewState>().load(petNo);
  }

  @override
  Widget build(BuildContext context) {
    final state = context.watch<ProfileOverviewState>();
    final overview = state.overview;
    final currentPet = context.watch<PetState>().pet;
    final petName = overview?.pet.name ?? currentPet?.name ?? '它';
    return AppScaffold(
      body: RefreshIndicator(
        onRefresh: () => _refresh(context),
        child: ListView(
          key: const Key('profile-page'),
          padding: const EdgeInsets.fromLTRB(
            AppSpacing.page,
            AppSpacing.lg,
            AppSpacing.page,
            AppSpacing.xxl,
          ),
          children: [
            PageHeader(
              title: '我和$petName',
              subtitle: '你们认识的日子，都慢慢放在这里。',
              trailing: Padding(
                padding: const EdgeInsets.only(top: AppSpacing.lg),
                child: IconButton(
                  key: const Key('profile-settings-entry'),
                  tooltip: '设置',
                  visualDensity: VisualDensity.compact,
                  iconSize: 20,
                  color: AppColors.secondaryText,
                  onPressed: () => context.push('/settings'),
                  icon: const Icon(Icons.settings_outlined),
                ),
              ),
            ),
            const SectionHeader(title: '我们的关系'),
            const SizedBox(height: AppSpacing.sm),
            RelationshipHero(
              loading: state.loading,
              error: state.error,
              pet: overview?.pet,
              growth: overview?.growth,
              onRetry: () => _refresh(context),
            ),
            const SizedBox(height: _profileSectionSpacing),
            SectionHeader(
              title: '我们的时光',
              actionLabel: '全部',
              onAction: () => context.push('/memories'),
            ),
            const SizedBox(height: AppSpacing.sm),
            LatestSharedMemoryPreview(
              memory: overview?.latestSharedMemory,
              onOpen: () => overview?.latestSharedMemory == null
                  ? context.push('/memories')
                  : context.push(
                      '/memories/${overview!.latestSharedMemory!.memoryId}',
                    ),
            ),
            const SizedBox(height: _profileSectionSpacing),
            SectionHeader(title: '关于$petName'),
            const SizedBox(height: AppSpacing.sm),
            AboutPetOverview(
              rememberedCount: overview?.growth.confirmedMemoryCount,
              preferences: overview?.preferences ?? const [],
              onOpenMemories: () => context.push('/profile/remembered'),
              onOpenPreferences: () => context.push('/profile/pet/preferences'),
            ),
          ],
        ),
      ),
    );
  }
}
