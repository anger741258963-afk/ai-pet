package com.virtualaipet.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Product-layer storage for high-value shared memories.  It deliberately
 * leaves pet_diary untouched so old clients, favorites and deep links remain
 * valid while new memories can be keyed by the source event instead of date.
 */
@Component
@Order(2)
public class SharedMemorySchemaInitializer implements ApplicationRunner {
    private final JdbcTemplate jdbc;

    public SharedMemorySchemaInitializer(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    public void run(ApplicationArguments args) {
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS shared_memory (
              id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
              pet_id BIGINT UNSIGNED NOT NULL,
              memory_type VARCHAR(32) NOT NULL,
              generation_reason VARCHAR(48) NOT NULL,
              source_type VARCHAR(32) NOT NULL,
              source_id BIGINT UNSIGNED DEFAULT NULL,
              memory_key VARCHAR(160) NOT NULL,
              title VARCHAR(128) NOT NULL,
              content TEXT NOT NULL,
              emotion VARCHAR(32) DEFAULT NULL,
              snapshot_json JSON DEFAULT NULL,
              importance_level INT NOT NULL DEFAULT 50,
              occurred_at DATETIME(3) NOT NULL,
              is_read TINYINT NOT NULL DEFAULT 0,
              read_at DATETIME(3) DEFAULT NULL,
              created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
              updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
              PRIMARY KEY (id),
              UNIQUE KEY uk_shared_memory_key (pet_id,memory_key),
              KEY idx_shared_memory_list (pet_id,occurred_at,id),
              KEY idx_shared_memory_source (pet_id,source_type,source_id),
              KEY idx_shared_memory_type (pet_id,memory_type,occurred_at),
              CONSTRAINT fk_shared_memory_pet FOREIGN KEY (pet_id) REFERENCES pet(id) ON DELETE CASCADE ON UPDATE CASCADE
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
            """);
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS shared_memory_favorite (
              id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
              pet_id BIGINT UNSIGNED NOT NULL,
              memory_id BIGINT UNSIGNED NOT NULL,
              created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
              PRIMARY KEY (id),
              UNIQUE KEY uk_shared_memory_favorite (pet_id,memory_id),
              KEY idx_shared_memory_favorite_time (pet_id,created_at),
              CONSTRAINT fk_shared_memory_favorite_pet FOREIGN KEY (pet_id) REFERENCES pet(id) ON DELETE CASCADE ON UPDATE CASCADE,
              CONSTRAINT fk_shared_memory_favorite_memory FOREIGN KEY (memory_id) REFERENCES shared_memory(id) ON DELETE CASCADE ON UPDATE CASCADE
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
            """);

        // Historical diaries are immutable snapshots.  Mapping them once keeps
        // all existing content reachable through the new product API.
        jdbc.update("""
            INSERT IGNORE INTO shared_memory
              (pet_id,memory_type,generation_reason,source_type,source_id,memory_key,title,content,emotion,snapshot_json,importance_level,occurred_at,is_read,read_at,created_at,updated_at)
            SELECT d.pet_id,
              CASE WHEN JSON_LENGTH(JSON_EXTRACT(d.related_event_ids,'$.sourceReferences.eventRecordIds')) > 0 THEN 'EVENT' ELSE 'COMPANION' END,
              'LEGACY_DIARY_MIGRATION','LEGACY_DIARY',d.id,CONCAT('LEGACY_DIARY:',d.id),
              COALESCE(d.title,'共同回忆'),d.content,d.emotion,d.related_event_ids,50,
              COALESCE(d.created_at,CAST(d.biz_date AS DATETIME)),d.is_read,d.read_at,d.created_at,d.updated_at
            FROM pet_diary d
            """);
        jdbc.update("""
            INSERT IGNORE INTO shared_memory_favorite (pet_id,memory_id,created_at)
            SELECT f.pet_id,m.id,f.created_at FROM pet_diary_favorite f
            JOIN shared_memory m ON m.pet_id=f.pet_id AND m.memory_key=CONCAT('LEGACY_DIARY:',f.diary_id)
            """);
    }
}
