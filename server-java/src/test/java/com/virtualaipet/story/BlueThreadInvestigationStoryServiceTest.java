package com.virtualaipet.story;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class BlueThreadInvestigationStoryServiceTest {
    private final BlueThreadInvestigationStoryService service = new BlueThreadInvestigationStoryService(null, new ObjectMapper(), null);

    @Test
    void recognizesFourAdviceTypesAndPrioritizesNegation() {
        assertThat(service.classifyAdvice("顺着线看看通向哪里")).isEqualTo("FOLLOW_THE_TRACE");
        assertThat(service.classifyAdvice("别碰它，先拍下来记住位置")).isEqualTo("OBSERVE_AND_MARK");
        assertThat(service.classifyAdvice("先别动它，让它保持原样")).isEqualTo("LEAVE_UNTOUCHED");
        assertThat(service.classifyAdvice("按你的判断来")).isEqualTo("FOLLOW_YOUR_JUDGMENT");
        assertThat(service.classifyAdvice("不要顺着线继续找")).isEqualTo("LEAVE_UNTOUCHED");
        assertThat(service.classifyAdvice("今天湖边风很轻")).isNull();
    }

    @Test
    void explicitAdviceProducesOnlyItsAllowedInvestigationMode() {
        assertThat(service.decide("FOLLOW_THE_TRACE", "{}")).isEqualTo("FOLLOW_TRACE_CAREFULLY");
        assertThat(service.decide("OBSERVE_AND_MARK", "{}")).isEqualTo("DOCUMENT_WITHOUT_TOUCHING");
        assertThat(service.decide("LEAVE_UNTOUCHED", "{}")).isEqualTo("PRESERVE_SITE_AND_RETURN");
    }

    @Test
    void judgmentUsesPersonalityWithoutRandomness() {
        String curious = "{\"CURIOSITY\":70,\"COURAGE\":60,\"CAUTION\":25}";
        String cautious = "{\"CURIOSITY\":35,\"COURAGE\":30,\"CAUTION\":80}";
        assertThat(service.decide("FOLLOW_YOUR_JUDGMENT", curious)).isEqualTo("FOLLOW_TRACE_CAREFULLY");
        assertThat(service.decide("FOLLOW_YOUR_JUDGMENT", cautious)).isEqualTo("PRESERVE_SITE_AND_RETURN");
        assertThat(service.decide("FOLLOW_YOUR_JUDGMENT", cautious)).isEqualTo("PRESERVE_SITE_AND_RETURN");
    }

    @Test
    void neutralPersonalityDefaultsToDocumentingWithoutTouching() {
        assertThat(service.decide("FOLLOW_YOUR_JUDGMENT", "{\"CURIOSITY\":50,\"COURAGE\":50,\"CAUTION\":50}"))
            .isEqualTo("DOCUMENT_WITHOUT_TOUCHING");
    }
}
