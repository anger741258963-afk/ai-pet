import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:go_router/go_router.dart';

import '../../models/api_models.dart';
import '../../models/pet_type.dart';
import '../../pet/animation/dog/dog_visible_bounds.dart';
import '../../pet/animation/cat/cat_visible_bounds.dart';
import '../../pet/animation/pet_animation_state.dart';
import '../../pet/config/pet_visual_config.dart';
import '../../pet/view/pet_animated_view.dart';
import '../../pet/view/pet_avatar_view.dart';
import '../../pet/visual/dog_visual_state.dart';
import '../../pet/visual/cat_visual_state.dart';
import '../formatters/app_date_formatter.dart';
import '../theme/app_theme.dart';

class AppScaffold extends StatelessWidget {
  const AppScaffold({
    super.key,
    required this.body,
    this.title,
    this.actions,
    this.leading,
    this.bottomNavigationBar,
    this.floatingActionButton,
    this.resizeToAvoidBottomInset = true,
    this.safeTop = true,
  });

  final Widget body;
  final String? title;
  final List<Widget>? actions;
  final Widget? leading;
  final Widget? bottomNavigationBar;
  final Widget? floatingActionButton;
  final bool resizeToAvoidBottomInset;
  final bool safeTop;

  @override
  Widget build(BuildContext context) => AnnotatedRegion<SystemUiOverlayStyle>(
    value: SystemUiOverlayStyle.dark,
    child: Scaffold(
      resizeToAvoidBottomInset: resizeToAvoidBottomInset,
      appBar: title == null
          ? null
          : AppBar(title: Text(title!), leading: leading, actions: actions),
      body: SafeArea(top: safeTop && title == null, child: body),
      bottomNavigationBar: bottomNavigationBar,
      floatingActionButton: floatingActionButton,
    ),
  );
}

class SecondaryPageScaffold extends StatelessWidget {
  const SecondaryPageScaffold({
    super.key,
    required this.title,
    required this.body,
    required this.fallbackLocation,
    this.actions,
    this.resizeToAvoidBottomInset = true,
  });

  final String title;
  final Widget body;
  final String fallbackLocation;
  final List<Widget>? actions;
  final bool resizeToAvoidBottomInset;

  void _back(BuildContext context) {
    if (context.canPop()) {
      context.pop();
    } else {
      context.go(fallbackLocation);
    }
  }

  @override
  Widget build(BuildContext context) {
    final canPop = context.canPop();
    return PopScope(
      canPop: canPop,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop && !canPop) context.go(fallbackLocation);
      },
      child: AnnotatedRegion<SystemUiOverlayStyle>(
        value: SystemUiOverlayStyle.dark,
        child: Scaffold(
          resizeToAvoidBottomInset: resizeToAvoidBottomInset,
          appBar: AppBar(
            automaticallyImplyLeading: false,
            leading: IconButton(
              key: const Key('secondary-back-button'),
              tooltip: '返回',
              onPressed: () => _back(context),
              icon: const Icon(Icons.arrow_back_ios_new_rounded),
            ),
            title: Text(title),
            actions: actions,
          ),
          body: SafeArea(top: false, child: body),
        ),
      ),
    );
  }
}

class PrimaryButton extends StatelessWidget {
  const PrimaryButton({
    super.key,
    required this.label,
    required this.onPressed,
    this.icon,
    this.loading = false,
    this.progressKey,
  });

  final String label;
  final VoidCallback? onPressed;
  final IconData? icon;
  final bool loading;
  final Key? progressKey;

  @override
  Widget build(BuildContext context) => SizedBox(
    width: double.infinity,
    child: ElevatedButton(
      onPressed: loading ? null : onPressed,
      child: loading
          ? SizedBox.square(
              key: progressKey,
              dimension: 20,
              child: const CircularProgressIndicator(
                strokeWidth: 2.4,
                color: Colors.white,
              ),
            )
          : Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                if (icon != null) ...[
                  Icon(icon, size: 20),
                  const SizedBox(width: AppSpacing.xs),
                ],
                Text(label),
              ],
            ),
    ),
  );
}

class SecondaryButton extends StatelessWidget {
  const SecondaryButton({
    super.key,
    required this.label,
    required this.onPressed,
    this.icon,
  });

  final String label;
  final VoidCallback? onPressed;
  final IconData? icon;

  @override
  Widget build(BuildContext context) => SizedBox(
    width: double.infinity,
    child: OutlinedButton(
      onPressed: onPressed,
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          if (icon != null) ...[
            Icon(icon, size: 20),
            const SizedBox(width: AppSpacing.xs),
          ],
          Text(label),
        ],
      ),
    ),
  );
}

class AppCard extends StatelessWidget {
  const AppCard({
    super.key,
    required this.child,
    this.padding = const EdgeInsets.all(AppSpacing.lg),
    this.color = AppColors.paper,
    this.onTap,
  });

  final Widget child;
  final EdgeInsets padding;
  final Color color;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) => DecoratedBox(
    decoration: BoxDecoration(
      color: color,
      borderRadius: BorderRadius.circular(AppRadii.large),
      border: Border.all(color: AppColors.border),
      boxShadow: AppShadows.card,
    ),
    child: Material(
      color: Colors.transparent,
      borderRadius: BorderRadius.circular(AppRadii.large),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: Padding(padding: padding, child: child),
      ),
    ),
  );
}

class LoadingState extends StatelessWidget {
  const LoadingState({super.key, this.message = '正在准备它的小世界…'});

  final String message;

  @override
  Widget build(BuildContext context) => Center(
    child: Padding(
      padding: const EdgeInsets.all(AppSpacing.xxl),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          const CircularProgressIndicator(strokeWidth: 3),
          const SizedBox(height: AppSpacing.lg),
          Text(
            message,
            textAlign: TextAlign.center,
            style: Theme.of(context).textTheme.titleMedium,
          ),
        ],
      ),
    ),
  );
}

class EmptyState extends StatelessWidget {
  const EmptyState({
    super.key,
    required this.title,
    required this.message,
    this.icon = Icons.auto_awesome_rounded,
    this.actionLabel,
    this.onAction,
  });

  final String title;
  final String message;
  final IconData icon;
  final String? actionLabel;
  final VoidCallback? onAction;

  @override
  Widget build(BuildContext context) => Center(
    child: Padding(
      padding: const EdgeInsets.all(AppSpacing.xxl),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          DecoratedBox(
            decoration: const BoxDecoration(
              color: AppColors.lilac,
              shape: BoxShape.circle,
            ),
            child: Padding(
              padding: const EdgeInsets.all(AppSpacing.md),
              child: Icon(icon, color: AppColors.lavenderDark, size: 34),
            ),
          ),
          const SizedBox(height: AppSpacing.lg),
          Text(
            title,
            textAlign: TextAlign.center,
            style: Theme.of(context).textTheme.titleLarge,
          ),
          const SizedBox(height: AppSpacing.xs),
          Text(message, textAlign: TextAlign.center),
          if (actionLabel != null && onAction != null) ...[
            const SizedBox(height: AppSpacing.lg),
            OutlinedButton(onPressed: onAction, child: Text(actionLabel!)),
          ],
        ],
      ),
    ),
  );
}

class ErrorState extends StatelessWidget {
  const ErrorState({super.key, required this.message, required this.onRetry});

  final String message;
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) => Center(
    child: Padding(
      padding: const EdgeInsets.all(AppSpacing.xl),
      child: AppCard(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            const Icon(
              Icons.cloud_off_rounded,
              size: 44,
              color: AppColors.error,
            ),
            const SizedBox(height: AppSpacing.md),
            Text(
              '暂时没能连上它的世界',
              textAlign: TextAlign.center,
              style: Theme.of(context).textTheme.titleLarge,
            ),
            const SizedBox(height: AppSpacing.xs),
            Text(message, textAlign: TextAlign.center),
            const SizedBox(height: AppSpacing.lg),
            OutlinedButton(onPressed: onRetry, child: const Text('再试一次')),
          ],
        ),
      ),
    ),
  );
}

class PetStatusChip extends StatelessWidget {
  const PetStatusChip({
    super.key,
    required this.label,
    this.icon = Icons.circle,
    this.color = AppColors.lavender,
  });

  final String label;
  final IconData icon;
  final Color color;

  @override
  Widget build(BuildContext context) => Container(
    padding: const EdgeInsets.symmetric(
      horizontal: AppSpacing.sm,
      vertical: AppSpacing.xs,
    ),
    decoration: BoxDecoration(
      color: color.withValues(alpha: 0.1),
      borderRadius: BorderRadius.circular(AppRadii.pill),
    ),
    child: ConstrainedBox(
      constraints: const BoxConstraints(maxWidth: 240),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(icon, size: AppSizes.statusIcon, color: color),
          const SizedBox(width: AppSpacing.xs),
          Flexible(
            child: Text(
              label,
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              style: Theme.of(
                context,
              ).textTheme.labelMedium?.copyWith(color: color),
            ),
          ),
        ],
      ),
    ),
  );
}

class PetStatusSummary extends StatelessWidget {
  const PetStatusSummary({
    super.key,
    required this.summary,
    this.onDarkSurface = false,
  });

  final String summary;
  final bool onDarkSurface;

  @override
  Widget build(BuildContext context) {
    final locationColor = onDarkSurface
        ? AppColors.onPetStageMuted
        : AppColors.primary;
    return Container(
      key: const Key('home-status-bar'),
      margin: const EdgeInsets.symmetric(horizontal: AppSpacing.xs),
      padding: const EdgeInsets.symmetric(
        horizontal: AppSpacing.xs,
        vertical: AppSpacing.xxs,
      ),
      decoration: BoxDecoration(
        color: onDarkSurface ? const Color(0xA6000000) : AppColors.surfaceMuted,
        borderRadius: BorderRadius.circular(AppRadii.pill),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(
            Icons.place_outlined,
            size: AppSizes.statusIcon,
            color: locationColor,
          ),
          const SizedBox(width: AppSpacing.xxs),
          Flexible(
            child: Text(
              summary,
              key: const Key('home-environment-summary'),
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              style: Theme.of(
                context,
              ).textTheme.labelMedium?.copyWith(color: locationColor),
            ),
          ),
        ],
      ),
    );
  }
}

class PetHeroCard extends StatelessWidget {
  const PetHeroCard({
    super.key,
    required this.speech,
    required this.environmentSummary,
    required this.onPetTap,
    this.onSpeechTap,
    this.backgroundAssetPath,
    this.backgroundAlignment = Alignment.center,
    this.petAnchor = const Alignment(-0.48, -0.08),
    this.petWidthFactor = .34,
    this.dogVisibleHeightFactor = .54,
    this.catVisibleHeightFactor = .54,
    this.speechBubbleAnchor = const Alignment(0.97, -0.56),
    this.statusAnchor = Alignment.bottomCenter,
    this.petVisualScale = 1,
    this.petVisualOffset = Offset.zero,
    this.petFeedbackScale = 1,
    this.petFeedbackOffset = Offset.zero,
    this.sceneOverlay,
    this.visualStateOverride,
    this.dogVisualState,
    this.dogReactionIntensity = DogReactionIntensity.fresh,
    this.dogAmbientTone = DogAmbientTone.day,
    this.catVisualState,
    this.catReactionIntensity = CatReactionIntensity.fresh,
    this.catAmbientTone = CatAmbientTone.day,
    this.petConfig,
    this.petType,
    this.hidePet = false,
    this.petTapEnabled = true,
  });

  final String speech;
  final String environmentSummary;
  final VoidCallback onPetTap;
  final VoidCallback? onSpeechTap;
  final String? backgroundAssetPath;
  final Alignment backgroundAlignment;
  final Alignment petAnchor;
  final double petWidthFactor;
  final double dogVisibleHeightFactor;
  final double catVisibleHeightFactor;
  final Alignment speechBubbleAnchor;
  final Alignment statusAnchor;
  final double petVisualScale;
  final Offset petVisualOffset;

  /// Short-lived, local interaction feedback applied around the pet view.
  final double petFeedbackScale;
  final Offset petFeedbackOffset;
  final Widget? sceneOverlay;
  final PetVisualState? visualStateOverride;
  final DogVisualState? dogVisualState;
  final DogReactionIntensity dogReactionIntensity;
  final DogAmbientTone dogAmbientTone;
  final CatVisualState? catVisualState;
  final CatReactionIntensity catReactionIntensity;
  final CatAmbientTone catAmbientTone;
  final PetVisualConfig? petConfig;
  final PetType? petType;
  final bool hidePet;
  final bool petTapEnabled;

  @override
  Widget build(BuildContext context) => AppCard(
    key: const Key('home-pet-scene-card'),
    color: AppColors.petStageSurface,
    padding: const EdgeInsets.all(AppSpacing.sm),
    child: Center(
      child: ConstrainedBox(
        constraints: const BoxConstraints(maxWidth: 720),
        child: AspectRatio(
          aspectRatio: 3 / 2,
          child: LayoutBuilder(
            key: const Key('home-pet-scene-content'),
            builder: (context, constraints) =>
                _scene(context, constraints.maxWidth),
          ),
        ),
      ),
    ),
  );

  Widget _scene(BuildContext context, double width) {
    final cacheWidth = (width * MediaQuery.devicePixelRatioOf(context))
        .round()
        .clamp(1, 1536)
        .toInt();
    final speechMaxWidth = (width * .38).clamp(118.0, 165.0).toDouble();
    final resolvedPetType = petConfig?.petType ?? petType ?? PetType.dog;
    final stageHeight = width * 2 / 3;
    final requestedPetExtent = switch (resolvedPetType) {
      PetType.dog => DogVisibleBounds.canvasExtentForVisibleHeight(
        stageHeight * dogVisibleHeightFactor,
      ),
      PetType.cat => CatVisibleBounds.canvasExtentForVisibleHeight(
        stageHeight * catVisibleHeightFactor,
      ),
    };
    final petSize = requestedPetExtent.clamp(
      112.0,
      AppSizes.homePetVisualExpanded,
    );
    return Stack(
      fit: StackFit.expand,
      children: [
        if (backgroundAssetPath != null)
          ClipRRect(
            borderRadius: BorderRadius.circular(AppRadii.large),
            child: Image(
              image: ResizeImage(
                AssetImage(backgroundAssetPath!),
                width: cacheWidth,
              ),
              fit: BoxFit.cover,
              alignment: backgroundAlignment,
              errorBuilder: (_, _, _) =>
                  const ColoredBox(color: AppColors.petStageSurface),
            ),
          ),
        const IgnorePointer(
          child: DecoratedBox(
            decoration: BoxDecoration(
              gradient: LinearGradient(
                begin: Alignment.topCenter,
                end: Alignment.bottomCenter,
                colors: [Color(0x10000000), Color(0x48000000)],
              ),
            ),
          ),
        ),
        if (!hidePet)
          Align(
            alignment: petAnchor,
            child: PetAnimatedView(
              key: const Key('home-pet-visual'),
              size: petSize,
              showFrame: false,
              visualScale: petVisualScale * petFeedbackScale,
              visualOffset: petVisualOffset + petFeedbackOffset,
              visualStateOverride: visualStateOverride,
              dogVisualState: dogVisualState,
              dogReactionIntensity: dogReactionIntensity,
              dogAmbientTone: dogAmbientTone,
              catVisualState: catVisualState,
              catReactionIntensity: catReactionIntensity,
              catAmbientTone: catAmbientTone,
              showContactShadow: true,
              config: petConfig,
              tapEnabled: petTapEnabled,
              onTap: petTapEnabled ? onPetTap : null,
            ),
          ),
        if (sceneOverlay != null)
          Positioned.fill(child: IgnorePointer(child: sceneOverlay!)),
        Align(
          key: const Key('home-status'),
          alignment: speechBubbleAnchor,
          child: _PetSpeechBubble(
            text: speech,
            maxWidth: speechMaxWidth,
            onTap: onSpeechTap,
          ),
        ),
        Align(
          alignment: statusAnchor,
          child: PetStatusSummary(
            summary: environmentSummary,
            onDarkSurface: true,
          ),
        ),
      ],
    );
  }
}

class _PetSpeechBubble extends StatelessWidget {
  const _PetSpeechBubble({
    required this.text,
    required this.maxWidth,
    this.onTap,
  });
  final String text;
  final double maxWidth;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) => Semantics(
    button: onTap != null,
    label: '宠物说：$text',
    child: GestureDetector(
      key: const Key('home-pet-speech-bubble'),
      onTap: onTap,
      child: ConstrainedBox(
        constraints: BoxConstraints(maxWidth: maxWidth),
        child: Stack(
          clipBehavior: Clip.none,
          children: [
            Container(
              decoration: BoxDecoration(
                color: AppColors.surface,
                borderRadius: BorderRadius.circular(AppRadii.medium),
              ),
              padding: const EdgeInsets.all(AppSpacing.sm),
              child: Text(
                text,
                key: const Key('home-pet-speech'),
                maxLines: 2,
                overflow: TextOverflow.ellipsis,
                style: Theme.of(
                  context,
                ).textTheme.bodyMedium?.copyWith(color: AppColors.textPrimary),
              ),
            ),
            Positioned(
              left: AppSpacing.md,
              bottom: -AppSizes.homeSpeechTail / 2,
              child: Transform.rotate(
                angle: 0.785398,
                child: Container(
                  width: AppSizes.homeSpeechTail,
                  height: AppSizes.homeSpeechTail,
                  color: AppColors.surface,
                ),
              ),
            ),
          ],
        ),
      ),
    ),
  );
}

class PrimaryInteractionCard extends StatelessWidget {
  const PrimaryInteractionCard({
    super.key,
    required this.title,
    required this.message,
    this.needsAttention = false,
    this.actionLabel,
    this.onAction,
  });

  final String title;
  final String message;
  final bool needsAttention;
  final String? actionLabel;
  final VoidCallback? onAction;

  @override
  Widget build(BuildContext context) => AppCard(
    color: needsAttention
        ? AppColors.eventAttentionContainer
        : AppColors.surfaceMuted,
    onTap: onAction,
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Row(
          children: [
            Icon(
              needsAttention
                  ? Icons.chat_bubble_outline_rounded
                  : Icons.auto_awesome_outlined,
              color: needsAttention
                  ? AppColors.eventAttention
                  : AppColors.primary,
            ),
            const SizedBox(width: AppSpacing.xs),
            Expanded(
              child: Text(title, style: Theme.of(context).textTheme.titleSmall),
            ),
          ],
        ),
        const SizedBox(height: AppSpacing.sm),
        Text(
          message,
          key: const Key('home-primary-message'),
          maxLines: 4,
          overflow: TextOverflow.ellipsis,
          style: Theme.of(context).textTheme.bodyLarge,
        ),
        if (actionLabel != null && onAction != null) ...[
          const SizedBox(height: AppSpacing.md),
          PrimaryButton(label: actionLabel!, onPressed: onAction),
        ],
      ],
    ),
  );
}

class CompactChatLauncher extends StatefulWidget {
  const CompactChatLauncher({
    super.key,
    required this.petName,
    required this.sending,
    required this.onSend,
    required this.maxMessageCodePoints,
    required this.canSend,
    this.disabledMessage,
    this.alwaysExpanded = false,
  });

  final String petName;
  final bool sending;
  final Future<bool> Function(String text) onSend;
  final int? maxMessageCodePoints;
  final bool canSend;
  final String? disabledMessage;
  final bool alwaysExpanded;

  @override
  State<CompactChatLauncher> createState() => _CompactChatLauncherState();
}

class _CompactChatLauncherState extends State<CompactChatLauncher> {
  final _controller = TextEditingController();
  final _focusNode = FocusNode();
  bool _expanded = false;
  bool _submitting = false;

  bool get _busy => widget.sending || _submitting;

  @override
  void initState() {
    super.initState();
    _expanded = widget.alwaysExpanded;
    _focusNode.addListener(_handleFocusChange);
    _controller.addListener(_handleTextChange);
  }

  @override
  void dispose() {
    _focusNode.removeListener(_handleFocusChange);
    _controller.removeListener(_handleTextChange);
    _focusNode.dispose();
    _controller.dispose();
    super.dispose();
  }

  void _handleTextChange() {
    if (mounted) setState(() {});
  }

  void _handleFocusChange() {
    if (!widget.alwaysExpanded &&
        !_focusNode.hasFocus &&
        _controller.text.trim().isEmpty &&
        mounted) {
      setState(() => _expanded = false);
    }
  }

  void _expand() {
    if (_expanded) return;
    setState(() => _expanded = true);
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      _focusNode.requestFocus();
      Scrollable.ensureVisible(
        context,
        duration: AppMotion.normal,
        curve: AppCurves.standard,
        alignment: 1,
      );
    });
  }

  Future<void> _send() async {
    final text = _controller.text.trim();
    final maxCodePoints = widget.maxMessageCodePoints;
    if (text.isEmpty ||
        _busy ||
        !widget.canSend ||
        maxCodePoints == null ||
        text.runes.length > maxCodePoints) {
      return;
    }
    setState(() => _submitting = true);
    final success = await widget.onSend(text);
    if (!mounted) return;
    setState(() => _submitting = false);
    if (!success) return;
    _controller.clear();
    if (!widget.alwaysExpanded) {
      _focusNode.unfocus();
      setState(() => _expanded = false);
    }
  }

  void _submitIfCommitted() {
    final composing = _controller.value.composing;
    if (composing.isValid && !composing.isCollapsed) return;
    _send();
  }

  void _insertLineBreak() {
    final value = _controller.value;
    if (value.composing.isValid && !value.composing.isCollapsed) return;
    final selection = value.selection;
    final start = selection.start < 0 ? value.text.length : selection.start;
    final end = selection.end < 0 ? value.text.length : selection.end;
    _controller.value = value.copyWith(
      text: '${value.text.substring(0, start)}\n${value.text.substring(end)}',
      selection: TextSelection.collapsed(offset: start + 1),
      composing: TextRange.empty,
    );
  }

  @override
  Widget build(BuildContext context) {
    final maxCodePoints = widget.maxMessageCodePoints;
    final remaining = maxCodePoints == null
        ? null
        : maxCodePoints - _controller.text.runes.length;
    final overLimit = remaining != null && remaining < 0;
    final warningThreshold = maxCodePoints == null
        ? 0
        : (maxCodePoints / 10).ceil();
    if (!_expanded) {
      return AppCard(
        key: const Key('compact-chat-launcher'),
        padding: const EdgeInsets.symmetric(
          horizontal: AppSpacing.md,
          vertical: AppSpacing.sm,
        ),
        onTap: _expand,
        child: Row(
          children: [
            const Icon(
              Icons.chat_bubble_outline_rounded,
              color: AppColors.primary,
            ),
            const SizedBox(width: AppSpacing.sm),
            Expanded(
              child: Text(
                '和${widget.petName}说句话…',
                style: Theme.of(context).textTheme.bodyMedium,
              ),
            ),
            const Icon(Icons.keyboard_rounded, color: AppColors.textSubtle),
          ],
        ),
      );
    }

    return AppCard(
      key: const Key('compact-chat-composer'),
      padding: const EdgeInsets.all(AppSpacing.sm),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          Row(
            children: [
              Expanded(
                child: Shortcuts(
                  shortcuts: const {
                    SingleActivator(LogicalKeyboardKey.enter):
                        _SendCompactChatIntent(),
                    SingleActivator(LogicalKeyboardKey.enter, shift: true):
                        _InsertCompactChatLineBreakIntent(),
                  },
                  child: Actions(
                    actions: {
                      _SendCompactChatIntent:
                          CallbackAction<_SendCompactChatIntent>(
                            onInvoke: (_) {
                              if (!overLimit && widget.canSend) {
                                _submitIfCommitted();
                              }
                              return null;
                            },
                          ),
                      _InsertCompactChatLineBreakIntent:
                          CallbackAction<_InsertCompactChatLineBreakIntent>(
                            onInvoke: (_) {
                              _insertLineBreak();
                              return null;
                            },
                          ),
                    },
                    child: TextField(
                      key: const Key('home-chat-input'),
                      controller: _controller,
                      focusNode: _focusNode,
                      textInputAction: TextInputAction.send,
                      onSubmitted: (_) => overLimit || !widget.canSend
                          ? null
                          : _submitIfCommitted(),
                      minLines: 1,
                      maxLines: 3,
                      decoration: InputDecoration(
                        hintText: '和${widget.petName}说点什么…',
                        errorText: overLimit ? '内容过长，请缩短后再发送' : null,
                      ),
                    ),
                  ),
                ),
              ),
              const SizedBox(width: AppSpacing.xs),
              IconButton.filled(
                key: const Key('home-send-button'),
                tooltip: '发送',
                onPressed:
                    _busy ||
                        overLimit ||
                        !widget.canSend ||
                        _controller.text.trim().isEmpty
                    ? null
                    : _send,
                icon: _busy
                    ? const SizedBox.square(
                        dimension: AppSizes.inlineProgress,
                        child: CircularProgressIndicator(strokeWidth: 2),
                      )
                    : const Icon(Icons.arrow_upward_rounded),
              ),
            ],
          ),
          if (_controller.text.isNotEmpty && remaining != null) ...[
            const SizedBox(height: AppSpacing.xxs),
            Align(
              alignment: Alignment.centerRight,
              child: Text(
                overLimit ? '已超出 ${-remaining} 字' : '还可输入 $remaining 字',
                key: const Key('home-chat-input-remaining'),
                style: Theme.of(context).textTheme.labelSmall?.copyWith(
                  color: overLimit
                      ? AppColors.error
                      : remaining <= warningThreshold
                      ? AppColors.warning
                      : AppColors.textSubtle,
                ),
              ),
            ),
          ],
          if (!widget.canSend && widget.disabledMessage != null)
            Padding(
              padding: const EdgeInsets.only(top: AppSpacing.xxs),
              child: Text(
                widget.disabledMessage!,
                key: const Key('home-chat-policy-disabled'),
                style: Theme.of(
                  context,
                ).textTheme.labelSmall?.copyWith(color: AppColors.warning),
              ),
            ),
        ],
      ),
    );
  }
}

class _SendCompactChatIntent extends Intent {
  const _SendCompactChatIntent();
}

class _InsertCompactChatLineBreakIntent extends Intent {
  const _InsertCompactChatLineBreakIntent();
}

class SectionHeader extends StatelessWidget {
  const SectionHeader({
    super.key,
    required this.title,
    this.subtitle,
    this.actionLabel,
    this.onAction,
  });

  final String title;
  final String? subtitle;
  final String? actionLabel;
  final VoidCallback? onAction;

  @override
  Widget build(BuildContext context) => Row(
    crossAxisAlignment: CrossAxisAlignment.end,
    children: [
      Expanded(
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(title, style: Theme.of(context).textTheme.titleMedium),
            if (subtitle != null) ...[
              const SizedBox(height: AppSpacing.xxs),
              Text(subtitle!, style: Theme.of(context).textTheme.bodySmall),
            ],
          ],
        ),
      ),
      if (actionLabel != null)
        TextButton(onPressed: onAction, child: Text(actionLabel!)),
    ],
  );
}

class PetAvatar extends StatelessWidget {
  const PetAvatar({
    super.key,
    this.size = 46,
    this.dogVisualState = DogVisualState.neutral,
    this.borderRadius,
  });

  final double size;
  final DogVisualState dogVisualState;
  final double? borderRadius;

  @override
  Widget build(BuildContext context) => PetAvatarView(
    size: size,
    dogVisualState: dogVisualState,
    borderRadius: borderRadius,
  );
}

class DiaryCard extends StatelessWidget {
  const DiaryCard({
    super.key,
    required this.diary,
    this.onTap,
    this.favorite = false,
    this.favoriteLoading = false,
    this.onFavorite,
  });

  final DiarySummaryView diary;
  final VoidCallback? onTap;
  final bool favorite;
  final bool favoriteLoading;
  final VoidCallback? onFavorite;

  @override
  Widget build(BuildContext context) => AppCard(
    onTap: onTap,
    child: Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Container(
          width: 72,
          height: 88,
          decoration: BoxDecoration(
            color: AppColors.lilac,
            borderRadius: BorderRadius.circular(AppRadii.medium),
          ),
          child: const PetAvatar(size: 72, borderRadius: AppRadii.medium),
        ),
        const SizedBox(width: AppSpacing.md),
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                diary.createdAt == null
                    ? AppDateFormatter.dateFromIso(diary.diaryDate)
                    : AppDateFormatter.full(diary.createdAt!),
                style: Theme.of(context).textTheme.bodySmall,
              ),
              const SizedBox(height: AppSpacing.xxs),
              Text(diary.title, style: Theme.of(context).textTheme.titleMedium),
              const SizedBox(height: AppSpacing.xs),
              Text(diary.preview, maxLines: 2, overflow: TextOverflow.ellipsis),
              const SizedBox(height: AppSpacing.xs),
              Wrap(
                spacing: AppSpacing.xs,
                children: [
                  if (!diary.read)
                    const PetStatusChip(
                      label: '新回忆',
                      icon: Icons.fiber_new_outlined,
                      color: AppColors.lavender,
                    ),
                  if (diary.sharedMemoryKind == SharedMemoryKind.event)
                    const PetStatusChip(label: '事件回忆', icon: Icons.pets),
                  if (diary.sharedMemoryKind == SharedMemoryKind.companion)
                    const PetStatusChip(
                      label: '日常记录',
                      icon: Icons.wb_sunny_outlined,
                    ),
                  if (diary.sharedMemoryKind == SharedMemoryKind.relationship ||
                      diary.sharedMemoryKind == SharedMemoryKind.unknown)
                    const PetStatusChip(
                      label: '共同回忆',
                      icon: Icons.auto_awesome_outlined,
                    ),
                ],
              ),
            ],
          ),
        ),
        IconButton(
          tooltip: favorite ? '取消收藏' : '收藏',
          onPressed: favoriteLoading ? null : onFavorite,
          icon: favoriteLoading
              ? const SizedBox.square(
                  dimension: 18,
                  child: CircularProgressIndicator(strokeWidth: 2),
                )
              : Icon(favorite ? Icons.bookmark : Icons.bookmark_border),
          color: AppColors.lavender,
        ),
      ],
    ),
  );
}

class EventCard extends StatelessWidget {
  const EventCard({
    super.key,
    required this.title,
    required this.description,
    this.onTap,
    this.status,
  });

  final String title;
  final String description;
  final String? status;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) => AppCard(
    color: AppColors.peach,
    onTap: onTap,
    child: Row(
      children: [
        const DecoratedBox(
          decoration: BoxDecoration(
            color: AppColors.paper,
            shape: BoxShape.circle,
          ),
          child: Padding(
            padding: EdgeInsets.all(AppSpacing.sm),
            child: Icon(Icons.auto_stories, color: AppColors.coral),
          ),
        ),
        const SizedBox(width: AppSpacing.md),
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              if (status != null)
                Text(status!, style: Theme.of(context).textTheme.bodySmall),
              Text(title, style: Theme.of(context).textTheme.titleMedium),
              const SizedBox(height: AppSpacing.xxs),
              Text(description, maxLines: 2, overflow: TextOverflow.ellipsis),
            ],
          ),
        ),
        if (onTap != null)
          const Icon(Icons.chevron_right_rounded, color: AppColors.subtleText),
      ],
    ),
  );
}

class QuickQuestionChip extends StatelessWidget {
  const QuickQuestionChip({
    super.key,
    required this.label,
    required this.onTap,
  });

  final String label;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) => ConstrainedBox(
    constraints: const BoxConstraints(minHeight: 48),
    child: ActionChip(
      label: Text(label),
      avatar: const Icon(Icons.auto_awesome, size: 16),
      onPressed: onTap,
    ),
  );
}

enum MessageDeliveryState {
  pending,
  sending,
  sent,
  failed,
  streaming,
  completed,
}

class MessageBubble extends StatefulWidget {
  const MessageBubble({
    super.key,
    required this.content,
    required this.role,
    this.state = MessageDeliveryState.completed,
    this.onRetry,
    this.onSkip,
    this.showAvatar = false,
    this.startsGroup = true,
    this.endsGroup = true,
    this.timeLabel,
  });

  final String content;
  final ChatRole role;
  final MessageDeliveryState state;
  final VoidCallback? onRetry;
  final VoidCallback? onSkip;
  final bool showAvatar;
  final bool startsGroup;
  final bool endsGroup;
  final String? timeLabel;

  bool get isUser => role == ChatRole.user;
  bool get isPet => role == ChatRole.pet;

  @override
  State<MessageBubble> createState() => _MessageBubbleState();
}

class _MessageBubbleState extends State<MessageBubble> {
  bool showTime = false;

  @override
  Widget build(BuildContext context) => LayoutBuilder(
    builder: (context, constraints) {
      final hasDeliveryControl =
          widget.isUser &&
          (widget.state == MessageDeliveryState.pending ||
              widget.state == MessageDeliveryState.sending ||
              widget.state == MessageDeliveryState.failed);
      final availableWidth = hasDeliveryControl
          ? constraints.maxWidth -
                AppSizes.messageStatusTapTarget -
                AppSpacing.xxs
          : constraints.maxWidth;
      final targetMaxWidth =
          constraints.maxWidth *
          (widget.isUser
              ? AppSizes.userBubbleWidthFactor
              : AppSizes.petBubbleWidthFactor);
      final maxWidth = targetMaxWidth > availableWidth
          ? availableWidth
          : targetMaxWidth;
      return Row(
        crossAxisAlignment: widget.isUser
            ? CrossAxisAlignment.center
            : CrossAxisAlignment.end,
        mainAxisAlignment: widget.isUser
            ? MainAxisAlignment.end
            : MainAxisAlignment.start,
        children: [
          if (!widget.isUser) ...[
            SizedBox.square(
              dimension: AppSizes.chatAvatar,
              child: widget.showAvatar
                  ? const PetAvatar(size: AppSizes.chatAvatar)
                  : null,
            ),
            const SizedBox(width: AppSpacing.xs),
          ],
          if (widget.isUser &&
              (widget.state == MessageDeliveryState.pending ||
                  widget.state == MessageDeliveryState.sending)) ...[
            Semantics(
              label: '消息发送中',
              child: const SizedBox.square(
                dimension: AppSizes.messageStatusTapTarget,
                child: Center(
                  child: SizedBox.square(
                    dimension: AppSizes.inlineProgress,
                    child: CircularProgressIndicator(strokeWidth: 2),
                  ),
                ),
              ),
            ),
            const SizedBox(width: AppSpacing.xxs),
          ],
          if (widget.isUser && widget.state == MessageDeliveryState.failed) ...[
            Semantics(
              button: true,
              label: '消息发送失败，点击重试',
              child: SizedBox.square(
                dimension: AppSizes.messageStatusTapTarget,
                child: IconButton(
                  key: const Key('chat-message-retry'),
                  tooltip: '消息发送失败，点击重试',
                  onPressed: widget.onRetry,
                  padding: EdgeInsets.zero,
                  constraints: const BoxConstraints.tightFor(
                    width: AppSizes.messageStatusTapTarget,
                    height: AppSizes.messageStatusTapTarget,
                  ),
                  icon: Icon(
                    Icons.error_outline_rounded,
                    size: AppSizes.actionIcon,
                    color: Theme.of(context).colorScheme.error,
                  ),
                ),
              ),
            ),
            const SizedBox(width: AppSpacing.xxs),
          ],
          ConstrainedBox(
            constraints: BoxConstraints(maxWidth: maxWidth),
            child: GestureDetector(
              onTap: widget.timeLabel == null
                  ? null
                  : () => setState(() => showTime = !showTime),
              onLongPress: widget.timeLabel == null
                  ? null
                  : () => setState(() => showTime = true),
              child: Column(
                crossAxisAlignment: widget.isUser
                    ? CrossAxisAlignment.end
                    : CrossAxisAlignment.start,
                children: [
                  Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: AppSpacing.md,
                      vertical: AppSpacing.sm,
                    ),
                    decoration: BoxDecoration(
                      color: widget.isUser
                          ? AppColors.messageUser
                          : AppColors.messagePet,
                      borderRadius: _bubbleRadius(),
                      border: widget.isUser
                          ? null
                          : Border.all(color: AppColors.outline),
                      boxShadow: widget.isUser ? null : AppShadows.card,
                    ),
                    child: Text(
                      widget.content,
                      style:
                          (widget.isUser
                                  ? Theme.of(context).textTheme.bodyMedium
                                  : Theme.of(context).textTheme.bodyLarge)
                              ?.copyWith(
                                color: widget.isUser
                                    ? AppColors.onAccent
                                    : AppColors.textPrimary,
                              ),
                    ),
                  ),
                  if (showTime && widget.timeLabel != null)
                    Padding(
                      padding: const EdgeInsets.only(top: AppSpacing.xxs),
                      child: Text(
                        widget.timeLabel!,
                        key: const Key('chat-message-time'),
                        style: Theme.of(context).textTheme.bodySmall,
                      ),
                    ),
                  if (widget.isPet &&
                      widget.state == MessageDeliveryState.streaming)
                    Padding(
                      padding: const EdgeInsets.only(top: AppSpacing.xxs),
                      child: Text(
                        '正在说…',
                        style: Theme.of(context).textTheme.bodySmall,
                      ),
                    ),
                  if (widget.isPet &&
                      widget.state == MessageDeliveryState.streaming &&
                      widget.onSkip != null)
                    TextButton(
                      onPressed: widget.onSkip,
                      child: const Text('显示完整回复'),
                    ),
                ],
              ),
            ),
          ),
        ],
      );
    },
  );

  BorderRadius _bubbleRadius() {
    final leading = widget.startsGroup ? AppRadii.large : AppRadii.small;
    final trailing = widget.endsGroup ? AppRadii.chatTail : AppRadii.small;
    return BorderRadius.only(
      topLeft: Radius.circular(widget.isUser ? AppRadii.large : leading),
      topRight: Radius.circular(widget.isUser ? leading : AppRadii.large),
      bottomLeft: Radius.circular(widget.isUser ? AppRadii.large : trailing),
      bottomRight: Radius.circular(widget.isUser ? trailing : AppRadii.large),
    );
  }
}
