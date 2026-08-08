package com.virtualaipet.notification;

import com.virtualaipet.api.ApiException;
import com.virtualaipet.time.AppClock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The single transactional entry point for the database-backed push outbox. */
@Service
public class PushNotificationService {
    private static final Set<String> CATEGORIES = Set.of("RELATIONSHIP", "FOLLOW_UP", "EVENT", "MEMORY");
    private static final Set<String> TARGET_TYPES = Set.of("CHAT", "EVENT", "MEMORY");
    private static final Set<String> NOTIFICATION_TYPES = Set.of(
        "RELATIONSHIP_MILESTONE", "FOLLOW_UP", "EVENT_AWAITING_ADVICE", "EVENT_COMPLETED",
        "SHARED_MEMORY_CREATED", "MEMORY_RECALL");
    private static final Pattern DEEP_LINK = Pattern.compile("^/(?:chat|events/[0-9]+|memories/[A-Za-z0-9_-]+)$");
    private static final Pattern INTERNAL_JSON_KEY = Pattern.compile(
        "(?i)(structured_(?:result|metadata)_json|internal_json|engineType|definitionVersion)\\s*[\"':=]");

    private final JdbcTemplate jdbc;
    private final PushNotificationProperties properties;
    private final AppClock clock;

    public PushNotificationService(JdbcTemplate jdbc, PushNotificationProperties properties, AppClock clock) {
        this.jdbc = jdbc;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional
    public CreatePushNotificationResult createNotification(CreatePushNotificationCommand raw) {
        CreatePushNotificationCommand command = validate(raw);
        validateOwnership(command);

        LocalDateTime nowUtc = LocalDateTime.ofInstant(clock.currentInstant(), ZoneOffset.UTC);
        String status = "PENDING";
        String reason = null;
        CreateDisposition disposition = CreateDisposition.CREATED;
        if (!properties.enabled()) {
            status = "SUPPRESSED";
            reason = "PUSH_DISABLED";
            disposition = CreateDisposition.SUPPRESSED;
        } else if (!command.expireAt().isAfter(nowUtc)) {
            status = "EXPIRED";
            reason = "EXPIRED_AT_CREATION";
            disposition = CreateDisposition.SUPPRESSED;
        }

        jdbc.execute("SET @p0_push_duplicate=0");
        jdbc.update("""
                INSERT INTO push_notification
                  (user_id,proactive_message_id,notification_type,category,target_type,target_id,
                   title,body,deep_link,dedup_key,scheduled_at,expire_at,status,suppressed_reason)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                ON DUPLICATE KEY UPDATE
                  id=id+(0*LAST_INSERT_ID(id))+(0*(@p0_push_duplicate:=1))
                """, command.userId(), command.proactiveMessageId(), command.notificationType(), command.category(),
                command.targetType(), command.targetId(), command.title(), command.body(), command.deepLink(),
                command.dedupKey(), command.scheduledAt(), command.expireAt(), status, reason);
        int duplicate = jdbc.queryForObject("SELECT COALESCE(@p0_push_duplicate,0)", Integer.class);
        long id = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        return new CreatePushNotificationResult(duplicate == 0 ? disposition : CreateDisposition.DUPLICATE, id);
    }

    public NotificationStatusView currentUserNotification(long userId, long notificationId) {
        List<NotificationStatusView> rows = jdbc.query("""
            SELECT id,notification_type,category,target_type,target_id,status,suppressed_reason,
                   scheduled_at,expire_at,sent_at,attempt_count
            FROM push_notification WHERE id=? AND user_id=?
            """, (rs, row) -> new NotificationStatusView(
                rs.getLong("id"), rs.getString("notification_type"), rs.getString("category"),
                rs.getString("target_type"), (Long) rs.getObject("target_id"), rs.getString("status"),
                rs.getString("suppressed_reason"), rs.getTimestamp("scheduled_at").toLocalDateTime(),
                rs.getTimestamp("expire_at").toLocalDateTime(),
                rs.getTimestamp("sent_at") == null ? null : rs.getTimestamp("sent_at").toLocalDateTime(),
                rs.getInt("attempt_count")), notificationId, userId);
        if (!rows.isEmpty()) return rows.getFirst();
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM push_notification WHERE id=?", Integer.class, notificationId);
        if (exists != null && exists > 0) throw new ApiException(HttpStatus.FORBIDDEN, "无权访问其他用户的通知");
        throw new ApiException(HttpStatus.NOT_FOUND, "通知不存在");
    }

    private CreatePushNotificationCommand validate(CreatePushNotificationCommand command) {
        if (command == null || command.userId() <= 0) throw bad("通知参数无效");
        String type = required(command.notificationType(), "notificationType", 48);
        String category = required(command.category(), "category", 24);
        String targetType = required(command.targetType(), "targetType", 32);
        String title = required(command.title(), "title", 128);
        String body = required(command.body(), "body", 256);
        String deepLink = required(command.deepLink(), "deepLink", 256);
        String dedupKey = required(command.dedupKey(), "dedupKey", 192);
        if (!NOTIFICATION_TYPES.contains(type) || !CATEGORIES.contains(category) || !TARGET_TYPES.contains(targetType)) {
            throw bad("通知类型、分类或目标类型不在白名单中");
        }
        if (command.targetId() == null || command.targetId() <= 0) throw bad("targetId 无效");
        if (!DEEP_LINK.matcher(deepLink).matches()) throw bad("deepLink 不在白名单中");
        if (looksLikeInternalJson(title) || looksLikeInternalJson(body)) throw bad("通知内容不能包含内部 JSON");
        if (command.scheduledAt() == null || command.expireAt() == null
            || !command.expireAt().isAfter(command.scheduledAt())) throw bad("通知时间窗口无效");
        return new CreatePushNotificationCommand(command.userId(), command.proactiveMessageId(), type, category,
            targetType, command.targetId(), title, body, deepLink, dedupKey,
            command.scheduledAt(), command.expireAt());
    }

    private void validateOwnership(CreatePushNotificationCommand command) {
        Integer user = jdbc.queryForObject("SELECT COUNT(*) FROM `user` WHERE id=? AND status=1", Integer.class, command.userId());
        if (user == null || user != 1) throw new ApiException(HttpStatus.FORBIDDEN, "用户不可用");

        if (command.proactiveMessageId() != null) {
            List<String> content = jdbc.query("""
                SELECT m.content FROM pet_chat_message m JOIN pet p ON p.id=m.pet_id
                WHERE m.id=? AND p.user_id=? AND m.message_type='PROACTIVE'
                """, (rs, row) -> rs.getString(1), command.proactiveMessageId(), command.userId());
            if (content.isEmpty()) forbidOrMissing("pet_chat_message", command.proactiveMessageId(), "主动消息");
            if (normalize(content.getFirst()).equals(normalize(command.body()))) {
                throw bad("通知正文不能直接使用完整聊天原文");
            }
        }

        String ownershipSql = switch (command.targetType()) {
            case "CHAT" -> "SELECT COUNT(*) FROM pet_chat_message m JOIN pet p ON p.id=m.pet_id WHERE m.id=? AND p.user_id=?";
            case "EVENT" -> "SELECT COUNT(*) FROM pet_event_record e JOIN pet p ON p.id=e.pet_id WHERE e.id=? AND p.user_id=?";
            case "MEMORY" -> "SELECT COUNT(*) FROM shared_memory m JOIN pet p ON p.id=m.pet_id WHERE m.id=? AND p.user_id=?";
            default -> throw bad("目标类型无效");
        };
        Integer owned = jdbc.queryForObject(ownershipSql, Integer.class, command.targetId(), command.userId());
        if (owned == null || owned != 1) throw new ApiException(HttpStatus.FORBIDDEN, "通知目标不属于当前用户");
    }

    private void forbidOrMissing(String table, long id, String label) {
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE id=?", Integer.class, id);
        if (exists != null && exists > 0) throw new ApiException(HttpStatus.FORBIDDEN, label + "不属于当前用户");
        throw bad(label + "不存在");
    }

    private boolean looksLikeInternalJson(String value) {
        String trimmed = value.trim();
        return (trimmed.startsWith("{") && trimmed.endsWith("}"))
            || (trimmed.startsWith("[") && trimmed.endsWith("]"))
            || INTERNAL_JSON_KEY.matcher(trimmed).find();
    }

    private String normalize(String value) { return value == null ? "" : value.trim().replaceAll("\\s+", " "); }

    private String required(String value, String field, int maxCodePoints) {
        String normalized = value == null ? "" : value.trim();
        if (normalized.isEmpty() || normalized.codePointCount(0, normalized.length()) > maxCodePoints) {
            throw bad(field + " 无效或超过长度限制");
        }
        return normalized;
    }

    private ApiException bad(String message) { return new ApiException(HttpStatus.BAD_REQUEST, message); }

    public enum CreateDisposition { CREATED, DUPLICATE, SUPPRESSED }

    public record CreatePushNotificationCommand(long userId, Long proactiveMessageId, String notificationType,
                                                String category, String targetType, Long targetId,
                                                String title, String body, String deepLink, String dedupKey,
                                                LocalDateTime scheduledAt, LocalDateTime expireAt) { }

    public record CreatePushNotificationResult(CreateDisposition result, long notificationId) { }

    public record NotificationStatusView(long id, String notificationType, String category, String targetType,
                                         Long targetId, String status, String suppressedReason,
                                         LocalDateTime scheduledAt, LocalDateTime expireAt,
                                         LocalDateTime sentAt, int attemptCount) { }
}
