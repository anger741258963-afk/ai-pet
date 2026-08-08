package com.virtualaipet.ai;

import com.virtualaipet.ai.AiModels.DiaryGenerationContext;
import com.virtualaipet.ai.AiModels.EventNarrationContext;
import com.virtualaipet.ai.AiModels.GenerationResult;
import com.virtualaipet.ai.AiModels.GenerationUsage;
import com.virtualaipet.ai.AiModels.PetGeneratedContent;
import com.virtualaipet.ai.AiModels.PetReplyContext;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.transaction.support.TransactionSynchronizationManager;

final class FakePetContentGenerator implements PetContentGenerator {
    enum Mode { SUCCESS, TIMEOUT_THEN_SUCCESS, TIMEOUT_ALWAYS, NETWORK_ERROR_THEN_SUCCESS,
        NETWORK_ERROR_ALWAYS, HTTP_400, HTTP_401, HTTP_403, HTTP_404, HTTP_429_THEN_SUCCESS,
        HTTP_503_THEN_SUCCESS, HTTP_503_ALWAYS, INVALID_JSON, EMPTY_REPLY, INVALID_STRUCTURE,
        FACT_CONFLICT, SAFETY_CONFLICT, TRUNCATED_THEN_SUCCESS, TRUNCATED_ALWAYS }
    final Mode mode;
    final AtomicInteger invokeCount = new AtomicInteger();
    final CopyOnWriteArrayList<Boolean> transactionActive = new CopyOnWriteArrayList<>();
    final CopyOnWriteArrayList<PetReplyContext> received = new CopyOnWriteArrayList<>();
    final CopyOnWriteArrayList<AiProviderRequestOptions> receivedOptions = new CopyOnWriteArrayList<>();
    FakePetContentGenerator(Mode mode) { this.mode = mode; }
    @Override public GenerationResult generateReply(PetReplyContext context) {
        int call = invokeCount.incrementAndGet(); transactionActive.add(TransactionSynchronizationManager.isActualTransactionActive()); received.add(context);
        String error = switch (mode) {
            case TIMEOUT_THEN_SUCCESS, TIMEOUT_ALWAYS -> "TIMEOUT";
            case NETWORK_ERROR_THEN_SUCCESS, NETWORK_ERROR_ALWAYS -> "NETWORK_ERROR";
            case HTTP_429_THEN_SUCCESS -> "RATE_LIMITED";
            case HTTP_503_THEN_SUCCESS, HTTP_503_ALWAYS -> "PROVIDER_5XX";
            case HTTP_400 -> "BAD_REQUEST"; case HTTP_401 -> "AUTHENTICATION_ERROR"; case HTTP_403 -> "FORBIDDEN"; case HTTP_404 -> "NOT_FOUND";
            case INVALID_JSON -> "INVALID_JSON"; case EMPTY_REPLY -> "EMPTY_REPLY"; case INVALID_STRUCTURE -> "INVALID_STRUCTURE";
            case FACT_CONFLICT -> "FACT_CONFLICT"; case SAFETY_CONFLICT -> "SAFETY_CONFLICT";
            case TRUNCATED_THEN_SUCCESS, TRUNCATED_ALWAYS -> "OUTPUT_TRUNCATED"; default -> null;
        };
        boolean thenSuccess = mode.name().endsWith("_THEN_SUCCESS") && call == 2;
        if (error != null && !thenSuccess) return GenerationResult.fallback(context.fallback(), error);
        return GenerationResult.success(new PetGeneratedContent("好", "我在这里陪你。", "我在这里陪你。", "WARM", "IDLE"), "fake", new GenerationUsage(13, 7, 20, 3));
    }
    @Override public GenerationResult generateReply(PetReplyContext context, AiProviderRequestOptions options) {
        receivedOptions.add(options); return generateReply(context);
    }
    @Override public GenerationResult generateEventNarration(EventNarrationContext c) { return GenerationResult.fallback(c.fallback(), "UNUSED"); }
    @Override public GenerationResult generateDiary(DiaryGenerationContext c) { return GenerationResult.fallback(c.fallback(), "UNUSED"); }
}
