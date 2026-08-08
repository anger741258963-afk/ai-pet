package com.virtualaipet.outing;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class PetOutingDecisionServiceTest {
    private final PetOutingDecisionService service = new PetOutingDecisionService(new ObjectMapper());

    @Test
    void lowEnergyStaysHome() {
        var decision = service.decide("{\"CURIOSITY\":90,\"COURAGE\":90,\"CAUTION\":20}", 15, 50,
            OutingAdviceType.FOLLOW_YOUR_JUDGMENT);

        assertThat(decision.decision()).isEqualTo(OutingDecision.STAY_HOME);
    }

    @Test
    void carefulAdviceLeadsToCarefulObserve() {
        var decision = service.decide("{\"CURIOSITY\":65,\"COURAGE\":48,\"CAUTION\":55}", 100, 50,
            OutingAdviceType.EXPLORE_CAREFULLY);

        assertThat(decision.decision()).isEqualTo(OutingDecision.CAREFUL_OBSERVE);
    }

    @Test
    void highCuriosityAndCourageCanDeepExplore() {
        var decision = service.decide("{\"CURIOSITY\":86,\"COURAGE\":78,\"CAUTION\":35}", 90, 55,
            OutingAdviceType.FOLLOW_YOUR_JUDGMENT);

        assertThat(decision.decision()).isEqualTo(OutingDecision.DEEP_EXPLORE);
    }

    @Test
    void sameInputIsStable() {
        var first = service.decide("{\"CURIOSITY\":86,\"COURAGE\":78,\"CAUTION\":35}", 90, 55,
            OutingAdviceType.FOLLOW_YOUR_JUDGMENT);
        var second = service.decide("{\"CURIOSITY\":86,\"COURAGE\":78,\"CAUTION\":35}", 90, 55,
            OutingAdviceType.FOLLOW_YOUR_JUDGMENT);

        assertThat(second).isEqualTo(first);
    }
}
