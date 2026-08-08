package com.virtualaipet.notification;

import com.virtualaipet.notification.PushNotificationPolicy.Decision;
import com.virtualaipet.notification.PushNotificationPolicy.DeviceTarget;
import com.virtualaipet.notification.PushNotificationPolicy.NotificationCandidate;
import com.virtualaipet.time.AppClock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** Database polling dispatcher. Provider I/O always happens after the lease transaction commits. */
@Component
public class PushNotificationDispatcher {
    private static final Logger log = LoggerFactory.getLogger(PushNotificationDispatcher.class);

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final PushNotificationPolicy policy;
    private final PushProvider provider;
    private final PushNotificationProperties properties;
    private final AppClock clock;

    public PushNotificationDispatcher(JdbcTemplate jdbc, TransactionTemplate transactions,
                                      PushNotificationPolicy policy, PushProvider provider,
                                      PushNotificationProperties properties, AppClock clock) {
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.policy = policy;
        this.provider = provider;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${virtual-pet.push.dispatch-interval-ms:5000}",
               initialDelayString = "${virtual-pet.push.dispatch-initial-delay-ms:5000}")
    public void scheduledDispatch() {
        if (properties.enabled() && properties.dispatcherEnabled()) dispatch();
    }

    public int dispatch() {
        if (!properties.enabled() || !properties.dispatcherEnabled()) return 0;
        LocalDateTime nowUtc = nowUtc();
        List<Long> ids = jdbc.query("""
            SELECT id FROM push_notification
            WHERE (
              (status IN ('PENDING','FAILED_RETRYABLE') AND (lease_until IS NULL OR lease_until<=?)) OR
              (status='SENDING' AND lease_until<=?)
            ) AND (scheduled_at<=? OR expire_at<=?)
            ORDER BY scheduled_at,id LIMIT ?
            """, (rs, row) -> rs.getLong(1), nowUtc, nowUtc, nowUtc, nowUtc, properties.batchSize());
        int claimed = 0;
        for (Long id : ids) if (dispatchOne(id)) claimed++;
        return claimed;
    }

    public boolean dispatchOne(long notificationId) {
        if (!properties.enabled() || !properties.dispatcherEnabled()) return false;
        DeliveryWork work = transactions.execute(status -> acquire(notificationId, nowUtc()));
        if (work == null) return false;

        PushProvider.PushDeliveryResult result;
        try {
            result = provider.send(new PushProvider.PushDeliveryRequest(
                work.notificationId(), work.notificationType(), work.device().id(), work.device().pushToken(),
                work.device().platform(), work.device().environment(), work.title(), work.body(), work.deepLink()));
        } catch (RuntimeException providerFailure) {
            log.warn("push provider failed notification={} error={}", masked(work.notificationId()),
                providerFailure.getClass().getSimpleName());
            result = new PushProvider.PushDeliveryResult(PushProvider.Result.RETRYABLE_FAILURE,
                null, "PROVIDER_EXCEPTION", providerFailure.getClass().getSimpleName());
        }
        PushProvider.PushDeliveryResult finalResult = result;
        transactions.executeWithoutResult(status -> finalizeAttempt(work, finalResult, nowUtc()));
        return true;
    }

    private DeliveryWork acquire(long id, LocalDateTime nowUtc) {
        NotificationCandidate notification = loadForUpdate(id);
        if (notification == null) return null;

        if ("SENDING".equals(notification.status())) {
            if (notification.leaseUntil() == null || notification.leaseUntil().isAfter(nowUtc)) return null;
            int recovered = notification.leaseToken() == null
                ? jdbc.update("""
                    UPDATE push_notification SET status='FAILED_RETRYABLE',lease_until=NULL,lease_token=NULL
                    WHERE id=? AND status='SENDING' AND lease_token IS NULL
                    """, id)
                : jdbc.update("""
                    UPDATE push_notification SET status='FAILED_RETRYABLE',lease_until=NULL,lease_token=NULL
                    WHERE id=? AND status='SENDING' AND lease_token=?
                    """, id, notification.leaseToken());
            if (recovered != 1) return null;
            notification = loadForUpdate(id);
        }

        if (notification.expireAt() != null && !notification.expireAt().isAfter(nowUtc)) {
            transitionTerminal(notification, "EXPIRED", "EXPIRED", nowUtc);
            return null;
        }
        if (notification.scheduledAt().isAfter(nowUtc)) return null;

        PushNotificationPolicy.Evaluation evaluation = policy.evaluate(notification, nowUtc);
        if (evaluation.decision() == Decision.EXPIRED) {
            transitionTerminal(notification, "EXPIRED", "EXPIRED", nowUtc);
            return null;
        }
        if (evaluation.decision() == Decision.DELAY_QUIET_HOURS) {
            jdbc.update("UPDATE push_notification SET scheduled_at=?,lease_until=NULL,lease_token=NULL "
                    + "WHERE id=? AND status=?",
                evaluation.scheduledAt(), notification.id(), notification.status());
            return null;
        }
        if (evaluation.decision().name().startsWith("SUPPRESS_")) {
            transitionTerminal(notification, "SUPPRESSED", evaluation.decision().name().substring("SUPPRESS_".length()), nowUtc);
            return null;
        }
        if (evaluation.decision() != Decision.ALLOW) return null;

        String leaseToken = UUID.randomUUID().toString();
        LocalDateTime leaseUntil = nowUtc.plusSeconds(properties.leaseSeconds());
        int updated = jdbc.update("""
            UPDATE push_notification
            SET status='SENDING',lease_until=?,lease_token=?,attempt_count=attempt_count+1,updated_at=?
            WHERE id=? AND status=? AND (lease_until IS NULL OR lease_until<=?)
            """, leaseUntil, leaseToken, nowUtc, notification.id(), notification.status(), nowUtc);
        if (updated != 1) return null;
        return new DeliveryWork(notification.id(), notification.notificationType(), notification.attemptCount() + 1,
            leaseToken, evaluation.device(), notification.title(), notification.body(), notification.deepLink());
    }

    private void transitionTerminal(NotificationCandidate notification, String status, String reason,
                                    LocalDateTime nowUtc) {
        jdbc.update("""
            UPDATE push_notification SET status=?,suppressed_reason=?,lease_until=NULL,lease_token=NULL
            WHERE id=? AND status=?
            """, status, reason, notification.id(), notification.status());
    }

    private void finalizeAttempt(DeliveryWork work, PushProvider.PushDeliveryResult result, LocalDateTime nowUtc) {
        Integer owned = jdbc.queryForObject("""
            SELECT COUNT(*) FROM push_notification
            WHERE id=? AND status='SENDING' AND lease_token=?
            """, Integer.class, work.notificationId(), work.leaseToken());
        if (owned == null || owned != 1) return; // fencing: a recovered worker owns this row now

        // Lock the shared device parent before inserting the FK child. Concurrent successes then
        // serialize instead of each holding a shared FK lock and deadlocking on an S-to-X upgrade.
        jdbc.query("SELECT id FROM device_push_token WHERE id=? FOR UPDATE",
            (rs, row) -> rs.getLong(1), work.device().id());

        try {
            jdbc.update("""
                INSERT INTO push_delivery_attempt
                  (notification_id,device_token_id,attempt_no,provider,provider_message_id,
                   request_time,response_time,result,error_code,error_message)
                VALUES (?,?,?,?,?,?,?, ?,?,?)
                """, work.notificationId(), work.device().id(), work.attemptNo(), properties.provider(),
                truncate(result.providerMessageId(), 128), nowUtc, nowUtc, result.result().name(),
                truncate(result.errorCode(), 64), truncate(result.errorMessage(), 256));
        } catch (DuplicateKeyException duplicateAttempt) {
            log.warn("duplicate delivery attempt fenced notification={} attempt={}",
                masked(work.notificationId()), work.attemptNo());
            return;
        }

        switch (result.result()) {
            case SUCCESS -> {
                jdbc.update("""
                    UPDATE push_notification SET status='SENT',sent_at=?,lease_until=NULL,lease_token=NULL,updated_at=?
                    WHERE id=? AND status='SENDING' AND lease_token=?
                    """, nowUtc, nowUtc, work.notificationId(), work.leaseToken());
                jdbc.update("UPDATE device_push_token SET last_success_at=? WHERE id=? AND status='ACTIVE'",
                    nowUtc, work.device().id());
            }
            case INVALID_TOKEN -> {
                jdbc.update("UPDATE device_push_token SET status='INVALID',invalidated_at=? WHERE id=? AND status='ACTIVE'",
                    nowUtc, work.device().id());
                finalFailure(work, "INVALID_TOKEN");
            }
            case FINAL_FAILURE -> finalFailure(work, "FINAL_FAILURE");
            case RETRYABLE_FAILURE -> retryOrFail(work, nowUtc);
        }
    }

    private void retryOrFail(DeliveryWork work, LocalDateTime nowUtc) {
        if (work.attemptNo() > properties.maxRetries()) {
            finalFailure(work, "RETRY_EXHAUSTED");
            return;
        }
        Duration delay = properties.retryDelay(work.attemptNo());
        jdbc.update("""
            UPDATE push_notification
            SET status='FAILED_RETRYABLE',scheduled_at=?,suppressed_reason=NULL,lease_until=NULL,lease_token=NULL
            WHERE id=? AND status='SENDING' AND lease_token=?
            """, nowUtc.plus(delay), work.notificationId(), work.leaseToken());
    }

    private void finalFailure(DeliveryWork work, String reason) {
        jdbc.update("""
            UPDATE push_notification
            SET status='FAILED_FINAL',suppressed_reason=?,lease_until=NULL,lease_token=NULL
            WHERE id=? AND status='SENDING' AND lease_token=?
            """, reason, work.notificationId(), work.leaseToken());
    }

    private NotificationCandidate loadForUpdate(long id) {
        return jdbc.query("""
            SELECT id,user_id,notification_type,category,status,scheduled_at,expire_at,attempt_count,
                   lease_until,lease_token,title,body,deep_link
            FROM push_notification WHERE id=? FOR UPDATE
            """, (rs, row) -> new NotificationCandidate(
                rs.getLong("id"), rs.getLong("user_id"), rs.getString("notification_type"),
                rs.getString("category"), rs.getString("status"),
                rs.getTimestamp("scheduled_at").toLocalDateTime(), rs.getTimestamp("expire_at").toLocalDateTime(),
                rs.getInt("attempt_count"),
                rs.getTimestamp("lease_until") == null ? null : rs.getTimestamp("lease_until").toLocalDateTime(),
                rs.getString("lease_token"), rs.getString("title"), rs.getString("body"),
                rs.getString("deep_link")), id).stream().findFirst().orElse(null);
    }

    private LocalDateTime nowUtc() { return LocalDateTime.ofInstant(clock.currentInstant(), ZoneOffset.UTC); }
    private String truncate(String value, int max) { return value == null ? null : value.substring(0, Math.min(max, value.length())); }
    private String masked(long id) { String value = Long.toString(id); return value.length() <= 3 ? "***" : "***" + value.substring(value.length() - 3); }

    private record DeliveryWork(long notificationId, String notificationType, int attemptNo, String leaseToken,
                                DeviceTarget device, String title, String body, String deepLink) { }
}
