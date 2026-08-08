package com.virtualaipet.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ChatPolicyCatalogTest {
    private final ChatPolicyCatalog catalog = new ChatPolicyCatalog(100, 30, 20, 1000, 300, 100, 500, 200);

    @Test
    void freePolicyHasProductDefaults() {
        assertThat(catalog.policy("FREE").maxMessageCodePoints()).isEqualTo(100);
        assertThat(catalog.policy("FREE").dailyLimit()).isEqualTo(30);
    }

    @Test
    void paidPlansCanOverrideLengthAndDailyLimitWithoutChangingCallers() {
        assertThat(catalog.policy("VIP_MONTHLY").maxMessageCodePoints()).isEqualTo(300);
        assertThat(catalog.policy("VIP_MONTHLY").dailyLimit()).isEqualTo(100);
        assertThat(catalog.policy("VIP_YEARLY").maxMessageCodePoints()).isEqualTo(500);
        assertThat(catalog.policy("VIP_YEARLY").dailyLimit()).isEqualTo(200);
    }
}
