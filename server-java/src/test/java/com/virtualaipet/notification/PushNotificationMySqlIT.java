package com.virtualaipet.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.virtualaipet.api.ApiException;
import com.virtualaipet.auth.BearerTokenService;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

@EnabledIfSystemProperty(named = "push.mysql.it", matches = "true")
@SpringBootTest(properties = {
    "spring.datasource.url=${push.mysql.url:jdbc:mysql://127.0.0.1:3306/ai_pet?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai}",
    "spring.datasource.username=${push.mysql.username:root}",
    "spring.datasource.password=${push.mysql.password:}",
    "spring.datasource.hikari.maximum-pool-size=30",
    "virtual-pet.auth.secret=0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
    "virtual-pet.ai.mode=template",
    "virtual-pet.push.enabled=true",
    "virtual-pet.push.provider=LOGGING",
    "virtual-pet.push.dispatcher-enabled=true",
    "virtual-pet.push.dispatch-interval-ms=3600000",
    "virtual-pet.push.dispatch-initial-delay-ms=3600000",
    "virtual-pet.push.batch-size=50",
    "virtual-pet.push.lease-seconds=2",
    "virtual-pet.push.max-retries=3",
    "virtual-pet.push.daily-limit=3",
    "virtual-pet.push.cooldown-minutes=0",
    "virtual-pet.push.schema-bootstrap-enabled=false",
    "virtual-pet.push.default-timezone=Asia/Shanghai",
    "virtual-pet.push.default-quiet-start=22:30:00",
    "virtual-pet.push.default-quiet-end=08:00:00"
})
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import(PushNotificationMySqlIT.ProviderConfiguration.class)
class PushNotificationMySqlIT {
    private static final String PREFIX = "P0PUSHIT_";

    @Autowired JdbcTemplate jdbc;
    @Autowired DevicePushTokenService devices;
    @Autowired NotificationPreferenceService preferences;
    @Autowired PushNotificationService notifications;
    @Autowired PushNotificationDispatcher dispatcher;
    @Autowired RecordingProvider provider;
    @Autowired TransactionTemplate transactions;
    @Autowired BearerTokenService tokens;
    @Autowired MockMvc mvc;

    @BeforeEach
    void before() {
        cleanup();
        provider.reset();
    }

    @AfterEach
    void after() { cleanup(); }

    @Test
    void twentyConcurrentRegistrationsAreIdempotentAndUnbindIsCurrentDeviceOnly() throws Exception {
        Fixture fixture = fixture(false);
        runConcurrently(20, index -> devices.registerOrRefresh(fixture.userId(), new DevicePushTokenService.RegisterDeviceCommand(
            "same-device", "IOS", "same-token-" + fixture.userId(), "1.0", "iPhone", "sandbox",
            "authorized", "Asia/Shanghai")));

        assertEquals(1, count("SELECT COUNT(*) FROM device_push_token WHERE user_id=? AND device_id='same-device'", fixture.userId()));
        assertEquals(1, count("SELECT COUNT(*) FROM device_push_token WHERE user_id=? AND device_id='same-device' AND status='ACTIVE'", fixture.userId()));
        devices.unbindCurrentDevice(fixture.userId(), "same-device");
        assertEquals("INACTIVE", jdbc.queryForObject("SELECT status FROM device_push_token WHERE user_id=? AND device_id='same-device'", String.class, fixture.userId()));
    }

    @Test
    void pushTokenSwitchesUsersWithoutLeavingTwoActiveBindings() {
        Fixture first = fixture(false);
        Fixture second = fixture(false);
        String shared = "switch-token-" + UUID.randomUUID();
        devices.registerOrRefresh(first.userId(), deviceCommand("first-device", shared));
        devices.registerOrRefresh(second.userId(), deviceCommand("second-device", shared));

        assertEquals("INVALID", jdbc.queryForObject("SELECT status FROM device_push_token WHERE user_id=?", String.class, first.userId()));
        assertEquals("ACTIVE", jdbc.queryForObject("SELECT status FROM device_push_token WHERE user_id=?", String.class, second.userId()));
        assertEquals(1, count("SELECT COUNT(*) FROM device_push_token WHERE active_push_token=?", shared));
    }

    @Test
    void defaultsSwitchesTimezoneAndCrossUserApisAreIsolated() throws Exception {
        Fixture owner = fixture(true);
        Fixture other = fixture(true);
        var defaults = preferences.getOrCreate(owner.userId());
        assertTrue(defaults.enabled() && defaults.relationshipEnabled() && defaults.followUpEnabled()
            && defaults.eventEnabled() && defaults.memoryEnabled());
        assertEquals(3, defaults.dailyLimit());
        assertThrows(ApiException.class, () -> preferences.update(owner.userId(),
            new NotificationPreferenceService.UpdatePreferenceCommand(null, null, null, null, null,
                null, null, null, "Mars/Olympus", null)));
        preferences.update(owner.userId(), new NotificationPreferenceService.UpdatePreferenceCommand(
            false, null, null, false, null, false, null, null, "America/Los_Angeles", null));
        assertTrue(preferences.getOrCreate(other.userId()).enabled());

        String ownerToken = tokens.issue(owner.userId());
        mvc.perform(get("/api/notifications/devices/{id}", other.deviceId())
                .header("Authorization", "Bearer " + ownerToken))
            .andExpect(status().isForbidden());
        mvc.perform(patch("/api/notifications/devices/{id}/permission", other.deviceId())
                .header("Authorization", "Bearer " + ownerToken)
                .contentType("application/json").content("{\"permissionStatus\":\"denied\"}"))
            .andExpect(status().isForbidden());

        long otherNotification = create(other, "owner-check", "EVENT_AWAITING_ADVICE").notificationId();
        mvc.perform(get("/api/notifications/{id}", otherNotification)
                .header("Authorization", "Bearer " + ownerToken))
            .andExpect(status().isForbidden());
    }

    @Test
    void twentyConcurrentCreatesProduceOneDeduplicatedNotification() throws Exception {
        Fixture fixture = fixture(true);
        String dedup = "concurrent:" + UUID.randomUUID();
        List<PushNotificationService.CreatePushNotificationResult> results = runConcurrently(20,
            index -> notifications.createNotification(command(fixture, dedup, "EVENT_AWAITING_ADVICE")));

        assertEquals(1, count("SELECT COUNT(*) FROM push_notification WHERE dedup_key=?", dedup));
        assertEquals(1, results.stream().filter(result -> result.result() == PushNotificationService.CreateDisposition.CREATED).count());
        assertEquals(19, results.stream().filter(result -> result.result() == PushNotificationService.CreateDisposition.DUPLICATE).count());
    }

    @Test
    void twoDispatchersDoNotDeliverTheSameNotificationTwice() throws Exception {
        Fixture fixture = fixture(true);
        long id = create(fixture, "two-dispatchers", "EVENT_AWAITING_ADVICE").notificationId();
        runConcurrently(2, index -> dispatcher.dispatch());

        assertEquals(1, provider.calls());
        assertEquals("SENT", notificationStatus(id));
        assertEquals(1, count("SELECT COUNT(*) FROM push_delivery_attempt WHERE notification_id=?", id));
    }

    @Test
    void expiredLeaseIsRecoverable() {
        Fixture fixture = fixture(true);
        long id = create(fixture, "lease-recovery", "EVENT_AWAITING_ADVICE").notificationId();
        LocalDateTime nowUtc = LocalDateTime.now(ZoneOffset.UTC);
        jdbc.update("UPDATE push_notification SET status='SENDING',attempt_count=1,lease_until=?,lease_token='dead-worker',updated_at=? WHERE id=?",
            nowUtc.minusSeconds(1), nowUtc.minusSeconds(3), id);

        boolean recovered = dispatcher.dispatchOne(id);
        assertTrue(recovered, () -> "lease recovery row=" + jdbc.queryForMap(
            "SELECT status,scheduled_at,expire_at,attempt_count,lease_until,lease_token,suppressed_reason FROM push_notification WHERE id=?", id)
            + " devices=" + count("SELECT COUNT(*) FROM device_push_token WHERE user_id=? AND status='ACTIVE'", fixture.userId())
            + " preference=" + jdbc.queryForMap("SELECT * FROM notification_preference WHERE user_id=?", fixture.userId()));
        assertEquals("SENT", notificationStatus(id));
        assertEquals(2, jdbc.queryForObject("SELECT attempt_count FROM push_notification WHERE id=?", Integer.class, id));
        assertEquals(1, count("SELECT COUNT(*) FROM push_delivery_attempt WHERE notification_id=? AND attempt_no=2", id));
    }

    @Test
    void concurrentDailyLimitNeverExceedsDatabaseLimit() throws Exception {
        Fixture fixture = fixture(true);
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < 10; i++) ids.add(create(fixture, "daily-" + i,
            i % 3 == 0 ? "EVENT_AWAITING_ADVICE" : i % 3 == 1 ? "EVENT_COMPLETED" : "SHARED_MEMORY_CREATED").notificationId());

        runConcurrently(ids.size(), index -> dispatcher.dispatchOne(ids.get(index)));
        assertEquals(3, count("SELECT COUNT(*) FROM push_notification WHERE user_id=? AND status='SENT'", fixture.userId()));
        assertEquals(7, count("SELECT COUNT(*) FROM push_notification WHERE user_id=? AND status='SUPPRESSED' AND suppressed_reason='DAILY_LIMIT'", fixture.userId()));
        assertEquals(3, provider.calls());
    }

    @Test
    void globalCategoryNoDeviceCooldownAndExpirationProduceExplicitOutcomes() {
        Fixture noDevice = fixture(false);
        long noDeviceId = create(noDevice, "no-device", "EVENT_AWAITING_ADVICE").notificationId();
        dispatcher.dispatchOne(noDeviceId);
        assertOutcome(noDeviceId, "SUPPRESSED", "NO_DEVICE");

        Fixture globalOff = fixture(true);
        preferences.update(globalOff.userId(), update(false, null));
        long globalId = create(globalOff, "global-off", "EVENT_AWAITING_ADVICE").notificationId();
        dispatcher.dispatchOne(globalId);
        assertOutcome(globalId, "SUPPRESSED", "GLOBAL_DISABLED");

        Fixture categoryOff = fixture(true);
        preferences.update(categoryOff.userId(), update(true, false));
        long categoryId = create(categoryOff, "category-off", "EVENT_AWAITING_ADVICE").notificationId();
        dispatcher.dispatchOne(categoryId);
        assertOutcome(categoryId, "SUPPRESSED", "CATEGORY_DISABLED");

        Fixture expired = fixture(true);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        var result = notifications.createNotification(new PushNotificationService.CreatePushNotificationCommand(
            expired.userId(), null, "EVENT_AWAITING_ADVICE", "EVENT", "CHAT", expired.messageId(),
            "已过期", "安全摘要", "/chat", "expired:" + UUID.randomUUID(), now.minusHours(2), now.minusHours(1)));
        assertEquals(PushNotificationService.CreateDisposition.SUPPRESSED, result.result());
        assertOutcome(result.notificationId(), "EXPIRED", "EXPIRED_AT_CREATION");

        Fixture cooldown = fixture(true);
        long first = create(cooldown, "cooldown-first", "EVENT_AWAITING_ADVICE").notificationId();
        dispatcher.dispatchOne(first);
        PushNotificationProperties cooldownProperties = new PushNotificationProperties(true, "LOGGING", true,
            5_000, 20, 60, 3, 3, 60, false, "Asia/Shanghai", null, null);
        PushNotificationPolicy cooldownPolicy = new PushNotificationPolicy(jdbc, preferences, cooldownProperties);
        long second = create(cooldown, "cooldown-second", "EVENT_AWAITING_ADVICE").notificationId();
        var candidate = candidate(second);
        var decision = transactions.execute(tx -> cooldownPolicy.evaluate(candidate, LocalDateTime.now(ZoneOffset.UTC)));
        assertEquals(PushNotificationPolicy.Decision.SUPPRESS_COOLDOWN, decision.decision());
    }

    @Test
    void retryBackoffExhaustionFinalFailureAndInvalidTokenArePersisted() {
        Fixture retry = fixture(true);
        long retryId = create(retry, "retry", "EVENT_AWAITING_ADVICE").notificationId();
        provider.plan(PushProvider.Result.RETRYABLE_FAILURE, PushProvider.Result.RETRYABLE_FAILURE,
            PushProvider.Result.RETRYABLE_FAILURE, PushProvider.Result.RETRYABLE_FAILURE);
        long[] expectedMinutes = {1, 5, 30};
        for (int attempt = 1; attempt <= 3; attempt++) {
            dispatcher.dispatchOne(retryId);
            assertEquals("FAILED_RETRYABLE", notificationStatus(retryId));
            LocalDateTime scheduled = jdbc.queryForObject("SELECT scheduled_at FROM push_notification WHERE id=?", LocalDateTime.class, retryId);
            long delay = java.time.Duration.between(LocalDateTime.now(ZoneOffset.UTC), scheduled).toMinutes();
            assertTrue(delay >= expectedMinutes[attempt - 1] - 1 && delay <= expectedMinutes[attempt - 1]);
            jdbc.update("UPDATE push_notification SET scheduled_at=? WHERE id=?", LocalDateTime.now(ZoneOffset.UTC).minusSeconds(1), retryId);
        }
        dispatcher.dispatchOne(retryId);
        assertOutcome(retryId, "FAILED_FINAL", "RETRY_EXHAUSTED");
        assertEquals(4, count("SELECT COUNT(*) FROM push_delivery_attempt WHERE notification_id=?", retryId));

        provider.reset();
        provider.plan(PushProvider.Result.FINAL_FAILURE);
        Fixture finalFailure = fixture(true);
        long finalId = create(finalFailure, "final", "EVENT_COMPLETED").notificationId();
        dispatcher.dispatchOne(finalId);
        assertOutcome(finalId, "FAILED_FINAL", "FINAL_FAILURE");

        provider.reset();
        provider.plan(PushProvider.Result.INVALID_TOKEN);
        Fixture invalid = fixture(true);
        long invalidId = create(invalid, "invalid", "EVENT_COMPLETED").notificationId();
        dispatcher.dispatchOne(invalidId);
        assertOutcome(invalidId, "FAILED_FINAL", "INVALID_TOKEN");
        assertEquals("INVALID", jdbc.queryForObject("SELECT status FROM device_push_token WHERE user_id=?", String.class, invalid.userId()));
    }

    @Test
    void proactiveMessageAndOutboxRollbackTogetherWhileDedupDoesNotRollbackMessage() {
        Fixture fixture = fixture(true);
        String rollbackRequest = "ROLLBACK:" + UUID.randomUUID();
        assertThrows(ApiException.class, () -> transactions.executeWithoutResult(tx -> {
            jdbc.update("INSERT INTO pet_chat_message(session_id,pet_id,request_id,role,content,message_type) VALUES (?,?,?,'PET','原文','PROACTIVE')",
                fixture.sessionId(), fixture.petId(), rollbackRequest);
            notifications.createNotification(new PushNotificationService.CreatePushNotificationCommand(
                fixture.userId(), null, "EVENT_AWAITING_ADVICE", "EVENT", "CHAT", fixture.messageId(),
                "事务测试", "摘要", "https://not-allowed", "rollback:" + UUID.randomUUID(),
                LocalDateTime.now(ZoneOffset.UTC), LocalDateTime.now(ZoneOffset.UTC).plusHours(1)));
        }));
        assertEquals(0, count("SELECT COUNT(*) FROM pet_chat_message WHERE pet_id=? AND request_id=?", fixture.petId(), rollbackRequest));

        String commitRequest = "COMMIT:" + UUID.randomUUID();
        String dedup = "outbox-dedup:" + UUID.randomUUID();
        transactions.executeWithoutResult(tx -> {
            jdbc.update("INSERT INTO pet_chat_message(session_id,pet_id,request_id,role,content,message_type) VALUES (?,?,?,'PET','另一条原文','PROACTIVE')",
                fixture.sessionId(), fixture.petId(), commitRequest);
            long messageId = jdbc.queryForObject("SELECT id FROM pet_chat_message WHERE pet_id=? AND request_id=?", Long.class, fixture.petId(), commitRequest);
            var command = new PushNotificationService.CreatePushNotificationCommand(
                fixture.userId(), messageId, "EVENT_AWAITING_ADVICE", "EVENT", "CHAT", messageId,
                "事务测试", "独立摘要", "/chat", dedup,
                LocalDateTime.now(ZoneOffset.UTC).minusSeconds(1), LocalDateTime.now(ZoneOffset.UTC).plusHours(1));
            assertEquals(PushNotificationService.CreateDisposition.CREATED, notifications.createNotification(command).result());
            assertEquals(PushNotificationService.CreateDisposition.DUPLICATE, notifications.createNotification(command).result());
        });
        assertEquals(1, count("SELECT COUNT(*) FROM pet_chat_message WHERE pet_id=? AND request_id=?", fixture.petId(), commitRequest));
        assertEquals(1, count("SELECT COUNT(*) FROM push_notification WHERE dedup_key=?", dedup));
    }

    private PushNotificationService.CreatePushNotificationResult create(Fixture fixture, String key, String type) {
        return notifications.createNotification(command(fixture, PREFIX + key + ":" + UUID.randomUUID(), type));
    }

    private PushNotificationService.CreatePushNotificationCommand command(Fixture fixture, String dedup, String type) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        return new PushNotificationService.CreatePushNotificationCommand(fixture.userId(), fixture.messageId(),
            type, "EVENT", "CHAT", fixture.messageId(), "它想问问你", "它遇到了一件需要你建议的事。",
            "/chat", dedup, now.minusSeconds(1), now.plusHours(4));
    }

    private DevicePushTokenService.RegisterDeviceCommand deviceCommand(String deviceId, String token) {
        return new DevicePushTokenService.RegisterDeviceCommand(deviceId, "IOS", token, "1.0", "iPhone",
            "sandbox", "authorized", "Asia/Shanghai");
    }

    private NotificationPreferenceService.UpdatePreferenceCommand update(Boolean enabled, Boolean eventEnabled) {
        return new NotificationPreferenceService.UpdatePreferenceCommand(enabled, null, null, eventEnabled, null,
            false, null, null, null, null);
    }

    private Fixture fixture(boolean withDevice) {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        String userNo = PREFIX + suffix;
        jdbc.update("INSERT INTO `user`(user_no,auth_type,device_id,nickname,timezone) VALUES (?,'DEVICE',?,?, 'Asia/Shanghai')",
            userNo, PREFIX + "login-" + suffix, "Push IT");
        long userId = jdbc.queryForObject("SELECT id FROM `user` WHERE user_no=?", Long.class, userNo);
        String petNo = "PET_PUSH_" + suffix;
        jdbc.update("INSERT INTO pet(user_id,pet_no,species,name) VALUES (?,?,'CAT','小满')", userId, petNo);
        long petId = jdbc.queryForObject("SELECT id FROM pet WHERE pet_no=?", Long.class, petNo);
        String sessionNo = "PUSH_" + suffix;
        jdbc.update("INSERT INTO pet_chat_session(pet_id,session_no) VALUES (?,?)", petId, sessionNo);
        long sessionId = jdbc.queryForObject("SELECT id FROM pet_chat_session WHERE session_no=?", Long.class, sessionNo);
        String requestId = "BASE:" + suffix;
        jdbc.update("INSERT INTO pet_chat_message(session_id,pet_id,request_id,role,content,message_type) VALUES (?,?,?,'PET','完整的站内主动消息原文','PROACTIVE')",
            sessionId, petId, requestId);
        long messageId = jdbc.queryForObject("SELECT id FROM pet_chat_message WHERE pet_id=? AND request_id=?", Long.class, petId, requestId);
        preferences.getOrCreate(userId);
        preferences.update(userId, update(true, true));
        String deviceId = "push-device-" + suffix;
        if (withDevice) devices.registerOrRefresh(userId, deviceCommand(deviceId, "push-token-" + suffix));
        return new Fixture(userId, petId, sessionId, messageId, deviceId);
    }

    private PushNotificationPolicy.NotificationCandidate candidate(long id) {
        return jdbc.query("""
            SELECT id,user_id,notification_type,category,status,scheduled_at,expire_at,attempt_count,
                   lease_until,lease_token,title,body,deep_link FROM push_notification WHERE id=?
            """, (rs, row) -> new PushNotificationPolicy.NotificationCandidate(
                rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getString(4), rs.getString(5),
                rs.getTimestamp(6).toLocalDateTime(), rs.getTimestamp(7).toLocalDateTime(), rs.getInt(8),
                rs.getTimestamp(9) == null ? null : rs.getTimestamp(9).toLocalDateTime(), rs.getString(10),
                rs.getString(11), rs.getString(12), rs.getString(13)), id).getFirst();
    }

    private void assertOutcome(long id, String expectedStatus, String reason) {
        assertEquals(expectedStatus, notificationStatus(id));
        assertEquals(reason, jdbc.queryForObject("SELECT suppressed_reason FROM push_notification WHERE id=?", String.class, id));
    }

    private String notificationStatus(long id) { return jdbc.queryForObject("SELECT status FROM push_notification WHERE id=?", String.class, id); }
    private int count(String sql, Object... args) { return jdbc.queryForObject(sql, Integer.class, args); }

    private <T> List<T> runConcurrently(int count, ThrowingFunction<T> action) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(count);
        CountDownLatch ready = new CountDownLatch(count);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<T>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < count; i++) {
                int index = i;
                futures.add(executor.submit(() -> { ready.countDown(); start.await(); return action.apply(index); }));
            }
            ready.await(); start.countDown();
            List<T> values = new ArrayList<>();
            for (Future<T> future : futures) values.add(future.get());
            return values;
        } finally {
            executor.shutdownNow();
        }
    }

    private void cleanup() {
        jdbc.update("DELETE p FROM pet p JOIN `user` u ON u.id=p.user_id WHERE u.user_no LIKE ?", PREFIX + "%");
        jdbc.update("DELETE FROM `user` WHERE user_no LIKE ?", PREFIX + "%");
    }

    @FunctionalInterface interface ThrowingFunction<T> { T apply(int index) throws Exception; }
    record Fixture(long userId, long petId, long sessionId, long messageId, String deviceId) { }

    @TestConfiguration
    static class ProviderConfiguration {
        @Bean @Primary RecordingProvider recordingProvider() { return new RecordingProvider(); }
    }

    static class RecordingProvider implements PushProvider {
        private final AtomicInteger calls = new AtomicInteger();
        private final ConcurrentLinkedQueue<Result> results = new ConcurrentLinkedQueue<>();
        public PushDeliveryResult send(PushDeliveryRequest request) {
            calls.incrementAndGet();
            Result result = results.poll();
            if (result == null) result = Result.SUCCESS;
            return new PushDeliveryResult(result, "mysql-it", result == Result.SUCCESS ? null : "TEST", null);
        }
        void plan(Result... values) { results.addAll(List.of(values)); }
        int calls() { return calls.get(); }
        void reset() { calls.set(0); results.clear(); }
    }
}
