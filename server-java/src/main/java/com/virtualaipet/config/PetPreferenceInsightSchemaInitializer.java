package com.virtualaipet.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Runtime bootstrap for the P0 preference and relationship-insight facts. */
@Component
@Order(4)
public final class PetPreferenceInsightSchemaInitializer implements ApplicationRunner {
    private final JdbcTemplate jdbc;

    public PetPreferenceInsightSchemaInitializer(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    public void run(ApplicationArguments args) {
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS pet_self_preference (
              id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
              pet_id BIGINT UNSIGNED NOT NULL,
              dimension VARCHAR(32) NOT NULL,
              subject_code VARCHAR(48) NOT NULL,
              preference_level VARCHAR(16) NOT NULL DEFAULT 'NEUTRAL',
              score SMALLINT NOT NULL DEFAULT 0,
              evidence_count INT UNSIGNED NOT NULL DEFAULT 0,
              positive_evidence_count INT UNSIGNED NOT NULL DEFAULT 0,
              negative_evidence_count INT UNSIGNED NOT NULL DEFAULT 0,
              evidence_period_count INT UNSIGNED NOT NULL DEFAULT 0,
              first_evidence_at DATETIME(3) DEFAULT NULL,
              last_evidence_at DATETIME(3) DEFAULT NULL,
              revealed_at DATETIME(3) DEFAULT NULL,
              dedup_key VARCHAR(160) NOT NULL,
              version INT UNSIGNED NOT NULL DEFAULT 0,
              created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
              updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
              PRIMARY KEY(id),
              UNIQUE KEY uk_pet_self_preference_subject(pet_id,dimension,subject_code),
              UNIQUE KEY uk_pet_self_preference_dedup(dedup_key),
              KEY idx_pet_self_preference_revealed(pet_id,revealed_at,preference_level),
              CONSTRAINT fk_pet_self_preference_pet FOREIGN KEY(pet_id) REFERENCES pet(id) ON DELETE CASCADE
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
            """);
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS pet_relationship_milestone (
              id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
              pet_id BIGINT UNSIGNED NOT NULL,
              milestone_type VARCHAR(48) NOT NULL,
              relationship_stage_before VARCHAR(32) DEFAULT NULL,
              relationship_stage_after VARCHAR(32) DEFAULT NULL,
              title VARCHAR(96) NOT NULL,
              display_text VARCHAR(255) NOT NULL,
              occurred_at DATETIME(3) NOT NULL,
              seen_at DATETIME(3) DEFAULT NULL,
              source_type VARCHAR(32) NOT NULL,
              source_id BIGINT UNSIGNED DEFAULT NULL,
              target_type VARCHAR(32) NOT NULL,
              target_id BIGINT UNSIGNED DEFAULT NULL,
              dedup_key VARCHAR(180) NOT NULL,
              created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
              PRIMARY KEY(id),
              UNIQUE KEY uk_pet_relationship_milestone_dedup(dedup_key),
              KEY idx_pet_relationship_milestone_unseen(pet_id,seen_at,occurred_at,id),
              CONSTRAINT fk_pet_relationship_milestone_pet FOREIGN KEY(pet_id) REFERENCES pet(id) ON DELETE CASCADE
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
            """);
    }
}
