package com.virtualaipet.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.virtualaipet.ai.AiModels.GenerationResult;
import com.virtualaipet.ai.AiModels.GenerationUsage;
import com.virtualaipet.ai.AiModels.PetGeneratedContent;
import com.virtualaipet.ai.AiModels.PetReplyContext;
import com.virtualaipet.ai.PetContentService;
import com.virtualaipet.chat.ChatIntent;
import com.virtualaipet.chat.GroundedReplyContext;
import com.virtualaipet.chat.IntentReplyFallback;
import com.virtualaipet.chat.StoryActionResult;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class PetReplyOrchestratorTest {
    private PetContentService content;
    private PetReplyOrchestrator orchestrator;
    private PetReplyContext providerContext;

    @BeforeEach
    void setUp() {
        content = mock(PetContentService.class);
        orchestrator = new PetReplyOrchestrator(content, new IntentReplyFallback());
        providerContext = mock(PetReplyContext.class);
        when(content.replyContext(any(GroundedReplyContext.class), anyInt(), anyString())).thenReturn(providerContext);
        when(content.available()).thenReturn(true);
    }

    @Test
    void templateModeReturnsControlledFallbackForNormalConversation() {
        when(content.available()).thenReturn(false);
        when(content.mode()).thenReturn("TEMPLATE");

        var result = orchestrator.reply(context(ChatIntent.RELATIONSHIP_AFFECTION,
            Map.of("relationshipStage", "FAMILIAR_COMPANION"), null));

        assertThat(result.modelInvoked()).isFalse();
        assertThat(result.modelSucceeded()).isFalse();
        assertThat(result.replyPath()).isEqualTo("TEMPLATE_FALLBACK");
        assertThat(result.fallbackType()).isEqualTo("TEMPLATE_MODE");
        assertThat(result.generation().content().petSpeech()).isNotBlank();
        verify(content, org.mockito.Mockito.never()).reply(any(PetReplyContext.class));
    }

    @Test
    void configuredProviderWithoutCredentialsRemainsRetryableFailure() {
        when(content.available()).thenReturn(false);
        when(content.mode()).thenReturn("PROVIDER");

        assertThatThrownBy(() -> orchestrator.reply(context(ChatIntent.RELATIONSHIP_AFFECTION,
            Map.of("relationshipStage", "FAMILIAR_COMPANION"), null)))
            .isInstanceOf(com.virtualaipet.api.ApiException.class)
            .hasMessageContaining("宠物暂时没有生成");
    }

    @Test
    void irrelevantRelationshipModelReplyIsProviderFailure() {
        when(content.reply(providerContext)).thenReturn(success("我喜欢在树林里散步，也爱看路边的小动静。"));

        assertThatThrownBy(() -> orchestrator.reply(context(ChatIntent.RELATIONSHIP_REASSURANCE,
            Map.of("relationshipStage", "FAMILIAR_COMPANION"), null)))
            .isInstanceOf(com.virtualaipet.api.ApiException.class);
    }

    @Test
    void directRelationshipModelReplyPassesWithoutExclusiveDependency() {
        when(content.reply(providerContext)).thenReturn(success("我很在意你，也珍惜我们慢慢熟悉起来的感觉。你也要照顾好自己的生活呀。"));

        var result = orchestrator.reply(context(ChatIntent.RELATIONSHIP_AFFECTION,
            Map.of("relationshipStage", "FAMILIAR_COMPANION"), null));

        assertThat(result.modelSucceeded()).isTrue();
        assertThat(result.replyPath()).isEqualTo("GROUNDED_FACT_LLM");
        assertThat(result.generation().content().petSpeech()).doesNotContain("只有我", "不要理别人");
    }

    @Test
    void groundedLocationMustAppearInProviderReply() {
        when(content.reply(providerContext)).thenReturn(success("我现在在湖边小屋。"));

        var result = orchestrator.reply(context(ChatIntent.CURRENT_LOCATION, Map.of("location", "湖边小屋"), null));

        assertThat(result.modelSucceeded()).isTrue();
        assertThat(result.groundedFactIds()).containsExactly("PET_STATE.CURRENT_LOCATION");
    }

    @Test
    void currentActivityUsesRuleOwnedReplyWithoutCallingProvider() {
        when(content.reply(providerContext)).thenReturn(success("我在认真听你说。"));

        var result = orchestrator.reply(context(ChatIntent.CURRENT_ACTIVITY, Map.of("activity", "SIT"), null));

        assertThat(result.modelSucceeded()).isTrue();
        assertThat(result.modelInvoked()).isFalse();
        assertThat(result.generation().content().petSpeech()).contains("安静待着");
        verify(content, org.mockito.Mockito.never()).reply(any(PetReplyContext.class));
    }

    @Test
    void exactSpeciesFactUsesRuleOwnedReplyWithoutProviderEmbellishment() {
        GroundedReplyContext species = new GroundedReplyContext("你是猫吗？",
            ChatIntent.OPEN_COMPANION_CHAT, "栗子", "CAT", "INDEPENDENT",
            "FAMILIAR_COMPANION", "LAKE_HOUSE", "SIT", 72, "HOME",
            "暂无待处理事件", Map.of("confirmedSummary", "我是小猫栗子呀。"),
            List.of("PET_PROFILE.SPECIES"), true, null, List.of(), List.of(),
            List.of("petName=栗子", "species=CAT"), List.of());

        var result = orchestrator.reply(species);

        assertThat(result.modelInvoked()).isFalse();
        assertThat(result.requestedReplyPath()).isEqualTo("GROUNDED_FACT_RULE");
        assertThat(result.replyPath()).isEqualTo("HARD_FACT");
        assertThat(result.generation().content().petSpeech()).isEqualTo("我是小猫栗子呀。");
        verify(content, org.mockito.Mockito.never()).reply(any(PetReplyContext.class));
    }

    @Test
    void outputSafetyFailureNeverReturnsRejectedProviderTextAsSuccess() {
        when(content.reply(providerContext)).thenReturn(fallback("OUTPUT_SAFETY_VIOLENCE", "原始不安全输出"));

        assertThatThrownBy(() -> orchestrator.reply(context(ChatIntent.RELATIONSHIP_AFFECTION,
            Map.of("relationshipStage", "FAMILIAR_COMPANION"), null)))
            .isInstanceOf(com.virtualaipet.api.ApiException.class);
    }

    @Test
    void finalTruncationUsesAnExplicitProviderErrorCode() {
        when(content.reply(providerContext)).thenReturn(fallback("OUTPUT_TRUNCATED", "截断内容"));

        assertThatThrownBy(() -> orchestrator.reply(context(ChatIntent.RELATIONSHIP_AFFECTION,
            Map.of("relationshipStage", "FAMILIAR_COMPANION"), null)))
            .isInstanceOf(com.virtualaipet.api.ApiException.class)
            .satisfies(error -> assertThat(((com.virtualaipet.api.ApiException) error).code())
                .isEqualTo("CHAT_PROVIDER_OUTPUT_TRUNCATED"));
    }

    @Test
    void storyActionFactsAreRuleOwnedAndSkipTheProvider() {
        StoryActionResult action = new StoryActionResult(true, "OUTING", "MIST_FOREST", "WALK",
            List.of("petDecision=CAREFUL_OBSERVE"), "我会小心一点，不走太远。");
        when(content.reply(providerContext)).thenReturn(success("好，我会小心一点，不走太远。"));

        var result = orchestrator.reply(context(ChatIntent.EVENT_ADVICE,
            Map.of("petDecision", "CAREFUL_OBSERVE"), action));

        assertThat(result.replyPath()).isEqualTo("EVENT");
        assertThat(result.modelInvoked()).isFalse();
        assertThat(action.newStage()).isEqualTo("OUTING");
        assertThat(action.newLocation()).isEqualTo("MIST_FOREST");
    }

    private GroundedReplyContext context(ChatIntent intent, Map<String, String> facts, StoryActionResult action) {
        List<String> ids = intent == ChatIntent.CURRENT_LOCATION
            ? List.of("PET_STATE.CURRENT_LOCATION") : intent == ChatIntent.EVENT_ADVICE
            ? List.of("STORY_ACTION.1") : List.of("PET_RELATIONSHIP.STAGE");
        String activity = intent == ChatIntent.CURRENT_ACTIVITY ? facts.getOrDefault("activity", "SIT") : "WALK";
        return new GroundedReplyContext(intent == ChatIntent.RELATIONSHIP_REASSURANCE ? "你是不是不喜欢我？" : "你爱我吗？",
            intent, "栗子", "PET", "INDEPENDENT", "FAMILIAR_COMPANION", "MIST_FOREST", activity, 72,
            "OUTING", "准备前往树林", facts, ids, true, action, List.of("主人喜欢雨天"),
            List.of("USER: 你在哪里"), List.of("petName=栗子", "species=PET"),
            facts.containsValue("UNKNOWN") ? List.of("time") : List.of());
    }

    private GenerationResult success(String speech) {
        return GenerationResult.success(new PetGeneratedContent(speech, speech, speech, "WARM", "IDLE"),
            "fake", new GenerationUsage(10, 5, 15, 0));
    }

    private GenerationResult fallback(String reason, String speech) {
        return GenerationResult.fallback(new PetGeneratedContent(speech, speech, speech, "WARM", "IDLE"), reason);
    }
}
