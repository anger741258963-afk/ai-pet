package com.virtualaipet.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class PushNotificationPropertiesTest {
    @Test
    void retryBackoffIsCentralizedAndBounded() {
        var properties = NotificationPreferenceServiceTest.properties();
        assertEquals(Duration.ofMinutes(1), properties.retryDelay(1));
        assertEquals(Duration.ofMinutes(5), properties.retryDelay(2));
        assertEquals(Duration.ofMinutes(30), properties.retryDelay(3));
        assertEquals(Duration.ofMinutes(30), properties.retryDelay(99));
    }
}
