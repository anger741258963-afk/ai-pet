package com.virtualaipet.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.virtualaipet.auth.AuthInterceptor;
import com.virtualaipet.auth.CurrentUserContext;
import com.virtualaipet.auth.OwnedPetResolver;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Local-only, authenticated reply trace. It never returns prompts, memories, or the raw user message. */
@RestController
@RequestMapping("/api/dev/chat-debug")
@Profile({"local", "dev", "test"})
@ConditionalOnProperty(prefix = "virtual-pet.dev-auth", name = "enabled", havingValue = "true")
public class DevChatDebugController {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final OwnedPetResolver ownership;

    public DevChatDebugController(JdbcTemplate jdbc, ObjectMapper json, OwnedPetResolver ownership) {
        this.jdbc = jdbc;
        this.json = json;
        this.ownership = ownership;
    }

    @GetMapping("/pets/{petNo}/replies/{requestId}")
    public ReplyTrace trace(@RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,
                            @PathVariable String petNo, @PathVariable String requestId) {
        ownership.require(user.userId(), petNo);
        Long petId = jdbc.queryForObject("SELECT id FROM pet WHERE user_id=? AND pet_no=? AND status=1",
            Long.class, user.userId(), petNo);
        ReplyTrace messageTrace = jdbc.query("""
            SELECT p.content, CAST(p.structured_metadata_json AS CHAR) metadata
            FROM pet_chat_message u JOIN pet_chat_message p
              ON p.pet_id=u.pet_id AND p.role='PET' AND p.id>u.id
            WHERE u.pet_id=? AND u.role='USER' AND u.request_id=?
              AND JSON_UNQUOTE(JSON_EXTRACT(p.structured_metadata_json,'$.requestId'))=?
            ORDER BY p.id LIMIT 1
            """, (rs, n) -> fromMetadata(requestId, rs.getString("content"), rs.getString("metadata")),
            petId, requestId, requestId).stream().findFirst().orElse(null);
        if (messageTrace != null) return messageTrace;
        return jdbc.query("""
            SELECT CAST(properties_json AS CHAR) metadata FROM analytics_event
            WHERE user_id=? AND pet_id=? AND request_id=? AND event_name='CHAT_REPLY_TRACE'
            ORDER BY id DESC LIMIT 1
            """, (rs, n) -> fromMetadata(requestId, "", rs.getString("metadata")),
            user.userId(), petId, requestId).stream().findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "未找到对应回复调试记录"));
    }

    private ReplyTrace fromMetadata(String requestId, String finalReply, String raw) {
        try {
            JsonNode node = json.readTree(raw == null ? "{}" : raw);
            return new ReplyTrace(requestId, node.path("detectedIntent").asText("UNKNOWN"),
                node.path("replyPath").asText("UNKNOWN"), node.path("modelInvoked").asBoolean(false),
                node.path("modelSucceeded").asBoolean(false), blank(node.path("fallbackType").asText()),
                strings(node.path("groundedFactIds")), node.path("storyActionExecuted").asBoolean(false),
                node.path("safetyDecision").asText("UNKNOWN"), node.path("providerLatencyMs").asLong(0), finalReply);
        } catch (Exception exception) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "回复调试元数据无法解析");
        }
    }

    private List<String> strings(JsonNode node) {
        if (!node.isArray()) return List.of();
        java.util.ArrayList<String> result = new java.util.ArrayList<>();
        node.forEach(value -> result.add(value.asText()));
        return List.copyOf(result);
    }

    private String blank(String value) { return value == null || value.isBlank() ? null : value; }

    public record ReplyTrace(String requestId, String detectedIntent, String replyPath,
                             boolean modelInvoked, boolean modelSucceeded, String fallbackType,
                             List<String> groundedFactIds, boolean storyActionExecuted,
                             String safetyDecision, long providerLatencyMs, String finalReply) {}
}
