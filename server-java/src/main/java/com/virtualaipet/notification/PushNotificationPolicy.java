package com.virtualaipet.notification;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Ordered, explainable policy evaluation. It is called while the notification row is locked. */
@Component
public class PushNotificationPolicy {
    private final JdbcTemplate jdbc;
    private final NotificationPreferenceService preferences;
    private final PushNotificationProperties properties;

    public PushNotificationPolicy(JdbcTemplate jdbc, NotificationPreferenceService preferences,
                                  PushNotificationProperties properties) {
        this.jdbc = jdbc;
        this.preferences = preferences;
        this.properties = properties;
    }

    public Evaluation evaluate(NotificationCandidate notification, LocalDateTime nowUtc) {
        // 1. existence/sendable state
        if (notification == null || !("PENDING".equals(notification.status())
            || "FAILED_RETRYABLE".equals(notification.status()))) return Evaluation.of(Decision.SKIP_NOT_SENDABLE);
        // 2. expiration
        if (!notification.expireAt().isAfter(nowUtc)) return Evaluation.of(Decision.EXPIRED);
        // 3. valid device
        DeviceTarget device = validDevice(notification.userId());
        if (device == null) return Evaluation.of(Decision.SUPPRESS_NO_DEVICE);
        // Locking the preference row serializes daily-limit claims for this user across instances.
        NotificationPreferenceService.PreferenceView preference = preferences.getOrCreateLocked(notification.userId());
        // 4. global switch
        if (!preference.enabled()) return Evaluation.of(Decision.SUPPRESS_GLOBAL_DISABLED);
        // 5. category switch
        if (!categoryEnabled(preference, notification.category())) {
            return Evaluation.of(Decision.SUPPRESS_CATEGORY_DISABLED);
        }
        // 6. quiet hours
        Evaluation quiet = quietHours(nowUtc, notification.expireAt(), preference.quietHoursEnabled(),
            preference.quietStart(), preference.quietEnd(), ZoneId.of(preference.timezone()));
        if (quiet.decision() != Decision.ALLOW) return quiet;
        // 7. daily database count (SENDING reservations are included to close the concurrency race)
        if (dailyCount(notification.userId(), nowUtc, ZoneId.of(preference.timezone())) >= preference.dailyLimit()) {
            return Evaluation.of(Decision.SUPPRESS_DAILY_LIMIT);
        }
        // 8. notification-type cooldown
        if (properties.cooldownMinutes() > 0 && inCooldown(notification, nowUtc)) {
            return Evaluation.of(Decision.SUPPRESS_COOLDOWN);
        }
        // 9. lease held by another worker
        if (notification.leaseUntil() != null && notification.leaseUntil().isAfter(nowUtc)) {
            return Evaluation.of(Decision.SKIP_LEASED);
        }
        return new Evaluation(Decision.ALLOW, null, device);
    }

    /** Calculates quiet hours in the user's IANA timezone and returns a UTC database timestamp. */
    public Evaluation quietHours(LocalDateTime nowUtc, LocalDateTime expireAtUtc, boolean enabled,
                                 LocalTime start, LocalTime end, ZoneId userZone) {
        if (!enabled || start == null || end == null || start.equals(end)) return Evaluation.of(Decision.ALLOW);
        ZonedDateTime userNow = nowUtc.atZone(ZoneOffset.UTC).withZoneSameInstant(userZone);
        LocalTime localTime = userNow.toLocalTime();
        boolean inside = start.isBefore(end)
            ? !localTime.isBefore(start) && localTime.isBefore(end)
            : !localTime.isBefore(start) || localTime.isBefore(end);
        if (!inside) return Evaluation.of(Decision.ALLOW);
        LocalDate endDate = userNow.toLocalDate();
        if (!end.isAfter(localTime)) endDate = endDate.plusDays(1);
        LocalDateTime delayedUtc = LocalDateTime.ofInstant(endDate.atTime(end).atZone(userZone).toInstant(), ZoneOffset.UTC);
        return delayedUtc.isAfter(expireAtUtc)
            ? Evaluation.of(Decision.EXPIRED)
            : new Evaluation(Decision.DELAY_QUIET_HOURS, delayedUtc, null);
    }

    private DeviceTarget validDevice(long userId) {
        List<DeviceTarget> rows = jdbc.query("""
            SELECT id,push_token,platform,environment FROM device_push_token
            WHERE user_id=? AND status='ACTIVE' AND push_token<>''
              AND permission_status IN ('authorized','provisional')
            ORDER BY last_registered_at DESC,id DESC LIMIT 1 FOR SHARE
            """, (rs, row) -> new DeviceTarget(rs.getLong("id"), rs.getString("push_token"),
                rs.getString("platform"), rs.getString("environment")), userId);
        return rows.stream().findFirst().orElse(null);
    }

    private int dailyCount(long userId, LocalDateTime nowUtc, ZoneId zone) {
        Instant instant = nowUtc.toInstant(ZoneOffset.UTC);
        LocalDate date = instant.atZone(zone).toLocalDate();
        LocalDateTime startUtc = LocalDateTime.ofInstant(date.atStartOfDay(zone).toInstant(), ZoneOffset.UTC);
        LocalDateTime endUtc = LocalDateTime.ofInstant(date.plusDays(1).atStartOfDay(zone).toInstant(), ZoneOffset.UTC);
        Integer count = jdbc.queryForObject("""
            SELECT COUNT(*) FROM push_notification
            WHERE user_id=? AND (
              (status='SENT' AND sent_at>=? AND sent_at<?) OR
              (status='SENDING' AND updated_at>=? AND updated_at<?)
            )
            """, Integer.class, userId, startUtc, endUtc, startUtc, endUtc);
        return count == null ? 0 : count;
    }

    private boolean inCooldown(NotificationCandidate notification, LocalDateTime nowUtc) {
        Integer count = jdbc.queryForObject("""
            SELECT COUNT(*) FROM push_notification
            WHERE user_id=? AND notification_type=? AND status='SENT'
              AND sent_at>=? AND id<>?
            """, Integer.class, notification.userId(), notification.notificationType(),
            nowUtc.minusMinutes(properties.cooldownMinutes()), notification.id());
        return count != null && count > 0;
    }

    private boolean categoryEnabled(NotificationPreferenceService.PreferenceView preference, String category) {
        return switch (category) {
            case "RELATIONSHIP" -> preference.relationshipEnabled();
            case "FOLLOW_UP" -> preference.followUpEnabled();
            case "EVENT" -> preference.eventEnabled();
            case "MEMORY" -> preference.memoryEnabled();
            default -> false;
        };
    }

    public enum Decision {
        ALLOW,
        DELAY_QUIET_HOURS,
        SUPPRESS_NO_DEVICE,
        SUPPRESS_GLOBAL_DISABLED,
        SUPPRESS_CATEGORY_DISABLED,
        SUPPRESS_DAILY_LIMIT,
        SUPPRESS_COOLDOWN,
        EXPIRED,
        SKIP_NOT_SENDABLE,
        SKIP_LEASED
    }

    public record Evaluation(Decision decision, LocalDateTime scheduledAt, DeviceTarget device) {
        static Evaluation of(Decision decision) { return new Evaluation(decision, null, null); }
    }

    public record NotificationCandidate(long id, long userId, String notificationType, String category,
                                        String status, LocalDateTime scheduledAt, LocalDateTime expireAt,
                                        int attemptCount, LocalDateTime leaseUntil, String leaseToken,
                                        String title, String body, String deepLink) { }

    public record DeviceTarget(long id, String pushToken, String platform, String environment) { }
}
