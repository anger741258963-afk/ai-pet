package com.virtualaipet.config;

import java.sql.SQLException;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Adds authoritative pet-profile fields without using chat memory as a profile store. */
@Component
@Order(2)
public class PetProfileSchemaInitializer implements ApplicationRunner {
    private final JdbcTemplate jdbc;

    public PetProfileSchemaInitializer(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    public void run(ApplicationArguments args) {
        addColumnIfMissing("pet", "gender", "gender VARCHAR(16) NOT NULL DEFAULT 'UNSPECIFIED' AFTER name");
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS pet_profile_change_candidate (
              id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
              pet_id BIGINT UNSIGNED NOT NULL,
              field_name VARCHAR(32) NOT NULL,
              proposed_value VARCHAR(32) NOT NULL,
              source_message_id BIGINT UNSIGNED NOT NULL,
              candidate_key VARCHAR(128) NOT NULL,
              status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
              created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
              resolved_at DATETIME(3) DEFAULT NULL,
              PRIMARY KEY (id),
              UNIQUE KEY uk_pet_profile_candidate_key (pet_id,candidate_key),
              KEY idx_pet_profile_candidate_pending (pet_id,field_name,status,id),
              CONSTRAINT fk_pet_profile_candidate_pet FOREIGN KEY (pet_id) REFERENCES pet(id)
                ON DELETE CASCADE ON UPDATE CASCADE
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
            """);
    }

    private void addColumnIfMissing(String table, String column, String definition) {
        try {
            jdbc.execute("ALTER TABLE " + table + " ADD COLUMN " + definition);
        } catch (Exception error) {
            if (!columnExists(table, column)) throw error;
        }
    }

    private boolean columnExists(String table, String column) {
        try (var connection = jdbc.getDataSource().getConnection();
             var metadata = connection.getMetaData().getColumns(connection.getCatalog(), null, table, column)) {
            return metadata.next();
        } catch (SQLException error) {
            throw new IllegalStateException("Unable to inspect " + table + "." + column, error);
        }
    }
}
