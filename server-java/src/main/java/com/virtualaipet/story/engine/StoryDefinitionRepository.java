package com.virtualaipet.story.engine;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Repository deliberately exposes no generic SQL execution to story configuration. */
@Repository
public class StoryDefinitionRepository {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public StoryDefinitionRepository(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public Optional<StoryDefinition> latestPublished(String code) {
        return jdbc.query("""
            SELECT * FROM story_definition WHERE story_code=? AND status='PUBLISHED'
            ORDER BY version DESC LIMIT 1
            """, this::map, code).stream().findFirst();
    }

    public Optional<StoryDefinition> published(String code, int version) {
        return jdbc.query("SELECT * FROM story_definition WHERE story_code=? AND version=? AND status='PUBLISHED'",
            this::map, code, version).stream().findFirst();
    }

    public Optional<StoryDefinition> any(String code, int version) {
        return jdbc.query("SELECT * FROM story_definition WHERE story_code=? AND version=?", this::map, code, version)
            .stream().findFirst();
    }

    public List<StoryDefinition> publishedDefinitions() {
        return jdbc.query("SELECT * FROM story_definition WHERE status='PUBLISHED' ORDER BY story_code, version", this::map);
    }

    public void insert(StoryDefinition definition) {
        jdbc.update("""
            INSERT INTO story_definition (story_code,version,story_name,status,handler_key,trigger_config,phase_config,
              advice_config,decision_config,result_config,message_config,diary_config,fact_qa_config,display_config,
              content_checksum,published_at)
            VALUES (?,?,?,?,?,CAST(? AS JSON),CAST(? AS JSON),CAST(? AS JSON),CAST(? AS JSON),CAST(? AS JSON),
              CAST(? AS JSON),CAST(? AS JSON),CAST(? AS JSON),CAST(? AS JSON),?,?)
            """, definition.storyCode(), definition.version(), definition.storyName(), definition.status().name(),
            definition.handlerKey(), text(definition.triggerConfig()), text(definition.phaseConfig()), text(definition.adviceConfig()),
            text(definition.decisionConfig()), text(definition.resultConfig()), text(definition.messageConfig()),
            text(definition.diaryConfig()), text(definition.factQaConfig()), text(definition.displayConfig()),
            definition.checksum(), definition.publishedAt());
    }

    private StoryDefinition map(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
        Timestamp published = rs.getTimestamp("published_at");
        return new StoryDefinition(rs.getLong("id"), rs.getString("story_code"), rs.getInt("version"),
            rs.getString("story_name"), StoryDefinitionStatus.valueOf(rs.getString("status")), rs.getString("handler_key"),
            node(rs.getString("trigger_config")), node(rs.getString("phase_config")), node(rs.getString("advice_config")),
            node(rs.getString("decision_config")), node(rs.getString("result_config")), node(rs.getString("message_config")),
            node(rs.getString("diary_config")), node(rs.getString("fact_qa_config")), node(rs.getString("display_config")),
            rs.getString("content_checksum"), published == null ? null : published.toLocalDateTime());
    }

    private JsonNode node(String value) {
        try { return json.readTree(value == null ? "{}" : value); }
        catch (Exception exception) { throw new IllegalStateException("Invalid JSON stored in story_definition", exception); }
    }
    private String text(JsonNode value) { return value == null ? "{}" : value.toString(); }
}
