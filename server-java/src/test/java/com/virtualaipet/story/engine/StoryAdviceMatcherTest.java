package com.virtualaipet.story.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;

class StoryAdviceMatcherTest {
    private final ObjectMapper json = new ObjectMapper();
    private final StoryAdviceMatcher matcher = new StoryAdviceMatcher();

    @Test void matchesD01SafetyAdvice() throws Exception { assertEquals("BE_CAREFUL", match("D01_FOREST_BLUE_LIGHT", "可以去，但别走太远")); }
    @Test void matchesPublishedAdviceCodeExactly() throws Exception { assertEquals("BE_CAREFUL", match("D01_FOREST_BLUE_LIGHT", "BE_CAREFUL", "BE_CAREFUL")); }
    @Test void keepDistanceNeverLooksLikeTakeHome() throws Exception { assertEquals("KEEP_DISTANCE", match("D02_INJURED_XIAOLING", "先别碰它，保持距离")); }
    @Test void d03ObservationMatchesWait() throws Exception { assertEquals("WAIT_MORE", match("D03_XIAOLING_DEPARTURE", "再观察一段时间")); }
    @Test void d04DocumentBeatsBroadDontTouchKeyword() throws Exception { assertEquals("OBSERVE_AND_MARK", match("D04_BLUE_THREAD_INVESTIGATION", "别碰它，先拍下来记录位置")); }
    @Test void d04NegatedTracePreservesSite() throws Exception { assertEquals("LEAVE_UNTOUCHED", match("D04_BLUE_THREAD_INVESTIGATION", "不要顺着线继续找")); }

    private String match(String code, String input) throws Exception {
        return match(code, input, null);
    }

    private String match(String code, String input, String adviceCode) throws Exception {
        String advice = adviceCode == null ? "{\"advice\":[]}" : "{\"advice\":[{\"code\":\"" + adviceCode + "\",\"keywords\":[]}] }";
        StoryDefinition definition = new StoryDefinition(1, code, 1, "test", StoryDefinitionStatus.PUBLISHED, null,
            json.readTree("{}"), json.readTree("{\"phases\":[{\"code\":\"A\"},{\"code\":\"COMPLETED\"}]}"),
            json.readTree(advice), json.readTree("{}"), json.readTree("{}"), json.readTree("{}"),
            json.readTree("{}"), json.readTree("{}"), json.readTree("{}"), "x", null);
        return matcher.match(definition, input).orElseThrow();
    }
}
