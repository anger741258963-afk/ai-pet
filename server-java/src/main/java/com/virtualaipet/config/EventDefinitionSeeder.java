package com.virtualaipet.config;

import static com.virtualaipet.api.ApiModels.*;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@Order(0)
public class EventDefinitionSeeder implements ApplicationRunner {
    private static final List<EventOption> OUTING_OPTIONS = List.of(
        new EventOption("ENCOURAGE", "跟着你的好奇心走"),
        new EventOption("BE_CAREFUL", "可以去，但要小心"),
        new EventOption("STAY_CLOSE", "先留在小屋附近")
    );
    private static final List<EventOption> XIAOLING_HELP_OPTIONS = List.of(
        new EventOption("TAKE_HOME", "把它带回来照顾"),
        new EventOption("HELP_ON_SITE", "先留些食物，在旁边守着"),
        new EventOption("KEEP_DISTANCE", "先别碰它，保持距离"),
        new EventOption("FOLLOW_YOUR_JUDGMENT", "让你自己判断")
    );
    private static final List<EventOption> XIAOLING_DEPARTURE_OPTIONS = List.of(
        new EventOption("ACCOMPANY_TO_FOREST", "陪它回树林"),
        new EventOption("OFFER_NEARBY_HOME", "让它留在小屋附近"),
        new EventOption("WAIT_MORE", "再观察一段时间"),
        new EventOption("FOLLOW_YOUR_JUDGMENT", "让你自己判断")
    );
    private static final List<EventOption> BLUE_THREAD_OPTIONS = List.of(
        new EventOption("FOLLOW_THE_TRACE", "顺着细线继续找"),
        new EventOption("OBSERVE_AND_MARK", "不触碰，只记录"),
        new EventOption("LEAVE_UNTOUCHED", "先不打扰现场"),
        new EventOption("FOLLOW_YOUR_JUDGMENT", "让你自己判断")
    );

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public EventDefinitionSeeder(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public void run(ApplicationArguments args) throws JsonProcessingException {
        for (EventDefinition definition : definitions()) {
            jdbc.update("""
                INSERT INTO event_definition
                    (event_id, version, chapter_id, day_index, event_type, priority,
                     location_code, definition_json, enabled, published_at)
                VALUES (?, 1, 'CHAPTER_01', ?, 'MAIN_STORY', 100, ?, CAST(? AS JSON), 1, NOW(3))
                ON DUPLICATE KEY UPDATE definition_json = VALUES(definition_json),
                    location_code = VALUES(location_code), enabled = 1, published_at = NOW(3)
                """, definition.eventId(), definition.dayIndex(), definition.location(),
                json.writeValueAsString(definition));
        }
        for (EventDefinition definition : firstWeekStorylets()) {
            jdbc.update("""
                INSERT INTO event_definition
                    (event_id, version, chapter_id, day_index, event_type, priority,
                     location_code, definition_json, enabled, published_at)
                VALUES (?, 1, 'FIRST_WEEK', 0, 'MICRO_STORYLET', 10, ?, CAST(? AS JSON), 1, NOW(3))
                ON DUPLICATE KEY UPDATE definition_json = VALUES(definition_json),
                    location_code = VALUES(location_code), enabled = 1, published_at = VALUES(published_at)
                """, definition.eventId(), definition.location(), json.writeValueAsString(definition));
        }
    }

    private List<EventDefinition> definitions() {
        return List.of(
            definition("D01_FOREST_BLUE_LIGHT", 1, "门外的蓝色微光",
                "湖边小屋的窗外，一点蓝光正从薄雾树林的方向忽明忽暗。它像是在邀请，也像是在等待。",
                "MIST_FOREST", "发现蓝色羽毛", "BLUE_FEATHER", "第一次走进雾林，蓝光在叶片间为我带路。"),
            definition("D02_INJURED_XIAOLING", 2, "受伤的小翎",
                "这段经历会由宠物在回家后的聊天中讲给你听。",
                "MIST_FOREST_EDGE", "帮助小翎", null, "今天认识了小翎，也学着用不惊扰的方式帮助它。"),
            definition("D03_XIAOLING_DEPARTURE", 3, "小翎要走了",
                "这段经历由宠物观察小翎的选择后，在聊天中讲给你听。",
                "FOREST_EDGE", "陪伴小翎", null, "小翎做出了自己的选择，我们尊重它自己的节奏。"),
            definition("D04_BLUE_THREAD_INVESTIGATION", 4, "林边的淡蓝线索",
                "这段调查由宠物在确认线索后，通过聊天和共同日记讲述。",
                "FOREST_EDGE", "调查淡蓝线索", null, "我把林边能确认的证据记下了，也把未知留在原处。"),
            definition("D05_MISUNDERSTANDING", 5, "没有说出口的话",
                "小翎突然叼走了风铃。追到林边时，它却把铃铛放在一个被风吹倒的小巢旁。",
                "MIST_FOREST", "理解小翎", "BLUE_TWIG", "我差点误会了朋友，幸好愿意多等了一会。"),
            definition("D06_WIND_CHIME_LAKE", 6, "风铃湖的薄雾",
                "湖面升起了从未见过的浓雾，风铃声时远时近。回家的路暂时从视线里消失了。",
                "WIND_CHIME_LAKE", "找到回家方向", "LAKE_STONE", "在看不清路的时候，我听见了来自小屋方向的牵挂。"),
            definition("D07_SAFE_RETURN", 7, "回到灯火里",
                "雾散之后，小屋的灯一直亮着。七天里收集的羽毛、铃声与回忆，都在这一刻有了答案。",
                "LAKE_HOUSE", "平安回家", "CHAPTER_ONE_BADGE", "我带着自己的故事回家，也知道这里永远有人等我。")
        );
    }

    /** Small completed records used by the first-week relationship layer, never main-story gates. */
    private List<EventDefinition> firstWeekStorylets() {
        return List.of(
            storylet("FW_LEAF_AT_DOOR", "门边的大叶子", "今天门边落了一片比我脸还大的叶子。我绕着它看了好一会儿。", "LAKE_HOUSE"),
            storylet("FW_DRAGONFLY_BY_LAKE", "湖边的蜻蜓", "湖边停过一只很亮的蜻蜓，它飞走前在水面上画了一小圈。", "LAKE_HOUSE"),
            storylet("FW_FOREST_AFTER_RAIN", "雨后的树林", "雨后的树林闻起来和平时不一样。我只在边上听了一会儿雨水从叶尖落下。", "MIST_FOREST")
        );
    }

    private EventDefinition storylet(String id, String title, String description, String location) {
        return new EventDefinition(id, 0, title, description, location, List.of(), Map.of());
    }

    private EventDefinition definition(String id, int day, String title, String description,
                                       String location, String decision, String reward, String diary) {
        List<EventOption> options = optionsFor(id);
        Map<String, EventOutcome> outcomes = new LinkedHashMap<>();
        for (EventOption option : options) {
            boolean stayNear = "STAY_CLOSE".equals(option.optionId())
                || "OFFER_NEARBY_HOME".equals(option.optionId());
            outcomes.put(option.optionId(), outcome(decision + "，" + option.text(),
                "它认真听进了你的建议，并按眼前能确认的情况行动。",
                stayNear ? "LAKE_HOUSE" : location, stayNear ? 2 : -5, stayNear ? 4 : 7,
                "我记得你当时的建议：" + option.text(), reward, title, diary,
                stayNear ? "WARM" : "STEADY"));
        }
        return new EventDefinition(id, day, title, description, location, options, outcomes);
    }

    private List<EventOption> optionsFor(String eventId) {
        return switch (eventId) {
            case "D02_INJURED_XIAOLING" -> XIAOLING_HELP_OPTIONS;
            case "D03_XIAOLING_DEPARTURE" -> XIAOLING_DEPARTURE_OPTIONS;
            case "D04_BLUE_THREAD_INVESTIGATION" -> BLUE_THREAD_OPTIONS;
            default -> OUTING_OPTIONS;
        };
    }

    private EventOutcome outcome(String decision, String result, String location, int energyDelta,
                                 int moodDelta, String memory, String reward, String diaryTitle,
                                 String diaryContent, String emotion) {
        String action = location.equals("LAKE_HOUSE") ? "IDLE" : "WALK";
        String status = location.equals("LAKE_HOUSE") ? "HOME_IDLE" : "OUTING";
        return new EventOutcome(decision, result, action, status, energyDelta, moodDelta,
            memory, reward, diaryTitle, diaryContent, emotion);
    }
}
