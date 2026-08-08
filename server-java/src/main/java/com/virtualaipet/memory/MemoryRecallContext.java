package com.virtualaipet.memory;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record MemoryRecallContext(long petId, String species, String petName,
                                  LocalDate businessDate, LocalDateTime now) {}
