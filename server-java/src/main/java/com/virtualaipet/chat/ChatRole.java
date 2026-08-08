package com.virtualaipet.chat;

import java.util.Locale;

/** Canonical persisted and API roles for every chat message. */
public enum ChatRole {
    USER,
    PET,
    SYSTEM;

    public static ChatRole fromStored(String raw) {
        if (raw == null || raw.isBlank()) return SYSTEM;
        return switch (raw.trim().toUpperCase(Locale.ROOT)) {
            case "USER", "HUMAN", "OWNER" -> USER;
            case "PET", "ASSISTANT" -> PET;
            case "SYSTEM" -> SYSTEM;
            default -> SYSTEM;
        };
    }
}
