package com.virtualaipet.analytics;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Side-channel event writer. Facts are emitted after the enclosing business transaction commits;
 * an analytics outage is logged but cannot roll back pet, chat, memory, or event state.
 */
@Service
public final class AnalyticsEventService {
    private static final Logger log = LoggerFactory.getLogger(AnalyticsEventService.class);
    private static final int MAX_PROPERTIES_BYTES = 4096;
    private static final Set<String> SENSITIVE = Set.of("message", "content", "chatcontent", "memorycontent", "prompt", "response",
        "authorization", "accesstoken", "refreshtoken", "pushtoken", "phone", "email", "privatekey");
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final TransactionTemplate requiresNew;

    public AnalyticsEventService(JdbcTemplate jdbc, ObjectMapper json, PlatformTransactionManager manager) {
        this.jdbc = jdbc;
        this.json = json;
        this.requiresNew = new TransactionTemplate(manager);
        this.requiresNew.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public void recordAfterCommit(AnalyticsEventCommand command) {
        if (TransactionSynchronizationManager.isActualTransactionActive()
            && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { recordSafely(command); }
            });
        } else {
            recordSafely(command);
        }
    }

    /** Idempotent write for callers that are already after a completed business transaction. */
    public void recordSafely(AnalyticsEventCommand command) {
        try {
            requiresNew.executeWithoutResult(status -> record(command));
        } catch (RuntimeException failure) {
            log.error("analytics_event_write_failed eventType={} eventId={} error={}",
                command == null || command.eventType() == null ? "UNKNOWN" : command.eventType().eventName(),
                command == null ? "UNKNOWN" : safeId(command.eventId()), failure.getClass().getSimpleName());
        }
    }

    public void record(AnalyticsEventCommand command) {
        if (command == null || command.eventType() == null) throw new IllegalArgumentException("eventType is required");
        String eventId = requireId(command.eventId());
        Map<String, Object> properties = validatedProperties(command.eventType(), command.properties());
        LocalDateTime eventTime = command.eventTime() == null ? LocalDateTime.now(ZoneOffset.UTC) : command.eventTime();
        LocalDateTime receivedAt = LocalDateTime.now(ZoneOffset.UTC);
        String propertiesJson = serialize(properties);
        try {
            jdbc.update("""
                INSERT INTO analytics_event(event_id,event_name,event_version,event_time,received_at,user_id,pet_id,source,request_id,
                    notification_id,event_record_id,memory_id,properties_json)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,CAST(? AS JSON))
                """, eventId, command.eventType().eventName(), command.eventVersion() == null ? command.eventType().version() : command.eventVersion(),
                eventTime, receivedAt, command.userId(), command.petId(), "SERVER", command.requestId(), command.notificationId(),
                command.eventRecordId(), command.memoryId(), propertiesJson);
        } catch (DuplicateKeyException duplicate) {
            // Same deterministic fact can be replayed safely.
        }
    }

    public static String deterministicId(AnalyticsEventType type, String rawKey) {
        if (type == null || rawKey == null || rawKey.isBlank()) throw new IllegalArgumentException("type and rawKey are required");
        String value = type.eventName() + ":" + rawKey.trim();
        if (value.length() <= 160) return value;
        return type.eventName() + ":sha256:" + hex(value).substring(0, 64);
    }

    private Map<String, Object> validatedProperties(AnalyticsEventType type, Map<String, ?> raw) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (raw != null) for (Map.Entry<String, ?> entry : raw.entrySet()) {
            String key = entry.getKey() == null ? "" : entry.getKey().trim();
            String normalized = normalize(key);
            if (key.isBlank()) throw new IllegalArgumentException("analytics property name is required");
            // Catalogued identifier keys such as message_id are safe; uncatalogued content-like keys are rejected.
            if (!type.allowedProperties().contains(key)) {
                if (sensitive(normalized)) throw new IllegalArgumentException("sensitive analytics property: " + key);
                throw new IllegalArgumentException("property is not catalogued: " + key);
            }
            Object value = entry.getValue();
            if (!(value == null || value instanceof String || value instanceof Number || value instanceof Boolean || value instanceof Enum<?>)) {
                throw new IllegalArgumentException("properties must contain simple values only");
            }
            result.put(key, value instanceof Enum<?> e ? e.name() : value);
        }
        return result;
    }

    private String serialize(Map<String, Object> properties) {
        try {
            String serialized = json.writeValueAsString(properties);
            if (serialized.getBytes(StandardCharsets.UTF_8).length > MAX_PROPERTIES_BYTES) throw new IllegalArgumentException("properties are too large");
            return serialized;
        } catch (JsonProcessingException failure) {
            throw new IllegalArgumentException("properties cannot be serialized", failure);
        }
    }

    private String requireId(String value) {
        if (value == null || value.isBlank() || value.length() > 160) throw new IllegalArgumentException("eventId must be 1..160 characters");
        return value;
    }
    private static boolean sensitive(String normalized) { return SENSITIVE.stream().anyMatch(normalized::contains); }
    private static String normalize(String value) { return value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", ""); }
    private static String safeId(String value) { return value == null ? "NULL" : value.substring(0, Math.min(32, value.length())); }
    private static String hex(String value) { try { return java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); } catch (Exception e) { throw new IllegalStateException(e); } }

    public record AnalyticsEventCommand(AnalyticsEventType eventType, String eventId, Long userId, Long petId,
                                        String requestId, Long notificationId, Long eventRecordId, Long memoryId,
                                        Integer eventVersion, LocalDateTime eventTime, Map<String, ?> properties) {
        public AnalyticsEventCommand(AnalyticsEventType eventType, String eventId, Long userId, Long petId,
                                     String requestId, Long notificationId, Long eventRecordId, Long memoryId,
                                     Map<String, ?> properties) {
            this(eventType, eventId, userId, petId, requestId, notificationId, eventRecordId, memoryId, null, null, properties);
        }
    }
}
