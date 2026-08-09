package com.virtualaipet.conversation;

import static com.virtualaipet.conversation.ConversationModels.ConversationSubject;

import java.util.List;
import org.springframework.stereotype.Component;

/** Bounded reference resolution. Ambiguity remains UNKNOWN instead of inventing an NPC target. */
@Component
public class ReferenceResolver {
    public ConversationSubject resolvePronoun(String raw, List<String> previousMessages) {
        return resolvePronoun(raw, null, previousMessages);
    }

    public ConversationSubject resolvePronoun(String raw, String petName, List<String> previousMessages) {
        String text = raw == null ? "" : raw;
        if (!(text.contains("它") || text.contains("他") || text.contains("她") || text.contains("这个") || text.contains("那个"))) {
            return ConversationSubject.UNKNOWN;
        }
        String prior = previousMessages == null ? "" : String.join(" ", previousMessages);
        boolean npc = contains(prior, "小翎", "小鸟", "狐狸");
        boolean pet = contains(prior, "宠物", "你回来", "你在", "小狗", "小猫", "刚回家", "在家")
            || petName != null && !petName.isBlank() && prior.contains(petName);
        if (npc == pet) return ConversationSubject.UNKNOWN;
        return npc ? ConversationSubject.EVENT_NPC : ConversationSubject.PET;
    }

    /** Resolves deictic follow-ups from explicit UI identity before bounded visible candidates. */
    public ReferenceResolution resolve(ReferenceRequest request) {
        ExplicitSourceContext explicit = request.explicitSource();
        if (explicit != null && explicit.sourceId() != null && !explicit.sourceId().isBlank()) {
            return new ReferenceResolution(explicit.subject(), explicit.sourceType(), explicit.sourceId(),
                false, 1.0);
        }
        if (!isDeicticFollowUp(request.raw())) {
            return new ReferenceResolution(ConversationSubject.UNKNOWN, SourceType.NONE, null, false, 0);
        }
        List<ReferenceCandidate> candidates = request.candidates() == null ? List.of()
            : request.candidates().stream().filter(candidate -> candidate.sourceId() != null
                && !candidate.sourceId().isBlank()).distinct().toList();
        if (candidates.size() == 1) {
            ReferenceCandidate candidate = candidates.getFirst();
            return new ReferenceResolution(candidate.subject(), candidate.sourceType(), candidate.sourceId(),
                false, candidate.confidence());
        }
        if (candidates.size() > 1) {
            return new ReferenceResolution(ConversationSubject.UNKNOWN, SourceType.NONE, null, true, 0);
        }
        return new ReferenceResolution(ConversationSubject.UNKNOWN, SourceType.NONE, null, true, 0);
    }

    public boolean isDeicticFollowUp(String raw) {
        String value = raw == null ? "" : raw.replaceAll("[\\s，。！？?!]", "");
        return contains(value, "后来怎么样了", "后来呢", "结果怎么样", "那件事呢", "之后呢");
    }

    public enum SourceType { EVENT, OPEN_TOPIC, MEMORY, CHAT_MESSAGE, NONE }

    public record ExplicitSourceContext(SourceType sourceType, String sourceId,
                                        ConversationSubject subject) {}

    public record ReferenceCandidate(SourceType sourceType, String sourceId,
                                     ConversationSubject subject, double confidence) {}

    public record ReferenceRequest(String raw, String petName, ExplicitSourceContext explicitSource,
                                   List<ReferenceCandidate> candidates) {}

    public record ReferenceResolution(ConversationSubject subject, SourceType sourceType,
                                      String sourceId, boolean clarificationNeeded,
                                      double confidence) {}
    private boolean contains(String value, String... values) {
        for (String candidate : values) if (value.contains(candidate)) return true;
        return false;
    }
}
