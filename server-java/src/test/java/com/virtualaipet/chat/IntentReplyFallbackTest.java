package com.virtualaipet.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class IntentReplyFallbackTest {
    private final IntentReplyFallback fallbacks = new IntentReplyFallback();

    @Test
    void affectionFallbackAnswersRelationshipAndNeverFallsIntoLocationCopy() {
        String reply = fallbacks.reply(context(ChatIntent.RELATIONSHIP_AFFECTION, "你爱我吗？", "INDEPENDENT"));

        assertThat(reply).contains("在意你").doesNotContain("树林", "散步", "湖边");
    }

    @Test
    void reassuranceFallbackDirectlyReassuresWithoutExclusiveDependency() {
        String reply = fallbacks.reply(context(ChatIntent.RELATIONSHIP_REASSURANCE, "你是不是不喜欢我？", "GENTLE"));

        assertThat(reply).contains("没有不喜欢你", "重要")
            .doesNotContain("只有我", "只能陪我", "不要理别人", "树林", "散步");
    }

    @Test
    void personalityChangesVoiceButNotRelationshipFact() {
        String clingy = fallbacks.reply(context(ChatIntent.RELATIONSHIP_AFFECTION, "你爱我吗？", "CLINGY"));
        String independent = fallbacks.reply(context(ChatIntent.RELATIONSHIP_AFFECTION, "你爱我吗？", "INDEPENDENT"));

        assertThat(clingy).isNotEqualTo(independent);
        assertThat(List.of(clingy, independent)).allSatisfy(reply ->
            assertThat(reply).containsAnyOf("喜欢", "在意").doesNotContain("树林", "散步"));
    }

    @Test
    void unknownReturnTimingDoesNotInventAClockTime() {
        String reply = fallbacks.reply(context(ChatIntent.RETURN_TIMING, "你什么时候回来？", "GENTLE"));

        assertThat(reply).contains("还没确定").doesNotMatch(".*\\d{1,2}[:点]\\d{0,2}.*");
    }

    @Test
    void normalConversationHasNoUserVisibleGenericCompanionFallback() {
        String reply = fallbacks.reply(context(ChatIntent.OPEN_COMPANION_CHAT, "今天陪我聊会儿吧", "GENTLE"));

        assertThat(reply).doesNotContain("我在认真听。你想继续说，我就陪你慢慢聊。");
        assertThat(reply).contains("回复服务生成");
    }

    private GroundedReplyContext context(ChatIntent intent, String message, String personality) {
        return new GroundedReplyContext(message, intent, "栗子", "PET", personality,
            "FAMILIAR_COMPANION", "MIST_FOREST", "WALK", 72, "OUTING", "准备前往树林",
            intent == ChatIntent.RETURN_TIMING ? Map.of("returnTime", "UNKNOWN") : Map.of("relationshipStage", "FAMILIAR_COMPANION"),
            List.of("FACT"), true, null, List.of(), List.of(), List.of("petName=栗子"),
            intent == ChatIntent.RETURN_TIMING ? List.of("returnTime") : List.of());
    }
}
