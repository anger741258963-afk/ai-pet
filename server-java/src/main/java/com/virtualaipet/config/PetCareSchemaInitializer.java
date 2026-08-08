package com.virtualaipet.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Transitional bootstrap for local databases; versioned SQL remains canonical. */
@Component
@Order(4)
public class PetCareSchemaInitializer implements ApplicationRunner {
  private final JdbcTemplate jdbc;

  public PetCareSchemaInitializer(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public void run(ApplicationArguments arguments) {
    jdbc.execute("CREATE TABLE IF NOT EXISTS pet_care_state (pet_id BIGINT UNSIGNED NOT NULL,current_need VARCHAR(32) NOT NULL,next_refresh_at DATETIME(3) NOT NULL,resolved_at DATETIME(3) NULL,cooldown_until DATETIME(3) NULL,updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),PRIMARY KEY(pet_id),CONSTRAINT fk_care_state_pet FOREIGN KEY(pet_id) REFERENCES pet(id) ON DELETE CASCADE) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
    jdbc.execute("CREATE TABLE IF NOT EXISTS pet_care_interaction (id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,pet_id BIGINT UNSIGNED NOT NULL,request_id VARCHAR(128) NOT NULL,action_type VARCHAR(32) NOT NULL,result_code VARCHAR(32) NOT NULL,reaction_code VARCHAR(32) NOT NULL,repeat_stage VARCHAR(32) NOT NULL,response_text VARCHAR(255) NOT NULL,need_before VARCHAR(32) NOT NULL,need_after VARCHAR(32) NOT NULL,emotion_after VARCHAR(32) NOT NULL,effective TINYINT(1) NOT NULL,cooldown_until DATETIME(3) NOT NULL,occurred_at DATETIME(3) NOT NULL,PRIMARY KEY(id),UNIQUE KEY uk_care_request(pet_id,request_id),CONSTRAINT fk_care_interaction_pet FOREIGN KEY(pet_id) REFERENCES pet(id) ON DELETE CASCADE) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
    if (!hasColumn("reaction_code")) {
      jdbc.execute("ALTER TABLE pet_care_interaction ADD COLUMN reaction_code VARCHAR(32) NOT NULL DEFAULT 'NEUTRAL' AFTER result_code");
    }
    if (!hasColumn("repeat_stage")) {
      jdbc.execute("ALTER TABLE pet_care_interaction ADD COLUMN repeat_stage VARCHAR(32) NOT NULL DEFAULT 'FRESH' AFTER reaction_code");
    }
  }

  private boolean hasColumn(String column) {
    Boolean exists = jdbc.queryForObject(
        "SELECT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='pet_care_interaction' AND column_name=?)",
        Boolean.class,
        column);
    return Boolean.TRUE.equals(exists);
  }
}
