package com.virtualaipet.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class ChatIntentDetectorTest {
    private final ChatIntentDetector detector = new ChatIntentDetector();

    @Test
    void detectsRelationshipBeforeGenericPreferenceWords() {
        assertThat(detector.detect("你爱我吗？")).isEqualTo(ChatIntent.RELATIONSHIP_AFFECTION);
        assertThat(detector.detect("我对你重要吗？")).isEqualTo(ChatIntent.RELATIONSHIP_AFFECTION);
        assertThat(detector.detect("你会想我吗？")).isEqualTo(ChatIntent.RELATIONSHIP_AFFECTION);
        assertThat(detector.detect("你是不是不喜欢我？")).isEqualTo(ChatIntent.RELATIONSHIP_REASSURANCE);
    }

    @Test
    void coversEveryRequiredGroundedIntent() {
        Map<String, ChatIntent> cases = Map.ofEntries(
            Map.entry("我今天很难过", ChatIntent.USER_EMOTIONAL_SUPPORT),
            Map.entry("你喜欢做什么？", ChatIntent.PET_PREFERENCE),
            Map.entry("你是弟弟还是妹妹？", ChatIntent.PET_GENDER_QUERY),
            Map.entry("你是弟弟", ChatIntent.PET_GENDER_ASSIGNMENT),
            Map.entry("你现在在哪里？", ChatIntent.CURRENT_LOCATION),
            Map.entry("你当前的位置在哪里？", ChatIntent.CURRENT_LOCATION),
            Map.entry("今天心情怎么样？", ChatIntent.CURRENT_MOOD),
            Map.entry("你在干嘛？", ChatIntent.CURRENT_ACTIVITY),
            Map.entry("你当前行为是什么？", ChatIntent.CURRENT_ACTIVITY),
            Map.entry("你准备什么时候出发？", ChatIntent.ACTION_TIMING),
            Map.entry("你什么时候回来？", ChatIntent.RETURN_TIMING),
            Map.entry("回家吧", ChatIntent.RECALL_PET),
            Map.entry("别逛了，快回来", ChatIntent.RECALL_PET),
            Map.entry("为什么想去树林附近？", ChatIntent.CURRENT_EVENT),
            Map.entry("那道蓝色微光安全吗？", ChatIntent.CURRENT_EVENT),
            Map.entry("最近经历了什么？", ChatIntent.RECENT_EXPERIENCE),
            Map.entry("你喜欢我摸你哪里？", ChatIntent.TOUCH_PREFERENCE_QUERY),
            Map.entry("明天7点记得喊我起床", ChatIntent.REMINDER_REQUEST),
            Map.entry("把这件事记下来", ChatIntent.MEMORY_COMMAND),
            Map.entry("可以去，但别走太远。", ChatIntent.EVENT_ADVICE),
            Map.entry("别过去。", ChatIntent.EVENT_ADVICE),
            Map.entry("今天陪我聊聊吧", ChatIntent.OPEN_COMPANION_CHAT));
        cases.forEach((message, intent) -> assertThat(detector.detect(message)).as(message).isEqualTo(intent));
    }

    @Test
    void eventQuestionKeysDeduplicateEquivalentManualQuestions() {
        assertThat(EventQuestionSemanticKey.classify("那道蓝色微光安全吗？"))
            .isEqualTo(EventQuestionSemanticKey.SAFETY);
        assertThat(EventQuestionSemanticKey.classify("那边会不会危险"))
            .isEqualTo(EventQuestionSemanticKey.SAFETY);
        assertThat(EventQuestionSemanticKey.classify("为什么想去树林附近？"))
            .isEqualTo(EventQuestionSemanticKey.REASON);
        assertThat(EventQuestionSemanticKey.classify("你准备几点出发？"))
            .isEqualTo(EventQuestionSemanticKey.DEPARTURE_TIME);
        assertThat(EventQuestionSemanticKey.classify("别过去"))
            .isNull();
    }
}
