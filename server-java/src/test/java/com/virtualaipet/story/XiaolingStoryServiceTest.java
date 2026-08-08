package com.virtualaipet.story;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class XiaolingStoryServiceTest {
    private final XiaolingStoryService service = new XiaolingStoryService(null, new ObjectMapper(), null, 60, 60);

    @Test
    void normalizesAdviceWithoutTreatingOrdinaryChatAsAdvice() {
        assertThat(service.classifyAdvice("把它带回来照顾吧")).isEqualTo(XiaolingStoryService.Advice.TAKE_HOME);
        assertThat(service.classifyAdvice("先给它留点水和吃的，别吓到它")).isEqualTo(XiaolingStoryService.Advice.HELP_ON_SITE);
        assertThat(service.classifyAdvice("先别碰它，保持距离")).isEqualTo(XiaolingStoryService.Advice.KEEP_DISTANCE);
        assertThat(service.classifyAdvice("你自己决定")).isEqualTo(XiaolingStoryService.Advice.FOLLOW_YOUR_JUDGMENT);
        assertThat(service.classifyAdvice("今天的风有点凉")).isNull();
    }

    @Test
    void keepsExplicitDistanceBoundaryAndUsesStableDeterministicChoices() {
        var cautious = new XiaolingStoryService.PetContext(1, "PET_A", "CAT", 1,
            "{\"COURAGE\":48,\"CAUTION\":82,\"ATTACHMENT\":45}", 90, 50);
        var caring = new XiaolingStoryService.PetContext(2, "PET_B", "DOG", 1,
            "{\"COURAGE\":70,\"CAUTION\":30,\"ATTACHMENT\":80}", 90, 50);
        assertThat(service.determineDecision(caring, XiaolingStoryService.Advice.KEEP_DISTANCE))
            .isNotEqualTo(XiaolingStoryService.Decision.RESCUE_HOME);
        assertThat(service.determineDecision(caring, XiaolingStoryService.Advice.TAKE_HOME))
            .isEqualTo(XiaolingStoryService.Decision.RESCUE_HOME);
        assertThat(service.determineDecision(cautious, XiaolingStoryService.Advice.TAKE_HOME))
            .isEqualTo(XiaolingStoryService.Decision.HELP_AT_FOREST);
        assertThat(service.determineDecision(caring, XiaolingStoryService.Advice.HELP_ON_SITE))
            .isEqualTo(XiaolingStoryService.Decision.HELP_AT_FOREST);
    }
}
