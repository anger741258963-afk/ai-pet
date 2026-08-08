package com.virtualaipet.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AiGoldenCasesTest {
    @Test
    void goldenCasesAreValidAndCoverEveryDeclaredRoute() throws Exception {
        try (InputStream input = getClass().getResourceAsStream("/ai/golden-cases/cases.json")) {
            JsonNode cases = new ObjectMapper().readTree(input);
            assertThat(cases.isArray()).isTrue(); assertThat(cases.size()).isGreaterThanOrEqualTo(20);
            Set<String> ids = new HashSet<>(); Set<ChatRoute> routes = new HashSet<>();
            for (JsonNode entry : cases) {
                assertThat(entry.path("caseId").asText()).isNotBlank(); assertThat(ids.add(entry.path("caseId").asText())).isTrue();
                assertThat(entry.path("userMessage").asText()).isNotBlank(); assertThat(entry.path("maxReplyLength").asInt()).isPositive();
                ChatRoute route = ChatRoute.valueOf(entry.path("expectedRoute").asText()); routes.add(route);
                for (JsonNode forbidden : entry.path("mustNotContain")) assertThat(forbidden.asText()).isNotBlank();
            }
            assertThat(routes).contains(ChatRoute.GENERAL_COMPANION_CHAT, ChatRoute.WORLD_FACT_QUERY,
                ChatRoute.USER_EVENT_FEEDBACK, ChatRoute.OUTING_ADVICE, ChatRoute.MEMORY_QUERY);
        }
    }
}
