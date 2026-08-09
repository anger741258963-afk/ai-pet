-- ============================================================
-- Virtual AI Pet - MySQL 8.0 Full DDL
-- Database: ai_pet
--
-- 用途：
--   1. 创建全新的 ai_pet 数据库；
--   2. 作为项目当前最新完整表结构文档。
--
-- 注意：
--   1. 本文件不用于升级已存在的旧表；
--   2. 已有数据库请执行 V003 等 ALTER 迁移脚本；
--   3. 本文件仅包含非破坏性的建库、建表语句。
-- ============================================================

CREATE DATABASE IF NOT EXISTS `ai_pet`
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;

USE `ai_pet`;

SET NAMES utf8mb4;

-- ============================================================
-- 1. user
-- ============================================================
CREATE TABLE IF NOT EXISTS `user` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_no` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '对外用户编号',
  `auth_type` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'DEVICE' COMMENT '认证类型：DEVICE/TEST_CODE/APPLE/WECHAT等',
  `device_id` varchar(128) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '设备唯一标识',
  `test_code` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '封闭测试码',
  `nickname` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '用户昵称',
  `locale` varchar(16) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'zh-CN' COMMENT '语言区域',
  `timezone` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'Asia/Shanghai' COMMENT '用户时区',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '状态：1正常，0禁用',
  `last_login_at` datetime(3) DEFAULT NULL COMMENT '最后登录时间',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_no` (`user_no`),
  UNIQUE KEY `uk_device_id` (`device_id`),
  UNIQUE KEY `uk_test_code` (`test_code`),
  KEY `idx_user_status_created` (`status`,`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户';

-- ============================================================
-- 2. pet
-- ============================================================
CREATE TABLE IF NOT EXISTS `pet` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id` bigint unsigned NOT NULL COMMENT '所属用户ID',
  `pet_no` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '对外宠物编号',
  `species` varchar(16) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '物种：CAT/DOG',
  `name` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '宠物名称',
  `gender` varchar(16) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'UNSPECIFIED' COMMENT 'MALE/FEMALE/UNSPECIFIED',
  `appearance_id` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'DEFAULT' COMMENT '外观配置ID',
  `growth_stage` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'NEWBORN' COMMENT '成长阶段',
  `chapter_id` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'CHAPTER_01' COMMENT '当前章节',
  `chapter_cycle` int unsigned NOT NULL DEFAULT '1' COMMENT '章节周期，用于事件幂等',
  `birth_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '领养/诞生时间',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '状态：1正常，0停用',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_pet_user_id` (`user_id`),
  UNIQUE KEY `uk_pet_no` (`pet_no`),
  KEY `idx_pet_species_status` (`species`,`status`),
  CONSTRAINT `fk_pet_user` FOREIGN KEY (`user_id`) REFERENCES `user` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='宠物';

-- ============================================================
-- 3. pet_state
-- ============================================================
CREATE TABLE IF NOT EXISTS `pet_state` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `pet_id` bigint unsigned NOT NULL COMMENT '宠物ID',
  `current_location` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'LAKE_HOUSE' COMMENT '当前位置',
  `current_action` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'IDLE' COMMENT '当前动作',
  `current_status` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'AT_HOME' COMMENT '当前业务状态/lifeState',
  `energy` smallint NOT NULL DEFAULT '100' COMMENT '精力，建议范围0-100',
  `mood` smallint NOT NULL DEFAULT '50' COMMENT '心情，建议范围0-100',
  `personality_json` json NOT NULL COMMENT '性格维度JSON',
  `state_started_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '当前状态开始时间',
  `state_expected_end_at` datetime(3) DEFAULT NULL COMMENT '当前状态预计结束时间',
  `last_advance_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '上次时间推进时间',
  `next_event_time` datetime(3) DEFAULT NULL COMMENT '下一事件预计时间',
  `version` int unsigned NOT NULL DEFAULT '0' COMMENT '乐观锁版本号',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_pet_state_pet_id` (`pet_id`),
  KEY `idx_pet_state_next_event` (`next_event_time`),
  KEY `idx_pet_state_last_advance` (`last_advance_time`),
  CONSTRAINT `fk_pet_state_pet` FOREIGN KEY (`pet_id`) REFERENCES `pet` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='宠物当前状态';

-- ============================================================
-- 4. event_definition
-- ============================================================
CREATE TABLE IF NOT EXISTS `event_definition` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `event_id` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '稳定事件编码，例如D01_FOREST_BLUE_LIGHT',
  `version` int unsigned NOT NULL DEFAULT '1' COMMENT '事件版本',
  `chapter_id` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '章节编码',
  `day_index` int unsigned DEFAULT NULL COMMENT '章节内第几天',
  `event_type` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'MAIN_STORY/SIDE_STORY/DAILY等',
  `priority` int NOT NULL DEFAULT '0' COMMENT '事件优先级，值越大优先级越高',
  `location_code` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '主要发生地点',
  `definition_json` json NOT NULL COMMENT '完整事件配置JSON',
  `enabled` tinyint NOT NULL DEFAULT '1' COMMENT '是否启用：1启用，0禁用',
  `published_at` datetime(3) DEFAULT NULL COMMENT '发布时间',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_event_definition_event_version` (`event_id`,`version`),
  KEY `idx_event_definition_chapter_day` (`chapter_id`,`day_index`,`enabled`),
  KEY `idx_event_definition_type_priority` (`event_type`,`priority`,`enabled`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='事件定义';

-- ============================================================
-- 4.1 Story engine definitions
-- ============================================================
-- The rule-driven D01-D04 engine reads this table before it can create an
-- event record. Keeping it in the fresh-install DDL makes an isolated MySQL
-- database bootable without depending on a pre-existing development schema.
CREATE TABLE IF NOT EXISTS `story_definition` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `story_code` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '稳定剧情编码',
  `version` int NOT NULL COMMENT '剧情版本',
  `story_name` varchar(128) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '剧情名称',
  `status` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'DRAFT/PUBLISHED/OFFLINE',
  `handler_key` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '特殊规则处理器',
  `trigger_config` json NOT NULL COMMENT '触发条件',
  `phase_config` json NOT NULL COMMENT '阶段和持续时间',
  `advice_config` json DEFAULT NULL COMMENT '建议定义及识别规则',
  `decision_config` json DEFAULT NULL COMMENT '确定性决策规则',
  `result_config` json NOT NULL COMMENT '结果与副作用',
  `message_config` json DEFAULT NULL COMMENT '主动消息模板',
  `diary_config` json DEFAULT NULL COMMENT '共同日记模板',
  `fact_qa_config` json DEFAULT NULL COMMENT '确定性问答配置',
  `display_config` json DEFAULT NULL COMMENT '客户端展示配置',
  `content_checksum` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '配置校验值',
  `published_at` datetime DEFAULT NULL,
  `sys_create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `sys_update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_story_version` (`story_code`,`version`),
  KEY `idx_status_publish` (`status`,`published_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='规则剧情定义';

-- ============================================================
-- 5. pet_event_record
-- ============================================================
CREATE TABLE IF NOT EXISTS `pet_event_record` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `pet_id` bigint unsigned NOT NULL COMMENT '宠物ID',
  `event_definition_id` bigint unsigned NOT NULL COMMENT '事件定义ID',
  `event_id` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '冗余事件编码，便于查询和审计',
  `event_version` int unsigned NOT NULL COMMENT '事件版本',
  `chapter_id` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '章节编码',
  `chapter_cycle` int unsigned NOT NULL DEFAULT '1' COMMENT '章节周期',
  `status` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/WAITING_USER_CHOICE/EXECUTING/COMPLETED/SKIPPED/EXPIRED',
  `trigger_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '触发时间',
  `choice_deadline_at` datetime(3) DEFAULT NULL COMMENT '用户选择截止时间',
  `choice_time` datetime(3) DEFAULT NULL COMMENT '用户选择时间',
  `user_choice` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '用户选择项',
  `pet_decision` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '宠物自主决定',
  `matched_branch` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '命中的事件分支',
  `structured_result_json` json DEFAULT NULL COMMENT '结构化事件结果',
  `ai_content_json` json DEFAULT NULL COMMENT 'AI展示内容',
  `ai_generation_status` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'NOT_STARTED' COMMENT 'NOT_STARTED/SUCCESS/FAILED/FALLBACK',
  `idempotency_key` varchar(191) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '事件实例幂等键',
  `completed_at` datetime(3) DEFAULT NULL COMMENT '完成时间',
  `result_read_at` datetime(3) DEFAULT NULL COMMENT '用户查看完成结果的时间',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_pet_event_idempotency` (`idempotency_key`),
  UNIQUE KEY `uk_pet_event_cycle` (`pet_id`,`event_id`,`chapter_cycle`),
  KEY `idx_pet_event_pet_status` (`pet_id`,`status`,`trigger_time`),
  KEY `idx_pet_event_result_read` (`pet_id`,`status`,`result_read_at`),
  KEY `idx_pet_event_chapter` (`pet_id`,`chapter_id`,`chapter_cycle`),
  KEY `idx_pet_event_definition` (`event_definition_id`),
  CONSTRAINT `fk_pet_event_definition` FOREIGN KEY (`event_definition_id`) REFERENCES `event_definition` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `fk_pet_event_pet` FOREIGN KEY (`pet_id`) REFERENCES `pet` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='宠物事件实例';

-- ============================================================
-- 6. pet_memory
-- ============================================================
CREATE TABLE IF NOT EXISTS `pet_memory` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `pet_id` BIGINT UNSIGNED NOT NULL COMMENT '宠物ID',
  `memory_type` VARCHAR(32) NOT NULL
    COMMENT 'USER_FACT/USER_PREFERENCE/USER_CURRENT_STATE/USER_UPCOMING_EVENT/PET_ADVICE/RELATIONSHIP/PET_EXPERIENCE/SHARED_IMPORTANT_EVENT/NPC_RELATION/UNRESOLVED_CLUE',
  `subject` VARCHAR(128) NOT NULL COMMENT '记忆主题编码',
  `structured_content` JSON NOT NULL COMMENT '结构化记忆内容',
  `importance` SMALLINT NOT NULL DEFAULT 50 COMMENT '重要度，建议0-100',
  `emotion` VARCHAR(32) DEFAULT NULL COMMENT '情绪标签',
  `related_event_record_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '来源事件实例ID',
  `source_message_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '来源聊天消息ID；P0暂不加外键',
  `confidence` DECIMAL(5,4) NOT NULL DEFAULT 1.0000 COMMENT '记忆置信度，建议0-1',
  `memory_status` VARCHAR(32) NOT NULL DEFAULT 'ACTIVE'
    COMMENT 'CANDIDATE/ACTIVE/EXPIRED/REJECTED/SUPERSEDED',
  `valid_from` DATETIME(3) DEFAULT NULL COMMENT '开始生效时间',
  `valid_until` DATETIME(3) DEFAULT NULL COMMENT '失效时间；NULL表示长期有效',
  `recall_tags` JSON DEFAULT NULL COMMENT '召回标签数组',
  `last_recalled_at` DATETIME(3) DEFAULT NULL COMMENT '最近召回时间',
  `recall_count` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '召回次数',
  `dedup_key` VARCHAR(191) DEFAULT NULL COMMENT '确定性去重键，例如USER_PREFERENCE:rain',
  `active_dedup_key` VARCHAR(191)
    GENERATED ALWAYS AS (
      CASE
        WHEN `memory_status` = 'ACTIVE' AND `dedup_key` IS NOT NULL
        THEN `dedup_key`
        ELSE NULL
      END
    ) STORED COMMENT '仅ACTIVE记忆参与唯一约束的生成列',
  `superseded_by_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '被哪条新记忆覆盖',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_pet_memory_active_dedup` (`pet_id`, `active_dedup_key`),
  KEY `idx_pet_memory_pet_type` (`pet_id`, `memory_type`, `created_at`),
  KEY `idx_pet_memory_importance` (`pet_id`, `importance`, `created_at`),
  KEY `idx_pet_memory_subject` (`pet_id`, `subject`),
  KEY `idx_pet_memory_event` (`related_event_record_id`),
  KEY `idx_pet_memory_status_window` (`pet_id`, `memory_status`, `valid_from`, `valid_until`),
  KEY `idx_pet_memory_dedup_status` (`pet_id`, `dedup_key`, `memory_status`),
  KEY `idx_pet_memory_recall_rank` (`pet_id`, `memory_status`, `importance`, `last_recalled_at`),
  KEY `idx_pet_memory_source_message` (`source_message_id`),
  KEY `idx_pet_memory_superseded_by` (`superseded_by_id`),
  CONSTRAINT `fk_pet_memory_pet`
    FOREIGN KEY (`pet_id`) REFERENCES `pet` (`id`)
    ON DELETE CASCADE ON UPDATE CASCADE,
  CONSTRAINT `fk_pet_memory_event`
    FOREIGN KEY (`related_event_record_id`) REFERENCES `pet_event_record` (`id`)
    ON DELETE SET NULL ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='宠物结构化记忆';

-- ============================================================
-- 7. pet_inventory
-- ============================================================
CREATE TABLE IF NOT EXISTS `pet_inventory` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `pet_id` bigint unsigned NOT NULL COMMENT '宠物ID',
  `item_id` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '道具编码',
  `quantity` int unsigned NOT NULL DEFAULT '0' COMMENT '数量',
  `item_state` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'AVAILABLE' COMMENT 'AVAILABLE/USED/LOST/LOCKED',
  `source_event_record_id` bigint unsigned DEFAULT NULL COMMENT '最近来源事件实例ID',
  `metadata_json` json DEFAULT NULL COMMENT '扩展属性',
  `obtained_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '首次获得时间',
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_pet_inventory_item` (`pet_id`,`item_id`),
  KEY `idx_pet_inventory_state` (`pet_id`,`item_state`),
  KEY `idx_pet_inventory_source_event` (`source_event_record_id`),
  CONSTRAINT `fk_pet_inventory_event` FOREIGN KEY (`source_event_record_id`) REFERENCES `pet_event_record` (`id`) ON DELETE SET NULL ON UPDATE CASCADE,
  CONSTRAINT `fk_pet_inventory_pet` FOREIGN KEY (`pet_id`) REFERENCES `pet` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='宠物道具库存';

-- ============================================================
-- 8. npc_relation
-- ============================================================
CREATE TABLE IF NOT EXISTS `npc_relation` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `pet_id` bigint unsigned NOT NULL COMMENT '宠物ID',
  `npc_id` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'NPC编码',
  `relationship_level` int NOT NULL DEFAULT '0' COMMENT '关系值',
  `relationship_status` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'UNKNOWN' COMMENT 'UNKNOWN/ACQUAINTANCE/FRIEND/CONFLICT等',
  `relationship_memory_json` json DEFAULT NULL COMMENT '关系摘要和关键记忆',
  `last_interaction_time` datetime(3) DEFAULT NULL COMMENT '最近互动时间',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_npc_relation_pet_npc` (`pet_id`,`npc_id`),
  KEY `idx_npc_relation_status` (`pet_id`,`relationship_status`),
  KEY `idx_npc_relation_last_time` (`last_interaction_time`),
  CONSTRAINT `fk_npc_relation_pet` FOREIGN KEY (`pet_id`) REFERENCES `pet` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='宠物与NPC关系';

-- ============================================================
-- 9. pet_diary
-- ============================================================
CREATE TABLE IF NOT EXISTS `pet_diary` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `pet_id` bigint unsigned NOT NULL COMMENT '宠物ID',
  `biz_date` date NOT NULL COMMENT '业务日期，按用户时区计算',
  `related_event_ids` json DEFAULT NULL COMMENT '关联事件实例ID数组',
  `title` varchar(128) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '日记标题',
  `content` text COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '日记正文',
  `emotion` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '日记情绪',
  `content_source` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'TEMPLATE' COMMENT 'AI/TEMPLATE/MANUAL',
  `generation_status` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'SUCCESS' COMMENT 'SUCCESS/FAILED/FALLBACK',
  `is_read` tinyint NOT NULL DEFAULT '0' COMMENT '是否已读：1是，0否',
  `read_at` datetime(3) DEFAULT NULL COMMENT '阅读时间',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_pet_diary_date` (`pet_id`,`biz_date`),
  KEY `idx_pet_diary_read` (`pet_id`,`is_read`,`biz_date`),
  KEY `idx_pet_diary_created` (`created_at`),
  CONSTRAINT `fk_pet_diary_pet` FOREIGN KEY (`pet_id`) REFERENCES `pet` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='宠物日记';

CREATE TABLE IF NOT EXISTS `pet_diary_favorite` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `pet_id` bigint unsigned NOT NULL COMMENT '宠物ID',
  `diary_id` bigint unsigned NOT NULL COMMENT '日记ID',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '收藏时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_pet_diary_favorite` (`pet_id`,`diary_id`),
  KEY `idx_pet_diary_favorite_time` (`pet_id`,`created_at`),
  CONSTRAINT `fk_pet_diary_favorite_pet` FOREIGN KEY (`pet_id`) REFERENCES `pet` (`id`) ON DELETE CASCADE ON UPDATE CASCADE,
  CONSTRAINT `fk_pet_diary_favorite_diary` FOREIGN KEY (`diary_id`) REFERENCES `pet_diary` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='宠物日记收藏';

-- ============================================================
-- 10. pet_chat_session
-- ============================================================
CREATE TABLE IF NOT EXISTS `pet_chat_session` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `pet_id` bigint unsigned NOT NULL COMMENT '宠物ID',
  `session_no` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '对外聊天会话编号',
  `started_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '开始时间',
  `ended_at` datetime(3) DEFAULT NULL COMMENT '结束时间',
  `summary` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '会话摘要',
  `message_count` int unsigned NOT NULL DEFAULT '0' COMMENT '消息数量',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_pet_chat_session_no` (`session_no`),
  KEY `idx_pet_chat_session_pet_time` (`pet_id`,`started_at`),
  CONSTRAINT `fk_pet_chat_session_pet` FOREIGN KEY (`pet_id`) REFERENCES `pet` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='宠物聊天会话';

-- ============================================================
-- 11. pet_chat_message
-- ============================================================
CREATE TABLE IF NOT EXISTS `pet_chat_message` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `session_id` bigint unsigned NOT NULL COMMENT '聊天会话ID',
  `pet_id` bigint unsigned NOT NULL COMMENT '宠物ID',
  `request_id` varchar(128) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '客户端请求幂等ID；建议仅USER消息写入',
  `reply_to_message_id` bigint unsigned DEFAULT NULL COMMENT 'PET回复精确关联的USER消息ID；主动消息为空',
  `role` varchar(16) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'USER/PET/SYSTEM',
  `content` text COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '消息内容',
  `message_type` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'NORMAL' COMMENT 'NORMAL/EVENT/ADVICE/DELAYED/PROACTIVE',
  `related_event_record_id` bigint unsigned DEFAULT NULL COMMENT '关联事件实例ID',
  `structured_metadata_json` json DEFAULT NULL COMMENT '结构化扩展信息',
  `model_name` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '生成模型',
  `input_tokens` bigint unsigned NOT NULL DEFAULT '0' COMMENT '输入 token',
  `output_tokens` bigint unsigned NOT NULL DEFAULT '0' COMMENT '输出 token',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_pet_chat_message_request` (`pet_id`,`request_id`),
  UNIQUE KEY `uk_pet_chat_message_reply_to` (`reply_to_message_id`),
  KEY `idx_pet_chat_message_session_time` (`session_id`,`created_at`),
  KEY `idx_pet_chat_message_pet_time` (`pet_id`,`created_at`),
  KEY `idx_pet_chat_message_event` (`related_event_record_id`),
  CONSTRAINT `fk_pet_chat_message_reply_to` FOREIGN KEY (`reply_to_message_id`) REFERENCES `pet_chat_message` (`id`) ON DELETE SET NULL ON UPDATE CASCADE,
  CONSTRAINT `fk_pet_chat_message_event` FOREIGN KEY (`related_event_record_id`) REFERENCES `pet_event_record` (`id`) ON DELETE SET NULL ON UPDATE CASCADE,
  CONSTRAINT `fk_pet_chat_message_pet` FOREIGN KEY (`pet_id`) REFERENCES `pet` (`id`) ON DELETE CASCADE ON UPDATE CASCADE,
  CONSTRAINT `fk_pet_chat_message_session` FOREIGN KEY (`session_id`) REFERENCES `pet_chat_session` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='宠物聊天消息';

-- ============================================================
-- 12. ai_usage_daily
-- ============================================================
CREATE TABLE IF NOT EXISTS `ai_usage_daily` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id` bigint unsigned NOT NULL COMMENT '用户ID',
  `pet_id` bigint unsigned NOT NULL COMMENT '宠物ID',
  `biz_date` date NOT NULL COMMENT '业务日期',
  `chat_message_count` int unsigned NOT NULL DEFAULT '0' COMMENT '聊天生成次数',
  `event_generation_count` int unsigned NOT NULL DEFAULT '0' COMMENT '事件生成次数',
  `diary_generation_count` int unsigned NOT NULL DEFAULT '0' COMMENT '日记生成次数',
  `input_tokens` bigint unsigned NOT NULL DEFAULT '0' COMMENT '输入 token',
  `output_tokens` bigint unsigned NOT NULL DEFAULT '0' COMMENT '输出 token',
  `estimated_cost_micros` bigint unsigned NOT NULL DEFAULT '0' COMMENT '估算成本，微美元',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ai_usage_daily_pet_date` (`pet_id`,`biz_date`),
  KEY `idx_ai_usage_daily_user_date` (`user_id`,`biz_date`),
  CONSTRAINT `fk_ai_usage_daily_pet` FOREIGN KEY (`pet_id`) REFERENCES `pet` (`id`) ON DELETE CASCADE ON UPDATE CASCADE,
  CONSTRAINT `fk_ai_usage_daily_user` FOREIGN KEY (`user_id`) REFERENCES `user` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='每日AI用量汇总';

-- ============================================================
-- 13. analytics_event (formal upgrade: docs/db/migration/V005__p0_analytics_event_service.sql)
-- ============================================================
CREATE TABLE IF NOT EXISTS `analytics_event` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `event_id` varchar(160) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '稳定事实幂等键',
  `event_name` varchar(128) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '埋点事件名',
  `event_version` smallint unsigned NOT NULL DEFAULT '1' COMMENT '事件目录版本',
  `user_id` bigint unsigned DEFAULT NULL COMMENT '用户ID',
  `pet_id` bigint unsigned DEFAULT NULL COMMENT '宠物ID',
  `session_id` varchar(128) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '会话ID',
  `request_id` varchar(128) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '请求链路ID',
  `platform` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT 'IOS/ANDROID/EDITOR等',
  `app_version` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '客户端版本',
  `event_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '事件发生时间',
  `received_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '服务端接收时间',
  `source` varchar(24) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'SERVER',
  `notification_id` bigint unsigned DEFAULT NULL,
  `event_record_id` bigint unsigned DEFAULT NULL,
  `memory_id` bigint unsigned DEFAULT NULL,
  `properties_json` json NOT NULL COMMENT '目录允许的非敏感属性',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '入库时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_analytics_event_id` (`event_id`),
  KEY `idx_analytics_name_time` (`event_name`,`event_time`),
  KEY `idx_analytics_user_time` (`user_id`,`event_time`),
  KEY `idx_analytics_pet_time` (`pet_id`,`event_time`),
  KEY `idx_analytics_session` (`session_id`),
  KEY `idx_analytics_created` (`created_at`),
  KEY `idx_analytics_received` (`received_at`),
  KEY `idx_analytics_request` (`request_id`),
  KEY `idx_analytics_notification` (`notification_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='产品埋点事件';

CREATE TABLE IF NOT EXISTS `analytics_user_daily` (
  `biz_date` date NOT NULL, `user_id` bigint unsigned NOT NULL, `timezone` varchar(64) NOT NULL,
  `chat_count` int unsigned NOT NULL DEFAULT '0', `event_advice_count` int unsigned NOT NULL DEFAULT '0',
  `shared_memory_created_count` int unsigned NOT NULL DEFAULT '0', `provider_call_count` int unsigned NOT NULL DEFAULT '0',
  `provider_cost_micros` bigint unsigned NOT NULL DEFAULT '0', `unknown_provider_call_count` int unsigned NOT NULL DEFAULT '0',
  `is_active` tinyint(1) NOT NULL DEFAULT '0', `first_active_at` datetime(3) DEFAULT NULL, `last_active_at` datetime(3) DEFAULT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3), `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`biz_date`,`user_id`), KEY `idx_analytics_daily_active` (`biz_date`,`is_active`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='可重跑用户日汇总';

CREATE TABLE IF NOT EXISTS `provider_call_log` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT, `request_id` varchar(128) NOT NULL, `user_id` bigint unsigned DEFAULT NULL,
  `feature` varchar(32) NOT NULL, `provider` varchar(64) NOT NULL, `model` varchar(128) NOT NULL, `provider_request_id` varchar(128) DEFAULT NULL,
  `input_tokens` bigint unsigned NOT NULL DEFAULT '0', `output_tokens` bigint unsigned NOT NULL DEFAULT '0', `cached_input_tokens` bigint unsigned NOT NULL DEFAULT '0', `reasoning_tokens` bigint unsigned NOT NULL DEFAULT '0',
  `latency_ms` bigint unsigned DEFAULT NULL, `status` varchar(24) NOT NULL, `error_type` varchar(64) DEFAULT NULL, `http_status` smallint DEFAULT NULL, `retry_count` int unsigned NOT NULL DEFAULT '0',
  `cost_micros` bigint DEFAULT NULL, `currency` char(3) NOT NULL DEFAULT 'USD', `pricing_version` varchar(64) DEFAULT NULL,
  `started_at` datetime(3) NOT NULL, `finished_at` datetime(3) DEFAULT NULL, `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`), KEY `idx_provider_log_request` (`request_id`), KEY `idx_provider_log_user_time` (`user_id`,`started_at`),
  KEY `idx_provider_log_feature_time` (`feature`,`started_at`), KEY `idx_provider_log_provider_model_time` (`provider`,`model`,`started_at`), KEY `idx_provider_log_status_time` (`status`,`started_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Provider 调用 attempt 与成本';

-- ============================================================
-- 14. asset_license
-- ============================================================
CREATE TABLE IF NOT EXISTS `asset_license` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `asset_code` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '内部资产编码',
  `asset_name` varchar(128) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '资源名称',
  `asset_type` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'MODEL/ANIMATION/TEXTURE/AUDIO/SCENE等',
  `species` varchar(16) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT 'CAT/DOG/COMMON',
  `author` varchar(128) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '作者',
  `source_name` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '来源平台',
  `source_url` varchar(512) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '原始资源页面',
  `license_type` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'CC0/CC_BY/UNITY_ASSET_STORE等',
  `license_url` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '许可证页面',
  `commercial_use_allowed` tinyint NOT NULL DEFAULT '0' COMMENT '是否允许商业使用',
  `modification_allowed` tinyint NOT NULL DEFAULT '0' COMMENT '是否允许修改',
  `attribution_required` tinyint NOT NULL DEFAULT '0' COMMENT '是否需要署名',
  `attribution_text` text COLLATE utf8mb4_unicode_ci COMMENT '署名文案',
  `downloaded_at` datetime(3) DEFAULT NULL COMMENT '下载时间',
  `original_file_name` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '原始文件名',
  `sha256` char(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '原始文件SHA-256',
  `local_archive_path` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '本地归档路径',
  `metadata_json` json DEFAULT NULL COMMENT '面数、动画、格式等扩展信息',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '状态：1可用，0停用',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_asset_license_code` (`asset_code`),
  KEY `idx_asset_license_type_status` (`asset_type`,`status`),
  KEY `idx_asset_license_species` (`species`),
  KEY `idx_asset_license_license_type` (`license_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='第三方资产许可证归档';

-- ============================================================
-- 15. content_safety_audit
-- Only hashes and masked excerpts are retained; raw unsafe content is forbidden.
-- ============================================================
CREATE TABLE IF NOT EXISTS `content_safety_audit` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `feedback_token` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL,
  `user_id` bigint unsigned DEFAULT NULL,
  `pet_id` bigint unsigned DEFAULT NULL,
  `request_id` varchar(128) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `direction` varchar(16) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'INPUT/OUTPUT/PROACTIVE/DIARY/PUSH',
  `decision` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL,
  `categories` varchar(512) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT '',
  `reason_code` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL,
  `content_hash` char(64) COLLATE utf8mb4_unicode_ci NOT NULL,
  `masked_excerpt` varchar(128) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT '',
  `provider_checked` tinyint(1) NOT NULL DEFAULT 0,
  `false_positive_reported` tinyint(1) NOT NULL DEFAULT 0,
  `feedback_at` datetime(3) DEFAULT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `expires_at` datetime(3) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_content_safety_feedback_token` (`feedback_token`),
  KEY `idx_content_safety_user_time` (`user_id`,`created_at`),
  KEY `idx_content_safety_expiry` (`expires_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='内容安全脱敏审计';

-- ============================================================
-- 16. device_push_token
-- active_push_token only reserves a token while the row is actually pushable.
-- ============================================================
CREATE TABLE IF NOT EXISTS `device_push_token` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `user_id` bigint unsigned NOT NULL,
  `device_id` varchar(128) COLLATE utf8mb4_unicode_ci NOT NULL,
  `platform` varchar(16) COLLATE utf8mb4_unicode_ci NOT NULL,
  `push_token` varchar(512) COLLATE utf8mb4_unicode_ci NOT NULL,
  `app_version` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `device_model` varchar(128) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `environment` varchar(16) COLLATE utf8mb4_unicode_ci NOT NULL,
  `permission_status` varchar(24) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'notDetermined',
  `status` varchar(16) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'INACTIVE',
  `last_registered_at` datetime(3) NOT NULL,
  `last_success_at` datetime(3) DEFAULT NULL,
  `invalidated_at` datetime(3) DEFAULT NULL,
  `active_push_token` varchar(512) COLLATE utf8mb4_unicode_ci GENERATED ALWAYS AS
    ((CASE WHEN ((`status` = _utf8mb4'ACTIVE') AND (`permission_status` IN (_utf8mb4'authorized',_utf8mb4'provisional')) AND (`push_token` <> _utf8mb4'')) THEN `push_token` ELSE NULL END)) STORED,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_push_user_device` (`user_id`,`device_id`),
  UNIQUE KEY `uk_push_active_token` (`active_push_token`),
  KEY `idx_push_user_status` (`user_id`,`status`),
  KEY `idx_push_status` (`status`),
  CONSTRAINT `fk_push_device_user` FOREIGN KEY (`user_id`) REFERENCES `user` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='设备推送令牌';

-- ============================================================
-- 17. notification_preference
-- ============================================================
CREATE TABLE IF NOT EXISTS `notification_preference` (
  `user_id` bigint unsigned NOT NULL,
  `enabled` tinyint(1) NOT NULL DEFAULT '1',
  `relationship_enabled` tinyint(1) NOT NULL DEFAULT '1',
  `follow_up_enabled` tinyint(1) NOT NULL DEFAULT '1',
  `event_enabled` tinyint(1) NOT NULL DEFAULT '1',
  `memory_enabled` tinyint(1) NOT NULL DEFAULT '1',
  `quiet_hours_enabled` tinyint(1) NOT NULL DEFAULT '1',
  `quiet_start` time NOT NULL DEFAULT '22:30:00',
  `quiet_end` time NOT NULL DEFAULT '08:00:00',
  `timezone` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'Asia/Shanghai',
  `daily_limit` tinyint unsigned NOT NULL DEFAULT '3',
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`user_id`),
  CONSTRAINT `fk_notification_preference_user` FOREIGN KEY (`user_id`) REFERENCES `user` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户推送偏好';

-- ============================================================
-- 18. push_notification (UTC DATETIME outbox timestamps)
-- ============================================================
CREATE TABLE IF NOT EXISTS `push_notification` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `user_id` bigint unsigned NOT NULL,
  `proactive_message_id` bigint unsigned DEFAULT NULL,
  `notification_type` varchar(48) COLLATE utf8mb4_unicode_ci NOT NULL,
  `category` varchar(24) COLLATE utf8mb4_unicode_ci NOT NULL,
  `target_type` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL,
  `target_id` bigint unsigned DEFAULT NULL,
  `title` varchar(128) COLLATE utf8mb4_unicode_ci NOT NULL,
  `body` varchar(256) COLLATE utf8mb4_unicode_ci NOT NULL,
  `deep_link` varchar(256) COLLATE utf8mb4_unicode_ci NOT NULL,
  `dedup_key` varchar(192) COLLATE utf8mb4_unicode_ci NOT NULL,
  `priority` varchar(16) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'NORMAL',
  `scheduled_at` datetime(3) NOT NULL,
  `expire_at` datetime(3) NOT NULL,
  `status` varchar(24) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'PENDING',
  `suppressed_reason` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `sent_at` datetime(3) DEFAULT NULL,
  `opened_at` datetime(3) DEFAULT NULL,
  `replied_at` datetime(3) DEFAULT NULL,
  `attempt_count` int unsigned NOT NULL DEFAULT '0',
  `lease_until` datetime(3) DEFAULT NULL,
  `lease_token` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_push_notification_dedup` (`dedup_key`),
  KEY `idx_push_dispatch` (`status`,`scheduled_at`),
  KEY `idx_push_user_status_schedule` (`user_id`,`status`,`scheduled_at`),
  KEY `idx_push_lease` (`lease_until`),
  KEY `idx_push_proactive_message` (`proactive_message_id`),
  KEY `idx_push_expire` (`expire_at`),
  KEY `idx_push_user_status_sent` (`user_id`,`status`,`sent_at`),
  CONSTRAINT `fk_push_notification_user` FOREIGN KEY (`user_id`) REFERENCES `user` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_push_notification_message` FOREIGN KEY (`proactive_message_id`) REFERENCES `pet_chat_message` (`id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='推送通知 outbox';

-- ============================================================
-- 19. push_delivery_attempt
-- ============================================================
CREATE TABLE IF NOT EXISTS `push_delivery_attempt` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `notification_id` bigint unsigned NOT NULL,
  `device_token_id` bigint unsigned NOT NULL,
  `attempt_no` int unsigned NOT NULL,
  `provider` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL,
  `provider_message_id` varchar(128) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `request_time` datetime(3) NOT NULL,
  `response_time` datetime(3) DEFAULT NULL,
  `latency_ms` int unsigned DEFAULT NULL,
  `result` varchar(24) COLLATE utf8mb4_unicode_ci NOT NULL,
  `error_code` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `error_message` varchar(256) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_push_attempt_no` (`notification_id`,`attempt_no`),
  KEY `idx_push_attempt_notification` (`notification_id`),
  KEY `idx_push_attempt_token` (`device_token_id`),
  CONSTRAINT `fk_push_attempt_notification` FOREIGN KEY (`notification_id`) REFERENCES `push_notification` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_push_attempt_token` FOREIGN KEY (`device_token_id`) REFERENCES `device_push_token` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='推送投递尝试';
