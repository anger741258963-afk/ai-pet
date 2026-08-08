package com.virtualaipet.chat;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ChatRoleTest {
    @Test
    void normalizesCanonicalAndLegacyRoles() {
        assertThat(ChatRole.fromStored("USER")).isEqualTo(ChatRole.USER);
        assertThat(ChatRole.fromStored("user")).isEqualTo(ChatRole.USER);
        assertThat(ChatRole.fromStored("HUMAN")).isEqualTo(ChatRole.USER);
        assertThat(ChatRole.fromStored("OWNER")).isEqualTo(ChatRole.USER);
        assertThat(ChatRole.fromStored("PET")).isEqualTo(ChatRole.PET);
        assertThat(ChatRole.fromStored("pet")).isEqualTo(ChatRole.PET);
        assertThat(ChatRole.fromStored("ASSISTANT")).isEqualTo(ChatRole.PET);
        assertThat(ChatRole.fromStored("assistant")).isEqualTo(ChatRole.PET);
        assertThat(ChatRole.fromStored("SYSTEM")).isEqualTo(ChatRole.SYSTEM);
    }

    @Test
    void missingAndUnknownRolesBecomeSystemInsteadOfPet() {
        assertThat(ChatRole.fromStored(null)).isEqualTo(ChatRole.SYSTEM);
        assertThat(ChatRole.fromStored(" ")).isEqualTo(ChatRole.SYSTEM);
        assertThat(ChatRole.fromStored("LEGACY_UNKNOWN")).isEqualTo(ChatRole.SYSTEM);
    }
}
