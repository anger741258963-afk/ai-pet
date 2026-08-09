package com.virtualaipet.conversation;

import static com.virtualaipet.conversation.ConversationModels.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.virtualaipet.analytics.AnalyticsEventService;
import com.virtualaipet.analytics.AnalyticsEventType;
import com.virtualaipet.chat.ChatIntent;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Indexed, bounded memory retrieval. Chat history is never scanned as a memory store. */
@Service
public class RelevantMemoryRetriever {
    private static final int CANDIDATE_LIMIT = 48;
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final AnalyticsEventService analytics;

    public RelevantMemoryRetriever(JdbcTemplate jdbc, ObjectMapper json, AnalyticsEventService analytics) {
        this.jdbc = jdbc;
        this.json = json;
        this.analytics = analytics;
    }

    public List<RetrievedMemory> retrieve(long petId, String query, ChatIntent intent,
                                          LocalDateTime now, int requestedLimit) {
        // Compatibility callers of this overload are user-memory recall paths.
        // New conversation routing always supplies an explicit subject below.
        return retrieve(petId, query, intent, ConversationSubject.USER, now, requestedLimit);
    }

    /** Eligibility is applied before ranking so a user-life turn cannot be crowded out by pet history. */
    public List<RetrievedMemory> retrieve(long petId, String query, ChatIntent intent, ConversationSubject subject,
                                          LocalDateTime now, int requestedLimit) {
        int limit = Math.max(1, Math.min(requestedLimit, 5));
        Set<String> queryTerms = terms(query);
        List<Candidate> candidates = jdbc.query("""
            SELECT id,memory_type,subject,CAST(structured_content AS CHAR) content,
                   importance,is_important,created_at,updated_at,last_recalled_at,recall_count
            FROM pet_memory
            WHERE pet_id=? AND memory_status='ACTIVE' AND is_user_confirmed=1
              AND sensitivity_level<>'SENSITIVE'
              AND (valid_from IS NULL OR valid_from<=? OR memory_type='USER_UPCOMING_EVENT')
              AND (valid_until IS NULL OR valid_until>=?)
              AND (
                (?='USER' AND (memory_type LIKE 'USER_%' OR memory_type IN ('OPEN_TOPIC','INTERACTION_HABIT','RELATIONSHIP','RELATIONSHIP_MEMORY','PROMISE')))
                OR (?='PET' AND (memory_type LIKE 'PET_%' OR memory_type IN ('NPC_RELATION','UNRESOLVED_CLUE','RELATIONSHIP','RELATIONSHIP_MEMORY','PROMISE')))
                OR (?='SHARED' AND memory_type IN ('SHARED_IMPORTANT_EVENT','PET_EXPERIENCE','RELATIONSHIP','RELATIONSHIP_MEMORY','PROMISE'))
                OR (?='EVENT_NPC' AND memory_type IN ('PET_EXPERIENCE','SHARED_IMPORTANT_EVENT','NPC_RELATION','UNRESOLVED_CLUE'))
                OR (?='UNKNOWN' AND memory_type IN ('USER_FACT','USER_PREFERENCE','USER_CURRENT_STATE','RELATIONSHIP','RELATIONSHIP_MEMORY','PROMISE'))
              )
            ORDER BY is_important DESC,importance DESC,updated_at DESC
            LIMIT ?
            """, (rs, row) -> new Candidate(rs.getLong("id"), rs.getString("memory_type"),
            rs.getString("subject"), rs.getString("content"), rs.getInt("importance"),
            rs.getBoolean("is_important"), time(rs.getTimestamp("created_at")),
            time(rs.getTimestamp("updated_at")), time(rs.getTimestamp("last_recalled_at")),
            rs.getInt("recall_count")), petId, now, now, subject.name(), subject.name(), subject.name(), subject.name(),
            subject.name(), CANDIDATE_LIMIT);

        boolean explicitRecall = explicitRecall(query, intent);
        List<Scored> scored = new ArrayList<>();
        for (Candidate candidate : candidates) {
            if (!eligible(candidate, subject)) continue;
            String display = display(candidate);
            double relevance = relevance(queryTerms, candidate, display);
            if (!explicitRecall && relevance <= 0) continue;
            if (explicitRecall && relevance <= 0 && !queryTerms.isEmpty()) continue;
            double score = relevance * 8.0
                + candidate.importance() / 25.0
                + (candidate.important() ? 2.0 : 0.0)
                + intentBoost(intent, candidate.type())
                + recencyBoost(candidate.updatedAt(), now)
                - repetitionPenalty(candidate.lastRecalledAt(), candidate.recallCount(), now);
            scored.add(new Scored(candidate, display, score));
        }
        List<Scored> selected = scored.stream().sorted(Comparator.comparingDouble(Scored::score).reversed()
            .thenComparing(scoredMemory -> scoredMemory.candidate().id(), Comparator.reverseOrder()))
            .limit(limit).toList();

        List<RetrievedMemory> result = new ArrayList<>();
        for (int rank = 0; rank < selected.size(); rank++) {
            Scored value = selected.get(rank);
            Candidate candidate = value.candidate();
            result.add(new RetrievedMemory(candidate.id(), category(candidate.type(), candidate.subject(), candidate.content()),
                value.display(), sourceType(candidate), freshness(candidate, now), value.score(), candidate.updatedAt()));
            analytics.recordAfterCommit(new AnalyticsEventService.AnalyticsEventCommand(AnalyticsEventType.MEMORY_RETRIEVED,
                AnalyticsEventService.deterministicId(AnalyticsEventType.MEMORY_RETRIEVED,
                    petId + ":" + candidate.id() + ":" + now.withNano(0)), userId(petId), petId, null,
                null, null, candidate.id(), java.util.Map.of("memory_type", candidate.type(),
                    "source_type", sourceType(candidate), "rank", rank + 1)));
        }
        return List.copyOf(result);
    }

    /** Called only after a reply has committed and these memory ids were actually provided to it. */
    public void recordUsed(List<Long> memoryIds, LocalDateTime now) {
        if (memoryIds == null || memoryIds.isEmpty()) return;
        List<Long> ids = memoryIds.stream().filter(java.util.Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) return;
        jdbc.batchUpdate("UPDATE pet_memory SET last_recalled_at=?,recall_count=recall_count+1 WHERE id=?",
            ids, ids.size(), (statement, id) -> {
                statement.setTimestamp(1, Timestamp.valueOf(now));
                statement.setLong(2, id);
            });
    }

    private boolean eligible(Candidate candidate, ConversationSubject subject) {
        String type = candidate.type();
        return switch (subject) {
            case USER -> type.startsWith("USER_") || List.of("OPEN_TOPIC", "INTERACTION_HABIT", "RELATIONSHIP", "RELATIONSHIP_MEMORY", "PROMISE").contains(type);
            case PET -> type.startsWith("PET_") || List.of("NPC_RELATION", "UNRESOLVED_CLUE", "RELATIONSHIP", "RELATIONSHIP_MEMORY", "PROMISE").contains(type);
            case SHARED -> List.of("SHARED_IMPORTANT_EVENT", "PET_EXPERIENCE", "RELATIONSHIP", "RELATIONSHIP_MEMORY", "PROMISE").contains(type);
            case EVENT_NPC -> List.of("PET_EXPERIENCE", "SHARED_IMPORTANT_EVENT", "NPC_RELATION", "UNRESOLVED_CLUE").contains(type);
            case UNKNOWN -> List.of("USER_FACT", "USER_PREFERENCE", "USER_CURRENT_STATE", "RELATIONSHIP", "RELATIONSHIP_MEMORY", "PROMISE").contains(type);
        };
    }

    public double scoreForTest(String query, String type, String subject, String content, int importance,
                               boolean important, LocalDateTime updatedAt, LocalDateTime lastUsedAt,
                               int useCount, ChatIntent intent, LocalDateTime now) {
        Candidate candidate = new Candidate(1, type, subject, content, importance, important,
            updatedAt, updatedAt, lastUsedAt, useCount);
        return relevance(terms(query), candidate, display(candidate)) * 8.0 + importance / 25.0
            + (important ? 2 : 0) + intentBoost(intent, type) + recencyBoost(updatedAt, now)
            - repetitionPenalty(lastUsedAt, useCount, now);
    }

    private double relevance(Set<String> queryTerms, Candidate candidate, String display) {
        String haystack = (candidate.type() + " " + candidate.subject() + " " + candidate.content() + " " + display)
            .toLowerCase(Locale.ROOT);
        double value = 0;
        for (String term : queryTerms) if (haystack.contains(term)) value += term.length() >= 3 ? 1.3 : 1.0;
        if (contains(haystack, "面试") && containsAny(queryTerms, "面试", "重要", "之前")) value += 3;
        if (contains(haystack, "考试") && containsAny(queryTerms, "考试", "重要", "之前")) value += 3;
        if (contains(haystack, "答辩") && containsAny(queryTerms, "答辩", "重要", "之前")) value += 3;
        if (contains(haystack, "咖啡") && containsAny(queryTerms, "咖啡", "喜欢", "讨厌")) value += 3;
        if (contains(haystack, "香菜") && containsAny(queryTerms, "香菜", "喜欢", "讨厌")) value += 3;
        if (contains(candidate.subject(), "INTERACTION_BOUNDARY")) value += 0.8;
        return value;
    }

    private Set<String> terms(String value) {
        String normalized = value == null ? "" : value.toLowerCase(Locale.ROOT)
            .replaceAll("[\\p{P}\\p{S}\\s]+", "");
        Set<String> result = new LinkedHashSet<>();
        for (String known : List.of("面试", "考试", "答辩", "咖啡", "香菜", "下雨", "程序员", "广告项目",
            "周一", "周二", "周三", "周四", "周五", "周六", "周日", "重要", "喜欢", "讨厌", "不喜欢",
            "之前", "上次", "记得", "医院", "老板", "累", "焦虑")) if (normalized.contains(known)) result.add(known);
        for (int i = 0; i + 2 <= normalized.length() && i < 30; i++) result.add(normalized.substring(i, i + 2));
        return result;
    }

    private String display(Candidate value) {
        try {
            JsonNode node = json.readTree(value.content());
            for (String key : List.of("summary", "text", "sourceText", "value")) {
                String text = node.path(key).asText("").trim();
                if (!text.isBlank()) return text;
            }
        } catch (Exception ignored) { }
        return value.subject();
    }

    private MemoryCategory category(String type, String subject, String content) {
        if ("USER_PREFERENCE".equals(type)) {
            if (contains(subject, "BOUNDARY") || contains(content, "别问", "不要追问", "以后都不")) return MemoryCategory.USER_BOUNDARY;
            if (contains(content, "DISLIKE", "不喜欢", "讨厌", "不喝")) return MemoryCategory.NEGATIVE_PREFERENCE;
            return MemoryCategory.USER_PREFERENCE;
        }
        if ("USER_UPCOMING_EVENT".equals(type) || "OPEN_TOPIC".equals(type)) return MemoryCategory.USER_PLAN;
        if ("USER_CURRENT_STATE".equals(type)) return MemoryCategory.USER_EMOTION_CONTEXT;
        if ("PET_EXPERIENCE".equals(type)) return MemoryCategory.SHARED_EPISODE;
        if ("SHARED_IMPORTANT_EVENT".equals(type) || "RELATIONSHIP".equals(type)) return MemoryCategory.IMPORTANT_RELATIONSHIP_FACT;
        if (contains(type, "TOUCH") || contains(subject, "INTERACTION")) return MemoryCategory.INTERACTION_PREFERENCE;
        if (contains(subject, "GOAL")) return MemoryCategory.USER_GOAL;
        return MemoryCategory.USER_FACT;
    }

    private double intentBoost(ChatIntent intent, String type) {
        if (intent == ChatIntent.RECENT_EXPERIENCE || intent == ChatIntent.MEMORY_COMMAND) return 2.5;
        if (intent == ChatIntent.USER_EMOTIONAL_SUPPORT && "USER_CURRENT_STATE".equals(type)) return 2;
        if (intent == ChatIntent.CURRENT_EVENT && ("USER_UPCOMING_EVENT".equals(type) || "OPEN_TOPIC".equals(type))) return 1.5;
        return 0;
    }

    private double recencyBoost(LocalDateTime updated, LocalDateTime now) {
        if (updated == null) return 0;
        long days = Math.max(0, Duration.between(updated, now).toDays());
        return days <= 1 ? 2 : days <= 7 ? 1 : days <= 30 ? 0.4 : 0;
    }

    private double repetitionPenalty(LocalDateTime lastUsed, int useCount, LocalDateTime now) {
        if (lastUsed == null) return Math.min(1.5, useCount * 0.05);
        long minutes = Math.max(0, Duration.between(lastUsed, now).toMinutes());
        if (minutes < 10) return 6;
        if (minutes < 60) return 3;
        if (minutes < 24 * 60) return 1.5;
        return Math.min(1, useCount * 0.03);
    }

    private boolean explicitRecall(String query, ChatIntent intent) {
        return intent == ChatIntent.RECENT_EXPERIENCE || intent == ChatIntent.MEMORY_COMMAND
            || contains(query, "记得", "之前", "上次", "说过", "重要的事");
    }

    private String sourceType(Candidate value) {
        try {
            JsonNode node = json.readTree(value.content());
            if (node.hasNonNull("sourceMessageId") || node.hasNonNull("sourceText")) return "USER_MESSAGE";
        } catch (Exception ignored) { }
        return value.type().startsWith("PET_") ? "EVENT_RECORD" : "CONFIRMED_FACT";
    }

    private Freshness freshness(Candidate value, LocalDateTime now) {
        if (value.updatedAt() == null) return Freshness.HISTORICAL;
        long hours = Math.max(0, Duration.between(value.updatedAt(), now).toHours());
        if (hours < 1) return Freshness.REALTIME;
        if (hours < 72) return Freshness.RECENT;
        if (List.of("USER_FACT", "USER_PREFERENCE", "SHARED_IMPORTANT_EVENT").contains(value.type())) return Freshness.STABLE;
        return Freshness.HISTORICAL;
    }

    private Long userId(long petId) {
        return jdbc.query("SELECT user_id FROM pet WHERE id=?", (rs, row) -> rs.getLong(1), petId)
            .stream().findFirst().orElse(null);
    }
    private LocalDateTime time(Timestamp value) { return value == null ? null : value.toLocalDateTime(); }
    private boolean contains(String value, String... terms) { if (value == null) return false; for (String term : terms) if (value.contains(term)) return true; return false; }
    private boolean containsAny(Set<String> values, String... terms) { for (String term : terms) if (values.contains(term)) return true; return false; }
    private record Candidate(long id, String type, String subject, String content, int importance, boolean important,
                             LocalDateTime createdAt, LocalDateTime updatedAt, LocalDateTime lastRecalledAt, int recallCount) {}
    private record Scored(Candidate candidate, String display, double score) {}
}
