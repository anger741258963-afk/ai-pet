package com.virtualaipet.outing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Answers D01 follow-ups from completed structured facts only. */
@Service
public class WorldFactReplyService {
    private static final String D01_EVENT_ID = "D01_FOREST_BLUE_LIGHT";

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public WorldFactReplyService(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public Optional<FactReply> reply(long petId, String userMessage) {
        WorldFactContext context = latestD01Facts(petId);
        if (context == null) return Optional.empty();
        String message = userMessage == null ? "" : userMessage;
        if (contains(message, "狐狸", "fox")) return Optional.of(new FactReply(context.eventRecordId(), denyFox(context)));
        if (contains(message, "遇见", "见到")) {
            return Optional.of(new FactReply(context.eventRecordId(), "没有，我今天没有遇见其他人或动物。"));
        }
        if (contains(message, "受伤", "受了伤", "受伤了", "重伤", "生病")) {
            return Optional.of(new FactReply(context.eventRecordId(), "没有，我今天没有受伤。我已经安全回到小屋了。"));
        }
        if (contains(message, "去哪", "哪里", "在哪", "去过", "去了")) {
            return Optional.of(new FactReply(context.eventRecordId(), "我去了" + locationText(context) + "。"));
        }
        if (contains(message, "发现", "看到", "看见", "遇到什么")) {
            return Optional.of(new FactReply(context.eventRecordId(), discoveryText(context)));
        }
        if (contains(message, "为什么", "没继续", "没往里", "没有继续")) {
            return Optional.of(new FactReply(context.eventRecordId(), reasonText(context)));
        }
        if (contains(message, "听我的", "听我", "建议", "提醒")) {
            return Optional.of(new FactReply(context.eventRecordId(), adviceText(context)));
        }
        if (contains(message, "拿到", "物品", "羽毛", "带回")) {
            return Optional.of(new FactReply(context.eventRecordId(), itemText(context)));
        }
        if (contains(message, "今天", "经历", "外出", "回来")) {
            return Optional.of(new FactReply(context.eventRecordId(), summaryText(context)));
        }
        return Optional.empty();
    }

    public WorldFactContext latestD01Facts(long petId) {
        return jdbc.query("""
            SELECT r.id, r.pet_decision, CAST(r.structured_result_json AS CHAR) result_json,
                   EXISTS(SELECT 1 FROM pet_memory m WHERE m.pet_id = r.pet_id
                          AND m.related_event_record_id = r.id AND m.memory_type = 'PET_ADVICE') has_advice
            FROM pet_event_record r
            WHERE r.pet_id = ? AND r.event_id = ? AND r.status = 'COMPLETED'
              AND r.structured_result_json IS NOT NULL
            ORDER BY r.completed_at DESC, r.id DESC LIMIT 1
            """, (rs, rowNum) -> parse(rs.getLong("id"), rs.getString("pet_decision"), rs.getString("result_json"),
            rs.getBoolean("has_advice")), petId, D01_EVENT_ID).stream().findFirst().orElse(null);
    }

    private WorldFactContext parse(long eventRecordId, String decision, String resultJson, boolean hadAdvice) {
        try {
            JsonNode root = json.readTree(resultJson);
            Set<String> facts = new LinkedHashSet<>();
            for (JsonNode fact : root.path("facts")) facts.add(fact.path("factCode").asText());
            Set<String> items = new LinkedHashSet<>();
            for (JsonNode item : root.path("itemsGranted")) items.add(item.path("itemId").asText());
            Set<String> clues = new LinkedHashSet<>();
            for (JsonNode clue : root.path("unresolvedClues")) clues.add(clue.asText());
            return new WorldFactContext(eventRecordId, root.path("decision").asText(decision),
                Set.of(root.path("location").asText()), Set.of(), items, facts, clues, hadAdvice);
        } catch (Exception ignored) {
            return null;
        }
    }

    private String denyFox(WorldFactContext context) {
        return context.completedFacts().contains("FOUND_SMALL_FOOTPRINTS")
            ? "没有，我今天没有见到狐狸。我只看见了小脚印和那道淡蓝光。"
            : "没有，我今天没有见到狐狸。我只发现了一根蓝色羽毛，还听见了像翅膀一样的声音。";
    }

    private String locationText(WorldFactContext context) {
        return context.knownLocations().contains("MIST_FOREST_EDGE") ? "薄雾树林的边缘" : "薄雾树林的内侧小路";
    }

    private String discoveryText(WorldFactContext context) {
        return context.completedFacts().contains("FOUND_SMALL_FOOTPRINTS")
            ? "我看见了一些很小的脚印，还有一道很淡的蓝光。"
            : "我发现了一根蓝色羽毛，还听见了像翅膀一样的声音。";
    }

    private String reasonText(WorldFactContext context) {
        if (!context.completedFacts().contains("FOUND_SMALL_FOOTPRINTS")) {
            return "我往里面走了一段，但也一直留意着回家的方向。";
        }
        return context.hadAdvice()
            ? "你提醒我别走太远，所以我只在树林边缘观察了一会儿。"
            : "我想先把树林边缘看清楚，再决定以后要不要往里面走。";
    }

    private String adviceText(WorldFactContext context) {
        return context.hadAdvice() && context.completedFacts().contains("FOUND_SMALL_FOOTPRINTS")
            ? "有，我记得你的提醒，所以没有继续往树林里面走。"
            : "我记得你说的话，也把它带进了这次外出。";
    }

    private String itemText(WorldFactContext context) {
        return context.ownedItems().contains("BLUE_FEATHER")
            ? "我带回了一根蓝色羽毛，现在好好收着。"
            : "没有，这次我没有拿到羽毛。";
    }

    private String summaryText(WorldFactContext context) {
        return "我去了" + locationText(context) + "。" + discoveryText(context) + "我已经安全回到小屋了。";
    }

    private boolean contains(String text, String... terms) {
        String lower = text.toLowerCase();
        for (String term : terms) if (lower.contains(term.toLowerCase())) return true;
        return false;
    }

    public record FactReply(long eventRecordId, String content) {}
    public record WorldFactContext(long eventRecordId, String decision, Set<String> knownLocations,
                                   Set<String> knownNpcs, Set<String> ownedItems, Set<String> completedFacts,
                                   Set<String> unresolvedClues, boolean hadAdvice) {}
}
