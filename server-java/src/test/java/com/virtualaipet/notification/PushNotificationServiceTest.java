package com.virtualaipet.notification;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

import com.virtualaipet.api.ApiException;
import com.virtualaipet.time.AppClock;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class PushNotificationServiceTest {
    private final Instant now = Instant.parse("2026-07-19T08:00:00Z");
    private final PushNotificationService service = new PushNotificationService(mock(JdbcTemplate.class),
        NotificationPreferenceServiceTest.properties(), new AppClock(Clock.fixed(now, ZoneOffset.UTC), false));

    @Test
    void rejectsDeepLinkOutsideWhitelist() {
        assertThrows(ApiException.class, () -> service.createNotification(command("https://evil.example/path", "安全摘要")));
    }

    @Test
    void rejectsInternalJsonContent() {
        assertThrows(ApiException.class, () -> service.createNotification(command("/events/1", "{\"engineType\":\"GENERIC\"}")));
    }

    @Test
    void rejectsInvalidTimeWindow() {
        PushNotificationService.CreatePushNotificationCommand base = command("/events/1", "安全摘要");
        var invalid = new PushNotificationService.CreatePushNotificationCommand(
            base.userId(), base.proactiveMessageId(), base.notificationType(), base.category(), base.targetType(),
            base.targetId(), base.title(), base.body(), base.deepLink(), base.dedupKey(),
            base.scheduledAt(), base.scheduledAt());
        assertThrows(ApiException.class, () -> service.createNotification(invalid));
    }

    private PushNotificationService.CreatePushNotificationCommand command(String deepLink, String body) {
        LocalDateTime scheduled = LocalDateTime.ofInstant(now, ZoneOffset.UTC);
        return new PushNotificationService.CreatePushNotificationCommand(1, null, "EVENT_AWAITING_ADVICE",
            "EVENT", "EVENT", 1L, "它想问问你", body, deepLink, "unit:1",
            scheduled, scheduled.plusHours(4));
    }
}
