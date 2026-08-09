package com.virtualaipet.conversation;

import static com.virtualaipet.conversation.ConversationModels.*;

import java.util.EnumSet;
import org.springframework.stereotype.Component;

/** Final deterministic authorization layer for chat-originated state changes. */
@Component
public class SideEffectSafetyGate {
    private static final EnumSet<SpeechAct> MUTATING_ACTS = EnumSet.of(
        SpeechAct.COMMAND, SpeechAct.REQUEST, SpeechAct.CONFIRMATION, SpeechAct.CORRECTION);

    public GateDecision decide(Understanding understanding, ActionRequest action, Capability capability) {
        if (capability == null || !capability.sideEffect() || action.actionType() == ActionType.NONE) {
            return GateDecision.allow();
        }
        if (!MUTATING_ACTS.contains(understanding.speechAct())) {
            return GateDecision.deny("SIDE_EFFECT_REQUIRES_REQUEST");
        }
        if (understanding.speechAct() == SpeechAct.QUESTION) {
            return GateDecision.deny("QUESTION_CANNOT_MUTATE");
        }
        if (action.confidence() < 0.85d) return GateDecision.deny("LOW_SEMANTIC_CONFIDENCE");
        if (requiresPetTarget(action.actionType()) && understanding.actionTarget() != ActionTarget.PET) {
            return GateDecision.deny("ACTION_TARGET_NOT_PET");
        }
        return GateDecision.allow();
    }

    public GateDecision eventAdvice(Understanding understanding, boolean eventMatcherAccepted) {
        if (understanding.subject() == ConversationSubject.USER || understanding.actionTarget() == ActionTarget.USER) {
            return GateDecision.deny("USER_STATEMENT_CANNOT_ADVANCE_EVENT");
        }
        if (!EnumSet.of(SpeechAct.COMMAND, SpeechAct.REQUEST, SpeechAct.CONFIRMATION).contains(understanding.speechAct())) {
            return GateDecision.deny("EVENT_ADVICE_REQUIRES_REQUEST");
        }
        if (!EnumSet.of(ActionTarget.PET, ActionTarget.ACTIVE_EVENT).contains(understanding.actionTarget())) {
            return GateDecision.deny("EVENT_ADVICE_TARGET_INVALID");
        }
        return eventMatcherAccepted ? GateDecision.allow() : GateDecision.deny("EVENT_ADVICE_NOT_RELEVANT");
    }

    private boolean requiresPetTarget(ActionType action) {
        return EnumSet.of(ActionType.PET_RECALL, ActionType.NORMAL_OUTING_START,
            ActionType.CARE_FEED, ActionType.CARE_TOUCH, ActionType.CARE_PLAY, ActionType.PET_RENAME).contains(action);
    }

    public record GateDecision(boolean allowed, String reasonCode) {
        static GateDecision allow() { return new GateDecision(true, "SEMANTIC_GATE_ALLOWED"); }
        static GateDecision deny(String reasonCode) { return new GateDecision(false, reasonCode); }
    }
}
