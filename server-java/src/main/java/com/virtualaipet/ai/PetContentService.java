package com.virtualaipet.ai;

import com.virtualaipet.ai.AiModels.EventNarrationContext;
import com.virtualaipet.ai.AiModels.DiaryGenerationContext;
import com.virtualaipet.ai.AiModels.GenerationResult;
import com.virtualaipet.ai.AiModels.PetGeneratedContent;
import com.virtualaipet.ai.AiModels.PetReplyContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.virtualaipet.safety.ChatSafetyService;
import com.virtualaipet.safety.SafetyDirection;
import com.virtualaipet.chat.ChatIntent;
import com.virtualaipet.chat.GroundedReplyContext;
import com.virtualaipet.chat.PetChatPromptBuilder;
import com.virtualaipet.analytics.ProviderCallRecorder;

@Service
public class PetContentService {
    private final PetContentGenerator generator;
    private final boolean enabled;
    private final String model;
    private final String mode;
    private final boolean available;
    private volatile String lastErrorCategory;
    private volatile int lastAttemptCount;
    private final ChatSafetyService safety;
    private final PetChatPromptBuilder chatPrompts = new PetChatPromptBuilder();
    private final ProviderCallRecorder providerCalls;
    private final AiTokenBudgetPolicy tokenBudgets;

    @Autowired
    public PetContentService(ObjectMapper json,
                             @Value("${virtual-pet.ai.mode:template}") String mode,
                             @Value("${virtual-pet.ai.api-key:}") String apiKey,
                             @Value("${virtual-pet.ai.base-url:https://api.deepseek.com}") String baseUrl,
                             @Value("${virtual-pet.ai.model:deepseek-v4-flash}") String model,
                             @Value("${virtual-pet.ai.timeout-ms:10000}") int timeoutMs,
                             @Value("${virtual-pet.ai.temperature:0.7}") double temperature,
                             @Value("${virtual-pet.ai.input-usd-per-million:0}") double inputRate,
                             @Value("${virtual-pet.ai.output-usd-per-million:0}") double outputRate,
                             ChatSafetyService safety, ProviderCallRecorder providerCalls, AiTokenBudgetPolicy tokenBudgets) {
        this.mode = "provider".equalsIgnoreCase(mode) ? "PROVIDER" : "TEMPLATE";
        this.available = "PROVIDER".equals(this.mode) && apiKey != null && !apiKey.isBlank()
            && baseUrl != null && !baseUrl.isBlank() && model != null && !model.isBlank();
        this.enabled = available;
        this.model = model;
        this.safety = safety;
        this.providerCalls = providerCalls;
        this.tokenBudgets = tokenBudgets;
        this.generator = available
            ? new OpenAiPetContentGenerator(json, apiKey, baseUrl, model,
                Duration.ofMillis(Math.max(1000, timeoutMs)), tokenBudgets,
                Math.max(0, Math.min(1.5, temperature)), inputRate, outputRate)
            : new TemplatePetContentGenerator();
    }

    /** Kept for existing unit tests and direct construction. */
    public PetContentService(ObjectMapper json, String apiKey, String baseUrl, String model,
                             int timeoutSeconds, double inputRate, double outputRate) {
        this.generator = apiKey == null || apiKey.isBlank() ? new TemplatePetContentGenerator()
            : new OpenAiPetContentGenerator(json, apiKey, baseUrl, model, Duration.ofSeconds(Math.max(1, timeoutSeconds)),
                200, 0.7, inputRate, outputRate);
        this.mode = apiKey == null || apiKey.isBlank() ? "TEMPLATE" : "PROVIDER";
        this.available = "PROVIDER".equals(this.mode);
        this.enabled = available;
        this.model = model;
        this.safety = null;
        this.providerCalls = null;
        this.tokenBudgets = null;
    }

    // Test-only constructor: production still selects providers from configuration.
    PetContentService(PetContentGenerator generator, String model) {
        this.generator = generator;
        this.enabled = true;
        this.available = true;
        this.mode = "PROVIDER";
        this.model = model;
        this.safety = null;
        this.providerCalls = null;
        this.tokenBudgets = null;
    }

    public GenerationResult event(EventNarrationContext context) {
        return moderate(generator.generateEventNarration(context, options(AiTaskType.COMPLEX_REASONING)), context.fallback(), SafetyDirection.PROACTIVE);
    }

    public GenerationResult reply(PetReplyContext context) {
        return reply(context, null);
    }

    /** Records each actual remote attempt; template/fact fallbacks never masquerade as Provider calls. */
    public GenerationResult reply(PetReplyContext context, ProviderCallRecorder.ProviderCallRequest callRequest) {
        AiProviderRequestOptions request = options(AiTaskType.CHAT_REPLY);
        GenerationResult result = invoke(() -> generator.generateReply(context, request), callRequest, 0, request);
        lastAttemptCount = 1;
        if ("OUTPUT_TRUNCATED".equals(result.failureReason())) {
            AiProviderRequestOptions retry = retryOptions(request);
            result = invoke(() -> generator.generateReply(context, retry), callRequest, 1, retry);
            lastAttemptCount = 2;
        } else if ("FALLBACK".equals(result.status()) && category(result.failureReason()).retryable()) {
            result = invoke(() -> generator.generateReply(context, request), callRequest, 1, request);
            lastAttemptCount = 2;
        }
        lastErrorCategory = "FALLBACK".equals(result.status()) ? result.failureReason() : null;
        return moderate(result, context.fallback(), SafetyDirection.OUTPUT);
    }

    private GenerationResult invoke(java.util.function.Supplier<GenerationResult> action,
                                    ProviderCallRecorder.ProviderCallRequest request, int retryOffset,
                                    AiProviderRequestOptions options) {
        if (!available || providerCalls == null || request == null) return action.get();
        ProviderCallRecorder.ProviderCallRequest attempt = new ProviderCallRecorder.ProviderCallRequest(request.requestId(), request.userId(),
            options.taskType().name(), request.provider(), request.model(), request.retryCount() + retryOffset,
            options.maxOutputTokens());
        ProviderCallRecorder.Call call = providerCalls.start(attempt);
        GenerationResult result = action.get();
        ProviderCallRecorder.Usage usage = new ProviderCallRecorder.Usage(result.usage().inputTokens(), result.usage().outputTokens(), 0, result.usage().reasoningTokens());
        if ("SUCCESS".equals(result.status())) providerCalls.success(call, usage, null, result.finishReason());
        else providerCalls.failure(call, usage, result.failureReason(), null, result.finishReason());
        return result;
    }

    public GenerationResult diary(DiaryGenerationContext context) {
        AiProviderRequestOptions request = options(AiTaskType.STRUCTURED_OUTPUT);
        GenerationResult result = generator.generateDiary(context, request);
        lastAttemptCount = 1;
        if ("OUTPUT_TRUNCATED".equals(result.failureReason())) {
            result = generator.generateDiary(context, retryOptions(request));
            lastAttemptCount = 2;
        } else if ("FALLBACK".equals(result.status()) && category(result.failureReason()).retryable()) {
            result = generator.generateDiary(context, request);
            lastAttemptCount = 2;
        }
        lastErrorCategory = "FALLBACK".equals(result.status()) ? result.failureReason() : null;
        return moderate(result, context.fallback(), SafetyDirection.DIARY);
    }

    public DiaryGenerationContext diaryContext(String petName, String species, String diaryDate,
                                               String factSnapshotJson, List<String> factCodes,
                                               List<String> userEventTypes, int maxLength,
                                               String fallbackTitle, String fallbackContent,
                                               String emotion) {
        PetGeneratedContent fallback = new PetGeneratedContent(fallbackTitle, fallbackContent,
            fallbackContent, normalizeDiaryEmotion(emotion), "IDLE");
        return new DiaryGenerationContext(petName, species, diaryDate, factSnapshotJson, factCodes,
            userEventTypes, maxLength, fallback);
    }

    public EventNarrationContext eventContext(String eventId, int dayIndex, String petName, String species,
                                              String personality, String mood, String location,
                                              List<String> facts, List<String> memories, String userChoice,
                                              String decision, int maxLength, String fallbackSpeech,
                                              String fallbackDiary, String emotion, String action) {
        PetGeneratedContent fallback = new PetGeneratedContent(fallbackSpeech, fallbackSpeech,
            fallbackDiary, normalizeEmotion(emotion), normalizeAction(action));
        return new EventNarrationContext(eventId, dayIndex, petName, species, personality, mood, location,
            facts, memories, userChoice, decision, maxLength, fallback);
    }

    public PetReplyContext replyContext(String petName, String species, String personality, String mood,
                                        String location, String action, String lifeState, String currentEvent,
                                        List<String> memories,
                                        List<String> recentMessages, String userMessage,
                                        int maxLength, String fallbackReply) {
        PetGeneratedContent fallback = new PetGeneratedContent(fallbackReply, fallbackReply,
            fallbackReply, "WARM", "IDLE");
        List<String> safeMemories = safety == null ? memories : safety.safeContextItems(memories);
        List<String> safeMessages = safety == null ? recentMessages : safety.safeContextItems(recentMessages);
        ChatIntent detected = new com.virtualaipet.chat.ChatIntentDetector().detect(userMessage);
        GroundedReplyContext grounded = new GroundedReplyContext(userMessage, detected,
            petName, species, personality, "COMPANION", location, action, parseMood(mood), lifeState, currentEvent,
            java.util.Map.of(), List.of(), false, null, safeMemories, safeMessages,
            List.of("petName=" + petName, "species=" + species), List.of());
        PetChatPromptBuilder.PromptParts prompts = chatPrompts.build(grounded, maxLength);
        return new PetReplyContext(petName, species, personality, mood, location, action, lifeState, currentEvent,
            safeMemories, safeMessages, userMessage, grounded.detectedIntent().name(), grounded.relationshipStage(),
            List.of(), grounded.factsThatMustNotChange(), List.of(), List.of(), prompts.systemPrompt(), prompts.userPrompt(),
            maxLength, fallback);
    }

    public PetReplyContext replyContext(GroundedReplyContext grounded, int maxLength, String fallbackReply) {
        PetGeneratedContent fallback = new PetGeneratedContent(fallbackReply, fallbackReply,
            fallbackReply, "WARM", "IDLE");
        List<String> safeMemories = safety == null ? grounded.relevantMemories() : safety.safeContextItems(grounded.relevantMemories());
        List<String> safeMessages = safety == null ? grounded.recentMessages() : safety.safeContextItems(grounded.recentMessages());
        GroundedReplyContext safe = new GroundedReplyContext(grounded.userMessage(), grounded.detectedIntent(),
            grounded.petName(), grounded.species(), grounded.personality(), grounded.relationshipStage(), grounded.location(),
            grounded.activity(), grounded.mood(), grounded.lifeState(), grounded.currentEvent(), grounded.groundedFacts(),
            grounded.groundedFactIds(), grounded.exactAnswerRequired(), grounded.actionResult(), safeMemories, safeMessages,
            grounded.factsThatMustNotChange(), grounded.unknownFacts());
        PetChatPromptBuilder.PromptParts prompts = chatPrompts.build(safe, maxLength);
        List<String> action = safe.actionResult() == null ? List.of() : java.util.stream.Stream.concat(
            safe.actionResult().resultFacts().stream(), java.util.stream.Stream.of("summary=" + safe.actionResult().userVisibleSummary())).toList();
        List<String> facts = safe.groundedFacts().entrySet().stream()
            .map(entry -> entry.getKey() + "=" + entry.getValue()).toList();
        return new PetReplyContext(safe.petName(), safe.species(), safe.personality(), String.valueOf(safe.mood()),
            safe.location(), safe.activity(), safe.lifeState(), safe.currentEvent(), safeMemories, safeMessages,
            safe.userMessage(), safe.detectedIntent().name(), safe.relationshipStage(), facts,
            safe.factsThatMustNotChange(), safe.unknownFacts(), action, prompts.systemPrompt(), prompts.userPrompt(),
            maxLength, fallback);
    }

    private int parseMood(String value) {
        try { return Integer.parseInt(value); }
        catch (Exception ignored) { return 50; }
    }

    public boolean enabled() {
        return enabled;
    }

    public String model() {
        return model;
    }

    public String mode() { return mode; }
    public boolean available() { return available; }
    public String lastErrorCategory() { return lastErrorCategory; }
    public int lastAttemptCount() { return lastAttemptCount; }

    private AiProviderRequestOptions options(AiTaskType task) {
        if (tokenBudgets != null) return tokenBudgets.initial(task);
        return switch (task) {
            case INTENT_CLASSIFICATION -> new AiProviderRequestOptions(task, 512, false);
            case CHAT_REPLY, MEMORY_EXTRACTION, STRUCTURED_OUTPUT -> new AiProviderRequestOptions(task, 1024, false);
            case COMPLEX_REASONING -> new AiProviderRequestOptions(task, 4096, true);
        };
    }

    private AiProviderRequestOptions retryOptions(AiProviderRequestOptions request) {
        if (tokenBudgets != null) return tokenBudgets.afterTruncation(request);
        int ceiling = request.taskType() == AiTaskType.COMPLEX_REASONING ? 8192
            : request.taskType() == AiTaskType.INTENT_CLASSIFICATION ? 1024 : 2048;
        return new AiProviderRequestOptions(request.taskType(), Math.min(request.maxOutputTokens() * 2, ceiling), request.thinkingEnabled());
    }

    private GenerationResult moderate(GenerationResult result, PetGeneratedContent fallback, SafetyDirection direction) {
        if (safety == null || !"SUCCESS".equals(result.status())) return result;
        String combined = String.join("\n", result.content().summary(), result.content().petSpeech(), result.content().diaryDraft());
        var verdict = safety.reviewOutput(null, null, null, combined, direction);
        return verdict.canContinue() ? result : GenerationResult.fallback(fallback, "OUTPUT_SAFETY_" + verdict.reasonCode());
    }

    private AiProviderErrorCategory category(String value) {
        try { return AiProviderErrorCategory.valueOf(value == null ? "UNKNOWN" : value); }
        catch (Exception ignored) { return AiProviderErrorCategory.UNKNOWN; }
    }

    private String normalizeEmotion(String value) {
        return switch (value == null ? "" : value) {
            case "BRAVE", "STEADY", "WARM", "HAPPY", "SAD", "CURIOUS" -> value;
            default -> "CALM";
        };
    }

    private String normalizeAction(String value) {
        return switch (value == null ? "" : value) {
            case "WALK", "RUN", "SLEEP", "SIT", "OBSERVE", "HAPPY", "SAD" -> value;
            default -> "IDLE";
        };
    }

    private String normalizeDiaryEmotion(String value) {
        return switch (value == null ? "" : value) {
            case "CALM", "WARM", "HAPPY", "THOUGHTFUL", "HOPEFUL" -> value;
            default -> "WARM";
        };
    }
}
