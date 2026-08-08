class RelationshipStage {
  const RelationshipStage({
    required this.name,
    required this.description,
    required this.progress,
  });

  final String name;
  final String description;
  final double progress;
}

abstract final class RelationshipStageMapper {
  static RelationshipStage from({
    required String growthStage,
    required int completedDays,
    required int totalDays,
  }) {
    final normalized = growthStage.toUpperCase();
    final ratio = totalDays <= 0
        ? 0.0
        : (completedDays / totalDays).clamp(0.0, 1.0);
    if (normalized == 'MATURE' || ratio >= 0.85) {
      return RelationshipStage(
        name: '最重要的人',
        description: '你们已经拥有一段持续生长的共同生活。',
        progress: ratio,
      );
    }
    if (normalized == 'ADULT' || ratio >= 0.65) {
      return RelationshipStage(
        name: '依赖你',
        description: '它会更自然地把重要心情带来与你分享。',
        progress: ratio,
      );
    }
    if (normalized == 'YOUTH' || ratio >= 0.4) {
      return RelationshipStage(
        name: '信任你',
        description: '你的建议已经成为它做决定时会想起的声音。',
        progress: ratio,
      );
    }
    if (normalized == 'CHILD' || ratio >= 0.15) {
      return RelationshipStage(
        name: '开始熟悉',
        description: '它正在记住你的习惯，也慢慢形成自己的节奏。',
        progress: ratio,
      );
    }
    return RelationshipStage(
      name: '刚认识',
      description: '共同生活才刚刚开始，每一次回应都会留下痕迹。',
      progress: ratio,
    );
  }
}
