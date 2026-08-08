package com.virtualaipet.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PetChatPromptBuilderTest {
    private final PetChatPromptBuilder builder = new PetChatPromptBuilder();

    @Test
    void relationshipPromptExcludesIrrelevantLocationActivityEventAndHistory() {
        GroundedReplyContext context = context(ChatIntent.RELATIONSHIP_AFFECTION, "你爱我吗？", "INDEPENDENT");

        var prompt = builder.build(context, 90);
        String combined = prompt.systemPrompt() + prompt.userPrompt();

        assertThat(combined)
            .contains("直接回答是否喜欢、在意", "关系阶段：熟悉伙伴", "不制造排他关系")
            .doesNotContain("MIST_FOREST", "WALK", "准备前往树林", "USER: 你在哪里", "主人喜欢雨天");
    }

    @Test
    void groundedLocationPromptIncludesOnlyConfirmedLocationFact() {
        GroundedReplyContext context = new GroundedReplyContext("你现在在哪里？", ChatIntent.CURRENT_LOCATION,
            "栗子", "PET", "GENTLE", "FAMILIAR_COMPANION", "LAKE_HOUSE", "WALK", 70,
            "HOME_IDLE", "准备前往树林", Map.of("location", "湖边小屋"), List.of("PET_STATE.CURRENT_LOCATION"),
            true, null, List.of(), List.of(), List.of("location=湖边小屋"), List.of());

        String prompt = builder.build(context, 90).userPrompt();

        assertThat(prompt).contains("当前位置=湖边小屋", "location=湖边小屋", "直接说出已确认当前位置")
            .doesNotContain("LAKE_HOUSE", "WALK");
    }

    @Test
    void companionStyleIsCompactSpeciesAwareAndForbidsInventedFear() {
        GroundedReplyContext context = new GroundedReplyContext("我明天去医院。", ChatIntent.OPEN_COMPANION_CHAT,
            "小灰", "DOG", "GENTLE", "NEW_COMPANION", "LAKE_HOUSE", "SIT", 60,
            "HOME_IDLE", "暂无待处理事件", Map.of("userNeed", "CASUAL_CHAT", "detectedEmotion", "NEUTRAL",
                "responseStrategy", "CASUAL_COMPANION"), List.of(), false, null, List.of(), List.of(),
            List.of("petName=小灰", "species=DOG"), List.of());

        String prompt = builder.build(context, 90).systemPrompt() + builder.build(context, 90).userPrompt();

        assertThat(prompt).contains("[COMPANION_STYLE]", "狗狗表达稍微更直接", "allowQuestion=true",
            "普通陈述不等于害怕或焦虑", "少用“我会一直陪着你");
    }

    private GroundedReplyContext context(ChatIntent intent, String message, String personality) {
        return new GroundedReplyContext(message, intent, "栗子", "PET", personality,
            "FAMILIAR_COMPANION", "MIST_FOREST", "WALK", 72, "OUTING", "准备前往树林",
            Map.of("relationshipStage", "FAMILIAR_COMPANION"), List.of("PET_RELATIONSHIP.STAGE"), true,
            null, List.of("主人喜欢雨天"), List.of("USER: 你在哪里"),
            List.of("petName=栗子", "relationshipStage=FAMILIAR_COMPANION"), List.of());
    }
}
