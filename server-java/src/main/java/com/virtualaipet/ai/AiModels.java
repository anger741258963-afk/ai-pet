package com.virtualaipet.ai;

import java.util.List;

public final class AiModels {
    private AiModels() {}

    public record PetGeneratedContent(String summary, String petSpeech, String diaryDraft,
                                      String emotion, String suggestedAction, List<Long> usedMemoryIds) {
        public PetGeneratedContent(String summary, String petSpeech, String diaryDraft,
                                   String emotion, String suggestedAction) {
            this(summary, petSpeech, diaryDraft, emotion, suggestedAction, List.of());
        }
        public PetGeneratedContent {
            usedMemoryIds = usedMemoryIds == null ? List.of() : List.copyOf(usedMemoryIds);
        }
    }

    public record GenerationUsage(long inputTokens, long outputTokens, long totalTokens,
                                  long estimatedCostMicros, long reasoningTokens) {
        public GenerationUsage(long inputTokens, long outputTokens, long totalTokens,
                               long estimatedCostMicros) {
            this(inputTokens, outputTokens, totalTokens, estimatedCostMicros, 0);
        }
        public static GenerationUsage zero() {
            return new GenerationUsage(0, 0, 0, 0, 0);
        }
    }

    public record GenerationResult(PetGeneratedContent content, String status, String model,
                                   GenerationUsage usage, String failureReason, String finishReason) {
        public static GenerationResult success(PetGeneratedContent content, String model, GenerationUsage usage) {
            return new GenerationResult(content, "SUCCESS", model, usage, null, "stop");
        }

        public static GenerationResult fallback(PetGeneratedContent content, String reason) {
            return new GenerationResult(content, "FALLBACK", "template", GenerationUsage.zero(), reason, null);
        }

        public static GenerationResult fallback(PetGeneratedContent content, String reason, String finishReason,
                                                GenerationUsage usage) {
            return new GenerationResult(content, "FALLBACK", "template", usage, reason, finishReason);
        }

        public static GenerationResult success(PetGeneratedContent content, String model, GenerationUsage usage,
                                               String finishReason) {
            return new GenerationResult(content, "SUCCESS", model, usage, null, finishReason);
        }
    }

    public record EventNarrationContext(String eventId, int dayIndex, String petName, String species,
                                        String personalitySummary, String currentMood, String location,
                                        List<String> facts, List<String> relatedMemories, String userChoice,
                                        String petDecision, int maxLength, PetGeneratedContent fallback) {}

    /** The provider receives only this fact snapshot, never raw conversation history. */
    public record DiaryGenerationContext(String petName, String species, String diaryDate,
                                         String factSnapshotJson, List<String> allowedFactCodes,
                                         List<String> allowedUserEventTypes, int maxLength,
                                         PetGeneratedContent fallback) {}

    public record PetReplyContext(String petName, String species, String personalitySummary, String currentMood,
                                  String location, String currentAction, String lifeState, String currentEvent,
                                  List<String> relatedMemories,
                                  List<String> recentMessages, String userMessage,
                                  String detectedIntent, String relationshipStage,
                                  List<String> groundedFacts, List<String> factsThatMustNotChange,
                                  List<String> unknownFacts, List<String> actionResult,
                                  String systemPrompt, String userPrompt,
                                  int maxLength, PetGeneratedContent fallback) {}
}
