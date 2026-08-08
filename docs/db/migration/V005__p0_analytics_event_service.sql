-- P0 analytics fact events and provider cost. MySQL 8.0; idempotent on a new or legacy schema.
-- Production schema changes are released with this SQL. Java AnalyticsSchemaInitializer is local/test only.
SET NAMES utf8mb4;

DROP PROCEDURE IF EXISTS analytics_add_column;
DROP PROCEDURE IF EXISTS analytics_add_index;
DELIMITER //
CREATE PROCEDURE analytics_add_column(IN p_table VARCHAR(64), IN p_column VARCHAR(64), IN p_definition TEXT)
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name=p_table AND column_name=p_column) THEN
    SET @analytics_sql = CONCAT('ALTER TABLE `', p_table, '` ADD COLUMN ', p_definition);
    PREPARE analytics_stmt FROM @analytics_sql; EXECUTE analytics_stmt; DEALLOCATE PREPARE analytics_stmt;
  END IF;
END//
CREATE PROCEDURE analytics_add_index(IN p_table VARCHAR(64), IN p_index VARCHAR(64), IN p_definition TEXT)
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name=p_table AND index_name=p_index) THEN
    SET @analytics_sql = CONCAT('ALTER TABLE `', p_table, '` ADD ', p_definition);
    PREPARE analytics_stmt FROM @analytics_sql; EXECUTE analytics_stmt; DEALLOCATE PREPARE analytics_stmt;
  END IF;
END//
DELIMITER ;

CREATE TABLE IF NOT EXISTS analytics_event (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  event_id VARCHAR(160) NOT NULL, event_name VARCHAR(64) NOT NULL, event_version SMALLINT UNSIGNED NOT NULL DEFAULT 1,
  event_time DATETIME(3) NOT NULL, received_at DATETIME(3) NOT NULL,
  user_id BIGINT UNSIGNED NULL, pet_id BIGINT UNSIGNED NULL, device_id VARCHAR(128) NULL, session_id VARCHAR(64) NULL,
  platform VARCHAR(16) NULL, app_version VARCHAR(64) NULL, server_version VARCHAR(64) NULL, source VARCHAR(24) NOT NULL DEFAULT 'SERVER',
  request_id VARCHAR(128) NULL, notification_id BIGINT UNSIGNED NULL, event_record_id BIGINT UNSIGNED NULL, memory_id BIGINT UNSIGNED NULL,
  properties_json JSON NOT NULL, created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY(id), UNIQUE KEY uk_analytics_event_id(event_id), KEY idx_analytics_event_name_time(event_name,event_time),
  KEY idx_analytics_event_user_time(user_id,event_time), KEY idx_analytics_event_received(received_at),
  KEY idx_analytics_event_request(request_id), KEY idx_analytics_event_notification(notification_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CALL analytics_add_column('analytics_event','event_id','event_id VARCHAR(160) NULL AFTER id');
CALL analytics_add_column('analytics_event','event_version','event_version SMALLINT UNSIGNED NOT NULL DEFAULT 1 AFTER event_name');
CALL analytics_add_column('analytics_event','received_at','received_at DATETIME(3) NULL AFTER event_time');
CALL analytics_add_column('analytics_event','pet_id','pet_id BIGINT UNSIGNED NULL AFTER user_id');
CALL analytics_add_column('analytics_event','device_id','device_id VARCHAR(128) NULL AFTER pet_id');
CALL analytics_add_column('analytics_event','server_version','server_version VARCHAR(64) NULL AFTER app_version');
CALL analytics_add_column('analytics_event','source','source VARCHAR(24) NOT NULL DEFAULT \'LEGACY\' AFTER server_version');
CALL analytics_add_column('analytics_event','notification_id','notification_id BIGINT UNSIGNED NULL AFTER request_id');
CALL analytics_add_column('analytics_event','event_record_id','event_record_id BIGINT UNSIGNED NULL AFTER notification_id');
CALL analytics_add_column('analytics_event','memory_id','memory_id BIGINT UNSIGNED NULL AFTER event_record_id');
UPDATE analytics_event SET event_id=CONCAT('legacy:',id), received_at=COALESCE(received_at,event_time), source=COALESCE(source,'LEGACY') WHERE event_id IS NULL OR event_id='';
UPDATE analytics_event SET properties_json=JSON_OBJECT() WHERE properties_json IS NULL;
ALTER TABLE analytics_event MODIFY event_id VARCHAR(160) NOT NULL, MODIFY received_at DATETIME(3) NOT NULL, MODIFY properties_json JSON NOT NULL;
CALL analytics_add_index('analytics_event','uk_analytics_event_id','UNIQUE KEY uk_analytics_event_id(event_id)');
CALL analytics_add_index('analytics_event','idx_analytics_event_name_time','KEY idx_analytics_event_name_time(event_name,event_time)');
CALL analytics_add_index('analytics_event','idx_analytics_event_user_time','KEY idx_analytics_event_user_time(user_id,event_time)');
CALL analytics_add_index('analytics_event','idx_analytics_event_received','KEY idx_analytics_event_received(received_at)');
CALL analytics_add_index('analytics_event','idx_analytics_event_request','KEY idx_analytics_event_request(request_id)');
CALL analytics_add_index('analytics_event','idx_analytics_event_notification','KEY idx_analytics_event_notification(notification_id)');

CREATE TABLE IF NOT EXISTS analytics_user_daily (
  biz_date DATE NOT NULL, user_id BIGINT UNSIGNED NOT NULL, timezone VARCHAR(64) NOT NULL,
  app_open_count INT UNSIGNED NOT NULL DEFAULT 0, session_count INT UNSIGNED NOT NULL DEFAULT 0, chat_count INT UNSIGNED NOT NULL DEFAULT 0,
  touch_count INT UNSIGNED NOT NULL DEFAULT 0, event_view_count INT UNSIGNED NOT NULL DEFAULT 0, event_advice_count INT UNSIGNED NOT NULL DEFAULT 0,
  shared_memory_view_count INT UNSIGNED NOT NULL DEFAULT 0, shared_memory_created_count INT UNSIGNED NOT NULL DEFAULT 0,
  push_open_count INT UNSIGNED NOT NULL DEFAULT 0, push_reply_count INT UNSIGNED NOT NULL DEFAULT 0,
  provider_call_count INT UNSIGNED NOT NULL DEFAULT 0, provider_cost_micros BIGINT UNSIGNED NOT NULL DEFAULT 0,
  unknown_provider_call_count INT UNSIGNED NOT NULL DEFAULT 0, is_active TINYINT(1) NOT NULL DEFAULT 0,
  first_active_at DATETIME(3) NULL, last_active_at DATETIME(3) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3), updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY(biz_date,user_id), KEY idx_analytics_daily_active(biz_date,is_active)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CALL analytics_add_column('analytics_user_daily','shared_memory_created_count','shared_memory_created_count INT UNSIGNED NOT NULL DEFAULT 0 AFTER shared_memory_view_count');
CALL analytics_add_column('analytics_user_daily','unknown_provider_call_count','unknown_provider_call_count INT UNSIGNED NOT NULL DEFAULT 0 AFTER provider_cost_micros');
CALL analytics_add_index('analytics_user_daily','uk_analytics_daily_biz_user','UNIQUE KEY uk_analytics_daily_biz_user(biz_date,user_id)');
CALL analytics_add_index('analytics_user_daily','idx_analytics_daily_active','KEY idx_analytics_daily_active(biz_date,is_active)');

CREATE TABLE IF NOT EXISTS provider_call_log (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT, request_id VARCHAR(128) NOT NULL, user_id BIGINT UNSIGNED NULL,
  feature VARCHAR(32) NOT NULL, provider VARCHAR(64) NOT NULL, model VARCHAR(128) NOT NULL, provider_request_id VARCHAR(128) NULL,
  input_tokens BIGINT UNSIGNED NOT NULL DEFAULT 0, output_tokens BIGINT UNSIGNED NOT NULL DEFAULT 0,
  cached_input_tokens BIGINT UNSIGNED NOT NULL DEFAULT 0, reasoning_tokens BIGINT UNSIGNED NOT NULL DEFAULT 0,
  latency_ms BIGINT UNSIGNED NULL, status VARCHAR(24) NOT NULL, error_type VARCHAR(64) NULL, http_status SMALLINT NULL,
  retry_count INT UNSIGNED NOT NULL DEFAULT 0, cost_micros BIGINT NULL, currency CHAR(3) NOT NULL DEFAULT 'USD', pricing_version VARCHAR(64) NULL,
  started_at DATETIME(3) NOT NULL, finished_at DATETIME(3) NULL, created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY(id), KEY idx_provider_log_request(request_id), KEY idx_provider_log_user_time(user_id,started_at),
  KEY idx_provider_log_feature_time(feature,started_at), KEY idx_provider_log_provider_model_time(provider,model,started_at),
  KEY idx_provider_log_status_time(status,started_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
ALTER TABLE provider_call_log MODIFY input_tokens BIGINT UNSIGNED NOT NULL DEFAULT 0, MODIFY output_tokens BIGINT UNSIGNED NOT NULL DEFAULT 0,
  MODIFY cached_input_tokens BIGINT UNSIGNED NOT NULL DEFAULT 0, MODIFY reasoning_tokens BIGINT UNSIGNED NOT NULL DEFAULT 0,
  MODIFY latency_ms BIGINT UNSIGNED NULL, MODIFY cost_micros BIGINT NULL;
CALL analytics_add_index('provider_call_log','idx_provider_log_request','KEY idx_provider_log_request(request_id)');
CALL analytics_add_index('provider_call_log','idx_provider_log_user_time','KEY idx_provider_log_user_time(user_id,started_at)');
CALL analytics_add_index('provider_call_log','idx_provider_log_feature_time','KEY idx_provider_log_feature_time(feature,started_at)');
CALL analytics_add_index('provider_call_log','idx_provider_log_provider_model_time','KEY idx_provider_log_provider_model_time(provider,model,started_at)');
CALL analytics_add_index('provider_call_log','idx_provider_log_status_time','KEY idx_provider_log_status_time(status,started_at)');

DROP PROCEDURE IF EXISTS analytics_add_column;
DROP PROCEDURE IF EXISTS analytics_add_index;
