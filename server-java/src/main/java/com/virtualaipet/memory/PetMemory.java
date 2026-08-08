package com.virtualaipet.memory;

import java.time.LocalDateTime;

public record PetMemory(long id, long petId, MemoryType memoryType, String subject,
                        String structuredContentJson, int importance, String emotion,
                        LocalDateTime validFrom, LocalDateTime validUntil,
                        LocalDateTime lastRecalledAt, int recallCount, String dedupKey) {}
