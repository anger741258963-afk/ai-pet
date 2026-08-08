package com.virtualaipet.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

import com.virtualaipet.api.ApiException;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class NotificationPreferenceServiceTest {
    private final PushNotificationProperties properties = properties();
    private final NotificationPreferenceService service = new NotificationPreferenceService(
        mock(JdbcTemplate.class), properties);

    @Test
    void acceptsIanaTimezone() {
        assertEquals("America/Los_Angeles", service.validateTimezone("America/Los_Angeles").getId());
    }

    @Test
    void rejectsUnknownOrNumericTimezone() {
        assertThrows(ApiException.class, () -> service.validateTimezone("Mars/Olympus"));
        assertThrows(ApiException.class, () -> service.validateTimezone("+08:00"));
    }

    static PushNotificationProperties properties() {
        return new PushNotificationProperties(true, "LOGGING", true, 5_000, 20, 60, 3, 3, 60,
            false, "Asia/Shanghai", LocalTime.of(22, 30), LocalTime.of(8, 0));
    }
}
