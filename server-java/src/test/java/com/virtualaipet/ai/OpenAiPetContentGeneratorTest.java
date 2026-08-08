package com.virtualaipet.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class OpenAiPetContentGeneratorTest {
    @Test
    void lengthWithOnlyReasoningIsClassifiedAsOutputTruncated() throws Exception {
        HttpServer server = server("{\"choices\":[{\"finish_reason\":\"length\",\"message\":{\"content\":\"\",\"reasoning_content\":\"reasoning only\"}}]}");
        try {
            var result = generator(server).generateReply(context());

            assertThat(result.status()).isEqualTo("FALLBACK");
            assertThat(result.failureReason()).isEqualTo("OUTPUT_TRUNCATED");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void acceptsJsonWrappedInAMarkdownFence() throws Exception {
        HttpServer server = server("{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"```json\\n{\\\"summary\\\":\\\"好\\\",\\\"petSpeech\\\":\\\"好\\\",\\\"diaryDraft\\\":\\\"好\\\",\\\"emotion\\\":\\\"CALM\\\",\\\"suggestedAction\\\":\\\"IDLE\\\"}\\n```\"}}],\"usage\":{\"prompt_tokens\":1,\"completion_tokens\":1}}");
        try {
            var result = generator(server).generateReply(context());

            assertThat(result.status()).isEqualTo("SUCCESS");
            assertThat(result.content().petSpeech()).isEqualTo("好");
        } finally {
            server.stop(0);
        }
    }

    private HttpServer server(String body) throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/chat/completions", exchange -> {
            byte[] response = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        return server;
    }

    private OpenAiPetContentGenerator generator(HttpServer server) {
        return new OpenAiPetContentGenerator(new ObjectMapper(), "test-key",
            "http://127.0.0.1:" + server.getAddress().getPort(), "test-model",
            Duration.ofSeconds(2), 512, 0, 0, 0);
    }

    private AiModels.PetReplyContext context() {
        return new PetContentService(new FakePetContentGenerator(FakePetContentGenerator.Mode.SUCCESS), "fake")
            .replyContext("栗子", "CAT", "GENTLE", "50", "LAKE_HOUSE", "SIT", "HOME_IDLE",
                "暂无待处理事件", List.of(), List.of(), "你好", 90, "我听见啦。");
    }
}
