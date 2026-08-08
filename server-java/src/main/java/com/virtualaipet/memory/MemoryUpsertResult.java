package com.virtualaipet.memory;

public record MemoryUpsertResult(long memoryId, boolean created, boolean deduplicated, boolean superseded) {}
