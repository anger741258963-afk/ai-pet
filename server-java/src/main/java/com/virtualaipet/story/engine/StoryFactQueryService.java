package com.virtualaipet.story.engine;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Provider-free fact replies derived only from a version-bound event's stored JSON. */
@Service
public class StoryFactQueryService {
    private StoryFactQueryService() { }

    static Optional<GenericStoryEngine.FactReply> reply(JdbcTemplate jdbc, ObjectMapper json, long petId, String raw) {
        String text = raw == null ? "" : raw;
        StoryRow d04 = row(jdbc, json, petId, GenericStoryEngine.D04);
        if (d04 != null && d04.generic() && d04Question(text)) return Optional.of(d04(d04, text));
        StoryRow d03 = row(jdbc, json, petId, GenericStoryEngine.D03);
        if (d03 != null && d03.generic() && d03Question(text)) return Optional.of(d03(d03, text));
        StoryRow d02 = row(jdbc, json, petId, GenericStoryEngine.D02);
        if (d02 != null && d02.generic() && d02Question(text)) return Optional.of(d02(d02, text));
        StoryRow d01 = row(jdbc, json, petId, GenericStoryEngine.D01);
        if (d01 != null && d01.generic() && d01Question(text)) return Optional.of(d01(jdbc, d01, text));
        return Optional.empty();
    }

    private static GenericStoryEngine.FactReply d04(StoryRow event, String text) {
        if (!"COMPLETED".equals(event.phase())) return fact(event, "我还在调查这段线索，等回家后只把确认到的事实告诉你。", "D04_FACT");
        JsonNode root = event.result();
        boolean physical = root.path("physicalFiberConfirmed").asBoolean(false);
        boolean reflective = root.path("reflectiveUnderLight").asBoolean(false);
        boolean footprints = root.path("smallFootprintsObserved").asBoolean(false);
        String nesting = root.path("possibleNestingMaterial").asText("UNKNOWN");
        if (contains(text, "实体", "是什么")) return fact(event, physical ? "我确认那是能看到的细纤维材料；它的来源仍然未知。" : "我没有近距离确认它是不是实体材料，只能说当时看起来像细线。", "D04_FACT");
        if (contains(text, "发蓝", "蓝光", "D01")) return fact(event, reflective ? "它会在特定光线和角度下反射淡蓝色，但这只能解释一部分视觉现象，D01 的蓝光来源还没有解释清楚。" : "我没有确认它会发光，D01 的蓝光来源仍然未知。", "D04_FACT");
        if (text.contains("尽头")) return fact(event, "我没有找到线索的尽头，也没有把未知的方向当成答案。", "D04_FACT");
        if (contains(text, "碰", "移动")) return fact(event, "我没有触碰或移动那些细线，只记录了当时能确认的位置和现象。", "D04_FACT");
        if (text.contains("脚印")) return fact(event, footprints ? "附近能看到零散的小脚印，但不能据此确认是谁留下的。" : "这次我没有确认到可以作为证据的小脚印。", "D04_FACT");
        if (contains(text, "鸟巢", "筑巢")) return fact(event, "TRUE".equals(nesting) ? "附近有类似旧筑巢材料的东西，但不能确认是谁的巢。" : "我没有确认那里是鸟巢。", "D04_FACT");
        if (contains(text, "小翎", "魔法")) return fact(event, "没有证据说明细线来自小翎，也没有证据说明这是魔法。", "D04_FACT");
        if (text.contains("还在那里")) return fact(event, "我离开时没有移动现场；现在是否仍在原处，我不能保证。", "D04_FACT");
        if (contains(text, "以后", "继续调查")) return fact(event, "我会保留这份好奇，但不会替未来的事情作承诺。", "D04_FACT");
        return fact(event, "这次的结果是" + root.path("finalResult").asText() + "，能确认的证据和仍未知的来源都已经记下来了。", "D04_FACT");
    }

    private static GenericStoryEngine.FactReply d03(StoryRow event, String text) {
        if (!"COMPLETED".equals(event.phase())) return fact(event, "小翎还在考虑自己的选择，我想等事情真正发生后再告诉你。", "D03_FACT");
        JsonNode root = event.result();
        String result = root.path("finalResult").asText();
        String advice = root.path("userAdvice").asText();
        if (contains(text, "为什么总看树林", "为什么想走", "为什么没有留下")) return fact(event, "我只观察到小翎常望向树林，并不知道它心里唯一的原因。我们没有替它决定去留，而是尊重了它当时的节奏。", "D03_FACT");
        if (contains(text, "完全好", "能飞", "还在恢复")) return fact(event, "我不能说它已经完全康复，也不能确认它现在能飞多远。它还在按自己的节奏恢复，没有医学诊断。", "D03_FACT");
        if (contains(text, "蓝光", "细线", "淡蓝色", "那根线")) return fact(event, "我在树林边缘注意到一段淡蓝色细线，颜色和之前的光有些接近，但来源仍然未知，没有证据证明来自小翎，更不能说明它会魔法或制造了蓝光。", "D03_FACT");
        if (text.contains("不喜欢")) return fact(event, "不是的。回树林是小翎自己的选择，不代表它拒绝我们，关系仍然在那里。", "D03_FACT");
        if (contains(text, "回来", "以后")) return fact(event, "我现在不能保证它以后一定会不会回来；我只知道我们仍然记得彼此。", "D03_FACT");
        if (contains(text, "陪它", "送它")) return fact(event, "ACCOMPANY_TO_FOREST".equals(advice) ? "我陪小翎走到树林边缘。" : "我没有替它强行决定去留，只按当时确认的建议陪着它。", "D03_FACT");
        if (text.contains("让它留下")) return fact(event, "STAY_NEAR_LAKE_HOUSE".equals(result) ? "小翎选择留在湖边小屋附近，但不是住在屋里面。" : "我没有强迫它留下，最后尊重了它自己的节奏。", "D03_FACT");
        if ("STAY_NEAR_LAKE_HOUSE".equals(result)) return fact(event, "小翎现在留在湖边小屋附近，不是住在屋里面。", "D03_FACT");
        if ("RETURN_TO_FOREST".equals(result)) return fact(event, "小翎现在在树林边缘。我们尊重它回到熟悉地方的选择。", "D03_FACT");
        return fact(event, "小翎还在按自己的节奏恢复，目前的位置是" + root.path("xiaolingLocation").asText("未知地点") + "。", "D03_FACT");
    }

    private static GenericStoryEngine.FactReply d02(StoryRow event, String text) {
        if ("DISCOVERY_OUTING".equals(event.phase())) return fact(event, "我还在找，现在还不能确定。等我回去再告诉你。", "D02_FACT");
        if ("HELP_ACTION".equals(event.phase())) return fact(event, "我正在按我们商量的办法做，等我回来再告诉你最后怎么样了。", "D02_FACT");
        if ("AWAITING_HELP_DECISION".equals(event.phase())) {
            if (contains(text, "严重", "好了吗", "治愈")) return fact(event, "我只知道它的一边翅膀看起来受伤了，不能替它下医学结论。", "D02_FACT");
            if (contains(text, "在哪", "哪里")) return fact(event, "它现在在薄雾树林边缘，缩在草丛旁边。", "D02_FACT");
            return fact(event, "我发现它是一只叫小翎的小鸟，翅膀看起来受伤了，也很害怕。我还在等我们商量下一步。", "D02_FACT");
        }
        String decision = event.result().path("decision").asText(event.decision());
        if (contains(text, "明天", "还会去")) return fact(event, "我还没有决定，等明天再看看。", "D02_FACT");
        if (contains(text, "好了吗", "治愈", "康复", "严重")) return fact(event, "我不知道它之后会恢复得怎么样；我只知道它现在还需要安静休息，不能说已经完全好了。", "D02_FACT");
        if ("RESCUE_HOME".equals(decision)) return fact(event, contains(text, "哪里", "在哪") ? "小翎现在在湖边小屋，正在安静休息。" : "小翎被带回湖边小屋休息了。我会慢慢陪着它，但不会把它说成已经好了。", "D02_FACT");
        if ("HELP_AT_FOREST".equals(decision)) return fact(event, text.contains("带回来") ? "没有，我没有把小翎带回家；它还在树林边缘。" : "小翎还在薄雾树林边缘。我留了食物和水，它看起来没有刚开始那么害怕。", "D02_FACT");
        return fact(event, contains(text, "碰", "接触") ? "没有，我照我们商量的保持距离，没有碰小翎。" : "我没有靠近小翎，它还留在薄雾树林边缘，之后会怎么样暂时没有答案。", "D02_FACT");
    }

    private static GenericStoryEngine.FactReply d01(JdbcTemplate jdbc, StoryRow event, String text) {
        if (!"COMPLETED".equals(event.phase())) {
            if ("AWAITING_OUTING_ADVICE".equals(event.phase())) {
                if (contains(text, "安全吗", "安不安全", "是否安全", "危险")) {
                    return fact(event, "现在还不能确定那道蓝色微光是否安全。我只知道它在薄雾树林方向忽明忽暗，来源仍然未知。", "D01_FACT");
                }
                if (contains(text, "什么时候出发", "何时出发", "几点出发", "什么时候去", "几点走")) {
                    return fact(event, "我还没有出发，什么时候出发也还没有确定。", "D01_FACT");
                }
                if (contains(text, "为什么", "原因")) {
                    return fact(event, "我注意到薄雾树林方向有一点忽明忽暗的蓝光，想去附近看看它是什么。不过我还没有出发，也不知道蓝光真正来自哪里。", "D01_FACT");
                }
            }
            if (contains(text, "去哪", "哪里", "在哪")) {
                return fact(event, "我在薄雾树林附近，还在外出。", "D01_FACT");
            }
            return fact(event, "我还在看，等我回去再告诉你。", "D01_FACT");
        }
        JsonNode root = event.result();
        boolean careful = "CAREFUL_OBSERVE".equals(root.path("decision").asText(event.decision()));
        boolean hadAdvice = Optional.ofNullable(jdbc.queryForObject("SELECT COUNT(*) FROM pet_memory WHERE related_event_record_id=? AND memory_type='PET_ADVICE'", Integer.class, event.id())).orElse(0) > 0;
        if (contains(text, "狐狸", "fox")) return fact(event, careful ? "没有，我今天没有见到狐狸。我只看见了小脚印和那道淡蓝光。" : "没有，我今天没有见到狐狸。我只发现了一根蓝色羽毛，还听见了像翅膀一样的声音。", "D01_FACT");
        if (contains(text, "遇见", "见到")) return fact(event, "没有，我今天没有遇见其他人或动物。", "D01_FACT");
        if (contains(text, "受伤", "生病")) return fact(event, "没有，我今天没有受伤。我已经安全回到小屋了。", "D01_FACT");
        if (contains(text, "去哪", "哪里", "在哪", "去过", "去了")) return fact(event, careful ? "我去了薄雾树林的边缘。" : "我去了薄雾树林的内侧小路。", "D01_FACT");
        if (contains(text, "发现", "看到", "看见", "遇到什么")) return fact(event, careful ? "我看见了一些很小的脚印，还有一道很淡的蓝光。" : "我发现了一根蓝色羽毛，还听见了像翅膀一样的声音。", "D01_FACT");
        if (contains(text, "为什么", "没继续", "没往里")) return fact(event, careful && hadAdvice ? "你提醒我别走太远，所以我只在树林边缘观察了一会儿。" : "我一直留意着回家的方向。", "D01_FACT");
        if (contains(text, "拿到", "物品", "羽毛", "带回")) return fact(event, careful ? "没有，这次我没有拿到羽毛。" : "我带回了一根蓝色羽毛，现在好好收着。", "D01_FACT");
        return fact(event, careful ? "我去了薄雾树林的边缘，看见小脚印和淡蓝光，已经安全回家。" : "我去了树林内侧，发现蓝色羽毛并听见翅膀声，已经安全回家。", "D01_FACT");
    }

    private static StoryRow row(JdbcTemplate jdbc, ObjectMapper json, long petId, String code) {
        return jdbc.query("SELECT id,status,user_choice,pet_decision,CAST(structured_result_json AS CHAR) FROM pet_event_record WHERE pet_id=? AND event_id=? ORDER BY id DESC LIMIT 1",
            (rs, n) -> {
                JsonNode result;
                try { result = json.readTree(rs.getString(5) == null ? "{}" : rs.getString(5)); }
                catch (Exception ignored) { result = json.createObjectNode(); }
                return new StoryRow(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), result);
            }, petId, code).stream().findFirst().orElse(null);
    }

    private static GenericStoryEngine.FactReply fact(StoryRow event, String text, String source) {
        return new GenericStoryEngine.FactReply(event.id(), text, source);
    }

    private static boolean d04Question(String text) { return contains(text, "淡蓝", "实体", "发蓝", "尽头", "碰", "移动", "脚印", "鸟巢", "筑巢", "小翎", "魔法", "D01", "还在那里", "继续调查", "线索"); }
    private static boolean d03Question(String text) { return contains(text, "小翎", "蓝色细线", "蓝光", "淡蓝色", "那根线", "回树林", "住在我们家", "住在小屋", "陪它", "送它", "让它留下", "以后还会", "完全好", "能飞", "还在恢复", "不喜欢我们", "为什么没有留下", "现在在哪里"); }
    private static boolean d02Question(String text) { return contains(text, "小翎", "小鸟", "它伤", "翅膀", "带回来", "碰它", "给它吃", "给它水"); }
    static boolean d01Question(String text) {
        if (contains(text, "看见我", "看到我", "看得见我", "看得到我")) return false;
        return contains(text, "狐狸", "遇见", "见到", "受伤", "去哪", "哪里", "在哪", "去过", "去了", "发现", "看到", "看见", "为什么", "没继续", "建议", "提醒", "拿到", "物品", "羽毛", "经历", "外出", "回来", "脚印", "蓝光", "翅膀", "安全", "危险", "什么时候出发", "何时出发", "几点出发");
    }
    private static boolean contains(String text, String... terms) { for (String term : terms) if (text.toLowerCase().contains(term.toLowerCase())) return true; return false; }

    private record StoryRow(long id, String status, String userChoice, String decision, JsonNode result) {
        String phase() { return result.path("phase").asText(); }
        boolean generic() { return result.path("definitionVersion").asInt() > 0
            && (result.path("engineType").asText().isBlank() || "GENERIC".equals(result.path("engineType").asText())); }
    }
}
