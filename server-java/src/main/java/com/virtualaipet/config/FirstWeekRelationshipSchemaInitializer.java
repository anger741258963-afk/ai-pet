package com.virtualaipet.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Lightweight, source-linked delivery ledger for the first-week relationship experience. */
@Component
@Order(3)
public final class FirstWeekRelationshipSchemaInitializer implements ApplicationRunner {
    private final JdbcTemplate jdbc;

    public FirstWeekRelationshipSchemaInitializer(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    public void run(ApplicationArguments args) {
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS relationship_moment (
              id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
              pet_id BIGINT UNSIGNED NOT NULL,
              moment_type VARCHAR(48) NOT NULL,
              source_type VARCHAR(32) NOT NULL,
              source_id BIGINT UNSIGNED DEFAULT NULL,
              relationship_day SMALLINT UNSIGNED NOT NULL,
              eligible_at DATETIME(3) NOT NULL,
              delivered_at DATETIME(3) DEFAULT NULL,
              status VARCHAR(24) NOT NULL,
              channel VARCHAR(16) NOT NULL DEFAULT 'IN_APP',
              message_id BIGINT UNSIGNED DEFAULT NULL,
              shared_memory_id BIGINT UNSIGNED DEFAULT NULL,
              created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
              updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
              PRIMARY KEY(id),
              UNIQUE KEY uk_relationship_moment_once(pet_id,moment_type),
              KEY idx_relationship_moment_delivery(pet_id,delivered_at),
              KEY idx_relationship_moment_source(pet_id,source_type,source_id),
              CONSTRAINT fk_relationship_moment_pet FOREIGN KEY(pet_id) REFERENCES pet(id) ON DELETE CASCADE,
              CONSTRAINT fk_relationship_moment_message FOREIGN KEY(message_id) REFERENCES pet_chat_message(id) ON DELETE SET NULL,
              CONSTRAINT fk_relationship_moment_shared_memory FOREIGN KEY(shared_memory_id) REFERENCES shared_memory(id) ON DELETE SET NULL
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
            """);
    }
}
