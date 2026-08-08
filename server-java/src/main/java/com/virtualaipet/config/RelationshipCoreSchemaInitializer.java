package com.virtualaipet.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * F17 extends the existing pet_memory and chat tables instead of introducing a
 * second, client-owned relationship store.  All rows are scoped by pet_id;
 * ownership is still enforced by the controller before this data is exposed.
 */
@Component
@Order(3)
public class RelationshipCoreSchemaInitializer implements ApplicationRunner {
    private final JdbcTemplate jdbc;

    public RelationshipCoreSchemaInitializer(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    public void run(ApplicationArguments args) {
        addMemoryColumn("is_user_confirmed", "is_user_confirmed TINYINT(1) NOT NULL DEFAULT 0");
        addMemoryColumn("is_important", "is_important TINYINT(1) NOT NULL DEFAULT 0");
        addMemoryColumn("sensitivity_level", "sensitivity_level VARCHAR(24) NOT NULL DEFAULT 'NORMAL'");
        addMemoryColumn("version", "version INT UNSIGNED NOT NULL DEFAULT 0");
        createIndexIfMissing();
        confirmHistoricalAdoptionFacts();

        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS pet_relationship_state (
              pet_id BIGINT UNSIGNED NOT NULL,
              bond SMALLINT NOT NULL DEFAULT 0,
              trust SMALLINT NOT NULL DEFAULT 0,
              familiarity SMALLINT NOT NULL DEFAULT 0,
              comfort SMALLINT NOT NULL DEFAULT 0,
              interaction_need SMALLINT NOT NULL DEFAULT 0,
              curiosity SMALLINT NOT NULL DEFAULT 0,
              fatigue SMALLINT NOT NULL DEFAULT 0,
              emotion_code VARCHAR(32) NOT NULL DEFAULT 'CALM',
              emotion_intensity SMALLINT NOT NULL DEFAULT 0,
              emotion_cause_type VARCHAR(48) NOT NULL DEFAULT 'INITIAL',
              emotion_cause_ref_id VARCHAR(128) DEFAULT NULL,
              emotion_started_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
              emotion_expires_at DATETIME(3) DEFAULT NULL,
              last_expressed_at DATETIME(3) DEFAULT NULL,
              last_meaningful_contact_at DATETIME(3) DEFAULT NULL,
              last_positive_interaction_at DATETIME(3) DEFAULT NULL,
              proactive_emotion_enabled TINYINT(1) NOT NULL DEFAULT 1,
              version INT UNSIGNED NOT NULL DEFAULT 0,
              created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
              updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
              PRIMARY KEY (pet_id),
              KEY idx_relationship_emotion_due (emotion_code,emotion_expires_at,last_expressed_at),
              CONSTRAINT fk_relationship_state_pet FOREIGN KEY (pet_id) REFERENCES pet(id) ON DELETE CASCADE ON UPDATE CASCADE
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
            """);
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS pet_touch_preference (
              pet_id BIGINT UNSIGNED NOT NULL,
              region_code VARCHAR(32) NOT NULL,
              base_affinity SMALLINT NOT NULL,
              learned_affinity SMALLINT NOT NULL DEFAULT 0,
              interaction_count INT UNSIGNED NOT NULL DEFAULT 0,
              positive_interaction_count INT UNSIGNED NOT NULL DEFAULT 0,
              negative_interaction_count INT UNSIGNED NOT NULL DEFAULT 0,
              last_interacted_at DATETIME(3) DEFAULT NULL,
              last_positive_at DATETIME(3) DEFAULT NULL,
              habit_stage VARCHAR(24) NOT NULL DEFAULT 'NEW',
              version INT UNSIGNED NOT NULL DEFAULT 0,
              created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
              updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
              PRIMARY KEY (pet_id,region_code),
              CONSTRAINT fk_touch_preference_pet FOREIGN KEY (pet_id) REFERENCES pet(id) ON DELETE CASCADE ON UPDATE CASCADE
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
            """);
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS pet_touch_interaction (
              id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
              pet_id BIGINT UNSIGNED NOT NULL,
              request_id VARCHAR(128) NOT NULL,
              region_code VARCHAR(32) NOT NULL,
              gesture_code VARCHAR(32) NOT NULL,
              duration_ms INT UNSIGNED NOT NULL DEFAULT 0,
              accepted TINYINT(1) NOT NULL DEFAULT 0,
              reaction_code VARCHAR(48) NOT NULL,
              occurred_at DATETIME(3) NOT NULL,
              created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
              PRIMARY KEY (id),
              UNIQUE KEY uk_touch_request (pet_id,request_id),
              KEY idx_touch_pet_region_day (pet_id,region_code,occurred_at),
              CONSTRAINT fk_touch_interaction_pet FOREIGN KEY (pet_id) REFERENCES pet(id) ON DELETE CASCADE ON UPDATE CASCADE
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
            """);
    }

    private void addMemoryColumn(String columnName, String definition) {
        Integer existing = jdbc.queryForObject("""
            SELECT COUNT(*) FROM information_schema.columns
            WHERE table_schema = DATABASE() AND table_name = 'pet_memory' AND column_name = ?
            """, Integer.class, columnName);
        if (existing != null && existing == 0) {
            jdbc.execute("ALTER TABLE pet_memory ADD COLUMN " + definition);
        }
    }

    private void createIndexIfMissing() {
        try {
            jdbc.execute("CREATE INDEX idx_pet_memory_relationship_list ON pet_memory(pet_id,memory_status,is_user_confirmed,is_important,created_at)");
        } catch (RuntimeException ignored) {
            // MySQL versions used by local development do not support CREATE
            // INDEX IF NOT EXISTS. A duplicate-index failure is benign here.
        }
    }

    /** Adoption is an explicit completed user action, not an extractor candidate. */
    private void confirmHistoricalAdoptionFacts() {
        jdbc.update("""
            UPDATE pet_memory
            SET memory_status='ACTIVE', is_user_confirmed=1, updated_at=NOW(3)
            WHERE memory_type='SHARED_IMPORTANT_EVENT' AND subject='ADOPTION'
              AND memory_status IN ('ACTIVE','CANDIDATE') AND is_user_confirmed=0
            """);
    }
}
