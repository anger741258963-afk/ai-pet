import 'package:flutter/material.dart';

import '../../core/formatters/app_date_formatter.dart';
import '../../core/widgets/common_widgets.dart';
import '../../models/api_models.dart';

class TimelineGrowthDetailPage extends StatelessWidget {
  const TimelineGrowthDetailPage({super.key, required this.item});
  final TimelineItemView? item;

  @override
  Widget build(BuildContext context) => SecondaryPageScaffold(
    title: '成长足迹',
    fallbackLocation: '/memories?filter=growth',
    body: Padding(
      padding: const EdgeInsets.all(20),
      child: AppCard(
        key: const Key('timeline-growth-detail'),
        child: item == null
            ? const Text('这段成长足迹需要从“我们的时光”中打开。')
            : Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    item!.title,
                    style: Theme.of(context).textTheme.titleLarge,
                  ),
                  const SizedBox(height: 8),
                  Text(item!.summary),
                  const SizedBox(height: 12),
                  Text(
                    '${item!.sourceLabel} · ${item!.occurredAt == null ? '' : AppDateFormatter.relative(item!.occurredAt!)}',
                    style: Theme.of(context).textTheme.bodySmall,
                  ),
                ],
              ),
      ),
    ),
  );
}
