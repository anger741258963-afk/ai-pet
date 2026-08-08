package com.virtualaipet.memory;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public record MemoryCandidate(
    MemoryType memoryType,
    String subject,
    Map<String, Object> structuredContent,
    double confidence,
    MemoryStatus status,
    int importance,
    String emotion,
    LocalDateTime validFrom,
    LocalDateTime validUntil,
    String dedupKey,
    Long sourceMessageId,
    Long relatedEventRecordId,
    List<String> recallTags
) {}
