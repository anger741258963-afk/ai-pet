package com.virtualaipet.profile;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.virtualaipet.api.ApiException;
import com.virtualaipet.api.UiFactText;
import com.virtualaipet.time.AppClock;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** One facts-only read model shared by profile and growth screens. */
@Service
public class ProfileOverviewService {
    private static final List<String> BLOCKED_TITLES = List.of("一段已经完成的共同经历", "某个事件", "一段回忆", "成长记录", "已完成事件", "未知事件");
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final AppClock clock;

    public ProfileOverviewService(JdbcTemplate jdbc, ObjectMapper json, AppClock clock) {
        this.jdbc = jdbc;
        this.json = json;
        this.clock = clock;
    }

    public Overview overview(String petNo) {
        Pet pet = jdbc.query("""
            SELECT p.id,p.pet_no,p.name,p.growth_stage,p.birth_time,CAST(s.personality_json AS CHAR) personality,u.timezone
            FROM pet p JOIN pet_state s ON s.pet_id=p.id JOIN `user` u ON u.id=p.user_id
            WHERE p.pet_no=? AND p.status=1
            """, this::mapPet, petNo).stream().findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "宠物不存在"));
        LocalDate today = clock.today(pet.zone());
        int companionDays = Math.max(1, (int) (today.toEpochDay() - pet.birthDate().toEpochDay() + 1));
        Personality personality = personality(pet.personalityJson());
        Relationship relationship = relationship(pet.growthStage());
        Integer memories = jdbc.queryForObject("SELECT COUNT(*) FROM shared_memory WHERE pet_id=?", Integer.class, pet.id());
        Integer experiences = jdbc.queryForObject("SELECT COUNT(*) FROM pet_event_record WHERE pet_id=? AND status='COMPLETED'", Integer.class, pet.id());
        List<Milestone> milestones = jdbc.query("""
            SELECT id,title,occurred_at,source_type,source_id,memory_type,subject,content FROM (
              SELECT id,title,occurred_at,source_type,source_id,NULL AS memory_type,NULL AS subject,NULL AS content FROM shared_memory
              WHERE pet_id=? AND memory_type='EVENT'
              UNION ALL
              SELECT id,NULL AS title,created_at AS occurred_at,
                     'RELATIONSHIP_MEMORY' AS source_type,id AS source_id,
                     memory_type,subject,CAST(structured_content AS CHAR) AS content
              FROM pet_memory
              WHERE pet_id=? AND memory_type IN ('INTERACTION_HABIT','PET_PREFERENCE')
                AND memory_status='ACTIVE' AND is_user_confirmed=1
            ) milestones
            ORDER BY occurred_at DESC,id DESC LIMIT 12
            """, (rs, n) -> milestone(rs, pet.zone()), pet.id(), pet.id()).stream()
            .filter(value -> value.title() != null && !value.title().isBlank() && !BLOCKED_TITLES.contains(value.title()))
            .toList();
        return new Overview(new PetInfo(pet.petNo(), pet.name(), personality.code(), personality.name(), personality.description(),
                companionDays, relationship.code(), relationship.name(), relationship.description()),
            new Growth(Math.max(0, memories == null ? 0 : memories), Math.max(0, experiences == null ? 0 : experiences)), milestones);
    }

    private Pet mapPet(ResultSet rs, int row) throws SQLException {
        Timestamp birth = rs.getTimestamp("birth_time");
        return new Pet(rs.getLong("id"), rs.getString("pet_no"), rs.getString("name"), rs.getString("growth_stage"),
            birth.toLocalDateTime().toLocalDate(), rs.getString("personality"), zone(rs.getString("timezone")));
    }

    private Milestone milestone(ResultSet rs, ZoneId zone) throws SQLException {
        Timestamp occurred = rs.getTimestamp("occurred_at");
        String sourceType = rs.getString("source_type");
        Long eventRecordId = "STORY_EVENT".equals(sourceType)
            ? rs.getObject("source_id", Long.class) : null;
        String title = rs.getString("title");
        if (title == null || title.isBlank()) {
            title = UiFactText.memoryText(rs.getString("memory_type"), rs.getString("subject"), content(rs.getString("content")));
        } else {
            title = UiFactText.visibleText(title, "一段重要的共同经历。");
        }
        return new Milestone("MEM_" + rs.getLong("id"), title, occurred.toLocalDateTime().atZone(zone).toOffsetDateTime(),
            // A relationship fact is rendered in the growth timeline but is
            // not a shared-memory resource. Returning its pet_memory id here
            // made Flutter open /memories/:id and inevitably reach a 404.
            "RELATIONSHIP_MEMORY".equals(sourceType) ? null : rs.getLong("id"), eventRecordId);
    }

    private java.util.Map<String, Object> content(String raw) {
        try {
            return json.convertValue(json.readTree(raw == null ? "{}" : raw), new com.fasterxml.jackson.core.type.TypeReference<java.util.LinkedHashMap<String, Object>>() {});
        } catch (Exception ignored) {
            return java.util.Map.of();
        }
    }

    private Personality personality(String raw) {
        try {
            JsonNode value = json.readTree(raw == null ? "{}" : raw);
            int attachment = value.path("ATTACHMENT").asInt(50);
            int curiosity = value.path("CURIOSITY").asInt(50);
            if (attachment >= 70) return new Personality("CLINGY", "黏人", "它更愿意靠近你，也会直接表达想念。");
            if (attachment <= 40 && curiosity >= 60) return new Personality("INDEPENDENT", "独立", "它有自己的节奏，也会把重要的事告诉你。");
        } catch (Exception ignored) { }
        return new Personality("GENTLE", "温柔", "它更习惯温和地回应，也愿意认真听你说话。");
    }

    private Relationship relationship(String growthStage) {
        return switch (growthStage == null ? "" : growthStage.trim().toUpperCase()) {
            case "MATURE" -> new Relationship("TRUSTED_COMPANION", "彼此信任", "你们已经有了稳定、彼此信任的陪伴。");
            case "ADULT", "YOUTH" -> new Relationship("FAMILIAR_COMPANION", "慢慢熟悉", "它越来越了解你，也愿意分享自己的生活。");
            case "CHILD" -> new Relationship("GETTING_FAMILIAR", "开始熟悉", "它正在记住你的习惯，也慢慢形成自己的生活节奏。");
            default -> new Relationship("NEW_COMPANION", "刚刚认识", "你们的共同生活才刚刚开始。");
        };
    }

    private ZoneId zone(String value) { try { return ZoneId.of(value == null || value.isBlank() ? "Asia/Shanghai" : value); } catch (Exception ignored) { return ZoneId.of("Asia/Shanghai"); } }

    public record Overview(PetInfo pet, Growth growth, List<Milestone> milestones) {}
    public record PetInfo(String petNo, String name, String personalityCode, String personalityDisplayName,
                          String personalityDescription, int companionDays, String relationshipStageCode,
                          String relationshipStageDisplayName, String relationshipStageDescription) {}
    public record Growth(int sharedMemoryCount, int completedExperienceCount) {}
    public record Milestone(String milestoneId, String title, OffsetDateTime occurredAt, Long relatedMemoryId, Long relatedEventRecordId) {}
    private record Pet(long id, String petNo, String name, String growthStage, LocalDate birthDate, String personalityJson, ZoneId zone) {}
    private record Personality(String code, String name, String description) {}
    private record Relationship(String code, String name, String description) {}
}
