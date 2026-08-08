package com.virtualaipet.notification;

import java.time.Duration;
import java.time.LocalTime;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Central server-owned defaults and delivery limits. None of these values come from a client request. */
@ConfigurationProperties(prefix = "virtual-pet.push")
public record PushNotificationProperties(
    boolean enabled,
    String provider,
    boolean dispatcherEnabled,
    int dispatchIntervalMs,
    int batchSize,
    int leaseSeconds,
    int maxRetries,
    int dailyLimit,
    int cooldownMinutes,
    boolean schemaBootstrapEnabled,
    String defaultTimezone,
    LocalTime defaultQuietStart,
    LocalTime defaultQuietEnd
) {
    public PushNotificationProperties {
        provider = provider == null || provider.isBlank() ? "LOGGING" : provider.trim().toUpperCase();
        dispatchIntervalMs = dispatchIntervalMs <= 0 ? 5_000 : dispatchIntervalMs;
        batchSize = batchSize <= 0 ? 20 : batchSize;
        leaseSeconds = leaseSeconds <= 0 ? 60 : leaseSeconds;
        maxRetries = maxRetries < 0 ? 3 : maxRetries;
        dailyLimit = dailyLimit <= 0 ? 3 : dailyLimit;
        cooldownMinutes = Math.max(0, cooldownMinutes);
        defaultTimezone = defaultTimezone == null || defaultTimezone.isBlank() ? "Asia/Shanghai" : defaultTimezone;
        defaultQuietStart = defaultQuietStart == null ? LocalTime.of(22, 30) : defaultQuietStart;
        defaultQuietEnd = defaultQuietEnd == null ? LocalTime.of(8, 0) : defaultQuietEnd;
        if (dailyLimit > 255) throw new IllegalArgumentException("PUSH_DAILY_LIMIT must be <= 255");
    }

    /** maxRetries is the number of retry schedules after the initial attempt (three means four total attempts). */
    public Duration retryDelay(int failureNumber) {
        return switch (failureNumber) {
            case 1 -> Duration.ofMinutes(1);
            case 2 -> Duration.ofMinutes(5);
            default -> Duration.ofMinutes(30);
        };
    }
}
