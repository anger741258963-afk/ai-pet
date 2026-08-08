package com.virtualaipet.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Convenience bootstrap for fresh local/test databases only. Production schema changes must use
 * docs/db/migration/V004__p0_push_server_core.sql; this bean cannot exist under a prod profile.
 */
@Component
@Profile({"local", "test"})
@ConditionalOnProperty(prefix = "virtual-pet.push", name = "schema-bootstrap-enabled", havingValue = "true")
@Order(4)
public class PushNotificationSchemaInitializer implements ApplicationRunner {
    private final JdbcTemplate jdbc;

    public PushNotificationSchemaInitializer(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    public void run(ApplicationArguments args) {
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS device_push_token (
              id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,user_id BIGINT UNSIGNED NOT NULL,
              device_id VARCHAR(128) NOT NULL,platform VARCHAR(16) NOT NULL,push_token VARCHAR(512) NOT NULL,
              app_version VARCHAR(64) DEFAULT NULL,device_model VARCHAR(128) DEFAULT NULL,
              environment VARCHAR(16) NOT NULL,permission_status VARCHAR(24) NOT NULL DEFAULT 'notDetermined',
              status VARCHAR(16) NOT NULL DEFAULT 'INACTIVE',last_registered_at DATETIME(3) NOT NULL,
              last_success_at DATETIME(3) DEFAULT NULL,invalidated_at DATETIME(3) DEFAULT NULL,
              active_push_token VARCHAR(512) GENERATED ALWAYS AS
                (CASE WHEN status='ACTIVE' AND permission_status IN ('authorized','provisional') AND push_token<>''
                  THEN push_token ELSE NULL END) STORED,
              created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
              updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
              PRIMARY KEY(id),UNIQUE KEY uk_push_user_device(user_id,device_id),
              UNIQUE KEY uk_push_active_token(active_push_token),KEY idx_push_user_status(user_id,status),
              KEY idx_push_status(status),CONSTRAINT fk_push_device_user FOREIGN KEY(user_id) REFERENCES `user`(id) ON DELETE CASCADE
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
            """);
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS notification_preference (
              user_id BIGINT UNSIGNED NOT NULL,enabled TINYINT(1) NOT NULL DEFAULT 1,
              relationship_enabled TINYINT(1) NOT NULL DEFAULT 1,follow_up_enabled TINYINT(1) NOT NULL DEFAULT 1,
              event_enabled TINYINT(1) NOT NULL DEFAULT 1,memory_enabled TINYINT(1) NOT NULL DEFAULT 1,
              quiet_hours_enabled TINYINT(1) NOT NULL DEFAULT 1,quiet_start TIME NOT NULL DEFAULT '22:30:00',
              quiet_end TIME NOT NULL DEFAULT '08:00:00',timezone VARCHAR(64) NOT NULL DEFAULT 'Asia/Shanghai',
              daily_limit TINYINT UNSIGNED NOT NULL DEFAULT 3,
              updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
              PRIMARY KEY(user_id),CONSTRAINT fk_notification_preference_user FOREIGN KEY(user_id) REFERENCES `user`(id) ON DELETE CASCADE
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
            """);
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS push_notification (
              id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,user_id BIGINT UNSIGNED NOT NULL,
              proactive_message_id BIGINT UNSIGNED DEFAULT NULL,notification_type VARCHAR(48) NOT NULL,category VARCHAR(24) NOT NULL,
              target_type VARCHAR(32) NOT NULL,target_id BIGINT UNSIGNED DEFAULT NULL,title VARCHAR(128) NOT NULL,body VARCHAR(256) NOT NULL,
              deep_link VARCHAR(256) NOT NULL,dedup_key VARCHAR(192) NOT NULL,priority VARCHAR(16) NOT NULL DEFAULT 'NORMAL',
              scheduled_at DATETIME(3) NOT NULL,expire_at DATETIME(3) NOT NULL,status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
              suppressed_reason VARCHAR(64) DEFAULT NULL,sent_at DATETIME(3) DEFAULT NULL,opened_at DATETIME(3) DEFAULT NULL,
              replied_at DATETIME(3) DEFAULT NULL,attempt_count INT UNSIGNED NOT NULL DEFAULT 0,
              lease_until DATETIME(3) DEFAULT NULL,lease_token VARCHAR(64) DEFAULT NULL,
              created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
              updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
              PRIMARY KEY(id),UNIQUE KEY uk_push_notification_dedup(dedup_key),
              KEY idx_push_dispatch(status,scheduled_at),KEY idx_push_user_status_schedule(user_id,status,scheduled_at),
              KEY idx_push_lease(lease_until),KEY idx_push_proactive_message(proactive_message_id),KEY idx_push_expire(expire_at),
              KEY idx_push_user_status_sent(user_id,status,sent_at),
              CONSTRAINT fk_push_notification_user FOREIGN KEY(user_id) REFERENCES `user`(id) ON DELETE CASCADE,
              CONSTRAINT fk_push_notification_message FOREIGN KEY(proactive_message_id) REFERENCES pet_chat_message(id) ON DELETE SET NULL
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
            """);
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS push_delivery_attempt (
              id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,notification_id BIGINT UNSIGNED NOT NULL,
              device_token_id BIGINT UNSIGNED NOT NULL,attempt_no INT UNSIGNED NOT NULL,provider VARCHAR(32) NOT NULL,
              provider_message_id VARCHAR(128) DEFAULT NULL,request_time DATETIME(3) NOT NULL,response_time DATETIME(3) DEFAULT NULL,
              latency_ms INT UNSIGNED DEFAULT NULL,result VARCHAR(24) NOT NULL,error_code VARCHAR(64) DEFAULT NULL,
              error_message VARCHAR(256) DEFAULT NULL,created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
              PRIMARY KEY(id),UNIQUE KEY uk_push_attempt_no(notification_id,attempt_no),
              KEY idx_push_attempt_notification(notification_id),KEY idx_push_attempt_token(device_token_id),
              CONSTRAINT fk_push_attempt_notification FOREIGN KEY(notification_id) REFERENCES push_notification(id) ON DELETE CASCADE,
              CONSTRAINT fk_push_attempt_token FOREIGN KEY(device_token_id) REFERENCES device_push_token(id) ON DELETE CASCADE
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
            """);
    }
}
