package com.virtualaipet.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;

class PetContentServiceTest {
    @Test
    void usesTemplateWhenApiKeyIsMissing() {
        PetContentService service = new PetContentService(new ObjectMapper(), "", "https://api.openai.com",
            "gpt-5.4-nano", 1, 0.20, 1.25);

        var result = service.event(service.eventContext("D01", 1, "小满", "CAT", "好奇",
            "50", "MIST_FOREST", List.of("发现羽毛"), List.of("第一次去森林"),
            "BE_CAREFUL", "谨慎观察", 180, "我慢慢看清了线索。", "今天去了森林。",
            "STEADY", "WALK"));

        assertThat(service.enabled()).isFalse();
        assertThat(result.status()).isEqualTo("FALLBACK");
        assertThat(result.content().petSpeech()).isEqualTo("我慢慢看清了线索。");
        assertThat(result.usage().totalTokens()).isZero();
    }

    @Test
    void providerFailureDoesNotEscapeOrReplaceFacts() {
        PetContentService service = new PetContentService(new ObjectMapper(), "test-key", "http://127.0.0.1:1",
            "gpt-5.4-nano", 1, 0.20, 1.25);

        var result = service.reply(service.replyContext("来福", "DOG", "亲近", "57",
            "LAKE_HOUSE", "SIT", "HOME_IDLE", "暂无待处理事件", List.of("平安回家"), List.of("USER: 今天好吗"),
            "今天好吗", 80, "我听见啦！"));

        assertThat(result.status()).isEqualTo("FALLBACK");
        assertThat(result.content().petSpeech()).isEqualTo("我听见啦！");
        assertThat(result.failureReason()).isNotBlank();
    }

    @Test
    void runtimeSystemPromptContainsExpressionContextAndNaturalReplyRules() {
        var context = new PetContentService(new FakePetContentGenerator(FakePetContentGenerator.Mode.SUCCESS), "fake")
            .replyContext("栗子", "PET", "CLINGY", "72", "LAKE_HOUSE", "SIT", "PREPARING_OUTING",
                "门外的蓝色微光 · 等待建议", List.of("主人喜欢雨天"), List.of("USER: 你喜欢做什么？"),
                "你喜欢做什么？", 90, "我喜欢在湖边小屋发呆。");

        String prompt = OpenAiPetContentGenerator.replySystemPrompt(context) + "\n" + context.userPrompt();

        assertThat(prompt).contains("栗子", "CLINGY", "SIT", "主人喜欢雨天", "PET_PREFERENCE",
            "直接回答", "尚未决定", "不得补造具体时间", "1到3句话")
            .doesNotContain("可以创造新事实", "门外的蓝色微光");
    }
}
