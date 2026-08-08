package com.virtualaipet.memory;

import java.time.LocalDateTime;

public record MemoryRecallResult(Long messageId, Long memoryId, String content, LocalDateTime createdAt) {
    public static MemoryRecallResult none() {
        return new MemoryRecallResult(null, null, null, null);
    }

    public boolean present() {
        return messageId != null;
    }
}
