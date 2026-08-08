package com.virtualaipet.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@Order(1)
public class DiaryFavoriteSchemaInitializer implements ApplicationRunner {
    private final JdbcTemplate jdbc;

    public DiaryFavoriteSchemaInitializer(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS pet_diary_favorite (
              id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
              pet_id BIGINT UNSIGNED NOT NULL COMMENT '宠物ID',
              diary_id BIGINT UNSIGNED NOT NULL COMMENT '日记ID',
              created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '收藏时间',
              PRIMARY KEY (id),
              UNIQUE KEY uk_pet_diary_favorite (pet_id, diary_id),
              KEY idx_pet_diary_favorite_time (pet_id, created_at),
              CONSTRAINT fk_pet_diary_favorite_pet FOREIGN KEY (pet_id) REFERENCES pet (id)
                ON DELETE CASCADE ON UPDATE CASCADE,
              CONSTRAINT fk_pet_diary_favorite_diary FOREIGN KEY (diary_id) REFERENCES pet_diary (id)
                ON DELETE CASCADE ON UPDATE CASCADE
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='宠物日记收藏'
            """);
    }
}
