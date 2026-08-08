package com.virtualaipet.notification;

import com.virtualaipet.api.ApiException;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.zone.ZoneRulesException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Deterministic current-user preferences. Defaults and daily limits are server-owned configuration. */
@Service
public class NotificationPreferenceService {
    private final JdbcTemplate jdbc;
    private final PushNotificationProperties properties;

    public NotificationPreferenceService(JdbcTemplate jdbc, PushNotificationProperties properties) {
        this.jdbc = jdbc;
        this.properties = properties;
    }

    @Transactional
    public PreferenceView getOrCreate(long userId) {
        lockUser(userId);
        insertDefault(userId);
        synchronizeConfiguredLimit(userId);
        return read(userId, false);
    }

    /** Called inside the dispatcher's claim transaction to serialize a user's daily allowance. */
    PreferenceView getOrCreateLocked(long userId) {
        lockUser(userId);
        PreferenceView locked = readOptional(userId, true);
        if (locked == null) {
            insertDefault(userId);
            locked = read(userId, true);
        }
        if (locked.dailyLimit() != properties.dailyLimit()) {
            jdbc.update("UPDATE notification_preference SET daily_limit=? WHERE user_id=?",
                properties.dailyLimit(), userId);
            locked = read(userId, false);
        }
        return locked;
    }

    @Transactional
    public PreferenceView update(long userId, UpdatePreferenceCommand command) {
        if (command == null) throw bad("通知偏好参数无效");
        getOrCreate(userId);
        if (command.dailyLimit() != null && command.dailyLimit() != properties.dailyLimit()) {
            throw bad("每日通知上限只由服务端配置控制");
        }
        String timezone = command.timezone() == null ? null : validateTimezone(command.timezone()).getId();
        if (Boolean.TRUE.equals(command.quietHoursEnabled())) {
            PreferenceView current = read(userId, false);
            LocalTime start = command.quietStart() == null ? current.quietStart() : command.quietStart();
            LocalTime end = command.quietEnd() == null ? current.quietEnd() : command.quietEnd();
            if (start.equals(end)) throw bad("免打扰开始和结束时间不能相同");
        }
        jdbc.update("""
            UPDATE notification_preference SET
              enabled=COALESCE(?,enabled),relationship_enabled=COALESCE(?,relationship_enabled),
              follow_up_enabled=COALESCE(?,follow_up_enabled),event_enabled=COALESCE(?,event_enabled),
              memory_enabled=COALESCE(?,memory_enabled),quiet_hours_enabled=COALESCE(?,quiet_hours_enabled),
              quiet_start=COALESCE(?,quiet_start),quiet_end=COALESCE(?,quiet_end),
              timezone=COALESCE(?,timezone),daily_limit=?
            WHERE user_id=?
            """, command.enabled(), command.relationshipEnabled(), command.followUpEnabled(),
            command.eventEnabled(), command.memoryEnabled(), command.quietHoursEnabled(),
            command.quietStart(), command.quietEnd(), timezone, properties.dailyLimit(), userId);
        if (timezone != null) jdbc.update("UPDATE `user` SET timezone=? WHERE id=?", timezone, userId);
        return read(userId, false);
    }

    @Transactional
    public PreferenceView synchronizeTimezone(long userId, String timezoneValue) {
        ZoneId timezone = validateTimezone(timezoneValue);
        lockUser(userId);
        insertDefault(userId);
        jdbc.update("UPDATE notification_preference SET timezone=?,daily_limit=? WHERE user_id=?",
            timezone.getId(), properties.dailyLimit(), userId);
        jdbc.update("UPDATE `user` SET timezone=? WHERE id=?", timezone.getId(), userId);
        return read(userId, false);
    }

    public ZoneId validateTimezone(String value) {
        String normalized = value == null || value.isBlank() ? properties.defaultTimezone() : value.trim();
        try {
            ZoneId zone = ZoneId.of(normalized);
            // Fixed numeric offsets are valid ZoneIds but not IANA region identifiers required by this API.
            if (!zone.getId().contains("/")) throw new ZoneRulesException("not an IANA region");
            return zone;
        } catch (Exception exception) {
            throw bad("timezone 必须是合法的 IANA ZoneId");
        }
    }

    private void insertDefault(long userId) {
        jdbc.update("""
            INSERT IGNORE INTO notification_preference
              (user_id,enabled,relationship_enabled,follow_up_enabled,event_enabled,memory_enabled,
               quiet_hours_enabled,quiet_start,quiet_end,timezone,daily_limit)
            VALUES (?,1,1,1,1,1,1,?,?,?,?)
            """, userId, properties.defaultQuietStart(), properties.defaultQuietEnd(),
            properties.defaultTimezone(), properties.dailyLimit());
    }

    private void synchronizeConfiguredLimit(long userId) {
        jdbc.update("UPDATE notification_preference SET daily_limit=? WHERE user_id=? AND daily_limit<>?",
            properties.dailyLimit(), userId, properties.dailyLimit());
    }

    private PreferenceView read(long userId, boolean lock) {
        PreferenceView value = readOptional(userId, lock);
        if (value == null) throw new ApiException(HttpStatus.NOT_FOUND, "通知偏好不存在");
        return value;
    }

    private PreferenceView readOptional(long userId, boolean lock) {
        return jdbc.query("""
            SELECT enabled,relationship_enabled,follow_up_enabled,event_enabled,memory_enabled,
                   quiet_hours_enabled,quiet_start,quiet_end,timezone,daily_limit
            FROM notification_preference WHERE user_id=?
            """ + (lock ? " FOR UPDATE" : ""), (rs, row) -> new PreferenceView(
                rs.getBoolean("enabled"), rs.getBoolean("relationship_enabled"),
                rs.getBoolean("follow_up_enabled"), rs.getBoolean("event_enabled"),
                rs.getBoolean("memory_enabled"), rs.getBoolean("quiet_hours_enabled"),
                rs.getTime("quiet_start").toLocalTime(), rs.getTime("quiet_end").toLocalTime(),
                rs.getString("timezone"), rs.getInt("daily_limit")), userId).stream().findFirst().orElse(null);
    }

    private void lockUser(long userId) {
        if (jdbc.query("SELECT id FROM `user` WHERE id=? AND status=1 FOR UPDATE",
            (rs, row) -> rs.getLong(1), userId).isEmpty()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "用户不可用");
        }
    }

    private ApiException bad(String message) { return new ApiException(HttpStatus.BAD_REQUEST, message); }

    public record PreferenceView(boolean enabled, boolean relationshipEnabled, boolean followUpEnabled,
                                 boolean eventEnabled, boolean memoryEnabled, boolean quietHoursEnabled,
                                 LocalTime quietStart, LocalTime quietEnd, String timezone, int dailyLimit) { }

    public record UpdatePreferenceCommand(Boolean enabled, Boolean relationshipEnabled, Boolean followUpEnabled,
                                          Boolean eventEnabled, Boolean memoryEnabled, Boolean quietHoursEnabled,
                                          LocalTime quietStart, LocalTime quietEnd, String timezone,
                                          Integer dailyLimit) { }
}
