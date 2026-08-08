package com.virtualaipet.notification;

import com.virtualaipet.api.ApiException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Current-user device registration. Push tokens never leave this service in logs or API responses. */
@Service
public class DevicePushTokenService {
    private static final List<String> PLATFORMS = List.of("IOS", "ANDROID");
    private static final List<String> ENVIRONMENTS = List.of("sandbox", "production");
    private static final List<String> PERMISSIONS = List.of("notDetermined", "authorized", "provisional", "denied");

    private final JdbcTemplate jdbc;
    private final NotificationPreferenceService preferences;

    public DevicePushTokenService(JdbcTemplate jdbc, NotificationPreferenceService preferences) {
        this.jdbc = jdbc;
        this.preferences = preferences;
    }

    @Transactional
    public DeviceView registerOrRefresh(long userId, RegisterDeviceCommand command) {
        RegisterDeviceCommand normalized = validate(command);
        // One stable lock order (user -> preference -> token rows) prevents first-registration
        // deadlocks when the same account reports a device from many request threads.
        if (jdbc.query("SELECT id FROM `user` WHERE id=? AND status=1 FOR UPDATE",
            (rs, row) -> rs.getLong(1), userId).isEmpty()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "用户不可用");
        }
        preferences.synchronizeTimezone(userId, normalized.timezone());

        // The generated active_push_token unique key is the final concurrency guard. Locking both
        // business keys first keeps ordinary account switches deterministic and avoids token leaks.
        jdbc.query("SELECT id FROM device_push_token WHERE (user_id=? AND device_id=?) OR push_token=? FOR UPDATE",
            (rs, row) -> rs.getLong(1), userId, normalized.deviceId(), normalized.pushToken());
        jdbc.update("UPDATE device_push_token SET status='INVALID',invalidated_at=NOW(3) "
                + "WHERE push_token=? AND user_id<>? AND status='ACTIVE'",
            normalized.pushToken(), userId);

        Long id = ownedDeviceId(userId, normalized.deviceId(), true);
        if (id == null) {
            try {
                jdbc.update("""
                    INSERT INTO device_push_token
                      (user_id,device_id,platform,push_token,app_version,device_model,environment,
                       permission_status,status,last_registered_at)
                    VALUES (?,?,?,?,?,?,?,?,?,NOW(3))
                    """, userId, normalized.deviceId(), normalized.platform(), normalized.pushToken(),
                    normalized.appVersion(), normalized.deviceModel(), normalized.environment(),
                    normalized.permissionStatus(), pushable(normalized.permissionStatus()) ? "ACTIVE" : "INACTIVE");
            } catch (DuplicateKeyException race) {
                // A concurrent first registration of the same user/device won. Updating that exact
                // ownership row is safe; a token owned by somebody else is never updated here.
                id = ownedDeviceId(userId, normalized.deviceId(), true);
                if (id == null) throw race;
                update(id, normalized);
            }
        } else {
            update(id, normalized);
        }
        return currentDevice(userId, normalized.deviceId());
    }

    @Transactional
    public DeviceView updatePermission(long userId, String deviceId, String permissionStatus) {
        String normalizedDeviceId = required(deviceId, "deviceId", 128);
        String permission = required(permissionStatus, "permissionStatus", 24);
        if (!PERMISSIONS.contains(permission)) throw bad("无效通知权限状态");
        long id = requireOwnedDevice(userId, normalizedDeviceId);
        jdbc.update("UPDATE device_push_token SET permission_status=?,status=?,invalidated_at=?,updated_at=NOW(3) "
                + "WHERE id=? AND user_id=? AND status<>'INVALID'",
            permission, pushable(permission) ? "ACTIVE" : "INACTIVE",
            pushable(permission) ? null : LocalDateTime.now(), id, userId);
        return currentDevice(userId, normalizedDeviceId);
    }

    @Transactional
    public void unbindCurrentDevice(long userId, String deviceId) {
        long id = requireOwnedDevice(userId, required(deviceId, "deviceId", 128));
        jdbc.update("UPDATE device_push_token SET status='INACTIVE',invalidated_at=NOW(3),updated_at=NOW(3) "
            + "WHERE id=? AND user_id=? AND status<>'INVALID'", id, userId);
    }

    public DeviceView currentDevice(long userId, String deviceId) {
        String normalizedDeviceId = required(deviceId, "deviceId", 128);
        List<DeviceView> rows = jdbc.query("""
            SELECT id,device_id,platform,app_version,device_model,environment,permission_status,status,
                   last_registered_at,last_success_at
            FROM device_push_token WHERE user_id=? AND device_id=?
            """, (rs, row) -> new DeviceView(
                rs.getLong("id"), rs.getString("device_id"), rs.getString("platform"),
                rs.getString("app_version"), rs.getString("device_model"), rs.getString("environment"),
                rs.getString("permission_status"), rs.getString("status"),
                rs.getTimestamp("last_registered_at").toLocalDateTime(),
                rs.getTimestamp("last_success_at") == null ? null : rs.getTimestamp("last_success_at").toLocalDateTime()),
            userId, normalizedDeviceId);
        if (!rows.isEmpty()) return rows.getFirst();
        forbidIfOwnedByAnotherUser(userId, normalizedDeviceId);
        throw new ApiException(HttpStatus.NOT_FOUND, "当前设备没有已登记的推送令牌");
    }

    private void update(long id, RegisterDeviceCommand command) {
        jdbc.update("""
            UPDATE device_push_token
            SET platform=?,push_token=?,app_version=?,device_model=?,environment=?,permission_status=?,
                status=?,last_registered_at=NOW(3),invalidated_at=?,updated_at=NOW(3)
            WHERE id=?
            """, command.platform(), command.pushToken(), command.appVersion(), command.deviceModel(),
            command.environment(), command.permissionStatus(),
            pushable(command.permissionStatus()) ? "ACTIVE" : "INACTIVE",
            pushable(command.permissionStatus()) ? null : LocalDateTime.now(), id);
    }

    private RegisterDeviceCommand validate(RegisterDeviceCommand command) {
        if (command == null) throw bad("推送设备参数无效");
        String platform = required(command.platform(), "platform", 16).toUpperCase(Locale.ROOT);
        String environment = required(command.environment(), "environment", 16);
        String permission = required(command.permissionStatus(), "permissionStatus", 24);
        if (!PLATFORMS.contains(platform) || !ENVIRONMENTS.contains(environment) || !PERMISSIONS.contains(permission)) {
            throw bad("推送设备参数无效");
        }
        return new RegisterDeviceCommand(required(command.deviceId(), "deviceId", 128), platform,
            required(command.pushToken(), "pushToken", 512), optional(command.appVersion(), 64),
            optional(command.deviceModel(), 128), environment, permission,
            preferences.validateTimezone(command.timezone()).getId());
    }

    private long requireOwnedDevice(long userId, String deviceId) {
        Long id = ownedDeviceId(userId, deviceId, false);
        if (id != null) return id;
        forbidIfOwnedByAnotherUser(userId, deviceId);
        throw new ApiException(HttpStatus.NOT_FOUND, "当前设备没有已登记的推送令牌");
    }

    private Long ownedDeviceId(long userId, String deviceId, boolean lock) {
        return jdbc.query("SELECT id FROM device_push_token WHERE user_id=? AND device_id=?" + (lock ? " FOR UPDATE" : ""),
            (rs, row) -> rs.getLong(1), userId, deviceId).stream().findFirst().orElse(null);
    }

    private void forbidIfOwnedByAnotherUser(long userId, String deviceId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM device_push_token WHERE device_id=? AND user_id<>?",
            Integer.class, deviceId, userId);
        if (count != null && count > 0) throw new ApiException(HttpStatus.FORBIDDEN, "无权访问其他用户的推送设备");
    }

    private boolean pushable(String permission) {
        return "authorized".equals(permission) || "provisional".equals(permission);
    }

    private String required(String value, String field, int max) {
        String normalized = value == null ? "" : value.trim();
        if (normalized.isEmpty() || normalized.length() > max) throw bad(field + " 无效");
        return normalized;
    }

    private String optional(String value, int max) {
        if (value == null || value.isBlank()) return null;
        String normalized = value.trim();
        if (normalized.length() > max) throw bad("设备信息过长");
        return normalized;
    }

    private ApiException bad(String message) { return new ApiException(HttpStatus.BAD_REQUEST, message); }

    public record RegisterDeviceCommand(String deviceId, String platform, String pushToken, String appVersion,
                                        String deviceModel, String environment, String permissionStatus,
                                        String timezone) { }

    public record DeviceView(long id, String deviceId, String platform, String appVersion, String deviceModel,
                             String environment, String permissionStatus, String status,
                             LocalDateTime lastRegisteredAt, LocalDateTime lastSuccessAt) { }
}
