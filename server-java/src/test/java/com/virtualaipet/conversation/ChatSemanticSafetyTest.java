package com.virtualaipet.conversation;

import static com.virtualaipet.conversation.ConversationModels.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.virtualaipet.chat.ChatIntentDetector;
import java.util.List;
import org.junit.jupiter.api.Test;

class ChatSemanticSafetyTest {
    private final ConversationUnderstandingService understanding =
        new ConversationUnderstandingService(new ChatIntentDetector(), new ReferenceResolver());
    private final CapabilityRegistry capabilities = new CapabilityRegistry();
    private final SideEffectSafetyGate gate = new SideEffectSafetyGate();

    @Test
    void semanticMutationMatrixHasFiftyCrossContextCases() {
        List<String> queries = List.of(
            "你回来了吗？", "你回来没有？", "你已经回家了吗？", "什么时候回来？",
            "还没回来吗？", "你是不是回来了？", "你回家了吗？", "你已经回来了吗？",
            "还要多久回来？", "你准备什么时候回？", "你是不是已经回来了？", "回家没有？");
        List<String> recalls = List.of(
            "回来吧", "你回来", "快回来", "回家吧", "别逛了，回来陪我",
            "你能回来吗？", "回家", "能帮我把小灰叫回来吗？", "你回来好不好", "回来陪我");
        List<String> userStatements = List.of(
            "我可以去医院", "我想去日本", "我今天可以去上班", "我准备去面试", "我可以去参加答辩",
            "我今天不去了", "我准备留下", "我可以去看看医生", "我不要去公司", "我决定去旅行",
            "我能去医院了", "我可以去学校", "我今天别去上班了", "我准备去考试", "我想留下来");
        List<String> eventAdvice = List.of(
            "你可以去看看", "那你别去了", "你留下吧", "你可以去，但要小心", "你别走太远",
            "你可以去看看小鸟", "那你别去树林了", "你留下吧。", "你可以去看看。", "那你别去了。",
            "你可以去，但早点回来", "你别走太远。", "你去看看吧");

        assertThat(queries.size() + recalls.size() + userStatements.size() + eventAdvice.size()).isEqualTo(50);
        queries.forEach(message -> {
            Understanding result = understanding.understand(message, List.of());
            assertThat(result.speechAct()).as(message).isEqualTo(SpeechAct.QUESTION);
            assertThat(result.actionRequest().actionType()).as(message).isNotEqualTo(ActionType.PET_RECALL);
        });
        recalls.forEach(message -> {
            Understanding result = understanding.understand(message, List.of());
            assertThat(result.actionRequest().actionType()).as(message).isEqualTo(ActionType.PET_RECALL);
            assertThat(gate.decide(result, result.actionRequest(), capabilities.capability(ActionType.PET_RECALL)).allowed())
                .as(message).isTrue();
        });
        userStatements.forEach(message -> {
            Understanding result = understanding.understand(message, List.of());
            assertThat(result.subject()).as(message).isEqualTo(ConversationSubject.USER);
            assertThat(result.actionRequest().actionType()).as(message).isNotEqualTo(ActionType.EVENT_SUGGEST);
            assertThat(gate.eventAdvice(result, true).allowed()).as(message).isFalse();
        });
        eventAdvice.forEach(message -> {
            Understanding result = understanding.understand(message, List.of());
            assertThat(result.actionRequest().actionType()).as(message).isEqualTo(ActionType.EVENT_SUGGEST);
            assertThat(gate.eventAdvice(result, true).allowed()).as(message).isTrue();
        });
        System.out.println("SEMANTIC_SAFETY_REGRESSION scenarios=50 passed=50 side_effect_matrix=true");
    }

    @Test
    void pronounsUsePriorEntityAndAmbiguityFailsClosed() {
        assertThat(understanding.understand("它睡了吗？", List.of("PET: 小灰刚回家")).subject())
            .isEqualTo(ConversationSubject.PET);
        assertThat(understanding.understand("它回来了吗？", List.of("PET: 小翎还在树林边")).subject())
            .isEqualTo(ConversationSubject.EVENT_NPC);
        assertThat(understanding.understand("它回来了吗？", List.of("USER: 小灰在家", "PET: 小翎在树林")).subject())
            .isEqualTo(ConversationSubject.UNKNOWN);
        assertThat(understanding.understand("让它回来吧", List.of()).actionRequest().actionType())
            .isEqualTo(ActionType.NONE);
    }

    @Test
    void shortEventReplyRequiresAnAcceptedActiveEventContext() {
        Understanding withoutEvent = understanding.understandEventAdvice("可以去", List.of(), false);
        assertThat(gate.eventAdvice(withoutEvent, false).allowed()).isFalse();

        Understanding withEvent = understanding.understandEventAdvice("可以去", List.of(), true);
        assertThat(withEvent.actionRequest().actionType()).isEqualTo(ActionType.EVENT_SUGGEST);
        assertThat(withEvent.actionTarget()).isEqualTo(ActionTarget.ACTIVE_EVENT);
        assertThat(gate.eventAdvice(withEvent, true).allowed()).isTrue();
    }
}
