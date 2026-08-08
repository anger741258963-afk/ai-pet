package com.virtualaipet.safety;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.virtualaipet.api.ApiException;
import org.junit.jupiter.api.Test;

class ChatAbuseGuardTest {
    @Test
    void onlyOneActiveRequestPerUser() {
        ChatAbuseGuard guard = new ChatAbuseGuard(10, 60, 3);
        try (ChatAbuseGuard.Lease ignored = guard.acquire(1, "127.0.0.1", "r1", "你好")) {
            assertThatThrownBy(() -> guard.acquire(1, "127.0.0.1", "r2", "第二条"))
                .isInstanceOf(ApiException.class).hasMessageContaining("上一条消息");
        }
    }

    @Test
    void repeatedContentAndMinuteBurstAreLimited() {
        ChatAbuseGuard repeatGuard = new ChatAbuseGuard(10, 60, 2);
        try (var ignored = repeatGuard.acquire(1, null, "r1", "同一句")) { }
        try (var ignored = repeatGuard.acquire(1, null, "r2", "同一句")) { }
        assertThatThrownBy(() -> repeatGuard.acquire(1, null, "r3", "同一句"))
            .isInstanceOf(ApiException.class).hasMessageContaining("太快");

        ChatAbuseGuard minuteGuard = new ChatAbuseGuard(2, 60, 10);
        try (var ignored = minuteGuard.acquire(2, null, "a", "第一句")) { }
        try (var ignored = minuteGuard.acquire(2, null, "b", "第二句")) { }
        assertThatThrownBy(() -> minuteGuard.acquire(2, null, "c", "第三句"))
            .isInstanceOf(ApiException.class).hasMessageContaining("太快");
    }

    @Test
    void sameRequestIdCanRetryIdempotentlyWithoutConsumingRepeatQuota() {
        ChatAbuseGuard guard = new ChatAbuseGuard(2, 2, 1);
        try (var ignored = guard.acquire(9, null, "same-id", "相同消息")) { }
        try (var ignored = guard.acquire(9, null, "same-id", "相同消息")) { }
        try (var ignored = guard.acquire(9, null, "same-id", "相同消息")) { }
    }
}
