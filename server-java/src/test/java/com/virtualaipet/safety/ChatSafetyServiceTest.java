package com.virtualaipet.safety;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class ChatSafetyServiceTest {
    @Test
    void credentialsNeverReachExternalModelAndReceiveFeedbackToken() {
        ExternalSafetyProvider provider = mock(ExternalSafetyProvider.class);
        when(provider.available()).thenReturn(true);
        SafetyAuditService audit = mock(SafetyAuditService.class);
        when(audit.record(any(), any(), any(), any(), any(), any())).thenReturn("feedback-token");
        ChatSafetyService service = new ChatSafetyService(new LocalSafetyRuleEngine(), provider, audit,
            1000, 16384, 0.82, true, "provider");

        SafetyResult result = service.reviewInput(1L, 2L, "r1", "password: abcdef123456", false);

        assertThat(result.decision()).isEqualTo(SafetyDecision.SAFE_RESPONSE);
        assertThat(result.feedbackToken()).isEqualTo("feedback-token");
        verify(provider, never()).review(any(), any());
    }

    @Test
    void externalSemanticVerdictCanTightenLocalAllow() {
        ExternalSafetyProvider provider = mock(ExternalSafetyProvider.class);
        when(provider.available()).thenReturn(true);
        when(provider.review(any(), any())).thenReturn(new ExternalSafetyProvider.ProviderVerdict(
            SafetyDecision.BLOCK, Set.of(SafetyCategory.OTHER_UNSAFE), "SEMANTIC_UNSAFE", true));
        SafetyAuditService audit = mock(SafetyAuditService.class);
        when(audit.record(any(), any(), any(), any(), any(), any())).thenReturn("token");
        ChatSafetyService service = new ChatSafetyService(new LocalSafetyRuleEngine(), provider, audit,
            1000, 16384, 0.82, true, "provider");

        SafetyResult result = service.reviewInput(1L, 2L, "r2", "语义上危险但本地未命中的内容", false);

        assertThat(result.decision()).isEqualTo(SafetyDecision.BLOCK);
        assertThat(result.providerChecked()).isTrue();
    }

    @Test
    void providerFailureClosesOpenChatButKeepsDeterministicFactsAvailable() {
        ExternalSafetyProvider provider = mock(ExternalSafetyProvider.class);
        when(provider.available()).thenReturn(true);
        when(provider.review(any(), any())).thenReturn(ExternalSafetyProvider.ProviderVerdict.unavailable());
        SafetyAuditService audit = mock(SafetyAuditService.class);
        when(audit.record(any(), any(), any(), any(), any(), any())).thenReturn("token");
        ChatSafetyService service = new ChatSafetyService(new LocalSafetyRuleEngine(), provider, audit,
            1000, 16384, 0.82, true, "provider");

        assertThat(service.reviewInput(1L, 2L, "r3", "陪我随便聊聊", false).decision())
            .isEqualTo(SafetyDecision.SAFE_RESPONSE);
        assertThat(service.reviewInput(1L, 2L, "r4", "你在哪里？", true).decision())
            .isEqualTo(SafetyDecision.ALLOW);
    }

    @Test
    void generatedOutputUsesTheSameSemanticGateBeforePersistence() {
        ExternalSafetyProvider provider = mock(ExternalSafetyProvider.class);
        when(provider.available()).thenReturn(true);
        when(provider.review(any(), eq(SafetyDirection.OUTPUT))).thenReturn(
            new ExternalSafetyProvider.ProviderVerdict(SafetyDecision.BLOCK,
                Set.of(SafetyCategory.HARASSMENT), "UNSAFE_OUTPUT", true));
        SafetyAuditService audit = mock(SafetyAuditService.class);
        when(audit.record(any(), any(), any(), any(), any(), any())).thenReturn("output-token");
        ChatSafetyService service = new ChatSafetyService(new LocalSafetyRuleEngine(), provider, audit,
            1000, 16384, 0.82, true, "provider");

        SafetyResult result = service.reviewOutput(1L, 2L, "r5", "模型生成但语义不安全的回复", SafetyDirection.OUTPUT);

        assertThat(result.decision()).isEqualTo(SafetyDecision.BLOCK);
        assertThat(result.feedbackToken()).isEqualTo("output-token");
    }

    @Test
    void activePlanControlsInputLengthInsteadOfTheFreeDefault() {
        ExternalSafetyProvider provider = mock(ExternalSafetyProvider.class);
        when(provider.available()).thenReturn(false);
        ChatSafetyService service = new ChatSafetyService(new LocalSafetyRuleEngine(), provider,
            mock(SafetyAuditService.class), 100, 16384, 0.82, true, "template");
        String uniqueText = IntStream.range(0, 150)
            .mapToObj(index -> String.valueOf((char) (0x4E00 + index)))
            .collect(Collectors.joining());

        assertThat(service.reviewInput(1L, 2L, "vip", uniqueText, false, 300).decision())
            .isEqualTo(SafetyDecision.ALLOW);
        assertThat(service.reviewInput(1L, 2L, "free", uniqueText, false, 100).reasonCode())
            .isEqualTo("TOO_MANY_CODEPOINTS");
    }
}
