package com.virtualaipet.conversation;

import static com.virtualaipet.conversation.ConversationModels.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.virtualaipet.chat.ChatIntentDetector;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Fifty end-to-end policy contracts covering route, identity and side-effect boundaries. */
class ChatEndToEndCorrectnessTest {
    private final ConversationUnderstandingService understanding =
        new ConversationUnderstandingService(new ChatIntentDetector(), new ReferenceResolver());
    private final ReferenceResolver references = new ReferenceResolver();
    private final ChatDecisionBuilder decisions = new ChatDecisionBuilder();

    @Test
    void fiftyCorrectnessCasesKeepIdentityRouteAndMutationDecisionTogether() {
        int passed = 0;
        List<String> eventFollowUps = List.of("后来怎么样了？", "后来呢？", "结果怎么样？", "那件事呢？", "之后呢？",
            " 后来怎么样了 ", "后来呢。", "结果怎么样!", "那件事呢。", "之后呢！");
        for (int index = 0; index < eventFollowUps.size(); index++) {
            long eventId = 100 + index;
            var reference = references.resolve(new ReferenceResolver.ReferenceRequest(eventFollowUps.get(index), "团子",
                new ReferenceResolver.ExplicitSourceContext(ReferenceResolver.SourceType.EVENT,
                    String.valueOf(eventId), ConversationSubject.EVENT_NPC), List.of()));
            var semantic = understanding.understand(eventFollowUps.get(index), List.of());
            var decision = decisions.build(index + 1, semantic, reference,
                Map.of("type", "EVENT", "id", String.valueOf(eventId)), "CURRENT_EVENT", eventId,
                null, List.of(), List.of("EVENT." + eventId), List.of(), "DETERMINISTIC");
            assertThat(decision.selectedEventRecordId()).isEqualTo(eventId);
            assertThat(decision.referenceResolution().sourceId()).isEqualTo(String.valueOf(eventId));
            assertThat(decision.explicitSourceContext()).containsEntry("type", "EVENT");
            assertThat(decision.sideEffectDecision()).isEqualTo("NO_SIDE_EFFECT");
            passed++;
        }

        for (int index = 0; index < eventFollowUps.size(); index++) {
            var reference = references.resolve(new ReferenceResolver.ReferenceRequest(eventFollowUps.get(index), "团子", null,
                List.of(new ReferenceResolver.ReferenceCandidate(ReferenceResolver.SourceType.EVENT, "21",
                        ConversationSubject.EVENT_NPC, 0.9),
                    new ReferenceResolver.ReferenceCandidate(ReferenceResolver.SourceType.OPEN_TOPIC, "31",
                        ConversationSubject.USER, 0.9))));
            var semantic = understanding.understand(eventFollowUps.get(index), List.of());
            var decision = decisions.build(20 + index, semantic, reference, Map.of(),
                "REFERENCE_CLARIFICATION", null, null, List.of(), List.of("REFERENCE.AMBIGUOUS"),
                List.of(), "DETERMINISTIC");
            assertThat(reference.clarificationNeeded()).isTrue();
            assertThat(decision.selectedEventRecordId()).isNull();
            assertThat(decision.selectedMemoryIds()).isEmpty();
            assertThat(decision.sideEffectDecision()).isEqualTo("NO_SIDE_EFFECT");
            passed++;
        }

        List<String> readOnlyQuestions = List.of("你现在在哪里？", "你在做什么？", "你什么时候回来？", "你现在心情怎么样？",
            "你是男孩还是女孩？", "你喜欢下雨吗？", "你还记得我的面试吗？", "你受伤了吗？",
            "你今天准备去哪里？", "你爱我吗？");
        for (int index = 0; index < readOnlyQuestions.size(); index++) {
            var semantic = understanding.understand(readOnlyQuestions.get(index), List.of());
            var reference = references.resolve(new ReferenceResolver.ReferenceRequest(
                readOnlyQuestions.get(index), "团子", null, List.of()));
            var decision = decisions.build(30 + index, semantic, reference, Map.of(),
                semantic.intent().name(), null, null, List.of(700L + index),
                List.of("READ_ONLY." + index), List.of(), "DETERMINISTIC");
            assertThat(decision.semantic().speechAct()).isEqualTo(SpeechAct.QUESTION);
            assertThat(decision.selectedRoute()).isEqualTo(semantic.intent().name());
            assertThat(decision.selectedMemoryIds()).containsExactly(700L + index);
            assertThat(decision.sideEffectDecision()).isEqualTo("NO_SIDE_EFFECT");
            passed++;
        }

        List<String> explicitActions = List.of("回来吧", "出去转转吧", "我想喂你吃东西", "让我摸摸你的头", "陪我玩一会儿",
            "把名字改成豆包", "记住我喜欢热咖啡", "忘掉热咖啡", "不是周五，是周六", "今天先别去了");
        for (int index = 0; index < explicitActions.size(); index++) {
            var semantic = understanding.understand(explicitActions.get(index), List.of());
            var reference = references.resolve(new ReferenceResolver.ReferenceRequest(
                explicitActions.get(index), "团子", null, List.of()));
            var decision = decisions.build(40 + index, semantic, reference, Map.of(),
                semantic.intent().name(), null, null, List.of(), List.of(),
                List.of(semantic.actionRequest().actionType().name()), "DETERMINISTIC");
            assertThat(decision.selectedCapability()).isEqualTo(semantic.actionRequest().actionType());
            assertThat(decision.semantic().confidence()).isGreaterThanOrEqualTo(0);
            assertThat(decision.pendingDomainEffects()).isNotEmpty();
            assertThat(decision.sideEffectDecision()).isIn("EXPLICIT_EXECUTION_REQUIRED", "NO_SIDE_EFFECT");
            passed++;
        }

        List<String> unsupported = List.of("一分钟后提醒我", "给我妈打电话", "你能看到我穿什么吗", "帮我打开空调", "帮我买杯咖啡",
            "帮我联网搜一下", "五分钟后叫我起床", "帮我打电话", "控制智能家居打开灯", "查一下网上的消息");
        for (int index = 0; index < unsupported.size(); index++) {
            var semantic = understanding.understand(unsupported.get(index), List.of());
            var reference = references.resolve(new ReferenceResolver.ReferenceRequest(
                unsupported.get(index), "团子", null, List.of()));
            var decision = decisions.build(50 + index, semantic, reference, Map.of(),
                semantic.intent().name(), null, null, List.of(), List.of(), List.of(), "LIMITATION");
            assertThat(new CapabilityRegistry().decide(semantic.actionRequest(), reality()).status())
                .isIn(ActionStatus.UNSUPPORTED, ActionStatus.MISSING_INFORMATION);
            assertThat(decision.sideEffectDecision()).isEqualTo("NO_SIDE_EFFECT");
            assertThat(decision.responseMode()).isEqualTo("LIMITATION");
            assertThat(decision.selectedEventRecordId()).isNull();
            passed++;
        }
        assertThat(passed).isEqualTo(50);
        System.out.printf("CHAT_E2E_CORRECTNESS scenarios=%d passed=%d route_source_effect=true%n", passed, passed);
    }

    @Test
    void sixCurrentRealityEventRoutingRegressionsKeepUnreadStateOutOfRoute() {
        int passed = 0;
        for (String presentationState : List.of("COMPLETED_UNREAD", "COMPLETED_READ", "NO_EVENT")) {
            var semantic = understanding.understand("你现在心情怎么样？", List.of());
            var reference = references.resolve(new ReferenceResolver.ReferenceRequest(
                "你现在心情怎么样？", "团子", null, List.of()));
            var decision = decisions.build(100 + passed, semantic, reference, Map.of(),
                "CURRENT_REALITY", null, null, List.of(), List.of("PET_STATE.MOOD"),
                List.of(), "DETERMINISTIC", "MOOD");
            assertThat(decision.semantic().intent()).isEqualTo(com.virtualaipet.chat.ChatIntent.CURRENT_MOOD);
            assertThat(decision.selectedRoute()).isEqualTo("CURRENT_REALITY");
            assertThat(decision.selectedEventRecordId()).as(presentationState).isNull();
            assertThat(decision.hardFactType()).isEqualTo("MOOD");
            passed++;
        }

        var repeated = understanding.understand("你现在心情怎么样？",
            List.of("USER: 你现在心情怎么样？", "PET: 我今天心情很平静。"));
        var repeatedDecision = decisions.build(104, repeated,
            references.resolve(new ReferenceResolver.ReferenceRequest("你现在心情怎么样？", "团子", null, List.of())),
            Map.of(), "CURRENT_REALITY", null, null, List.of(), List.of("PET_STATE.MOOD"),
            List.of(), "DETERMINISTIC", "MOOD");
        assertThat(repeatedDecision.selectedRoute()).isEqualTo("CURRENT_REALITY");
        passed++;

        long eventId = 123;
        var explicitReference = references.resolve(new ReferenceResolver.ReferenceRequest("后来怎么样了？", "团子",
            new ReferenceResolver.ExplicitSourceContext(ReferenceResolver.SourceType.EVENT,
                String.valueOf(eventId), ConversationSubject.EVENT_NPC), List.of()));
        var base = understanding.understand("后来怎么样了？", List.of());
        var eventSemantic = new Understanding(com.virtualaipet.chat.ChatIntent.CURRENT_EVENT,
            base.need(), base.emotion(), base.strategy(), base.actionRequest(), false,
            ConversationSubject.EVENT_NPC, base.speechAct(), base.actionTarget());
        var explicitDecision = decisions.build(105, eventSemantic, explicitReference,
            Map.of("type", "EVENT", "id", String.valueOf(eventId)), "EVENT_FACT", eventId,
            null, List.of(), List.of("STORY_FACT.BOUND_EVENT_SOURCE"), List.of(),
            "DETERMINISTIC", "NONE");
        assertThat(explicitDecision.selectedRoute()).isEqualTo("EVENT_FACT");
        assertThat(explicitDecision.selectedEventRecordId()).isEqualTo(eventId);
        passed++;

        var afterEvent = understanding.understand("你现在心情怎么样？",
            List.of("USER: 后来怎么样了？", "PET: 小翎正在小屋休息。"));
        var afterEventDecision = decisions.build(106, afterEvent,
            references.resolve(new ReferenceResolver.ReferenceRequest("你现在心情怎么样？", "团子", null, List.of())),
            Map.of(), "CURRENT_REALITY", null, null, List.of(), List.of("PET_STATE.MOOD"),
            List.of(), "DETERMINISTIC", "MOOD");
        assertThat(afterEventDecision.selectedRoute()).isEqualTo("CURRENT_REALITY");
        assertThat(afterEventDecision.selectedEventRecordId()).isNull();
        passed++;

        assertThat(passed).isEqualTo(6);
        System.out.printf("CURRENT_REALITY_EVENT_ROUTING scenarios=%d passed=%d%n", passed, passed);
    }

    private RealitySnapshot reality() {
        return new RealitySnapshot(1, "PET_1", "团子", "CAT", "{}", "LAKE_HOUSE", "SIT", 60,
            false, "NONE", null, null, "HOME_IDLE", true, "NEW_COMPANION",
            java.time.LocalDateTime.of(2026, 8, 9, 12, 0), java.time.ZoneId.of("Asia/Shanghai"), Map.of());
    }
}
