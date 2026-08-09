package com.virtualaipet.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@Order(0)
public class ChatSchemaInitializer implements ApplicationRunner {
    private final JdbcTemplate jdbc;

    public ChatSchemaInitializer(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS pet_chat_session (
              id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
              pet_id BIGINT UNSIGNED NOT NULL COMMENT '宠物ID',
              session_no VARCHAR(64) NOT NULL COMMENT '对外聊天会话编号',
              started_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '开始时间',
              ended_at DATETIME(3) DEFAULT NULL COMMENT '结束时间',
              summary VARCHAR(512) DEFAULT NULL COMMENT '会话摘要',
              message_count INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '消息数量',
              created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
              updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
                ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
              PRIMARY KEY (id),
              UNIQUE KEY uk_pet_chat_session_no (session_no),
              KEY idx_pet_chat_session_pet_time (pet_id, started_at),
              CONSTRAINT fk_pet_chat_session_pet FOREIGN KEY (pet_id) REFERENCES pet (id)
                ON DELETE CASCADE ON UPDATE CASCADE
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='宠物聊天会话'
            """);
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS pet_chat_message (
              id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
              session_id BIGINT UNSIGNED NOT NULL COMMENT '聊天会话ID',
              pet_id BIGINT UNSIGNED NOT NULL COMMENT '宠物ID',
              request_id VARCHAR(128) DEFAULT NULL COMMENT '客户端请求幂等ID；建议仅USER和PROACTIVE消息写入',
              reply_to_message_id BIGINT UNSIGNED DEFAULT NULL COMMENT 'PET回复精确关联的USER消息ID',
              role VARCHAR(16) NOT NULL COMMENT 'USER/PET/SYSTEM',
              content TEXT NOT NULL COMMENT '消息内容',
              message_type VARCHAR(32) NOT NULL DEFAULT 'NORMAL' COMMENT 'NORMAL/EVENT/ADVICE/DELAYED/PROACTIVE',
              related_event_record_id BIGINT UNSIGNED DEFAULT NULL COMMENT '关联事件实例ID',
              structured_metadata_json JSON DEFAULT NULL COMMENT '结构化扩展信息',
              model_name VARCHAR(64) DEFAULT NULL COMMENT '生成模型',
              input_tokens BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '输入 token',
              output_tokens BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '输出 token',
              created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
              PRIMARY KEY (id),
              UNIQUE KEY uk_pet_chat_message_request (pet_id, request_id),
              UNIQUE KEY uk_pet_chat_message_reply_to (reply_to_message_id),
              KEY idx_pet_chat_message_session_time (session_id, created_at),
              KEY idx_pet_chat_message_pet_time (pet_id, created_at),
              KEY idx_pet_chat_message_event (related_event_record_id),
              CONSTRAINT fk_pet_chat_message_session FOREIGN KEY (session_id) REFERENCES pet_chat_session (id)
                ON DELETE CASCADE ON UPDATE CASCADE,
              CONSTRAINT fk_pet_chat_message_pet FOREIGN KEY (pet_id) REFERENCES pet (id)
                ON DELETE CASCADE ON UPDATE CASCADE,
              CONSTRAINT fk_pet_chat_message_event FOREIGN KEY (related_event_record_id) REFERENCES pet_event_record (id)
                ON DELETE SET NULL ON UPDATE CASCADE,
              CONSTRAINT fk_pet_chat_message_reply_to FOREIGN KEY (reply_to_message_id) REFERENCES pet_chat_message (id)
                ON DELETE SET NULL ON UPDATE CASCADE
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='宠物聊天消息'
            """);
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS ai_usage_daily (
              id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
              user_id BIGINT UNSIGNED NOT NULL COMMENT '用户ID',
              pet_id BIGINT UNSIGNED NOT NULL COMMENT '宠物ID',
              biz_date DATE NOT NULL COMMENT '业务日期',
              chat_message_count INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '聊天生成次数',
              event_generation_count INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '事件生成次数',
              diary_generation_count INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '日记生成次数',
              input_tokens BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '输入 token',
              output_tokens BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '输出 token',
              estimated_cost_micros BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '估算成本，微美元',
              created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
              updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
                ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
              PRIMARY KEY (id),
              UNIQUE KEY uk_ai_usage_daily_pet_date (pet_id, biz_date),
              KEY idx_ai_usage_daily_user_date (user_id, biz_date),
              CONSTRAINT fk_ai_usage_daily_user FOREIGN KEY (user_id) REFERENCES `user` (id)
                ON DELETE RESTRICT ON UPDATE CASCADE,
              CONSTRAINT fk_ai_usage_daily_pet FOREIGN KEY (pet_id) REFERENCES pet (id)
                ON DELETE CASCADE ON UPDATE CASCADE
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='每日AI用量汇总'
            """);
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS content_safety_audit (
              id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
              feedback_token VARCHAR(64) NOT NULL,
              user_id BIGINT UNSIGNED DEFAULT NULL,
              pet_id BIGINT UNSIGNED DEFAULT NULL,
              request_id VARCHAR(128) DEFAULT NULL,
              direction VARCHAR(16) NOT NULL,
              decision VARCHAR(32) NOT NULL,
              categories VARCHAR(512) NOT NULL DEFAULT '',
              reason_code VARCHAR(64) NOT NULL,
              content_hash CHAR(64) NOT NULL,
              masked_excerpt VARCHAR(128) NOT NULL DEFAULT '',
              provider_checked TINYINT(1) NOT NULL DEFAULT 0,
              false_positive_reported TINYINT(1) NOT NULL DEFAULT 0,
              feedback_at DATETIME(3) DEFAULT NULL,
              created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
              expires_at DATETIME(3) NOT NULL,
              PRIMARY KEY (id),
              UNIQUE KEY uk_content_safety_feedback_token (feedback_token),
              KEY idx_content_safety_user_time (user_id, created_at),
              KEY idx_content_safety_expiry (expires_at)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='内容安全脱敏审计'
            """);
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS user_chat_plan (
              id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
              user_id BIGINT UNSIGNED NOT NULL,
              plan_code VARCHAR(32) NOT NULL DEFAULT 'FREE',
              status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
              expires_at DATETIME(3) DEFAULT NULL,
              created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
              updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
              PRIMARY KEY (id),
              KEY idx_user_chat_plan_active (user_id,status,expires_at),
              CONSTRAINT fk_user_chat_plan_user FOREIGN KEY (user_id) REFERENCES `user` (id)
                ON DELETE CASCADE ON UPDATE CASCADE
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户聊天方案'
            """);
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS chat_usage_record (
              id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
              user_id BIGINT UNSIGNED NOT NULL,
              pet_id BIGINT UNSIGNED NOT NULL,
              pet_no VARCHAR(64) NOT NULL,
              biz_date DATE NOT NULL,
              request_id VARCHAR(128) NOT NULL,
              usage_type VARCHAR(32) NOT NULL,
              consumed TINYINT(1) NOT NULL DEFAULT 0,
              usage_status VARCHAR(16) NOT NULL DEFAULT 'RESERVED',
              plan_code VARCHAR(32) NOT NULL,
              consumed_at DATETIME(3) DEFAULT NULL,
              created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
              updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
              PRIMARY KEY (id),
              UNIQUE KEY uk_chat_usage_pet_request (pet_id,request_id),
              KEY idx_chat_usage_pet_date (pet_id,biz_date,usage_status),
              KEY idx_chat_usage_user_date (user_id,biz_date),
              CONSTRAINT fk_chat_usage_user FOREIGN KEY (user_id) REFERENCES `user` (id)
                ON DELETE CASCADE ON UPDATE CASCADE,
              CONSTRAINT fk_chat_usage_pet FOREIGN KEY (pet_id) REFERENCES pet (id)
                ON DELETE CASCADE ON UPDATE CASCADE
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='有效聊天回复用量明细'
            """);
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS chat_safety_feedback (
              id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
              feedback_no VARCHAR(64) NOT NULL,
              user_id BIGINT UNSIGNED NOT NULL,
              pet_no VARCHAR(64) DEFAULT NULL,
              safety_audit_id VARCHAR(64) NOT NULL,
              request_id VARCHAR(128) DEFAULT NULL,
              feedback_type VARCHAR(32) NOT NULL,
              source VARCHAR(32) NOT NULL DEFAULT 'CHAT',
              original_decision VARCHAR(32) NOT NULL,
              original_categories VARCHAR(512) NOT NULL DEFAULT '',
              rule_version VARCHAR(64) NOT NULL,
              provider VARCHAR(64) NOT NULL,
              content_hash CHAR(64) NOT NULL,
              masked_excerpt VARCHAR(128) DEFAULT NULL,
              user_comment VARCHAR(256) DEFAULT NULL,
              review_status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
              review_result VARCHAR(512) DEFAULT NULL,
              reviewed_at DATETIME(3) DEFAULT NULL,
              created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
              updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
              PRIMARY KEY (id),
              UNIQUE KEY uk_chat_safety_feedback_no (feedback_no),
              UNIQUE KEY uk_chat_safety_feedback_idempotent (user_id,safety_audit_id,feedback_type),
              KEY idx_chat_safety_feedback_review (review_status,created_at),
              CONSTRAINT fk_chat_safety_feedback_user FOREIGN KEY (user_id) REFERENCES `user` (id)
                ON DELETE CASCADE ON UPDATE CASCADE
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='聊天安全误判反馈'
            """);
        jdbc.update("DELETE FROM content_safety_audit WHERE expires_at < NOW(3)");
    }
}
