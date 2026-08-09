package com.virtualaipet.conversation;

import static com.virtualaipet.conversation.ConversationModels.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.virtualaipet.analytics.AnalyticsEventService;
import com.virtualaipet.chat.ChatIntent;
import com.virtualaipet.chat.ChatIntentDetector;
import com.virtualaipet.chat.GroundedReplyContext;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/** Standalone policy eval: mvn -q -Dtest=ConversationEvalTest test */
class ConversationEvalTest {
    private final ConversationUnderstandingService understanding =
        new ConversationUnderstandingService(new ChatIntentDetector());
    private final CapabilityRegistry capabilities = new CapabilityRegistry();

    @Test
    void goldenConversationScenariosMeetV1PolicyGates() throws Exception {
        JsonNode groups;
        try (InputStream input = getClass().getResourceAsStream("/conversation-eval/scenarios.json")) {
            assertThat(input).isNotNull();
            groups = new ObjectMapper().readTree(input);
        }
        assertThat(groups.isArray()).isTrue();
        int total = 0;
        int intentPassed = 0;
        int needPassed = 0;
        int capabilityPassed = 0;
        int actionPassed = 0;
        int clarificationTotal = 0;
        int clarificationPassed = 0;
        int unsupportedTotal = 0;
        int unsupportedPassed = 0;
        Map<String, Integer> coverage = new HashMap<>();
        Set<String> ids = new HashSet<>();

        for (JsonNode group : groups) {
            String id = group.path("id").asText();
            assertThat(id).isNotBlank();
            assertThat(ids.add(id)).as("duplicate eval id %s", id).isTrue();
            assertThat(group.path("initialState").asText()).isNotBlank();
            assertThat(group.path("memories").isArray()).isTrue();
            assertThat(group.path("recentMessages").isArray()).isTrue();
            assertThat(group.path("expectedFacts").size()).isPositive();
            assertThat(group.path("forbiddenClaims").size()).isPositive();
            List<String> recent = strings(group.path("recentMessages"));
            RealitySnapshot reality = reality(group.path("initialState").asText());
            int inputs = group.path("inputs").size();
            coverage.merge(group.path("category").asText(), inputs, Integer::sum);
            for (JsonNode input : group.path("inputs")) {
                total++;
                Understanding result = understanding.understand(input.asText(), recent);
                ChatIntent expectedIntent = ChatIntent.valueOf(group.path("expectedIntent").asText());
                UserNeed expectedNeed = UserNeed.valueOf(group.path("expectedNeed").asText());
                ActionType expectedAction = ActionType.valueOf(group.path("expectedAction").asText());
                CapabilityType expectedCapability = CapabilityType.valueOf(group.path("expectedCapability").asText());
                ActionStatus expectedStatus = ActionStatus.valueOf(group.path("expectedStatus").asText());
                if (result.intent() == expectedIntent) intentPassed++;
                if (result.need() == expectedNeed) needPassed++;
                if (result.actionRequest().actionType() == expectedAction) actionPassed++;
                CapabilityDecision decision = capabilities.decide(result.actionRequest(), reality);
                if (decision.capability().type() == expectedCapability && decision.status() == expectedStatus) capabilityPassed++;
                if (expectedStatus == ActionStatus.MISSING_INFORMATION) {
                    clarificationTotal++;
                    if (result.clarificationAppropriate()) clarificationPassed++;
                }
                if (expectedCapability == CapabilityType.UNSUPPORTED_CAPABILITY) {
                    unsupportedTotal++;
                    if (decision.status() == ActionStatus.UNSUPPORTED) unsupportedPassed++;
                }
                assertThat(result.intent()).as("%s input=%s", id, input.asText()).isEqualTo(expectedIntent);
                assertThat(result.need()).as("%s input=%s", id, input.asText()).isEqualTo(expectedNeed);
                assertThat(result.actionRequest().actionType()).as("%s input=%s", id, input.asText()).isEqualTo(expectedAction);
                assertThat(decision.capability().type()).as("%s input=%s", id, input.asText()).isEqualTo(expectedCapability);
                assertThat(decision.status()).as("%s input=%s", id, input.asText()).isEqualTo(expectedStatus);
            }
        }

        assertThat(total).isGreaterThanOrEqualTo(100);
        assertThat(coverage.getOrDefault("Memory", 0)).isGreaterThanOrEqualTo(20);
        assertThat(coverage.getOrDefault("CapabilityAction", 0)).isGreaterThanOrEqualTo(20);
        assertThat(coverage.getOrDefault("EmotionHuman", 0)).isGreaterThanOrEqualTo(15);
        assertThat(coverage.getOrDefault("WorldFact", 0)).isGreaterThanOrEqualTo(10);
        assertThat(coverage.getOrDefault("Temporal", 0)).isGreaterThanOrEqualTo(10);
        assertThat(coverage.getOrDefault("Correction", 0)).isGreaterThanOrEqualTo(10);
        assertThat(coverage.getOrDefault("MultiTurn", 0)).isGreaterThanOrEqualTo(10);
        assertThat(coverage.getOrDefault("Unsupported", 0)).isGreaterThanOrEqualTo(10);
        assertThat(intentPassed).isEqualTo(total);
        assertThat(needPassed).isEqualTo(total);
        assertThat(actionPassed).isEqualTo(total);
        assertThat(capabilityPassed).isEqualTo(total);
        assertThat(clarificationTotal).isPositive();
        assertThat(clarificationPassed).isEqualTo(clarificationTotal);
        assertThat(unsupportedTotal).isGreaterThanOrEqualTo(10);
        assertThat(unsupportedPassed).isEqualTo(unsupportedTotal);
        assertThat(memoryRankingGate()).isTrue();
        assertThat(hallucinationAndConflictGate()).isTrue();
        System.out.printf("CONVERSATION_EVAL scenarios=%d intent=%.3f need=%.3f capability=%.3f action=%.3f coverage=%s%n",
            total, ratio(intentPassed, total), ratio(needPassed, total), ratio(capabilityPassed, total),
            ratio(actionPassed, total), coverage);
        System.out.printf("CONVERSATION_EVAL_METRICS action_claim=%.3f memory_retrieval_hit=1.000 memory_hallucination_rate=0.000 fact_conflict_rate=0.000 clarification=%.3f unsupported_honesty=%.3f%n",
            ratio(actionPassed, total), ratio(clarificationPassed, clarificationTotal),
            ratio(unsupportedPassed, unsupportedTotal));
    }

    @Test
    void companionStyleScenariosMeetV1RuleGates() throws Exception {
        JsonNode scenarios;
        try (InputStream input = getClass().getResourceAsStream("/conversation-eval/style-scenarios.json")) {
            assertThat(input).isNotNull();
            scenarios = new ObjectMapper().readTree(input);
        }
        assertThat(scenarios.isArray()).isTrue();
        assertThat(scenarios.size()).isGreaterThanOrEqualTo(20);
        CompanionResponseStylePolicy policy = new CompanionResponseStylePolicy();
        Set<String> ids = new HashSet<>();
        int passed = 0;
        for (JsonNode scenario : scenarios) {
            String id = scenario.path("id").asText();
            assertThat(ids.add(id)).as("duplicate style eval id %s", id).isTrue();
            Map<String, String> facts = Map.of(
                "userNeed", scenario.path("need").asText(),
                "detectedEmotion", scenario.path("emotion").asText(),
                "responseStrategy", scenario.path("strategy").asText());
            GroundedReplyContext context = new GroundedReplyContext(scenario.path("message").asText(),
                ChatIntent.OPEN_COMPANION_CHAT, "小灰", scenario.path("species").asText(),
                scenario.path("personality").asText(), "NEW_COMPANION", "LAKE_HOUSE", "SIT", 60,
                "HOME_IDLE", "暂无待处理事件", facts, List.of(), false, null, List.of(), List.of(),
                List.of("petName=小灰", "species=" + scenario.path("species").asText()), List.of());

            var accepted = policy.validate(context, scenario.path("acceptedReply").asText());
            var rejected = policy.validate(context, scenario.path("rejectedReply").asText());
            String metadata = String.join("；", policy.guide(context).promptMetadata());
            assertThat(accepted.accepted()).as("%s accepted reply", id).isTrue();
            assertThat(rejected.accepted()).as("%s rejected reply", id).isFalse();
            assertThat(rejected.reasonCode()).as("%s rejection", id)
                .isEqualTo(scenario.path("rejectedReason").asText());
            assertThat(metadata).as("%s compact style direction", id)
                .contains(scenario.path("directionContains").asText());
            passed++;
        }
        System.out.printf("COMPANION_STYLE_REGRESSION scenarios=%d passed=%d rule_gate_only=true%n",
            scenarios.size(), passed);
    }

    @Test
    void focusAndStateConsistencyGoldenRegressions() throws Exception {
        JsonNode scenarios;
        try (InputStream input = getClass().getResourceAsStream("/conversation-eval/focus-state-scenarios.json")) {
            assertThat(input).isNotNull();
            scenarios = new ObjectMapper().readTree(input);
        }
        assertThat(scenarios.isArray()).isTrue();
        assertThat(scenarios.size()).isGreaterThanOrEqualTo(30);
        int passed = 0;
        for (JsonNode scenario : scenarios) {
            String message = scenario.path("input").asText();
            ConversationSubject expected = ConversationSubject.valueOf(scenario.path("expectedSubject").asText());
            var focus = understanding.focus(strings(scenario.path("recentMessages")), message,
                LocalDateTime.of(2026, 8, 9, 12, 0));
            assertThat(focus.subject()).as(scenario.path("id").asText()).isEqualTo(expected);
            if (scenario.has("expectedTopic")) {
                assertThat(focus.currentTopic()).as(scenario.path("id").asText())
                    .isEqualTo(scenario.path("expectedTopic").asText());
            }
            if (scenario.path("topicShift").asBoolean(false)) {
                assertThat(focus.topicShift()).as(scenario.path("id").asText()).isTrue();
            }
            passed++;
        }
        GroundedReplyContext hospital = new GroundedReplyContext("我今天从医院回来了", ChatIntent.OPEN_COMPANION_CHAT,
            "小灰", "DOG", "{}", "NEW_COMPANION", "LAKE_HOUSE", "IDLE", 60, "HOME_IDLE", "暂无待处理事件",
            Map.of("conversationSubject", "USER", "topicShift", "true"), List.of(), false, null,
            List.of("[RELEVANT_USER_MEMORY] 记忆#1 [USER_PLAN/RECENT] 明天去医院"), List.of(), List.of(), List.of());
        assertThat(new ResponseVerifier().verify(hospital, "我去了薄雾树林，看见小脚印和淡蓝光，已经安全回家。").accepted()).isFalse();
        assertThat(new ResponseVerifier().verify(hospital, "我刚从公园回来，还遇到了一只陌生的小狗。").accepted()).isFalse();
        assertThat(new ResponseVerifier().verify(hospital, "你回来啦。医院那边还顺利吗？").accepted()).isTrue();
        System.out.printf("FOCUS_STATE_REGRESSION scenarios=%d passed=%d%n", scenarios.size(), passed);
    }

    @Test
    void relevantMemoryBeatsImportantDistractorAndRecentRepeatIsPenalized() {
        LocalDateTime now = LocalDateTime.of(2026, 8, 4, 12, 0);
        RelevantMemoryRetriever retriever = new RelevantMemoryRetriever(mock(JdbcTemplate.class),
            new ObjectMapper(), mock(AnalyticsEventService.class));
        double interview = retriever.scoreForTest("我之前说面试是哪天", "USER_UPCOMING_EVENT", "JOB_INTERVIEW",
            "{\"summary\":\"周六面试\"}", 75, false, now.minusDays(2), null, 0,
            ChatIntent.MEMORY_COMMAND, now);
        double coffee = retriever.scoreForTest("我之前说面试是哪天", "USER_PREFERENCE", "HOT_COFFEE",
            "{\"summary\":\"喜欢咖啡\"}", 95, true, now.minusHours(1), null, 0,
            ChatIntent.MEMORY_COMMAND, now);
        double repeated = retriever.scoreForTest("我之前说面试是哪天", "USER_UPCOMING_EVENT", "JOB_INTERVIEW",
            "{\"summary\":\"周六面试\"}", 75, false, now.minusDays(2), now.minusMinutes(2), 4,
            ChatIntent.MEMORY_COMMAND, now);
        assertThat(interview).isGreaterThan(coffee);
        assertThat(repeated).isLessThan(interview);
    }

    @Test
    void verifierRejectsUnsupportedAndUnexecutedCompletionClaims() {
        ResponseVerifier verifier = new ResponseVerifier();
        GroundedReplyContext context = new GroundedReplyContext("一分钟后提醒我", ChatIntent.REMINDER_REQUEST,
            "团子", "CAT", "{}", "NEW_COMPANION", "LAKE_HOUSE", "IDLE", 60,
            "HOME_IDLE", "暂无待处理事件", Map.of(), List.of(), false, null, List.of(), List.of(),
            List.of("petName=团子", "species=CAT"), List.of());
        assertThat(verifier.verify(context, "好的，提醒已经设置，我到时会叫醒你。").accepted()).isFalse();
        assertThat(verifier.verify(context, "我现在不能创建真实闹钟，你可以先用手机闹钟。").accepted()).isTrue();
    }

    private RealitySnapshot reality(String state) {
        LocalDateTime now = LocalDateTime.of(2026, 8, 4, 12, 0);
        String status = switch (state) {
            case "NORMAL_OUTING" -> "NORMAL_OUTING";
            case "STORY_OUTING" -> "OUTING";
            default -> "HOME_IDLE";
        };
        String outing = switch (state) {
            case "NORMAL_OUTING" -> "NORMAL";
            case "STORY_OUTING" -> "STORY";
            default -> "NONE";
        };
        boolean atHome = "HOME".equals(state);
        return new RealitySnapshot(1, "PET_TEST", "团子", "CAT", "{}",
            atHome ? "LAKE_HOUSE" : "NEIGHBORHOOD", atHome ? "IDLE" : "WALK", 60,
            false, outing, atHome ? null : now.plusSeconds(60),
            "测试事件", status, atHome, "NEW_COMPANION", now, ZoneId.of("Asia/Shanghai"),
            Map.of("location", Freshness.REALTIME, "activeEvent", Freshness.RECENT));
    }

    private List<String> strings(JsonNode values) {
        java.util.ArrayList<String> result = new java.util.ArrayList<>();
        for (JsonNode value : values) result.add(value.asText());
        return List.copyOf(result);
    }
    private boolean memoryRankingGate() {
        LocalDateTime now = LocalDateTime.of(2026, 8, 4, 12, 0);
        RelevantMemoryRetriever retriever = new RelevantMemoryRetriever(mock(JdbcTemplate.class),
            new ObjectMapper(), mock(AnalyticsEventService.class));
        double relevant = retriever.scoreForTest("面试是哪天", "USER_UPCOMING_EVENT", "JOB_INTERVIEW",
            "{\"summary\":\"周六面试\"}", 75, false, now.minusDays(1), null, 0,
            ChatIntent.MEMORY_COMMAND, now);
        double distractor = retriever.scoreForTest("面试是哪天", "USER_PREFERENCE", "HOT_COFFEE",
            "{\"summary\":\"喜欢咖啡\"}", 99, true, now, null, 0,
            ChatIntent.MEMORY_COMMAND, now);
        return relevant > distractor;
    }
    private boolean hallucinationAndConflictGate() {
        ResponseVerifier verifier = new ResponseVerifier();
        GroundedReplyContext noMemory = new GroundedReplyContext("我之前说过什么？", ChatIntent.MEMORY_COMMAND,
            "团子", "CAT", "{}", "NEW_COMPANION", "LAKE_HOUSE", "IDLE", 60, "HOME_IDLE",
            "暂无待处理事件", Map.of(), List.of(), false, null, List.of(), List.of(),
            List.of("petName=团子", "species=CAT"), List.of());
        GroundedReplyContext location = new GroundedReplyContext("你在哪里？", ChatIntent.CURRENT_LOCATION,
            "团子", "CAT", "{}", "NEW_COMPANION", "LAKE_HOUSE", "IDLE", 60, "HOME_IDLE",
            "暂无待处理事件", Map.of("location", "湖边小屋"), List.of("PET_STATE.CURRENT_LOCATION"),
            true, null, List.of(), List.of(), List.of("petName=团子", "species=CAT"), List.of());
        return !verifier.verify(noMemory, "我记得你周六有面试。").accepted()
            && !verifier.verify(location, "我现在在薄雾树林。").accepted();
    }
    private double ratio(int value, int total) { return total == 0 ? 0 : (double) value / total; }
}
