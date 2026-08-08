package com.virtualaipet.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.virtualaipet.api.ApiException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** Small stateless token for P0 device login; the client never supplies a user id. */
@Service
public class BearerTokenService {
    private final ObjectMapper json;
    private final String secret;
    private final long ttlSeconds;

    public BearerTokenService(ObjectMapper json,
                              @Value("${virtual-pet.auth.secret:}") String secret,
                              @Value("${virtual-pet.auth.ttl-seconds:2592000}") long ttlSeconds) {
        this.json = json;
        this.secret = secret == null ? "" : secret;
        this.ttlSeconds = Math.max(60, ttlSeconds);
    }

    public String issue(long userId) {
        requireConfigured();
        try {
            String payload = encode(json.writeValueAsBytes(Map.of("uid", userId, "exp", Instant.now().getEpochSecond() + ttlSeconds)));
            return payload + "." + sign(payload);
        } catch (Exception exception) { throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "登录令牌无法生成"); }
    }

    public CurrentUserContext verify(String authorization) {
        requireConfigured();
        if (authorization == null || !authorization.startsWith("Bearer ")) throw unauthorized();
        String[] parts = authorization.substring(7).trim().split("\\.");
        if (parts.length != 2 || !constantTime(parts[1], sign(parts[0]))) throw unauthorized();
        try {
            @SuppressWarnings("unchecked") Map<String, Object> payload = json.readValue(Base64.getUrlDecoder().decode(parts[0]), Map.class);
            long userId = ((Number) payload.get("uid")).longValue();
            long expiry = ((Number) payload.get("exp")).longValue();
            if (userId <= 0 || Instant.now().getEpochSecond() >= expiry) throw unauthorized();
            return new CurrentUserContext(userId);
        } catch (ApiException exception) { throw exception; }
        catch (Exception exception) { throw unauthorized(); }
    }

    private String sign(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return encode(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) { throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "登录令牌无法验证"); }
    }
    private void requireConfigured() { if (secret.length() < 32) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "认证密钥未配置"); }
    private ApiException unauthorized() { return new ApiException(HttpStatus.UNAUTHORIZED, "登录已失效或无权访问"); }
    private String encode(byte[] bytes) { return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes); }
    private boolean constantTime(String left, String right) {
        return java.security.MessageDigest.isEqual(left.getBytes(StandardCharsets.UTF_8), right.getBytes(StandardCharsets.UTF_8));
    }
}
