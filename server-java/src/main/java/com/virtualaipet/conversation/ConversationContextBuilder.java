package com.virtualaipet.conversation;

import static com.virtualaipet.conversation.ConversationModels.*;

import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/** Builds the one typed context used before provider adaptation. */
@Service
public class ConversationContextBuilder {
    private final ConversationUnderstandingService understanding;
    private final RelevantMemoryRetriever memories;
    private final CapabilityRegistry capabilities;

    public ConversationContextBuilder(ConversationUnderstandingService understanding,
                                      RelevantMemoryRetriever memories,
                                      CapabilityRegistry capabilities) {
        this.understanding = understanding;
        this.memories = memories;
        this.capabilities = capabilities;
    }

    public ConversationContext build(RealitySnapshot reality, String message, List<String> previousMessages,
        Map<String, String> userContext,
                                     Map<String, String> relationshipContext) {
        Understanding result = understanding.understand(message, previousMessages);
        ConversationFocus focus = understanding.focus(previousMessages, message, reality.currentTime());
        ConversationSubject retrievalSubject = result.subject() == ConversationSubject.UNKNOWN
            ? focus.subject() : result.subject();
        List<RetrievedMemory> relevant = memories.retrieve(reality.petId(), message, result.intent(),
            retrievalSubject, reality.currentTime(), 4);
        return new ConversationContext(reality.currentTime(), reality.timezone(), reality,
            userContext, relationshipContext, message, previousMessages, relevant,
            focus, capabilities.available(reality), result);
    }
}
