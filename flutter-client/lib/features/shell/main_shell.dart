import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';

import '../../core/theme/app_theme.dart';
import '../home/home_state.dart';
import '../home/event_presentation.dart';

class MainShell extends StatelessWidget {
  const MainShell({super.key, required this.navigationShell});

  final StatefulNavigationShell navigationShell;

  void _go(int index) {
    navigationShell.goBranch(
      index,
      initialLocation: index == navigationShell.currentIndex,
    );
  }

  @override
  Widget build(BuildContext context) {
    final home = context.watch<HomeState>();
    final event = const EventPresentationResolver().resolve(home.snapshot);
    // Generic proactive messages retain their existing unread behavior. Event
    // results become read only from the persisted server fact above.
    final unread =
        event.needsAdvice ||
        event.hasUnreadResult ||
        (home.state?.proactiveMessage != null &&
            event.state == EventPresentationState.none);
    return Scaffold(
      body: navigationShell,
      bottomNavigationBar: SafeArea(
        top: false,
        child: DecoratedBox(
          decoration: const BoxDecoration(
            color: AppColors.paper,
            border: Border(top: BorderSide(color: AppColors.border)),
          ),
          child: NavigationBar(
            key: const Key('primary-navigation-bar'),
            selectedIndex: navigationShell.currentIndex,
            onDestinationSelected: _go,
            destinations: [
              const NavigationDestination(
                icon: Icon(Icons.home_outlined),
                selectedIcon: Icon(Icons.home_rounded),
                label: '首页',
              ),
              NavigationDestination(
                icon: Badge(
                  isLabelVisible: unread,
                  smallSize: 7,
                  child: const Icon(Icons.chat_bubble_outline_rounded),
                ),
                selectedIcon: const Icon(Icons.chat_bubble_rounded),
                label: '聊天',
              ),
              const NavigationDestination(
                icon: Icon(Icons.person_outline_rounded),
                selectedIcon: Icon(Icons.person_rounded),
                label: '我的',
              ),
            ],
          ),
        ),
      ),
    );
  }
}
