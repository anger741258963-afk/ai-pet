package com.virtualaipet.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class PushNotificationPolicyTest {
    private final PushNotificationPolicy policy = new PushNotificationPolicy(null, null, null);

    @Test
    void ordinaryQuietWindowDelaysToItsEnd() {
        var result = policy.quietHours(
            LocalDateTime.of(2026, 7, 19, 13, 30), // 21:30 Asia/Shanghai
            LocalDateTime.of(2026, 7, 20, 5, 0), true,
            LocalTime.of(21, 0), LocalTime.of(22, 0), ZoneId.of("Asia/Shanghai"));

        assertEquals(PushNotificationPolicy.Decision.DELAY_QUIET_HOURS, result.decision());
        assertEquals(LocalDateTime.of(2026, 7, 19, 14, 0), result.scheduledAt());
    }

    @Test
    void crossMidnightQuietWindowWorksOnBothSidesOfMidnight() {
        var beforeMidnight = policy.quietHours(
            LocalDateTime.of(2026, 7, 19, 15, 0), // 23:00 Asia/Shanghai
            LocalDateTime.of(2026, 7, 20, 4, 0), true,
            LocalTime.of(22, 30), LocalTime.of(8, 0), ZoneId.of("Asia/Shanghai"));
        var afterMidnight = policy.quietHours(
            LocalDateTime.of(2026, 7, 19, 22, 0), // 06:00 Asia/Shanghai next day
            LocalDateTime.of(2026, 7, 20, 4, 0), true,
            LocalTime.of(22, 30), LocalTime.of(8, 0), ZoneId.of("Asia/Shanghai"));
        var outside = policy.quietHours(
            LocalDateTime.of(2026, 7, 20, 2, 0), // 10:00 Asia/Shanghai
            LocalDateTime.of(2026, 7, 20, 4, 0), true,
            LocalTime.of(22, 30), LocalTime.of(8, 0), ZoneId.of("Asia/Shanghai"));

        assertEquals(PushNotificationPolicy.Decision.DELAY_QUIET_HOURS, beforeMidnight.decision());
        assertEquals(LocalDateTime.of(2026, 7, 20, 0, 0), beforeMidnight.scheduledAt());
        assertEquals(PushNotificationPolicy.Decision.DELAY_QUIET_HOURS, afterMidnight.decision());
        assertEquals(LocalDateTime.of(2026, 7, 20, 0, 0), afterMidnight.scheduledAt());
        assertEquals(PushNotificationPolicy.Decision.ALLOW, outside.decision());
    }

    @Test
    void quietDelayPastExpiryExpiresInstead() {
        var result = policy.quietHours(
            LocalDateTime.of(2026, 7, 19, 15, 0),
            LocalDateTime.of(2026, 7, 19, 23, 59), true,
            LocalTime.of(22, 30), LocalTime.of(8, 0), ZoneId.of("Asia/Shanghai"));

        assertEquals(PushNotificationPolicy.Decision.EXPIRED, result.decision());
    }
}
