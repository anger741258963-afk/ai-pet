-- P0 push server core. MySQL 8.0, idempotent on an empty or already initialized schema.
-- Existing projects do not use Flyway/Liquibase; execute this file through the release SQL workflow.
-- Foreign keys are added only when their base tables exist, so the file can bootstrap an empty schema.

SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS device_push_token (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id BIGINT UNSIGNED NOT NULL,
  device_id VARCHAR(128) NOT NULL,
  platform VARCHAR(16) NOT NULL,
  push_token VARCHAR(512) NOT NULL,
  app_version VARCHAR(64) DEFAULT NULL,
  device_model VARCHAR(128) DEFAULT NULL,
  environment VARCHAR(16) NOT NULL,
  permission_status VARCHAR(24) NOT NULL DEFAULT 'notDetermined',
  status VARCHAR(16) NOT NULL DEFAULT 'INACTIVE',
  last_registered_at DATETIME(3) NOT NULL,
  last_success_at DATETIME(3) DEFAULT NULL,
  invalidated_at DATETIME(3) DEFAULT NULL,
  active_push_token VARCHAR(512) GENERATED ALWAYS AS
    (CASE WHEN status='ACTIVE' AND permission_status IN ('authorized','provisional') AND push_token<>''
      THEN push_token ELSE NULL END) STORED,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_push_user_device (user_id,device_id),
  UNIQUE KEY uk_push_active_token (active_push_token),
  KEY idx_push_user_status (user_id,status),
  KEY idx_push_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS notification_preference (
  user_id BIGINT UNSIGNED NOT NULL,
  enabled TINYINT(1) NOT NULL DEFAULT 1,
  relationship_enabled TINYINT(1) NOT NULL DEFAULT 1,
  follow_up_enabled TINYINT(1) NOT NULL DEFAULT 1,
  event_enabled TINYINT(1) NOT NULL DEFAULT 1,
  memory_enabled TINYINT(1) NOT NULL DEFAULT 1,
  quiet_hours_enabled TINYINT(1) NOT NULL DEFAULT 1,
  quiet_start TIME NOT NULL DEFAULT '22:30:00',
  quiet_end TIME NOT NULL DEFAULT '08:00:00',
  timezone VARCHAR(64) NOT NULL DEFAULT 'Asia/Shanghai',
  daily_limit TINYINT UNSIGNED NOT NULL DEFAULT 3,
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS push_notification (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id BIGINT UNSIGNED NOT NULL,
  proactive_message_id BIGINT UNSIGNED DEFAULT NULL,
  notification_type VARCHAR(48) NOT NULL,
  category VARCHAR(24) NOT NULL,
  target_type VARCHAR(32) NOT NULL,
  target_id BIGINT UNSIGNED DEFAULT NULL,
  title VARCHAR(128) NOT NULL,
  body VARCHAR(256) NOT NULL,
  deep_link VARCHAR(256) NOT NULL,
  dedup_key VARCHAR(192) NOT NULL,
  priority VARCHAR(16) NOT NULL DEFAULT 'NORMAL',
  scheduled_at DATETIME(3) NOT NULL,
  expire_at DATETIME(3) NOT NULL,
  status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
  suppressed_reason VARCHAR(64) DEFAULT NULL,
  sent_at DATETIME(3) DEFAULT NULL,
  opened_at DATETIME(3) DEFAULT NULL,
  replied_at DATETIME(3) DEFAULT NULL,
  attempt_count INT UNSIGNED NOT NULL DEFAULT 0,
  lease_until DATETIME(3) DEFAULT NULL,
  lease_token VARCHAR(64) DEFAULT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_push_notification_dedup (dedup_key),
  KEY idx_push_dispatch (status,scheduled_at),
  KEY idx_push_user_status_schedule (user_id,status,scheduled_at),
  KEY idx_push_lease (lease_until),
  KEY idx_push_proactive_message (proactive_message_id),
  KEY idx_push_expire (expire_at),
  KEY idx_push_user_status_sent (user_id,status,sent_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS push_delivery_attempt (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  notification_id BIGINT UNSIGNED NOT NULL,
  device_token_id BIGINT UNSIGNED NOT NULL,
  attempt_no INT UNSIGNED NOT NULL,
  provider VARCHAR(32) NOT NULL,
  provider_message_id VARCHAR(128) DEFAULT NULL,
  request_time DATETIME(3) NOT NULL,
  response_time DATETIME(3) DEFAULT NULL,
  latency_ms INT UNSIGNED DEFAULT NULL,
  result VARCHAR(24) NOT NULL,
  error_code VARCHAR(64) DEFAULT NULL,
  error_message VARCHAR(256) DEFAULT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_push_attempt_no (notification_id,attempt_no),
  KEY idx_push_attempt_notification (notification_id),
  KEY idx_push_attempt_token (device_token_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

DROP PROCEDURE IF EXISTS p0_push_add_column;
DROP PROCEDURE IF EXISTS p0_push_add_index;
DROP PROCEDURE IF EXISTS p0_push_drop_index;
DROP PROCEDURE IF EXISTS p0_push_add_fk;

DELIMITER $$
CREATE PROCEDURE p0_push_add_column(IN p_table VARCHAR(64),IN p_column VARCHAR(64),IN p_definition TEXT)
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                 WHERE table_schema=DATABASE() AND table_name=p_table AND column_name=p_column) THEN
    SET @ddl=CONCAT('ALTER TABLE `',p_table,'` ADD COLUMN ',p_definition);
    PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
  END IF;
END$$

CREATE PROCEDURE p0_push_add_index(IN p_table VARCHAR(64),IN p_index VARCHAR(64),IN p_definition TEXT)
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.statistics
                 WHERE table_schema=DATABASE() AND table_name=p_table AND index_name=p_index) THEN
    SET @ddl=CONCAT('ALTER TABLE `',p_table,'` ADD ',p_definition);
    PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
  END IF;
END$$

CREATE PROCEDURE p0_push_drop_index(IN p_table VARCHAR(64),IN p_index VARCHAR(64))
BEGIN
  IF EXISTS (SELECT 1 FROM information_schema.statistics
             WHERE table_schema=DATABASE() AND table_name=p_table AND index_name=p_index) THEN
    SET @ddl=CONCAT('ALTER TABLE `',p_table,'` DROP INDEX `',p_index,'`');
    PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
  END IF;
END$$

CREATE PROCEDURE p0_push_add_fk(IN p_table VARCHAR(64),IN p_constraint VARCHAR(64),
                                IN p_referenced_table VARCHAR(64),IN p_definition TEXT)
BEGIN
  IF EXISTS (SELECT 1 FROM information_schema.tables
             WHERE table_schema=DATABASE() AND table_name=p_referenced_table)
     AND NOT EXISTS (SELECT 1 FROM information_schema.table_constraints
                     WHERE constraint_schema=DATABASE() AND table_name=p_table
                       AND constraint_name=p_constraint AND constraint_type='FOREIGN KEY') THEN
    SET @ddl=CONCAT('ALTER TABLE `',p_table,'` ADD CONSTRAINT `',p_constraint,'` ',p_definition);
    PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
  END IF;
END$$
DELIMITER ;

CALL p0_push_add_column('device_push_token','active_push_token',
  'active_push_token VARCHAR(512) GENERATED ALWAYS AS (CASE WHEN status=''ACTIVE'' AND permission_status IN (''authorized'',''provisional'') AND push_token<>'''' THEN push_token ELSE NULL END) STORED');
CALL p0_push_add_column('push_notification','lease_token','lease_token VARCHAR(64) DEFAULT NULL AFTER lease_until');

-- Legacy bootstrap used "development" and ACTIVE defaults. Normalize those rows to a non-pushable
-- sandbox binding, then remove the ambiguous environment default for all future direct SQL writes.
UPDATE device_push_token
SET environment='sandbox',status='INACTIVE',invalidated_at=COALESCE(invalidated_at,NOW(3))
WHERE environment NOT IN ('sandbox','production');
ALTER TABLE device_push_token MODIFY environment VARCHAR(16) NOT NULL;
ALTER TABLE device_push_token MODIFY status VARCHAR(16) NOT NULL DEFAULT 'INACTIVE';

-- The old unconditional token unique key prevents a valid account switch after invalidation.
CALL p0_push_drop_index('device_push_token','uk_push_token');
CALL p0_push_add_index('device_push_token','uk_push_user_device','UNIQUE KEY uk_push_user_device (user_id,device_id)');
CALL p0_push_add_index('device_push_token','uk_push_active_token','UNIQUE KEY uk_push_active_token (active_push_token)');
CALL p0_push_add_index('device_push_token','idx_push_user_status','KEY idx_push_user_status (user_id,status)');
CALL p0_push_add_index('device_push_token','idx_push_status','KEY idx_push_status (status)');

-- Normalize only legacy cross-user collisions before enforcing the global business dedup key.
UPDATE push_notification p
JOIN (SELECT dedup_key FROM push_notification GROUP BY dedup_key HAVING COUNT(*)>1) d ON d.dedup_key=p.dedup_key
SET p.dedup_key=CONCAT('u',p.user_id,':',LEFT(p.dedup_key,160));
CALL p0_push_drop_index('push_notification','uk_push_notification_dedup');
CALL p0_push_add_index('push_notification','uk_push_notification_dedup','UNIQUE KEY uk_push_notification_dedup (dedup_key)');
CALL p0_push_add_index('push_notification','idx_push_dispatch','KEY idx_push_dispatch (status,scheduled_at)');
CALL p0_push_add_index('push_notification','idx_push_user_status_schedule','KEY idx_push_user_status_schedule (user_id,status,scheduled_at)');
CALL p0_push_add_index('push_notification','idx_push_lease','KEY idx_push_lease (lease_until)');
CALL p0_push_add_index('push_notification','idx_push_proactive_message','KEY idx_push_proactive_message (proactive_message_id)');
CALL p0_push_add_index('push_notification','idx_push_expire','KEY idx_push_expire (expire_at)');
CALL p0_push_add_index('push_notification','idx_push_user_status_sent','KEY idx_push_user_status_sent (user_id,status,sent_at)');

-- Replace the legacy non-unique composite index with the required attempt invariant.
CALL p0_push_add_index('push_delivery_attempt','uk_push_attempt_no','UNIQUE KEY uk_push_attempt_no (notification_id,attempt_no)');
CALL p0_push_drop_index('push_delivery_attempt','idx_push_attempt_notification');
CALL p0_push_add_index('push_delivery_attempt','idx_push_attempt_notification','KEY idx_push_attempt_notification (notification_id)');
CALL p0_push_add_index('push_delivery_attempt','idx_push_attempt_token','KEY idx_push_attempt_token (device_token_id)');

CALL p0_push_add_fk('device_push_token','fk_push_device_user','user',
  'FOREIGN KEY (user_id) REFERENCES `user`(id) ON DELETE CASCADE');
CALL p0_push_add_fk('notification_preference','fk_notification_preference_user','user',
  'FOREIGN KEY (user_id) REFERENCES `user`(id) ON DELETE CASCADE');
CALL p0_push_add_fk('push_notification','fk_push_notification_user','user',
  'FOREIGN KEY (user_id) REFERENCES `user`(id) ON DELETE CASCADE');
CALL p0_push_add_fk('push_notification','fk_push_notification_message','pet_chat_message',
  'FOREIGN KEY (proactive_message_id) REFERENCES pet_chat_message(id) ON DELETE SET NULL');
CALL p0_push_add_fk('push_delivery_attempt','fk_push_attempt_notification','push_notification',
  'FOREIGN KEY (notification_id) REFERENCES push_notification(id) ON DELETE CASCADE');
CALL p0_push_add_fk('push_delivery_attempt','fk_push_attempt_token','device_push_token',
  'FOREIGN KEY (device_token_id) REFERENCES device_push_token(id) ON DELETE CASCADE');

DROP PROCEDURE p0_push_add_column;
DROP PROCEDURE p0_push_add_index;
DROP PROCEDURE p0_push_drop_index;
DROP PROCEDURE p0_push_add_fk;
