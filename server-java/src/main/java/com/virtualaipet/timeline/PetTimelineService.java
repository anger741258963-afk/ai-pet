package com.virtualaipet.timeline;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.virtualaipet.api.ApiException;
import com.virtualaipet.api.UiFactText;
import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** A read-only, server-owned merge of existing shared memories and durable growth facts. */
@Service
public class PetTimelineService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public PetTimelineService(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public TimelinePage list(String petNo, String requestedType, boolean favoritesOnly, int requestedLimit, String beforeCursor) {
        String type = normalizeType(requestedType);
        int limit = Math.max(1, Math.min(50, requestedLimit));
        Cursor cursor = cursor(beforeCursor);
        Pet pet = pet(petNo);
        List<Item> items = new ArrayList<>();
        if (!"GROWTH".equals(type)) items.addAll(sharedItems(pet, favoritesOnly));
        if (!favoritesOnly && !"SHARED_MEMORY".equals(type)) items.addAll(growthItems(pet));
        items.sort(Item.ORDER);
        List<Item> page = items.stream().filter(value -> cursor == null || value.after(cursor)).limit(limit + 1).toList();
        boolean hasMore = page.size() > limit;
        List<Item> visible = hasMore ? page.subList(0, limit) : page;
        String next = hasMore ? encode(visible.getLast()) : null;
        return new TimelinePage(visible, next);
    }

    private List<Item> sharedItems(Pet pet, boolean favoritesOnly) {
        String sql = """
            SELECT m.id,m.memory_type,m.title,m.content,m.occurred_at,
                   EXISTS(SELECT 1 FROM shared_memory_favorite f WHERE f.pet_id=m.pet_id AND f.memory_id=m.id) favorite
            FROM shared_memory m WHERE m.pet_id=? AND m.memory_type IN ('EVENT','COMPANION')
            """ + (favoritesOnly ? " AND EXISTS(SELECT 1 FROM shared_memory_favorite f WHERE f.pet_id=m.pet_id AND f.memory_id=m.id)" : "")
            + " ORDER BY m.occurred_at DESC,m.id DESC";
        return jdbc.query(sql, (rs, row) -> new Item("SHARED_MEMORY", rs.getString("memory_type"), rs.getLong("id"),
            time(rs.getTimestamp("occurred_at"), pet.zone()), safe(rs.getString("title"), "一段共同经历"), preview(rs.getString("content")),
            "EVENT".equals(rs.getString("memory_type")) ? "来自一次事件" : "来自日常陪伴", rs.getBoolean("favorite")), pet.id());
    }

    private List<Item> growthItems(Pet pet) {
        return jdbc.query("""
            SELECT id,memory_type,subject,CAST(structured_content AS CHAR) content,created_at
            FROM pet_memory
            WHERE pet_id=? AND memory_status='ACTIVE' AND is_user_confirmed=1
              AND (memory_type='INTERACTION_HABIT'
                   OR (memory_type='SHARED_IMPORTANT_EVENT' AND subject IN ('ADOPTION','PET_RENAMED')))
            ORDER BY created_at DESC,id DESC
            """, (rs, row) -> growth(rs, pet.zone()), pet.id());
    }

    private Item growth(ResultSet rs, ZoneId zone) throws SQLException {
        String type = rs.getString("memory_type");
        String subject = rs.getString("subject");
        String text = UiFactText.memoryText(type, subject, content(rs.getString("content")));
        String subType = "INTERACTION_HABIT".equals(type) ? "INTERACTION_HABIT" : "ADOPTION".equals(subject) ? "ADOPTION" : "NAMING";
        String source = switch (subType) {
            case "INTERACTION_HABIT" -> "互动习惯";
            case "ADOPTION" -> "开始相伴";
            default -> "一次命名";
        };
        String title = switch (subType) {
            case "INTERACTION_HABIT" -> "它形成了新的互动习惯";
            case "ADOPTION" -> "你们认识的第一天";
            default -> "它有了新的名字";
        };
        return new Item("GROWTH_MILESTONE", subType, rs.getLong("id"), time(rs.getTimestamp("created_at"), zone),
            title, safe(text, "一段重要的成长变化。"), source, false);
    }

    private Pet pet(String petNo) {
        return jdbc.query("""
            SELECT p.id,u.timezone FROM pet p JOIN `user` u ON u.id=p.user_id
            WHERE p.pet_no=? AND p.status=1
            """, (rs, row) -> new Pet(rs.getLong("id"), zone(rs.getString("timezone"))), petNo).stream().findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "宠物不存在"));
    }

    private String normalizeType(String value) {
        String type = value == null || value.isBlank() ? "ALL" : value.trim().toUpperCase(Locale.ROOT);
        if (List.of("ALL", "SHARED_MEMORY", "GROWTH").contains(type)) return type;
        throw new ApiException(HttpStatus.BAD_REQUEST, "时间线筛选无效");
    }

    private OffsetDateTime time(Timestamp timestamp, ZoneId zone) {
        return timestamp.toLocalDateTime().atZone(zone).toOffsetDateTime();
    }

    private Map<String, Object> content(String raw) {
        try { return json.readValue(raw == null ? "{}" : raw, new TypeReference<Map<String, Object>>() {}); }
        catch (Exception ignored) { return Map.of(); }
    }

    private String safe(String value, String fallback) { return value == null || value.isBlank() ? fallback : value.trim(); }
    private String preview(String value) { String text = safe(value, "一段共同经历。").replaceAll("\\s+", " "); return text.length() <= 96 ? text : text.substring(0, 96) + "…"; }

    private Cursor cursor(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            String[] values = new String(Base64.getUrlDecoder().decode(raw), StandardCharsets.UTF_8).split("\\|", -1);
            return new Cursor(LocalDateTime.parse(values[0]), values[1], Long.parseLong(values[2]));
        } catch (Exception error) { throw new ApiException(HttpStatus.BAD_REQUEST, "时间线分页游标无效"); }
    }

    private String encode(Item item) {
        String value = item.occurredAt().toLocalDateTime() + "|" + item.timelineType() + "|" + item.targetId();
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    public record TimelinePage(List<Item> items, String nextCursor) {}
    public record Item(String timelineType, String subType, long targetId, OffsetDateTime occurredAt,
                       String title, String summary, String sourceLabel, boolean favorite) {
        private static final Comparator<Item> ORDER = (left, right) -> {
            int byTime = right.occurredAt().compareTo(left.occurredAt());
            if (byTime != 0) return byTime;
            int byType = right.timelineType().compareTo(left.timelineType());
            if (byType != 0) return byType;
            return Long.compare(right.targetId(), left.targetId());
        };
        boolean after(Cursor cursor) {
            int byTime = occurredAt.toLocalDateTime().compareTo(cursor.occurredAt());
            if (byTime != 0) return byTime < 0;
            int byType = timelineType.compareTo(cursor.timelineType());
            if (byType != 0) return byType < 0;
            return targetId < cursor.targetId();
        }
    }
    private record Cursor(LocalDateTime occurredAt, String timelineType, long targetId) {}
    private record Pet(long id, ZoneId zone) {}
    private ZoneId zone(String value) { try { return ZoneId.of(value == null || value.isBlank() ? "Asia/Shanghai" : value); } catch (Exception ignored) { return ZoneId.of("Asia/Shanghai"); } }
}
