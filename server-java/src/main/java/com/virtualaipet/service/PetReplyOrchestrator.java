package com.virtualaipet.service;

import com.virtualaipet.ai.AiModels.GenerationResult;
import com.virtualaipet.ai.AiModels.GenerationUsage;
import com.virtualaipet.ai.AiModels.PetGeneratedContent;
import com.virtualaipet.ai.PetContentService;
import com.virtualaipet.chat.ChatIntent;
import com.virtualaipet.chat.GroundedReplyContext;
import com.virtualaipet.chat.IntentReplyFallback;
import com.virtualaipet.analytics.ProviderCallRecorder;
import com.virtualaipet.conversation.ResponseVerifier;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class PetReplyOrchestrator {
    private final PetContentService content;
    private final IntentReplyFallback fallbacks;
    private final ResponseVerifier verifier;

    public PetReplyOrchestrator(PetContentService content, IntentReplyFallback fallbacks) {
        this(content, fallbacks, new ResponseVerifier());
    }

    @org.springframework.beans.factory.annotation.Autowired
    public PetReplyOrchestrator(PetContentService content, IntentReplyFallback fallbacks, ResponseVerifier verifier) {
        this.content = content;
        this.fallbacks = fallbacks;
        this.verifier = verifier;
    }

    public OrchestrationResult reply(GroundedReplyContext context) {
        return reply(context, null);
    }

    public OrchestrationResult reply(GroundedReplyContext context, ProviderCallRecorder.ProviderCallRequest providerCall) {
        String fallback = fallbacks.reply(context);
        String requestedPath = requestedPath(context);
        if (deterministicRoute(context)) return deterministic(context, fallback, requestedPath);
        if (!content.available()) {
            // Template is the documented local/default mode. It must remain a
            // usable, rule-owned companion fallback rather than turning every
            // ordinary message into a provider outage. A configured PROVIDER
            // mode without usable credentials still fails loudly below.
            if ("TEMPLATE".equals(content.mode())) {
                return templateFallback(context, fallback, requestedPath);
            }
            throw providerFailure("PROVIDER_UNAVAILABLE");
        }
        boolean modelInvoked = content.available();
        long started = System.nanoTime();
        var providerContext = content.replyContext(context, 90, fallback);
        GenerationResult generated = providerCall == null ? content.reply(providerContext) : content.reply(providerContext, providerCall);
        long latencyMs = Math.max(0, (System.nanoTime() - started) / 1_000_000);
        String relevanceFailure = "SUCCESS".equals(generated.status())
            ? relevanceFailure(context, generated.content().petSpeech()) : null;
        String verifiedFallback = null;
        if (relevanceFailure == null && "SUCCESS".equals(generated.status())) {
            var verification = verifier.verify(context, generated.content().petSpeech());
            if (!verification.accepted()) {
                relevanceFailure = verification.reasonCode();
                verifiedFallback = verification.safeFallback();
            }
        }
        boolean succeeded = "SUCCESS".equals(generated.status()) && relevanceFailure == null;
        if (!succeeded) {
            String reason = relevanceFailure == null ? generated.failureReason() : relevanceFailure;
            if (verifiedFallback != null && !verifiedFallback.isBlank()) {
                GenerationResult fallbackResult = GenerationResult.fallback(
                    new PetGeneratedContent(verifiedFallback, verifiedFallback, verifiedFallback, "CALM", "IDLE"),
                    "VERIFIER_REJECTED:" + reason);
                return new OrchestrationResult(fallbackResult, context.detectedIntent().name(), requestedPath,
                    "VERIFIER_SAFE_FALLBACK", modelInvoked, false, "VERIFIER_SAFE_FALLBACK",
                    context.groundedFactIds(), context.actionResult() != null, "OUTPUT_REJECTED", latencyMs);
            }
            throw providerFailure(reason);
        }
        String safetyDecision = generated.failureReason() != null && generated.failureReason().startsWith("OUTPUT_SAFETY_")
            ? "OUTPUT_REJECTED" : "ALLOW";
        return new OrchestrationResult(generated, context.detectedIntent().name(), requestedPath, succeeded ? requestedPath : "INTENT_FALLBACK",
            modelInvoked, succeeded, succeeded ? null : context.detectedIntent().name(),
            context.groundedFactIds(), context.actionResult() != null, safetyDecision, latencyMs);
    }

    private com.virtualaipet.api.ApiException providerFailure(String reason) {
        String code = switch (reason == null ? "" : reason) {
            case "OUTPUT_TRUNCATED" -> "CHAT_PROVIDER_OUTPUT_TRUNCATED";
            case "PROVIDER_TIMEOUT" -> "CHAT_PROVIDER_TIMEOUT";
            case "PROVIDER_INVALID_RESPONSE", "PROVIDER_EMPTY_RESPONSE" -> "CHAT_PROVIDER_INVALID_RESPONSE";
            default -> "CHAT_PROVIDER_UNAVAILABLE";
        };
        return new com.virtualaipet.api.ApiException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, code,
            "宠物暂时没有生成可展示的回复，请稍后再试");
    }

    public String fallback(GroundedReplyContext context) {
        return fallbacks.reply(context);
    }

    private OrchestrationResult deterministic(GroundedReplyContext context, String reply, String requestedPath) {
        String route = switch (context.detectedIntent()) {
            case PET_GENDER_QUERY, PET_GENDER_ASSIGNMENT, PET_GENDER_CONFIRM, PET_GENDER_CANCEL -> "PROFILE_MUTATION";
            case CURRENT_EVENT, EVENT_ADVICE -> "EVENT";
            case MEMORY_COMMAND, REMINDER_REQUEST, RECENT_EXPERIENCE, TOUCH_PREFERENCE_QUERY -> "MEMORY";
            default -> "HARD_FACT";
        };
        String action = context.groundedFacts().getOrDefault("profileSuggestedAction", "IDLE");
        GenerationResult result = GenerationResult.success(new PetGeneratedContent(reply, reply, reply, "CALM", action),
            "rule", GenerationUsage.zero());
        return new OrchestrationResult(result, context.detectedIntent().name(), requestedPath, route,
            false, true, null, context.groundedFactIds(), context.actionResult() != null, "ALLOW", 0);
    }

    private OrchestrationResult templateFallback(GroundedReplyContext context, String reply, String requestedPath) {
        GenerationResult result = GenerationResult.fallback(
            new PetGeneratedContent(reply, reply, reply, "CALM", "IDLE"), "TEMPLATE_MODE");
        return new OrchestrationResult(result, context.detectedIntent().name(), requestedPath,
            "TEMPLATE_FALLBACK", false, false, "TEMPLATE_MODE", context.groundedFactIds(),
            context.actionResult() != null, "ALLOW", 0);
    }

    private boolean deterministicRoute(GroundedReplyContext context) {
        if (context.exactAnswerRequired()
            && context.groundedFactIds().contains("PET_PROFILE.SPECIES")) {
            return true;
        }
        return switch (context.detectedIntent()) {
            case PET_GENDER_QUERY, PET_GENDER_ASSIGNMENT, PET_GENDER_CONFIRM, PET_GENDER_CANCEL,
                 CURRENT_LOCATION, CURRENT_MOOD, CURRENT_ACTIVITY, ACTION_TIMING, RETURN_TIMING,
                 CURRENT_EVENT, RECENT_EXPERIENCE, EVENT_ADVICE, MEMORY_COMMAND, REMINDER_REQUEST, TOUCH_PREFERENCE_QUERY -> true;
            default -> false;
        };
    }

    private String requestedPath(GroundedReplyContext context) {
        if (context.actionResult() != null) return "STORY_ACTION_LLM";
        if (context.exactAnswerRequired()
            && context.groundedFactIds().contains("PET_PROFILE.SPECIES")) {
            return "GROUNDED_FACT_RULE";
        }
        if (context.detectedIntent() == ChatIntent.OPEN_COMPANION_CHAT) return "LLM_CONVERSATION";
        return "GROUNDED_FACT_LLM";
    }

    private String relevanceFailure(GroundedReplyContext context, String reply) {
        String value = reply == null ? "" : reply.trim();
        if (value.isEmpty()) return "EMPTY_REPLY";
        if (isRelationship(context.detectedIntent())) {
            if (contains(value, "树林", "湖边", "散步", "外出", "当前位置", "正在休息", "正在观察")) {
                return "INTENT_IRRELEVANT_CONTEXT";
            }
            if (!contains(value, "喜欢", "在意", "重要", "想你", "爱", "讨厌")) {
                return "INTENT_NOT_ANSWERED";
            }
        }
        if (context.detectedIntent() == ChatIntent.CURRENT_LOCATION) {
            String location = context.groundedFacts().get("location");
            if (location != null && !location.isBlank() && !value.contains(location)) return "GROUNDED_FACT_MISSING";
        }
        if (context.detectedIntent() == ChatIntent.CURRENT_ACTIVITY
            && !mentionsCurrentActivity(value, context.groundedFacts().get("activity"))) {
            return "GROUNDED_FACT_MISSING";
        }
        if (value.contains("我叫") && !value.contains("我叫" + context.petName())
            && !value.contains("我叫“" + context.petName()) && !value.contains("我叫「" + context.petName())) {
            return "IDENTITY_FACT_CONFLICT";
        }
        if ((context.detectedIntent() == ChatIntent.ACTION_TIMING || context.detectedIntent() == ChatIntent.RETURN_TIMING)
            && !context.unknownFacts().isEmpty() && value.matches(".*\\d{1,2}[:点]\\d{0,2}.*")) {
            return "UNKNOWN_TIME_FABRICATED";
        }
        return null;
    }

    private boolean isRelationship(ChatIntent intent) {
        return intent == ChatIntent.RELATIONSHIP_AFFECTION || intent == ChatIntent.RELATIONSHIP_REASSURANCE;
    }

    private boolean mentionsCurrentActivity(String reply, String activity) {
        if (activity == null || activity.isBlank()) return true;
        return switch (activity) {
            case "WALK" -> contains(reply, "散步", "走");
            case "SLEEP" -> contains(reply, "休息", "睡");
            case "OBSERVE" -> contains(reply, "观察", "看");
            case "SIT" -> contains(reply, "待", "坐", "休息");
            default -> contains(reply, "日常", "待");
        };
    }

    private boolean contains(String value, String... terms) {
        for (String term : terms) if (value.contains(term)) return true;
        return false;
    }

    public record OrchestrationResult(
        GenerationResult generation,
        String detectedIntent,
        String requestedReplyPath,
        String replyPath,
        boolean modelInvoked,
        boolean modelSucceeded,
        String fallbackType,
        List<String> groundedFactIds,
        boolean storyActionExecuted,
        String safetyDecision,
        long providerLatencyMs
    ) {
        public Map<String, Object> metadata(String requestId, String source) {
            Map<String, Object> value = new LinkedHashMap<>();
            value.put("requestId", requestId == null ? "" : requestId);
            value.put("detectedIntent", detectedIntent);
            value.put("replyPath", replyPath);
            value.put("requestedReplyPath", requestedReplyPath);
            value.put("modelInvoked", modelInvoked);
            value.put("modelSucceeded", modelSucceeded);
            value.put("fallbackType", fallbackType == null ? "" : fallbackType);
            value.put("groundedFactIds", groundedFactIds);
            value.put("storyActionExecuted", storyActionExecuted);
            value.put("safetyDecision", safetyDecision);
            value.put("providerLatencyMs", providerLatencyMs);
            value.put("generationStatus", generation.status());
            value.put("source", source);
            value.put("suggestedAction", generation.content().suggestedAction());
            return value;
        }

    }
}
