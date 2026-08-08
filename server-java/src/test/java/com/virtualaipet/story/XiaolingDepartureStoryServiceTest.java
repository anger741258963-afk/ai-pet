package com.virtualaipet.story;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class XiaolingDepartureStoryServiceTest {
    private final XiaolingDepartureStoryService service = new XiaolingDepartureStoryService(null, new ObjectMapper(), null);

    @Test
    void recognizesAllFourAdviceTypesWithoutTreatingOrdinaryChatAsAdvice() {
        assertThat(service.classifyAdvice("陪它回树林吧")).isEqualTo("ACCOMPANY_TO_FOREST");
        assertThat(service.classifyAdvice("让它留在我们附近")).isEqualTo("OFFER_NEARBY_HOME");
        assertThat(service.classifyAdvice("它可能还没准备好，再等等")).isEqualTo("WAIT_MORE");
        assertThat(service.classifyAdvice("你自己决定，我相信你的判断")).isEqualTo("FOLLOW_YOUR_JUDGMENT");
        assertThat(service.classifyAdvice("不要送它回树林，让它留在小屋附近")).isEqualTo("OFFER_NEARBY_HOME");
        assertThat(service.classifyAdvice("今天风有点凉")).isNull();
    }

    @Test
    void appliesHardConstraintsBeforeAdviceAndRelationship() {
        assertThat(service.determineResult("ACCOMPANY_TO_FOREST", "RESCUE_HOME", 50, false)).isEqualTo("CONTINUE_RECOVERY");
        assertThat(service.determineResult("WAIT_MORE", "RESCUE_HOME", 50, true)).isEqualTo("CONTINUE_RECOVERY");
        assertThat(service.determineResult("ACCOMPANY_TO_FOREST", "RESCUE_HOME", 30, true)).isEqualTo("RETURN_TO_FOREST");
    }

    @Test
    void cannotForceNearbyHomeWhenD02OrRelationshipDoesNotAllowIt() {
        assertThat(service.determineResult("OFFER_NEARBY_HOME", "OBSERVE_FROM_DISTANCE", 90, true)).isEqualTo("RETURN_TO_FOREST");
        assertThat(service.determineResult("OFFER_NEARBY_HOME", "RESCUE_HOME", 29, true)).isEqualTo("RETURN_TO_FOREST");
        assertThat(service.determineResult("OFFER_NEARBY_HOME", "RESCUE_HOME", 30, true)).isEqualTo("STAY_NEAR_LAKE_HOUSE");
    }

    @Test
    void judgmentIsStableForIdenticalInputs() {
        String first = service.determineResult("FOLLOW_YOUR_JUDGMENT", "HELP_AT_FOREST", 30, true);
        assertThat(service.determineResult("FOLLOW_YOUR_JUDGMENT", "HELP_AT_FOREST", 30, true)).isEqualTo(first);
    }

    @Test
    void followJudgmentAndRecoveryRemainDeterministicAcrossEveryResultBranch() {
        assertThat(service.determineResult("FOLLOW_YOUR_JUDGMENT", "RESCUE_HOME", 10, true))
            .isEqualTo("CONTINUE_RECOVERY");
        assertThat(service.determineResult("FOLLOW_YOUR_JUDGMENT", "RESCUE_HOME", 30, true))
            .isEqualTo("RETURN_TO_FOREST");
        assertThat(service.determineResult("WAIT_MORE", "OBSERVE_FROM_DISTANCE", 90, false))
            .isEqualTo("CONTINUE_RECOVERY");
    }

    @Test
    void nearbyHomeNeverOverridesTheDistanceBranchEvenWhenTheRelationshipIsHigh() {
        assertThat(service.determineResult("OFFER_NEARBY_HOME", "OBSERVE_FROM_DISTANCE", 999, true))
            .isNotEqualTo("STAY_NEAR_LAKE_HOUSE");
    }
}
