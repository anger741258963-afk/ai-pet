package com.virtualaipet.analytics;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** Run only through tools/p0-analytics-event-service-mysql.sh against MySQL, never H2. */
@SpringBootTest(properties = {
    "virtual-pet.analytics.schema-bootstrap-enabled=false",
    "virtual-pet.analytics.pricing[0].provider=TEST",
    "virtual-pet.analytics.pricing[0].model=test-model",
    "virtual-pet.analytics.pricing[0].input-price-per-million=2.00",
    "virtual-pet.analytics.pricing[0].cached-input-price-per-million=1.00",
    "virtual-pet.analytics.pricing[0].output-price-per-million=10.00",
    "virtual-pet.analytics.pricing[0].reasoning-price-per-million=20.00",
    "virtual-pet.analytics.pricing[0].currency=USD",
    "virtual-pet.analytics.pricing[0].pricing-version=it-v1"
})
@EnabledIfSystemProperty(named = "analytics.mysql.it", matches = "true")
class AnalyticsMySqlIT {
    @Autowired JdbcTemplate jdbc;
    @Autowired AnalyticsEventService events;
    @Autowired ProviderCallRecorder providers;
    @Autowired AnalyticsUserDailyAggregator daily;

    @AfterEach void cleanup() {
        jdbc.update("DELETE FROM analytics_user_daily WHERE user_id IN (SELECT id FROM (SELECT id FROM `user` WHERE device_id LIKE 'P0ANALYTICS-%') x)");
        jdbc.update("DELETE FROM analytics_event WHERE event_id LIKE 'it:%' OR request_id LIKE 'it:%'");
        jdbc.update("DELETE FROM provider_call_log WHERE request_id LIKE 'it:%'");
        jdbc.update("DELETE FROM `user` WHERE device_id LIKE 'P0ANALYTICS-%'");
    }

    @org.junit.jupiter.api.BeforeEach void cleanBefore() { cleanup(); }

    @Test void concurrentSameFactAndBusinessRetryProduceOneRow() throws Exception {
        long user = user("concurrent");
        String id = "it:adoption:concurrent";
        ExecutorService pool = Executors.newFixedThreadPool(20);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> work = new ArrayList<>();
        for (int i = 0; i < 20; i++) work.add(pool.submit(() -> { start.await(); events.record(adoption(id, user)); return null; }));
        start.countDown();
        for (Future<?> result : work) result.get();
        pool.shutdown();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM analytics_event WHERE event_id=?", Integer.class, id)).isEqualTo(1);
        events.record(adoption(id, user));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM analytics_event WHERE event_id=?", Integer.class, id)).isEqualTo(1);
    }

    @Test void recordsProviderSuccessFailureAndEachRetrySeparately() {
        long user = user("provider");
        ProviderCallRecorder.Call first = providers.start(new ProviderCallRecorder.ProviderCallRequest("it:provider", user, "CHAT", "TEST", "test-model", 0));
        providers.failure(first, new ProviderCallRecorder.Usage(1_000_000, 0, 0, 0), "TIMEOUT", 504);
        ProviderCallRecorder.Call retry = providers.start(new ProviderCallRecorder.ProviderCallRequest("it:provider", user, "CHAT", "TEST", "test-model", 1));
        providers.success(retry, new ProviderCallRecorder.Usage(1_000_000, 100_000, 100_000, 10_000), "provider-it-2");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM provider_call_log WHERE request_id='it:provider'", Integer.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM provider_call_log WHERE request_id='it:provider' AND status='FAILED'", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM provider_call_log WHERE request_id='it:provider' AND cost_micros IS NOT NULL", Integer.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM analytics_event WHERE event_name IN ('provider_call_succeeded','provider_call_failed') AND request_id='it:provider'", Integer.class)).isEqualTo(2);
    }

    @Test void dailyAggregationIsRepeatableAndDoesNotTreatUnknownCostAsZeroKnownCost() {
        long user = user("daily");
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC).withNano(0);
        events.record(new AnalyticsEventService.AnalyticsEventCommand(AnalyticsEventType.CHAT_REQUEST_ACCEPTED, "it:chat:1", user, null, "it:daily", null, null, null, 1, now, Map.of("message_id", 1L, "pet_id", 0L, "source", "TEST")));
        events.record(new AnalyticsEventService.AnalyticsEventCommand(AnalyticsEventType.EVENT_ADVICE_SUBMITTED, "it:advice:1", user, null, "it:daily", null, 1L, null, 1, now, Map.of("event_record_id", 1L, "event_type", "D01", "advice_type", "CAREFUL")));
        ProviderCallRecorder.Call known = providers.start(new ProviderCallRecorder.ProviderCallRequest("it:daily", user, "CHAT", "TEST", "test-model", 0));
        providers.success(known, new ProviderCallRecorder.Usage(1_000_000, 0, 0, 0), null);
        ProviderCallRecorder.Call unknown = providers.start(new ProviderCallRecorder.ProviderCallRequest("it:daily", user, "CHAT", "UNKNOWN", "unknown-model", 0));
        providers.success(unknown, new ProviderCallRecorder.Usage(1_000_000, 0, 0, 0), null);
        daily.aggregateUser(LocalDate.now(ZoneOffset.UTC), user);
        Map<String, Object> once = jdbc.queryForMap("SELECT chat_count,event_advice_count,provider_call_count,provider_cost_micros,unknown_provider_call_count,is_active FROM analytics_user_daily WHERE biz_date=? AND user_id=?", LocalDate.now(ZoneOffset.UTC), user);
        daily.aggregateUser(LocalDate.now(ZoneOffset.UTC), user);
        Map<String, Object> twice = jdbc.queryForMap("SELECT chat_count,event_advice_count,provider_call_count,provider_cost_micros,unknown_provider_call_count,is_active FROM analytics_user_daily WHERE biz_date=? AND user_id=?", LocalDate.now(ZoneOffset.UTC), user);
        assertThat(twice).isEqualTo(once);
        assertThat(once.get("chat_count")).isEqualTo(1L);
        assertThat(once.get("event_advice_count")).isEqualTo(1L);
        assertThat(once.get("provider_call_count")).isEqualTo(2L);
        assertThat(once.get("unknown_provider_call_count")).isEqualTo(1L);
    }

    private AnalyticsEventService.AnalyticsEventCommand adoption(String id, long user) {
        return new AnalyticsEventService.AnalyticsEventCommand(AnalyticsEventType.ADOPTION_COMPLETED, id, user, null, null, null, null, null,
            Map.of("adoption_id", 1L, "pet_id", 1L, "species", "CAT"));
    }
    private long user(String suffix) {
        String device = "P0ANALYTICS-" + suffix + "-" + System.nanoTime();
        jdbc.update("INSERT INTO `user`(user_no,auth_type,device_id,timezone) VALUES (?,?,?,'Asia/Shanghai')", "USR_" + device, "DEVICE", device);
        return jdbc.queryForObject("SELECT id FROM `user` WHERE device_id=?", Long.class, device);
    }
}
