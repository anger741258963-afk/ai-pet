package com.virtualaipet.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class AiProviderRetryTest {
    @ParameterizedTest
    @EnumSource(value = FakePetContentGenerator.Mode.class, names = {"TIMEOUT_THEN_SUCCESS", "NETWORK_ERROR_THEN_SUCCESS", "HTTP_429_THEN_SUCCESS", "HTTP_503_THEN_SUCCESS"})
    void retryableFailureRetriesOnce(FakePetContentGenerator.Mode mode) {
        FakePetContentGenerator fake = new FakePetContentGenerator(mode);
        var result = new PetContentService(fake, "fake").reply(context());
        assertThat(result.status()).isEqualTo("SUCCESS"); assertThat(fake.invokeCount.get()).isEqualTo(2);
    }
    @ParameterizedTest
    @EnumSource(value = FakePetContentGenerator.Mode.class, names = {"TIMEOUT_ALWAYS", "NETWORK_ERROR_ALWAYS", "HTTP_503_ALWAYS", "EMPTY_REPLY"})
    void retryableFailureFallsBackAfterTwoAttempts(FakePetContentGenerator.Mode mode) {
        FakePetContentGenerator fake = new FakePetContentGenerator(mode);
        assertThat(new PetContentService(fake, "fake").reply(context()).status()).isEqualTo("FALLBACK"); assertThat(fake.invokeCount.get()).isEqualTo(2);
    }
    @ParameterizedTest
    @EnumSource(value = FakePetContentGenerator.Mode.class, names = {"HTTP_400","HTTP_401","HTTP_403","HTTP_404","INVALID_JSON","INVALID_STRUCTURE","FACT_CONFLICT","SAFETY_CONFLICT"})
    void nonRetryableFailureCallsProviderOnce(FakePetContentGenerator.Mode mode) {
        FakePetContentGenerator fake = new FakePetContentGenerator(mode);
        assertThat(new PetContentService(fake, "fake").reply(context()).status()).isEqualTo("FALLBACK"); assertThat(fake.invokeCount.get()).isEqualTo(1);
    }
    @ParameterizedTest
    @EnumSource(value = FakePetContentGenerator.Mode.class, names = {"TRUNCATED_THEN_SUCCESS", "TRUNCATED_ALWAYS"})
    void truncationRetriesOnceWithTheTaskBudgetDoubled(FakePetContentGenerator.Mode mode) {
        FakePetContentGenerator fake = new FakePetContentGenerator(mode);
        var result = new PetContentService(fake, "fake").reply(context());

        assertThat(fake.invokeCount.get()).isEqualTo(2);
        assertThat(fake.receivedOptions).extracting(AiProviderRequestOptions::maxOutputTokens).containsExactly(1024, 2048);
        assertThat(fake.receivedOptions).extracting(AiProviderRequestOptions::thinkingEnabled).containsOnly(false);
        assertThat(result.status()).isEqualTo(mode == FakePetContentGenerator.Mode.TRUNCATED_THEN_SUCCESS ? "SUCCESS" : "FALLBACK");
        assertThat(result.failureReason()).isEqualTo(mode == FakePetContentGenerator.Mode.TRUNCATED_ALWAYS ? "OUTPUT_TRUNCATED" : null);
    }
    private com.virtualaipet.ai.AiModels.PetReplyContext context() { return new PetContentService(new FakePetContentGenerator(FakePetContentGenerator.Mode.SUCCESS), "fake").replyContext("小满","CAT","{}","50","LAKE_HOUSE","SIT","HOME_IDLE","暂无待处理事件",List.of(),List.of(),"今天累了",90,"我听见啦。"); }
}
