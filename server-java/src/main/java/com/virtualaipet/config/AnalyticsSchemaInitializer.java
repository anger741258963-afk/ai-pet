package com.virtualaipet.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Small-scale, replayable analytics storage. No product module writes these tables directly. */
@Component
@Order(5)
@Profile({"local", "test"})
@ConditionalOnProperty(prefix = "virtual-pet.analytics", name = "schema-bootstrap-enabled", havingValue = "true")
public final class AnalyticsSchemaInitializer implements ApplicationRunner {
    private final JdbcTemplate jdbc;
    public AnalyticsSchemaInitializer(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override public void run(ApplicationArguments args) {
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS analytics_event (
              id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT, event_id VARCHAR(64) NOT NULL, event_name VARCHAR(64) NOT NULL,
              event_version SMALLINT UNSIGNED NOT NULL, event_time DATETIME(3) NOT NULL, received_at DATETIME(3) NOT NULL,
              user_id BIGINT UNSIGNED DEFAULT NULL, pet_id BIGINT UNSIGNED DEFAULT NULL, device_id VARCHAR(128) DEFAULT NULL, session_id VARCHAR(64) DEFAULT NULL,
              platform VARCHAR(16) DEFAULT NULL, app_version VARCHAR(64) DEFAULT NULL, server_version VARCHAR(64) DEFAULT NULL,
              source VARCHAR(24) NOT NULL, request_id VARCHAR(128) DEFAULT NULL, notification_id BIGINT UNSIGNED DEFAULT NULL,
              event_record_id BIGINT UNSIGNED DEFAULT NULL, memory_id BIGINT UNSIGNED DEFAULT NULL, properties_json JSON NOT NULL,
              created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3), PRIMARY KEY(id), UNIQUE KEY uk_analytics_event_id(event_id),
              KEY idx_analytics_event_user_time(user_id,event_time), KEY idx_analytics_event_name_time(event_name,event_time),
              KEY idx_analytics_event_request(request_id), KEY idx_analytics_event_received(received_at), KEY idx_analytics_event_notification(notification_id)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
            """);
        upgradeLegacyAnalyticsEvent();
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS analytics_user_daily (
              biz_date DATE NOT NULL, user_id BIGINT UNSIGNED NOT NULL, timezone VARCHAR(64) NOT NULL,
              app_open_count INT UNSIGNED NOT NULL DEFAULT 0, session_count INT UNSIGNED NOT NULL DEFAULT 0, chat_count INT UNSIGNED NOT NULL DEFAULT 0,
              touch_count INT UNSIGNED NOT NULL DEFAULT 0, event_view_count INT UNSIGNED NOT NULL DEFAULT 0, event_advice_count INT UNSIGNED NOT NULL DEFAULT 0,
              shared_memory_view_count INT UNSIGNED NOT NULL DEFAULT 0, shared_memory_created_count INT UNSIGNED NOT NULL DEFAULT 0, push_open_count INT UNSIGNED NOT NULL DEFAULT 0, push_reply_count INT UNSIGNED NOT NULL DEFAULT 0,
              provider_call_count INT UNSIGNED NOT NULL DEFAULT 0, provider_cost_micros BIGINT UNSIGNED NOT NULL DEFAULT 0, unknown_provider_call_count INT UNSIGNED NOT NULL DEFAULT 0,
              is_active TINYINT(1) NOT NULL DEFAULT 0, first_active_at DATETIME(3) DEFAULT NULL, last_active_at DATETIME(3) DEFAULT NULL,
              created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3), updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
              PRIMARY KEY(biz_date,user_id), KEY idx_analytics_daily_active(biz_date,is_active), CONSTRAINT fk_analytics_daily_user FOREIGN KEY(user_id) REFERENCES `user`(id) ON DELETE CASCADE
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
            """);
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS provider_call_log (
              id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT, request_id VARCHAR(128) NOT NULL, user_id BIGINT UNSIGNED DEFAULT NULL,
              feature VARCHAR(32) NOT NULL, provider VARCHAR(64) NOT NULL, model VARCHAR(128) NOT NULL, provider_request_id VARCHAR(128) DEFAULT NULL,
              input_tokens BIGINT UNSIGNED NOT NULL DEFAULT 0, output_tokens BIGINT UNSIGNED NOT NULL DEFAULT 0, cached_input_tokens BIGINT UNSIGNED NOT NULL DEFAULT 0,
              reasoning_tokens BIGINT UNSIGNED NOT NULL DEFAULT 0, latency_ms BIGINT UNSIGNED DEFAULT NULL, status VARCHAR(24) NOT NULL,
              error_type VARCHAR(64) DEFAULT NULL, http_status SMALLINT DEFAULT NULL, retry_count INT UNSIGNED NOT NULL DEFAULT 0,
              configured_max_tokens INT UNSIGNED NOT NULL DEFAULT 1, finish_reason VARCHAR(32) DEFAULT NULL,
              cost_micros BIGINT DEFAULT NULL, currency CHAR(3) NOT NULL DEFAULT 'USD', pricing_version VARCHAR(64) DEFAULT NULL,
              started_at DATETIME(3) NOT NULL, finished_at DATETIME(3) DEFAULT NULL, created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3), PRIMARY KEY(id),
              KEY idx_provider_log_user_time(user_id,started_at), KEY idx_provider_log_feature_time(feature,started_at), KEY idx_provider_log_request(request_id),
              KEY idx_provider_log_provider_model_time(provider,model,started_at), KEY idx_provider_log_status_time(status,started_at)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
            """);
        upgradeProviderCallLog();
    }

    /** Existing developer builds had a smaller event table; retain its rows and make them replay-safe. */
    private void upgradeLegacyAnalyticsEvent() {
        addColumn("event_id", "event_id VARCHAR(64) NULL AFTER id");
        addColumn("event_version", "event_version SMALLINT UNSIGNED NOT NULL DEFAULT 1 AFTER event_name");
        addColumn("received_at", "received_at DATETIME(3) NULL AFTER event_time");
        addColumn("pet_id", "pet_id BIGINT UNSIGNED NULL AFTER user_id");
        addColumn("device_id", "device_id VARCHAR(128) NULL AFTER user_id");
        addColumn("server_version", "server_version VARCHAR(64) NULL AFTER app_version");
        addColumn("source", "source VARCHAR(24) NOT NULL DEFAULT 'LEGACY' AFTER server_version");
        addColumn("notification_id", "notification_id BIGINT UNSIGNED NULL AFTER request_id");
        addColumn("event_record_id", "event_record_id BIGINT UNSIGNED NULL AFTER notification_id");
        addColumn("memory_id", "memory_id BIGINT UNSIGNED NULL AFTER event_record_id");
        jdbc.update("UPDATE analytics_event SET event_id=CONCAT('LEGACY_',id),received_at=event_time WHERE event_id IS NULL");
        jdbc.execute("ALTER TABLE analytics_event MODIFY event_id VARCHAR(64) NOT NULL, MODIFY received_at DATETIME(3) NOT NULL");
        createIndex("CREATE UNIQUE INDEX uk_analytics_event_id ON analytics_event(event_id)");
        createIndex("CREATE INDEX idx_analytics_event_name_time ON analytics_event(event_name,event_time)");
        createIndex("CREATE INDEX idx_analytics_event_request ON analytics_event(request_id)");
        createIndex("CREATE INDEX idx_analytics_event_received ON analytics_event(received_at)");
        createIndex("CREATE INDEX idx_analytics_event_notification ON analytics_event(notification_id)");
    }

    private void upgradeProviderCallLog() {
        addProviderColumn("configured_max_tokens", "configured_max_tokens INT UNSIGNED NOT NULL DEFAULT 1 AFTER model");
        addProviderColumn("finish_reason", "finish_reason VARCHAR(32) DEFAULT NULL AFTER error_type");
    }

    private void addProviderColumn(String name, String definition) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='provider_call_log' AND column_name=?", Integer.class, name);
        if (count != null && count == 0) jdbc.execute("ALTER TABLE provider_call_log ADD COLUMN " + definition);
    }

    private void addColumn(String name, String definition) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='analytics_event' AND column_name=?", Integer.class, name);
        if (count != null && count == 0) jdbc.execute("ALTER TABLE analytics_event ADD COLUMN " + definition);
    }

    private void createIndex(String sql) {
        try { jdbc.execute(sql); } catch (RuntimeException ignored) { /* duplicate index is benign */ }
    }
}
