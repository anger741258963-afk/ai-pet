package com.virtualaipet.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ContextualChatFallbackTest {
    @Test
    void providerFallbackUsesFullContextAndNeverExplainsMechanisms() {
        String home = ContextualChatFallback.reply(new ContextualChatFallback.Context("栗子", "{\"ATTACHMENT\":82}",
            "LAKE_HOUSE", "SIT", 72, "PREPARING_OUTING", "门外的蓝色微光 · 等待建议", true, java.util.List.of()), "你喜欢做什么");
        String outing = ContextualChatFallback.reply(new ContextualChatFallback.Context("栗子", "{\"ATTACHMENT\":34,\"CURIOSITY\":76}",
            "MIST_FOREST_EDGE", "WALK", 60, "OUTING", "暂无待处理事件", false, java.util.List.of()), "给我讲个故事");

        assertThat(home).contains("湖边小屋", "出去走走").doesNotContain("记住", "数据", "记录", "机制");
        assertThat(outing).contains("薄雾树林边缘", "等我回去").isNotEqualTo(home);
    }

    @Test
    void differentQuestionsAndPersonalitiesProduceDifferentGroundedReplies() {
        var gentle = new ContextualChatFallback.Context("栗子", "GENTLE", "LAKE_HOUSE", "SLEEP", 28,
            "HOME_IDLE", "暂无待处理事件", false, java.util.List.of("你喜欢雨天"));
        var independent = new ContextualChatFallback.Context("栗子", "INDEPENDENT", "LAKE_HOUSE", "OBSERVE", 60,
            "HOME_IDLE", "暂无待处理事件", false, java.util.List.of());

        assertThat(ContextualChatFallback.reply(gentle, "你现在在哪里？")).startsWith("我还在湖边小屋");
        assertThat(ContextualChatFallback.reply(gentle, "今天心情怎么样？")).contains("没精神");
        assertThat(ContextualChatFallback.reply(independent, "你喜欢做什么？")).contains("自己安静待一会儿");
        assertThat(ContextualChatFallback.reply(gentle, "今天有点累")).contains("安静听你说");
    }

    @Test
    void providerFallbackAnswersUnknownDepartureTimeWithoutInventingAClockTime() {
        var pending = new ContextualChatFallback.Context("栗子", "INDEPENDENT", "LAKE_HOUSE", "SIT", 60,
            "PREPARING_OUTING", "准备去树林；出发时间尚未确定", true, java.util.List.of());

        String reply = ContextualChatFallback.reply(pending, "准备几点走？");

        assertThat(reply).contains("还没定", "决定什么时候出发")
            .doesNotContain("我听见了", "放在心上")
            .doesNotMatch(".*\\d{1,2}[:点]\\d{0,2}.*");
    }
}
