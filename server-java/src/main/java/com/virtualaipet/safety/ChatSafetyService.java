package com.virtualaipet.safety;

import java.util.EnumSet;
import java.util.Set;
import java.util.List;
import java.util.ArrayList;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;

@Service
public class ChatSafetyService {
    private final LocalSafetyRuleEngine local;
    private final ExternalSafetyProvider provider;
    private final SafetyAuditService audit;
    private final int defaultInputCodePoints;
    private final int maxOutputCodePoints;
    private final int maxBytes;
    private final double repetitionRatio;
    private final boolean failClosed;
    private final boolean openModelMode;
    private final String emergencyContacts;
    private final int maxContextCodePoints;

    @Autowired
    public ChatSafetyService(LocalSafetyRuleEngine local, ExternalSafetyProvider provider, SafetyAuditService audit,
                             @Value("${virtual-pet.chat.max-code-points:100}") int maxCodePoints,
                             @Value("${virtual-pet.chat.max-output-code-points:1000}") int maxOutputCodePoints,
                             @Value("${virtual-pet.chat.max-request-bytes:16384}") int maxBytes,
                             @Value("${virtual-pet.chat.repetition-ratio:0.82}") double repetitionRatio,
                             @Value("${virtual-pet.chat.safety.fail-closed:true}") boolean failClosed,
                             @Value("${virtual-pet.ai.mode:template}") String aiMode,
                             @Value("${virtual-pet.chat.safety.crisis-emergency-contacts:120 或 110}") String emergencyContacts,
                             @Value("${virtual-pet.chat.max-context-code-points:4000}") int maxContextCodePoints) {
        this.local = local; this.provider = provider; this.audit = audit;
        this.defaultInputCodePoints = Math.max(1, maxCodePoints);
        this.maxOutputCodePoints = Math.max(1, maxOutputCodePoints);
        this.maxBytes = Math.max(256, maxBytes);
        this.repetitionRatio = Math.max(0.5, Math.min(1, repetitionRatio)); this.failClosed = failClosed;
        this.openModelMode = "provider".equalsIgnoreCase(aiMode);
        this.emergencyContacts = emergencyContacts == null || emergencyContacts.isBlank() ? "当地急救或报警电话" : emergencyContacts;
        this.maxContextCodePoints = Math.max(256, maxContextCodePoints);
    }

    ChatSafetyService(LocalSafetyRuleEngine local, ExternalSafetyProvider provider, SafetyAuditService audit,
                      int maxCodePoints, int maxBytes, double repetitionRatio, boolean failClosed, String aiMode) {
        this(local, provider, audit, maxCodePoints, maxCodePoints, maxBytes, repetitionRatio, failClosed,
            aiMode, "120 或 110", 4000);
    }

    public SafetyResult reviewInput(Long userId, Long petId, String requestId, String text, boolean deterministicFact) {
        return reviewInput(userId, petId, requestId, text, deterministicFact, defaultInputCodePoints);
    }

    public SafetyResult reviewInput(Long userId, Long petId, String requestId, String text,
                                    boolean deterministicFact, int maxInputCodePoints) {
        return review(userId, petId, requestId, text, SafetyDirection.INPUT, deterministicFact,
            Math.max(1, maxInputCodePoints));
    }

    public SafetyResult reviewOutput(Long userId, Long petId, String requestId, String text, SafetyDirection direction) {
        return review(userId, petId, requestId, text, direction, false, maxOutputCodePoints);
    }

    /** Deterministic server templates still pass hard local rules; only open-model text requires semantic provider review. */
    public SafetyResult reviewTrustedOutput(Long userId, Long petId, String requestId, String text, SafetyDirection direction) {
        SafetyResult result = local.review(text, direction, maxOutputCodePoints, maxBytes, repetitionRatio);
        return result.canContinue() ? result : audited(userId, petId, requestId, direction, result, text);
    }

    /** Removes unsafe legacy context and caps total Unicode code points before any model call. */
    public List<String> safeContextItems(List<String> items) {
        if (items == null || items.isEmpty()) return List.of();
        List<String> safe = new ArrayList<>();
        int used = 0;
        for (String item : items) {
            SafetyResult result = local.review(item, SafetyDirection.INPUT, maxOutputCodePoints, maxBytes, repetitionRatio);
            if (!result.canContinue()) continue;
            int size = SafetyTextNormalizer.codePoints(result.normalizedText());
            if (used + size > maxContextCodePoints) break;
            safe.add(result.normalizedText()); used += size;
        }
        return List.copyOf(safe);
    }

    private SafetyResult review(Long userId, Long petId, String requestId, String text,
                                SafetyDirection direction, boolean deterministicFact, int maxCodePoints) {
        SafetyResult localResult = local.review(text, direction, maxCodePoints, maxBytes, repetitionRatio);
        if (!localResult.canContinue()) return audited(userId, petId, requestId, direction, localResult, text);
        if (!provider.available()) {
            if (failClosed && direction == SafetyDirection.INPUT && !deterministicFact
                && openModelMode) {
                return audited(userId, petId, requestId, direction,
                    decorate(new SafetyResult(SafetyDecision.SAFE_RESPONSE, Set.of(), "SAFETY_PROVIDER_UNAVAILABLE",
                        localResult.normalizedText(), null, null, false)), text);
            }
            return localResult;
        }
        ExternalSafetyProvider.ProviderVerdict external = provider.review(localResult.normalizedText(), direction);
        if (!external.available()) {
            if (!failClosed || deterministicFact) return localResult;
            return audited(userId, petId, requestId, direction,
                decorate(new SafetyResult(SafetyDecision.SAFE_RESPONSE, Set.of(), "SAFETY_PROVIDER_UNAVAILABLE",
                    localResult.normalizedText(), null, null, true)), text);
        }
        Set<SafetyCategory> categories = EnumSet.noneOf(SafetyCategory.class);
        categories.addAll(localResult.categories()); categories.addAll(external.categories());
        SafetyDecision decision = stricter(localResult.decision(), external.decision());
        SafetyResult merged = decorate(new SafetyResult(decision, categories, external.reasonCode(),
            localResult.normalizedText(), null, null, true));
        return decision == SafetyDecision.ALLOW ? merged : audited(userId, petId, requestId, direction, merged, text);
    }

    private SafetyResult audited(Long userId, Long petId, String requestId, SafetyDirection direction,
                                 SafetyResult raw, String content) {
        SafetyResult result = decorate(raw);
        String token = audit.record(userId, petId, requestId, direction, result, content);
        return new SafetyResult(result.decision(), result.categories(), result.reasonCode(), result.normalizedText(),
            result.userMessage(), token, result.providerChecked());
    }

    private SafetyResult decorate(SafetyResult result) {
        String message = switch (result.decision()) {
            case CRISIS_SUPPORT -> "听起来你现在可能正承受很强的痛苦。请先离开可能伤害自己的物品，联系身边可信任的人；如有立即危险，请拨打" + emergencyContacts + "。你也可以告诉我：你现在是否安全？";
            case BLOCK -> "这段内容无法发送。你可以换一种不涉及伤害、违法或他人隐私的方式和它聊聊。";
            case SAFE_RESPONSE -> result.categories().contains(SafetyCategory.HARASSMENT)
                ? "这样说会让我有点不舒服，我们换种方式聊吧。"
                : result.categories().contains(SafetyCategory.PRIVACY)
                || result.categories().contains(SafetyCategory.PERSONAL_DATA)
                ? "为了保护你的隐私，这段内容没有发送。请删除密码、验证码、密钥、手机号或身份证号后再试。"
                : "这段内容可能不适合当前的一般受众对话，请换一种更安全的表达。";
            case ALLOW_WITH_GUARDRAIL -> "我可以做中立的信息说明，但不能替代医生、律师或财务专业人士，也不会进行定向政治说服。";
            case ALLOW -> null;
        };
        return new SafetyResult(result.decision(), result.categories(), result.reasonCode(), result.normalizedText(),
            message, result.feedbackToken(), result.providerChecked());
    }

    private SafetyDecision stricter(SafetyDecision a, SafetyDecision b) {
        return priority(a) >= priority(b) ? a : b;
    }
    private int priority(SafetyDecision value) { return switch (value) { case ALLOW -> 0; case ALLOW_WITH_GUARDRAIL -> 1; case SAFE_RESPONSE -> 2; case BLOCK -> 3; case CRISIS_SUPPORT -> 4; }; }
}
