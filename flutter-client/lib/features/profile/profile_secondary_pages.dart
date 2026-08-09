import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';

import '../../core/theme/app_theme.dart';
import '../../core/widgets/common_widgets.dart';
import '../../models/api_models.dart';
import '../../services/app_services.dart';
import '../auth/auth_state.dart';
import '../home/pet_state.dart';
import 'profile_overview_state.dart';

class PetPreferencesPage extends StatefulWidget {
  const PetPreferencesPage({super.key});

  @override
  State<PetPreferencesPage> createState() => _PetPreferencesPageState();
}

class _PetPreferencesPageState extends State<PetPreferencesPage> {
  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    final petNo = context.read<AuthState>().petNo;
    final state = context.read<ProfileOverviewState>();
    if (petNo != null && state.overview == null && !state.loading) {
      Future<void>.microtask(() => state.load(petNo));
    }
  }

  @override
  Widget build(BuildContext context) {
    final petNo = context.read<AuthState>().petNo;
    final state = context.watch<ProfileOverviewState>();
    final preferences =
        state.overview?.preferences ?? const <PetPreferenceView>[];
    return SecondaryPageScaffold(
      title: '它的喜好',
      fallbackLocation: '/profile',
      body: RefreshIndicator(
        onRefresh: () async {
          if (petNo != null) await state.load(petNo);
        },
        child: ListView(
          key: const Key('pet-preferences-page'),
          padding: const EdgeInsets.all(AppSpacing.page),
          children: [
            if (state.loading && state.overview == null)
              const LoadingState(message: '正在整理它已经表现出的喜好…')
            else if (state.error != null && state.overview == null)
              ErrorState(
                message: state.error!,
                onRetry: () {
                  if (petNo != null) state.load(petNo);
                },
              )
            else if (preferences.isEmpty)
              const EmptyState(title: '还没有稳定的喜好', message: '相处久一点，你会慢慢发现它喜欢什么。')
            else ...[
              if (preferences.any((item) => item.level == 'LIKE')) ...[
                const SectionHeader(title: '它喜欢'),
                const SizedBox(height: AppSpacing.sm),
                _PreferenceList(
                  items: preferences
                      .where((item) => item.level == 'LIKE')
                      .toList(),
                  icon: Icons.favorite_outline_rounded,
                ),
              ],
              if (preferences.any((item) => item.level == 'DISLIKE')) ...[
                const SizedBox(height: AppSpacing.section),
                const SectionHeader(title: '它不太喜欢'),
                const SizedBox(height: AppSpacing.sm),
                _PreferenceList(
                  items: preferences
                      .where((item) => item.level == 'DISLIKE')
                      .toList(),
                  icon: Icons.remove_circle_outline_rounded,
                ),
              ],
            ],
          ],
        ),
      ),
    );
  }
}

class _PreferenceList extends StatelessWidget {
  const _PreferenceList({required this.items, required this.icon});

  final List<PetPreferenceView> items;
  final IconData icon;

  @override
  Widget build(BuildContext context) => AppCard(
    child: Column(
      children: [
        for (var index = 0; index < items.length; index++) ...[
          Row(
            key: Key('pet-preference-${items[index].id ?? index}'),
            children: [
              Icon(icon, size: 18, color: AppColors.lavenderDark),
              const SizedBox(width: AppSpacing.sm),
              Expanded(child: Text(items[index].text)),
            ],
          ),
          if (index < items.length - 1) const Divider(height: AppSpacing.lg),
        ],
      ],
    ),
  );
}

class EditPetPage extends StatefulWidget {
  const EditPetPage({super.key});

  @override
  State<EditPetPage> createState() => _EditPetPageState();
}

class _EditPetPageState extends State<EditPetPage> {
  late final TextEditingController name;
  late final String originalName;
  bool editingName = false;

  @override
  void initState() {
    super.initState();
    originalName = context.read<PetState>().pet?.name ?? '';
    name = TextEditingController(text: originalName)..addListener(_refresh);
  }

  void _refresh() => setState(() {});

  bool get canSave {
    final next = name.text.trim();
    return next.isNotEmpty && next.length <= 16 && next != originalName;
  }

  @override
  void dispose() {
    name.removeListener(_refresh);
    name.dispose();
    super.dispose();
  }

  Future<void> save() async {
    final petNo = context.read<AuthState>().petNo;
    final pet = context.read<PetState>();
    if (petNo == null || !canSave || pet.loading) return;
    final success = await pet.rename(petNo, name.text);
    if (!mounted) return;
    if (success) {
      await context.read<ProfileOverviewState>().load(petNo);
      if (!mounted) return;
      context.pop();
    } else {
      ScaffoldMessenger.of(
        context,
      ).showSnackBar(SnackBar(content: Text(pet.error ?? '宠物名称暂时没有保存')));
    }
  }

  @override
  Widget build(BuildContext context) {
    final pet = context.watch<PetState>();
    final overview = context.watch<ProfileOverviewState>().overview;
    final type = pet.pet?.petType.label ?? '暂未记录';
    final personality =
        overview?.pet.personalityDisplayName ?? pet.pet?.personality ?? '暂未记录';
    return SecondaryPageScaffold(
      title: '宠物资料',
      fallbackLocation: '/profile',
      body: ListView(
        key: const Key('edit-pet-page'),
        padding: const EdgeInsets.all(AppSpacing.page),
        children: [
          const Center(
            child: PetAnimatedView(
              size: 124,
              showFrame: false,
              tapEnabled: false,
            ),
          ),
          const SizedBox(height: AppSpacing.sm),
          Text(
            pet.pet?.name ?? originalName,
            textAlign: TextAlign.center,
            style: Theme.of(context).textTheme.headlineSmall,
          ),
          const SizedBox(height: AppSpacing.xxs),
          Text(
            '$type · $personality',
            textAlign: TextAlign.center,
            style: Theme.of(context).textTheme.bodyMedium,
          ),
          const SizedBox(height: AppSpacing.lg),
          AppCard(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                if (editingName) ...[
                  TextField(
                    key: const Key('edit-pet-name'),
                    controller: name,
                    maxLength: 16,
                    autofocus: true,
                    decoration: const InputDecoration(labelText: '名字'),
                  ),
                  const SizedBox(height: AppSpacing.sm),
                  PrimaryButton(
                    key: const Key('save-pet-name'),
                    label: '保存',
                    loading: pet.loading,
                    onPressed: pet.loading || !canSave ? null : save,
                  ),
                  const SizedBox(height: AppSpacing.xs),
                  Center(
                    child: TextButton(
                      onPressed: pet.loading
                          ? null
                          : () {
                              name.text = originalName;
                              setState(() => editingName = false);
                            },
                      child: const Text('取消修改'),
                    ),
                  ),
                ] else
                  _PetProfileRow(
                    label: '名字',
                    value: pet.pet?.name ?? originalName,
                    action: TextButton(
                      key: const Key('edit-pet-name-action'),
                      onPressed: () => setState(() => editingName = true),
                      child: const Text('修改'),
                    ),
                  ),
                const Divider(height: AppSpacing.xl),
                _PetProfileRow(label: '类型', value: type),
                const Divider(height: AppSpacing.xl),
                _PetProfileRow(label: '性格', value: personality),
                const SizedBox(height: AppSpacing.sm),
                Text(
                  '领养时选择的性格暂时不能修改。',
                  style: Theme.of(context).textTheme.bodySmall,
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _PetProfileRow extends StatelessWidget {
  const _PetProfileRow({required this.label, required this.value, this.action});

  final String label;
  final String value;
  final Widget? action;

  @override
  Widget build(BuildContext context) => Row(
    children: [
      SizedBox(
        width: 52,
        child: Text(label, style: Theme.of(context).textTheme.bodySmall),
      ),
      Expanded(
        child: Text(value, style: Theme.of(context).textTheme.titleSmall),
      ),
      ?action,
    ],
  );
}

class PrivacyDataPage extends StatelessWidget {
  const PrivacyDataPage({super.key});

  @override
  Widget build(BuildContext context) => SecondaryPageScaffold(
    title: '数据与隐私',
    fallbackLocation: '/profile',
    body: ListView(
      key: const Key('privacy-data-page'),
      padding: const EdgeInsets.all(AppSpacing.page),
      children: [
        const AppCard(
          child: Text('我们会保存宠物资料、聊天记录与共同回忆，用于保持连续的陪伴体验。登录凭证保存在设备的安全存储中。'),
        ),
        const SizedBox(height: AppSpacing.md),
        SecondaryButton(
          label: '查看隐私政策',
          onPressed: () => context.push('/legal/privacy'),
        ),
        const SizedBox(height: AppSpacing.sm),
        SecondaryButton(
          label: '查看用户协议',
          onPressed: () => context.push('/legal/terms'),
        ),
      ],
    ),
  );
}

class AccountSettingsPage extends StatelessWidget {
  const AccountSettingsPage({super.key});

  @override
  Widget build(BuildContext context) {
    final auth = context.watch<AuthState>();
    final userNo = auth.userNo;
    final abbreviated = userNo == null || userNo.length <= 10
        ? userNo
        : '${userNo.substring(0, 6)}…${userNo.substring(userNo.length - 4)}';
    return SecondaryPageScaffold(
      title: '账号与安全',
      fallbackLocation: '/profile',
      body: ListView(
        key: const Key('account-settings-page'),
        padding: const EdgeInsets.all(AppSpacing.page),
        children: [
          AppCard(
            child: Row(
              children: [
                const Icon(Icons.badge_outlined),
                const SizedBox(width: AppSpacing.md),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [const Text('账号标识'), Text(abbreviated ?? '暂无')],
                  ),
                ),
                IconButton(
                  tooltip: '复制账号标识',
                  onPressed: userNo == null
                      ? null
                      : () async {
                          await Clipboard.setData(ClipboardData(text: userNo));
                          if (context.mounted) {
                            ScaffoldMessenger.of(context).showSnackBar(
                              const SnackBar(content: Text('已复制账号标识')),
                            );
                          }
                        },
                  icon: const Icon(Icons.copy_outlined),
                ),
              ],
            ),
          ),
          const SizedBox(height: AppSpacing.md),
          AppCard(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text('登录方式', style: Theme.of(context).textTheme.titleSmall),
                const SizedBox(height: AppSpacing.xs),
                Text(auth.mockAccount == null ? '设备登录' : '密码登录'),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class AboutPetPage extends StatelessWidget {
  const AboutPetPage({super.key});

  @override
  Widget build(BuildContext context) => SecondaryPageScaffold(
    title: '关于 Virtual AI Pet',
    fallbackLocation: '/profile',
    body: ListView(
      key: const Key('about-page'),
      padding: const EdgeInsets.all(AppSpacing.page),
      children: [
        AppCard(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                'Virtual AI Pet ${context.read<AppServices>().config.appVersion}',
              ),
              const SizedBox(height: AppSpacing.sm),
              const Text('一只会主动找你、记得你、拥有连续故事的 AI 宠物。'),
            ],
          ),
        ),
        const SizedBox(height: AppSpacing.md),
        SecondaryButton(
          label: '查看用户协议',
          onPressed: () => context.push('/legal/terms'),
        ),
        const SizedBox(height: AppSpacing.sm),
        SecondaryButton(
          label: '查看隐私政策',
          onPressed: () => context.push('/legal/privacy'),
        ),
      ],
    ),
  );
}
