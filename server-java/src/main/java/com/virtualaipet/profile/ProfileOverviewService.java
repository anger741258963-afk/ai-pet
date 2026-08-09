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
import java.util.Objects;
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
            SELECT p.id,p.pet_no,p.name,p.birth_time,CAST(s.personality_json AS CHAR) personality,u.timezone,
                   COALESCE(r.bond,0) bond,COALESCE(r.trust,0) trust,COALESCE(r.familiarity,0) familiarity
            FROM pet p JOIN pet_state s ON s.pet_id=p.id JOIN `user` u ON u.id=p.user_id
            LEFT JOIN pet_relationship_state r ON r.pet_id=p.id
            WHERE p.pet_no=? AND p.status=1
            """, this::mapPet, petNo).stream().findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "宠物不存在"));
        LocalDate today = clock.today(pet.zone());
        int companionDays = Math.max(1, (int) (today.toEpochDay() - pet.birthDate().toEpochDay() + 1));
        Personality personality = personality(pet.personalityJson());
        Relationship relationship = relationship(pet.bond(), pet.trust(), pet.familiarity());
        Integer memories = jdbc.queryForObject("SELECT COUNT(*) FROM shared_memory WHERE pet_id=?", Integer.class, pet.id());
        Integer experiences = jdbc.queryForObject("SELECT COUNT(*) FROM pet_event_record WHERE pet_id=? AND status='COMPLETED'", Integer.class, pet.id());
        LocalDateTime now = clock.now(pet.zone());
        Integer confirmedMemories = jdbc.queryForObject("""
            SELECT COUNT(*) FROM pet_memory
            WHERE pet_id=? AND memory_status='ACTIVE' AND is_user_confirmed=1
              AND (valid_until IS NULL OR valid_until>=?)
            """, Integer.class, pet.id(), now);
        SharedMemoryPreview latestSharedMemory = jdbc.query("""
            SELECT id,title,content,memory_type,CAST(snapshot_json AS CHAR) snapshot,occurred_at FROM shared_memory
            WHERE pet_id=? ORDER BY occurred_at DESC,id DESC LIMIT 1
            """, (rs, n) -> sharedMemoryPreview(rs, pet.name(), pet.zone()), pet.id()).stream().findFirst().orElse(null);
        RelationshipMemoryPreview latestRelationshipMemory = jdbc.query("""
            SELECT memory_type,subject,CAST(structured_content AS CHAR) content
            FROM pet_memory
            WHERE pet_id=? AND memory_status='ACTIVE' AND is_user_confirmed=1
              AND sensitivity_level <> 'SENSITIVE' AND (valid_until IS NULL OR valid_until>=?)
            ORDER BY is_important DESC,importance DESC,updated_at DESC,id DESC LIMIT 10
            """, (rs, n) -> relationshipMemoryPreview(rs), pet.id(), now).stream()
            .filter(Objects::nonNull).findFirst().orElse(null);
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
            new Growth(Math.max(0, memories == null ? 0 : memories),
                Math.max(0, confirmedMemories == null ? 0 : confirmedMemories),
                Math.max(0, experiences == null ? 0 : experiences)),
            latestSharedMemory, latestRelationshipMemory, milestones);
    }

    private SharedMemoryPreview sharedMemoryPreview(ResultSet rs, String petName, ZoneId zone) throws SQLException {
        Timestamp occurred = rs.getTimestamp("occurred_at");
        String content = UiFactText.visibleText(rs.getString("content"), "");
        return new SharedMemoryPreview(rs.getLong("id"),
            UiFactText.visibleText(rs.getString("title"), "共同回忆"),
            preview(content, 120),
            displaySummary(rs.getString("memory_type"), rs.getString("snapshot"), content, petName),
            occurred.toLocalDateTime().atZone(zone).toOffsetDateTime());
    }

    private String displaySummary(String memoryType, String rawSnapshot, String content, String petName) {
        if (!"EVENT".equalsIgnoreCase(memoryType)) return preview(content, 72);
        try {
            JsonNode snapshot = json.readTree(rawSnapshot == null ? "{}" : rawSnapshot);
            String explicit = UiFactText.visibleText(snapshot.path("displaySummary").asText(null), null);
            if (explicit != null && !explicit.isBlank()) return preview(explicit, 72);
            String rawDecision = snapshot.path("petDecision").asText(null);
            String decision = UiFactText.decision(rawDecision);
            if (decision == null) decision = UiFactText.visibleText(rawDecision, null);
            if (decision != null && !decision.isBlank()) {
                return preview("你和" + petName + "一起" + sentenceBody(decision) + "。", 72);
            }
            String outcome = UiFactText.visibleText(snapshot.path("resultFacts").asText(null), null);
            if (outcome != null && !outcome.isBlank()) {
                String subject = outcome.startsWith("我") || outcome.startsWith("它") ? petName + outcome.substring(1) : outcome;
                return preview(subject, 72);
            }
        } catch (Exception ignored) { }
        return "你和" + petName + "一起经历的这件事，已经被好好记下。";
    }

    private String sentenceBody(String value) {
        return value.trim().replaceFirst("[。！？!?]+$", "");
    }

    private RelationshipMemoryPreview relationshipMemoryPreview(ResultSet rs) throws SQLException {
        String type = rs.getString("memory_type");
        String text = UiFactText.memoryTextOrNull(type, rs.getString("subject"), content(rs.getString("content")))
            .orElse(null);
        if (text == null || text.isBlank()) return null;
        return new RelationshipMemoryPreview(memoryGroup(type), preview(text, 120));
    }

    private String memoryGroup(String type) {
        return switch (type == null ? "" : type) {
            case "USER_FACT", "USER_PREFERENCE", "USER_UPCOMING_EVENT", "OPEN_TOPIC" -> "关于你";
            case "INTERACTION_HABIT", "PET_PREFERENCE" -> "它形成的习惯";
            default -> "关于我们";
        };
    }

    private String preview(String value, int limit) {
        String normalized = value == null ? "" : value.replaceAll("\\s+", " ").trim();
        return normalized.length() <= limit ? normalized : normalized.substring(0, limit) + "…";
    }

    private Pet mapPet(ResultSet rs, int row) throws SQLException {
        Timestamp birth = rs.getTimestamp("birth_time");
        return new Pet(rs.getLong("id"), rs.getString("pet_no"), rs.getString("name"),
            birth.toLocalDateTime().toLocalDate(), rs.getString("personality"), zone(rs.getString("timezone")),
            rs.getInt("bond"), rs.getInt("trust"), rs.getInt("familiarity"));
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

    private Relationship relationship(int bond, int trust, int familiarity) {
        int value = bond + trust + familiarity;
        if (value >= 72) return new Relationship("TRUSTED_COMPANION", "开始信任彼此", "你们已经开始建立稳定的信任。");
        if (value >= 24) return new Relationship("FAMILIAR_COMPANION", "正在慢慢熟悉彼此", "你们正在了解彼此的习惯和节奏。");
        return new Relationship("NEW_COMPANION", "还在慢慢认识彼此", "你们正在一点点认识彼此。");
    }

    private ZoneId zone(String value) { try { return ZoneId.of(value == null || value.isBlank() ? "Asia/Shanghai" : value); } catch (Exception ignored) { return ZoneId.of("Asia/Shanghai"); } }

    public record Overview(PetInfo pet, Growth growth, SharedMemoryPreview latestSharedMemory,
                           RelationshipMemoryPreview latestRelationshipMemory, List<Milestone> milestones) {}
    public record PetInfo(String petNo, String name, String personalityCode, String personalityDisplayName,
                          String personalityDescription, int companionDays, String relationshipStageCode,
                          String relationshipStageDisplayName, String relationshipStageDescription) {}
    public record Growth(int sharedMemoryCount, int confirmedMemoryCount, int completedExperienceCount) {}
    public record SharedMemoryPreview(long memoryId, String title, String summary, String displaySummary, OffsetDateTime occurredAt) {}
    public record RelationshipMemoryPreview(String group, String content) {}
    public record Milestone(String milestoneId, String title, OffsetDateTime occurredAt, Long relatedMemoryId, Long relatedEventRecordId) {}
    private record Pet(long id, String petNo, String name, LocalDate birthDate, String personalityJson, ZoneId zone,
                       int bond, int trust, int familiarity) {}
    private record Personality(String code, String name, String description) {}
    private record Relationship(String code, String name, String description) {}
}
