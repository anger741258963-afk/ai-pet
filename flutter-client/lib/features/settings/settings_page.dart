import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:intl/intl.dart';
import 'package:provider/provider.dart';

import '../../core/theme/app_theme.dart';
import '../../core/widgets/common_widgets.dart';
import '../../services/app_services.dart';
import '../auth/auth_state.dart';

class SettingsPage extends StatefulWidget {
  const SettingsPage({super.key});
  @override
  State<SettingsPage> createState() => _SettingsPageState();
}

class _SettingsPageState extends State<SettingsPage> {
  final clockController = TextEditingController();
  String? result;
  bool busy = false;

  @override
  void initState() {
    super.initState();
    clockController.text = DateTime.now().toIso8601String();
  }

  @override
  void dispose() {
    clockController.dispose();
    super.dispose();
  }

  Future<void> action(Future<String> Function() operation) async {
    setState(() {
      busy = true;
      result = null;
    });
    try {
      final message = await operation();
      if (mounted) setState(() => result = message);
    } catch (failure) {
      if (mounted) setState(() => result = failure.toString());
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final services = context.read<AppServices>();
    final auth = context.watch<AuthState>();
    return SecondaryPageScaffold(
      title: '设置',
      fallbackLocation: '/profile',
      body: ListView(
        padding: const EdgeInsets.all(20),
        children: [
          WarmCard(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Text('账号', style: Theme.of(context).textTheme.titleLarge),
                const SizedBox(height: 8),
                Text(auth.isAuthenticated ? '已安全登录' : '未登录'),
                const SizedBox(height: 14),
                OutlinedButton.icon(
                  onPressed: busy
                      ? null
                      : () async {
                          await context.read<AuthState>().clearAuthentication();
                          if (context.mounted) context.go('/login');
                        },
                  icon: const Icon(Icons.logout),
                  label: const Text('退出或切换账号'),
                ),
              ],
            ),
          ),
          if (services.config.isDevelopment) ...[
            const SizedBox(height: 16),
            WarmCard(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  Text('开发调试', style: Theme.of(context).textTheme.titleLarge),
                  const SizedBox(height: 8),
                  Text('环境：${services.config.environment}'),
                  Text('后端：${services.config.apiBaseUrl}'),
                  const Text('认证：Bearer Token 已隐藏，不会写入日志'),
                  const SizedBox(height: 14),
                  OutlinedButton(
                    onPressed: busy
                        ? null
                        : () => action(() async {
                            final health = await services.gateway.health();
                            return 'Health：${health.status}';
                          }),
                    child: const Text('Health 检查'),
                  ),
                  OutlinedButton(
                    onPressed: busy || auth.petNo == null
                        ? null
                        : () => action(() async {
                            final state = await services.gateway.advance(
                              auth.petNo!,
                            );
                            services.home.useState(state);
                            return '时间已推进 10 分钟';
                          }),
                    child: const Text('推进时间 10 分钟'),
                  ),
                  const SizedBox(height: 8),
                  TextField(
                    controller: clockController,
                    decoration: const InputDecoration(
                      labelText: 'DevClock ISO 时间',
                    ),
                  ),
                  const SizedBox(height: 8),
                  Row(
                    children: [
                      Expanded(
                        child: OutlinedButton(
                          onPressed: busy
                              ? null
                              : () => action(() async {
                                  final value = await services.gateway
                                      .setDevClock(clockController.text.trim());
                                  return 'DevClock：${value ?? '已设置'}';
                                }),
                          child: const Text('设置时钟'),
                        ),
                      ),
                      const SizedBox(width: 8),
                      Expanded(
                        child: OutlinedButton(
                          onPressed: busy
                              ? null
                              : () => action(() async {
                                  await services.gateway.resetDevClock();
                                  return 'DevClock 已重置';
                                }),
                          child: const Text('重置时钟'),
                        ),
                      ),
                    ],
                  ),
                  OutlinedButton(
                    onPressed: busy || auth.petNo == null
                        ? null
                        : () => action(() async {
                            final date = DateFormat(
                              'yyyy-MM-dd',
                            ).format(DateTime.now());
                            await services.gateway.generateDiary(
                              auth.petNo!,
                              date,
                            );
                            await services.diary.load(auth.petNo!);
                            return '已请求生成 $date 的日记';
                          }),
                    child: const Text('生成或刷新今日日记'),
                  ),
                  OutlinedButton(
                    onPressed: busy || auth.petNo == null
                        ? null
                        : () => action(() async {
                            final usage = await services.gateway.aiUsage(
                              auth.petNo!,
                            );
                            return '今日已记录 ${usage.requestCount} 次生成请求';
                          }),
                    child: const Text('查看每日额度使用'),
                  ),
                  if (result != null) ...[
                    const SizedBox(height: 8),
                    Text(
                      result!,
                      key: const Key('dev-result'),
                      style: const TextStyle(color: AppColors.pine),
                    ),
                  ],
                ],
              ),
            ),
          ],
        ],
      ),
    );
  }
}
