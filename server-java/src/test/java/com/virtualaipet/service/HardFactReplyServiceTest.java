package com.virtualaipet.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.virtualaipet.memory.PetMemoryService;
import java.sql.ResultSet;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class HardFactReplyServiceTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final HardFactReplyService service = new HardFactReplyService(jdbc, new ObjectMapper(), mock(PetMemoryService.class));
    private final HardFactReplyService.Context context = new HardFactReplyService.Context(
        1L, 2L, "栗子", "CAT", "{\"ATTACHMENT\":82}", "LAKE_HOUSE", "HOME_IDLE", "SIT", 72, 80,
        LocalDateTime.of(2026, 7, 17, 23, 41), "暂无待处理事件", false);

    @Test
    void locationMoodAndActionSynonymsResolveToDifferentCurrentFacts() {
        var location = service.resolve(context, "你跑去哪了？", 10L, context.now()).orElseThrow();
        var mood = service.resolve(context, "今天心情如何？", 11L, context.now()).orElseThrow();
        var action = service.resolve(context, "你现在在做什么？", 12L, context.now()).orElseThrow();

        assertThat(location.intent()).isEqualTo("PET_LOCATION");
        assertThat(location.content()).contains("湖边小屋");
        assertThat(mood.intent()).isEqualTo("PET_MOOD");
        assertThat(mood.content()).contains("心情很好");
        assertThat(action.intent()).isEqualTo("PET_ACTION");
        assertThat(action.content()).contains("安静待着");
        assertThat(List.of(location.content(), mood.content(), action.content())).doesNotHaveDuplicates();
    }

    @Test
    void currentMoodAndSleepWordingsProduceTypedDeterministicFacts() {
        for (String question : List.of("你现在心情怎么样？", "你心情好吗？", "现在开心吗？", "你现在感觉怎么样？")) {
            var result = service.ground(context, question, 20L, context.now()).orElseThrow();
            assertThat(result.intent()).isEqualTo(com.virtualaipet.chat.ChatIntent.CURRENT_MOOD);
            assertThat(result.facts()).containsEntry("hardFactType", "MOOD");
            assertThat(result.factIds()).contains("PET_STATE.MOOD");
            assertThat(result.fallback()).doesNotContain("小翎");
        }
        var sleep = service.ground(context, "你睡了吗？", 21L, context.now()).orElseThrow();
        assertThat(sleep.intent()).isEqualTo(com.virtualaipet.chat.ChatIntent.CURRENT_ACTIVITY);
        assertThat(sleep.facts()).containsEntry("hardFactType", "SLEEP");
        assertThat(sleep.factIds()).contains("PET_STATE.SLEEP");
    }

    @Test
    void currentPositionAndCurrentBehaviorAlwaysResolveToStructuredFacts() {
        var position = service.ground(context, "你当前的位置在哪里？", 10L, context.now()).orElseThrow();
        var behavior = service.ground(context, "你当前行为是什么？", 11L, context.now()).orElseThrow();

        assertThat(position.intent()).isEqualTo(com.virtualaipet.chat.ChatIntent.CURRENT_LOCATION);
        assertThat(position.facts()).containsEntry("location", "湖边小屋");
        assertThat(position.exactAnswerRequired()).isTrue();
        assertThat(behavior.intent()).isEqualTo(com.virtualaipet.chat.ChatIntent.CURRENT_ACTIVITY);
        assertThat(behavior.facts()).containsEntry("activity", "SIT");
        assertThat(behavior.fallback()).contains("安静待着");
        assertThat(behavior.exactAnswerRequired()).isTrue();
    }

    @Test
    void restingAtNightAnswersEveryCurrentActivityWordingFromPersistedState() {
        var restingAtNight = new HardFactReplyService.Context(
            1L, 2L, "栗子", "CAT", "GENTLE", "LAKE_HOUSE", "RESTING", "SIT", 72, 80,
            LocalDateTime.of(2026, 7, 22, 22, 15), "暂无待处理事件", false);

        for (String question : List.of("你在做什么", "你在湖边小屋做什么", "现在正在干嘛", "你此刻在做什么")) {
            var result = service.ground(restingAtNight, question, 10L, restingAtNight.now()).orElseThrow();

            assertThat(result.intent()).isEqualTo(com.virtualaipet.chat.ChatIntent.CURRENT_ACTIVITY);
            assertThat(result.facts()).containsEntry("activity", "SIT");
            assertThat(result.fallback()).contains("休息", "湖边小屋")
                .doesNotContain("晒太阳", "阳光", "午后");
            assertThat(result.exactAnswerRequired()).isTrue();
        }
    }

    @Test
    void latestEventComesFromPersistedEventResult() throws Exception {
        mockEventRow("D01_FOREST_BLUE_LIGHT", "COMPLETED", "CAREFUL_OBSERVE",
            "{\"decision\":\"CAREFUL_OBSERVE\",\"resultText\":\"它已经安全回家。\"}");

        var result = service.resolve(context, "最近发生了什么？", 10L, context.now()).orElseThrow();

        assertThat(result.intent()).isEqualTo("RECENT_EVENT");
        assertThat(result.content()).contains("门外的蓝色微光", "已经安全回家");
    }

    @Test
    void xiaolingStateComesFromLatestPersistedNpcFacts() throws Exception {
        mockEventRow("D02_INJURED_XIAOLING", "COMPLETED", "RESCUE_HOME",
            "{\"xiaolingStatus\":\"RECOVERING_AT_HOME\",\"xiaolingLocation\":\"LAKE_HOUSE\"}");

        var result = service.resolve(context, "小翎现在怎么样了？", 10L, context.now()).orElseThrow();

        assertThat(result.intent()).isEqualTo("NPC_XIAOLING_STATE");
        assertThat(result.content()).contains("小翎", "休息恢复", "湖边小屋");
    }

    @Test
    void recentDiaryReturnsStoredSharedMemoryInsteadOfGenericFallback() throws Exception {
        ResultSet row = mock(ResultSet.class);
        when(row.getString("title")).thenReturn("我们认识的第一天");
        when(row.getString("content")).thenReturn("你为我取了名字，我们从湖边小屋开始共同生活。");
        mockSingleRow(row);

        var result = service.resolve(context, "我们最近有什么共同回忆？", 10L, context.now()).orElseThrow();

        assertThat(result.intent()).isEqualTo("RECENT_DIARY");
        assertThat(result.content()).contains("我们认识的第一天", "你为我取了名字");
    }

    @Test
    void requiredFactSynonymsAreCandidatesButUnknownCompanionChatIsNot() {
        assertThat(service.isCandidate("当前地点在哪里")).isTrue();
        assertThat(service.isCandidate("你当前行为是什么")).isTrue();
        assertThat(service.isCandidate("小翎还好吗")).isTrue();
        assertThat(service.isCandidate("我们最近的共同回忆呢")).isTrue();
        assertThat(service.isCandidate("给我讲一个完全新的故事")).isFalse();
    }

    @Test
    void speciesQuestionsAnswerThePersistedDogOrCatIdentityBriefly() {
        var dog = new HardFactReplyService.Context(1L, 2L, "小灰", "DOG", "GENTLE", "LAKE_HOUSE",
            "HOME_IDLE", "SIT", 60, 70, context.now(), "暂无待处理事件", false);

        assertThat(service.resolve(context, "你是狗吗？", 10L, context.now()).orElseThrow().content())
            .isEqualTo("我是小猫栗子呀。");
        assertThat(service.resolve(dog, "你是猫吗？", 11L, context.now()).orElseThrow().content())
            .isEqualTo("我是小狗小灰呀。");
    }

    @Test
    void preferenceIsNaturalAndNeverExplainsStorageMechanisms() {
        var result = service.resolve(context, "你喜欢做什么？", 10L, context.now()).orElseThrow();

        assertThat(result.intent()).isEqualTo("PET_PREFERENCE");
        assertThat(result.content()).contains("湖边小屋", "听你讲今天的事")
            .doesNotContain("真实发生", "数据", "记录", "机制", "以后有新的喜好");
    }

    @Test
    void departureTimingQuestionsResolveToTheSameGroundedFactIntent() {
        var pending = new HardFactReplyService.Context(
            1L, 2L, "栗子", "PET", "GENTLE", "LAKE_HOUSE", "PREPARING_OUTING", "SIT", 72, 80,
            context.now(), "准备前往树林附近；当前等待用户建议；出发时间尚未确定", true);

        for (String question : List.of("你准备什么时候出发？", "什么时候去树林？", "准备几点走？",
            "现在会出发吗？", "你还要等多久？")) {
            var result = service.resolve(pending, question, 10L, pending.now()).orElseThrow();
            assertThat(result.intent()).isEqualTo("ACTION_TIMING");
            assertThat(result.content())
                .containsAnyOf("还没决定", "还没定")
                .contains("建议")
                .doesNotContain("我听见了", "我还放在心上")
                .doesNotMatch(".*\\d{1,2}[:点]\\d{0,2}.*");
        }
    }

    @Test
    void departureTimingPersonalityChangesVoiceButNotTheUnknownTimeFact() {
        var clingy = new HardFactReplyService.Context(1L, 2L, "栗子", "PET", "CLINGY", "LAKE_HOUSE",
            "PREPARING_OUTING", "SIT", 72, 80, context.now(), "等待建议；出发时间尚未确定", true);
        var independent = new HardFactReplyService.Context(1L, 2L, "栗子", "PET", "INDEPENDENT", "LAKE_HOUSE",
            "PREPARING_OUTING", "SIT", 72, 80, context.now(), "等待建议；出发时间尚未确定", true);

        String closeReply = service.resolve(clingy, "你打算什么时候去？", 10L, context.now()).orElseThrow().content();
        String independentReply = service.resolve(independent, "你打算什么时候去？", 11L, context.now()).orElseThrow().content();

        assertThat(closeReply).isNotEqualTo(independentReply).contains("没");
        assertThat(independentReply).contains("没");
        assertThat(List.of(closeReply, independentReply)).allSatisfy(reply ->
            assertThat(reply).doesNotMatch(".*\\d{1,2}[:点]\\d{0,2}.*"));
    }

    @Test
    void nullNicknameReturnsUnknownNameInsteadOfThrowing() throws Exception {
        ResultSet row = mock(ResultSet.class);
        when(row.getString(1)).thenReturn(null);
        mockSingleRow(row);

        var result = service.resolve(context, "你知道我的名字吗？", 10L, context.now()).orElseThrow();

        assertThat(result.intent()).isEqualTo("USER_IDENTITY");
        assertThat(result.content()).isEqualTo("我现在还不知道你希望我怎么称呼你。你可以告诉我。");
    }

    @Test
    void groundedLocationReturnsStructuredFactAndKeepsTemplateOnlyAsFallback() {
        var result = service.ground(context, "你现在在哪里？", 10L, context.now()).orElseThrow();

        assertThat(result.intent()).isEqualTo(com.virtualaipet.chat.ChatIntent.CURRENT_LOCATION);
        assertThat(result.facts()).containsEntry("location", "湖边小屋");
        assertThat(result.factIds()).containsExactly("PET_STATE.CURRENT_LOCATION");
        assertThat(result.exactAnswerRequired()).isTrue();
        assertThat(result.fallback()).contains("湖边小屋");
    }

    @Test
    void unknownReturnTimingIsStructuredAndNeverInventsTime() {
        var outing = new HardFactReplyService.Context(1L, 2L, "栗子", "PET", "GENTLE", "MIST_FOREST",
            "OUTING", "WALK", 72, 80, context.now(), "正在树林附近探索", false);

        var result = service.ground(outing, "你什么时候回来？", 10L, outing.now()).orElseThrow();

        assertThat(result.intent()).isEqualTo(com.virtualaipet.chat.ChatIntent.RETURN_TIMING);
        assertThat(result.facts()).containsEntry("returnTime", "UNKNOWN");
        assertThat(result.unknownFacts()).containsExactly("returnTime");
        assertThat(result.fallback()).contains("还没确定").doesNotMatch(".*\\d{1,2}[:点]\\d{0,2}.*");
    }

    private void mockEventRow(String eventId, String status, String decision, String resultJson) throws Exception {
        ResultSet row = mock(ResultSet.class);
        when(row.getString("event_id")).thenReturn(eventId);
        when(row.getString("status")).thenReturn(status);
        when(row.getString("pet_decision")).thenReturn(decision);
        when(row.getString("result_json")).thenReturn(resultJson);
        mockSingleRow(row);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void mockSingleRow(ResultSet row) throws Exception {
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenAnswer(invocation -> {
            RowMapper mapper = invocation.getArgument(1);
            return java.util.Collections.singletonList(mapper.mapRow(row, 0));
        });
    }
}
